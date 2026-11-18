package com.qingjizhang.app.vm

import com.qingjizhang.app.data.Reimburse
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.util.UserError
import kotlinx.coroutines.launch

/**
 * 报销管理的命令（v2.69.0）。
 *
 * 与攒钱计划最大的区别：**它会真的写一笔收入流水、真的改账户余额**。
 * 收入是「报销到账」，跟原始支出是两条独立记录 —— 支出扣全额、收入加回来，
 * 净支出自然对上，历史账一分都不用回填。
 */

fun AppViewModel.setReimburseDraft(ids: Set<Long>) {
    _reimburseDraft.value = ids
}

fun AppViewModel.clearReimburseDraft() {
    _reimburseDraft.value = emptySet()
}

fun AppViewModel.toggleReimburseDraft(id: Long) {
    _reimburseDraft.value = _reimburseDraft.value.let {
        if (id in it) it - id else it + id
    }
}

/**
 * 提交报销单。
 *
 * @param items 账单 id to 本次报销金额（分）。金额由界面算好（全额 = 可报额度，
 *              部分 = 用户改过的数，按比例分摊 = 各条摊到的数），这里只负责落库。
 * @param onDone 报销单 id；0 = 一条都没报成（额度已失效 / 账户无效）
 */
fun AppViewModel.submitReimburse(
    title: String,
    accountId: Long,
    dateMillis: Long,
    items: List<Pair<Long, Long>>,
    onDone: (Long) -> Unit = {}
) {
    val total = items.sumOf { it.second }
    scope.launch {
        runCatching {
            val id = repo().createReimbursement(
                ledgerId = currentLedgerId.value,
                title = title.trim(),
                accountId = accountId,
                dateMillis = dateMillis,
                items = items
            )
            if (id == 0L) {
                _snack.emit("这批账单已经报完了，没有可报金额")
            } else {
                _reimburseDraft.value = emptySet()
                _reimburseDone.value = true
                _snack.emit("已报销 ¥${Money.text(total)}，到账记入收入")
                onDone(id)
            }
        }.onFailure { _snack.emit(UserError.text("报销失败", it)) }
    }
}

/** 撤销整张报销单：删单 + 回滚已报金额 + 删掉那笔自动生成的收入 */
fun AppViewModel.deleteReimbursement(reimburse: Reimburse) {
    scope.launch {
        runCatching {
            repo().deleteReimbursement(reimburse)
            _snack.emit("已撤销这笔报销，¥${Money.text(reimburse.amountCents)} 已从收入中移除")
        }.onFailure { _snack.emit(UserError.text("撤销失败", it)) }
    }
}
