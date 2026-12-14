package com.qingjizhang.app.vm

import com.qingjizhang.app.data.BillTemplate
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.data.quickEntryOrNull
import com.qingjizhang.app.util.UserError
import kotlinx.coroutines.launch

/**
 * 记账模板命令（v2.42.0 · §8.6）。
 *
 * 与 `AppViewModelTxn.kt` 分开，因为模板不是账单：它不写 txn 表、不动余额、
 * 不进回收站，删模板对历史账**零影响**。混在记账命令里容易让人以为它有统计副作用。
 */

/** 新建或更新一条模板；成功返回是否落库成功（面板「存为模板」要据此提示） */
fun AppViewModel.saveTemplate(template: BillTemplate, isNew: Boolean) {
    scope.launch {
        runCatching {
            if (isNew) repo().addTemplate(template) else repo().updateTemplate(template)
            _snack.emit(if (isNew) "已存为模板「${template.name}」" else "模板已保存")
        }.onFailure { _snack.emit(UserError.text("保存模板失败", it)) }
    }
}

fun AppViewModel.deleteTemplate(template: BillTemplate) {
    scope.launch {
        runCatching {
            repo().deleteTemplate(template)
            _snack.emit("已删除模板「${template.name}」")
        }.onFailure { _snack.emit(UserError.text("删除模板失败", it)) }
    }
}

/** 置顶开关：模板管理页那一行的图钉 */
fun AppViewModel.toggleTemplatePinned(template: BillTemplate) {
    scope.launch {
        runCatching { repo().updateTemplate(template.copy(pinned = !template.pinned)) }
    }
}

/**
 * 面板里点了某个模板：把使用次数 +1，用于横条排序。
 *
 * 只记「用过一次」，不检查这笔最后有没有真的保存 —— 用户点了模板却取消记账，
 * 说明这个模板他也不常用，多算一次不会把排序带偏；反过来要是等保存成功才 +1，
 * 又得把模板 id 一路传到保存逻辑里，代价比收益大。
 */
fun AppViewModel.bumpTemplateUse(id: Long) {
    if (id <= 0L) return
    scope.launch { runCatching { repo().bumpTemplateUse(id) } }
}

/**
 * v2.97.0 · 随手记：**点一下直接记一笔**（时间是现在）。
 *
 * 走的是「模板 → 一笔账」这条路：金额 / 分类 / 账户 / 备注 / 商家 / 标签 / 口径开关 /
 * 退款手续费优惠全部照抄，不打开面板、不等用户确认 —— 这是用户自己点的一下，属于显式记账，
 * 不是自动入账。
 *
 * 返回 false = **这一条不能一键记**（金额为 0 / 分类或账户已被删），调用方要退回
 * 「套用模板打开面板」那条老路让用户补齐，绝不能替用户猜一个值写进账本。
 * 成功时发 [SavedEntryEvent]（带撤销），首页弹顶部玻璃胶囊。
 */
suspend fun AppViewModel.quickAddFromTemplate(t: BillTemplate): Boolean {
    if (t.ledgerId != _currentLedgerId.value) return false
    val draft = t.quickEntryOrNull(
        validCategoryIds = categories.value.mapTo(mutableSetOf()) { it.id },
        validAccountIds = accounts.value.mapTo(mutableSetOf()) { it.id },
        validTagIds = tags.value.mapTo(mutableSetOf()) { it.id }
    ) ?: return false
    val txn = Txn(
        ledgerId = t.ledgerId,
        accountId = draft.accountId,
        categoryId = draft.categoryId,
        type = draft.type,
        amountCents = draft.amountCents,
        note = draft.note,
        merchant = draft.merchant,
        dateMillis = System.currentTimeMillis(),
        excludeFromStats = draft.excludeFromStats,
        excludeFromBudget = draft.excludeFromBudget,
        refundCents = draft.refundCents,
        feeCents = draft.feeCents,
        discountCents = draft.discountCents
    )
    val id = writeTxnId(txn, isNew = true, tagIds = draft.tagIds)
    if (id < 0L) return false
    bumpTemplateUse(t.id)
    _snack.emit(savedNoticeOf(txn, id, quickName = t.name))
    return true
}

/**
 * v2.97.0：随手记拖拽后落库手动顺序。
 *
 * [ordered] 是用户看到的顺序；空 / 只有一条不用写。失败不提示 —— 顺序错了只是排序不对，
 * 下次拖一下就好，弹一条「保存失败」反而吓人。
 */
fun AppViewModel.reorderTemplates(ordered: List<BillTemplate>) {
    if (ordered.size <= 1) return
    scope.launch { runCatching { repo().reorderTemplates(ordered) } }
}

/**
 * v2.97.0：随手记页右上角「＋」的新建草稿。
 *
 * id = 0 表示**还没落库**，记一笔面板据此走「新建模板」而不是「改模板」；
 * 顺序直接排在现有条目之后。
 */
suspend fun AppViewModel.newTemplateDraft(): BillTemplate = BillTemplate(
    ledgerId = _currentLedgerId.value,
    name = "",
    sortOrder = repo().nextTemplateSortOrder(_currentLedgerId.value)
)

/**
 * 把当前面板的内容存成模板。
 *
 * 金额、分类、账户、备注、商家、标签都照抄；**互转 / 借贷不存**（见 `BillTemplate` 类注释）。
 * 名字空了给个默认名，别让用户卡在「必须起名」这一步上。
 *
 * v2.50.0：口径开关（不计入收支 / 不计入预算）与退款 / 手续费 / 优惠也一并记住。
 * 这几个字段才是「每次都要重拨」的部分，只存金额分类等于只存了一半。
 */
fun AppViewModel.saveCurrentAsTemplate(
    name: String,
    type: TxnType,
    amountCents: Long,
    categoryId: Long,
    accountId: Long,
    note: String,
    merchant: String,
    tagIds: List<Long>,
    excludeFromStats: Boolean = false,
    excludeFromBudget: Boolean = false,
    refundCents: Long = 0L,
    feeCents: Long = 0L,
    discountCents: Long = 0L
) {
    if (type != TxnType.EXPENSE && type != TxnType.INCOME) {
        toast("互转与借贷不存模板（要两个账户，一键填一半反而更慢）")
        return
    }
    val finalName = name.trim().ifBlank {
        note.trim().ifBlank { if (type == TxnType.INCOME) "收入模板" else "支出模板" }
    }
    saveTemplate(
        BillTemplate(
            ledgerId = currentLedgerId.value,
            name = finalName,
            type = type,
            amountCents = amountCents.coerceAtLeast(0L),
            categoryId = categoryId,
            accountId = accountId,
            note = note,
            merchant = merchant,
            tagIdsCsv = tagIds.joinToString(","),
            excludeFromStats = excludeFromStats,
            excludeFromBudget = excludeFromBudget,
            refundCents = refundCents.coerceAtLeast(0L),
            feeCents = feeCents.coerceAtLeast(0L),
            discountCents = discountCents.coerceAtLeast(0L),
            pinned = false
        ),
        isNew = true
    )
}
