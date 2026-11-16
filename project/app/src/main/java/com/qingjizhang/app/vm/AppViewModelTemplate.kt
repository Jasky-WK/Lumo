package com.qingjizhang.app.vm

import com.qingjizhang.app.data.BillTemplate
import com.qingjizhang.app.data.TxnType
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
