package com.qingjizhang.app.vm

import com.qingjizhang.app.data.AutoInvest
import com.qingjizhang.app.data.Holding
import com.qingjizhang.app.data.HoldingGroup
import com.qingjizhang.app.data.HoldingLog
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.util.UserError
import kotlinx.coroutines.launch

/**
 * 投资理财持仓的命令（v2.76.0 建立 / v2.76.1 改口径）。
 *
 * 这里的写入**不改变账户余额**：余额只认「初始余额 + 流水」（转账、买入卖出都记在账单里），
 * 持仓只表示「这笔钱分配给了哪些产品」。增删改持仓影响的是「已分配 / 未分配」，
 * 口径在 `InvestLogic`。
 *
 * 所以这里没有「记账」逻辑：投资不是消费，浮盈浮亏也不进收支统计；
 * 卖出落袋那笔由用户自己记（收入或互转），那时才真正算数。
 */

fun AppViewModel.saveHolding(holding: Holding, isNew: Boolean) {
    scope.launch {
        runCatching {
            val now = System.currentTimeMillis()
            if (isNew) {
                repo().addHolding(holding.copy(createdAt = now, updatedAt = now))
                _snack.emit("已添加持仓：${holding.name}")
            } else {
                repo().updateHolding(holding.copy(updatedAt = now))
                _snack.emit("已保存：${holding.name}")
            }
        }.onFailure { _snack.emit(UserError.text("保存失败", it)) }
    }
}

fun AppViewModel.deleteHolding(holding: Holding) {
    scope.launch {
        runCatching {
            repo().deleteHolding(holding.id)
            _snack.emit("已删除持仓：${holding.name}")
        }.onFailure { _snack.emit(UserError.text("删除失败", it)) }
    }
}

/**
 * 更新净值 / 份额 / 市值（v2.76.2）。
 *
 * 只改持仓自己的数字，账户余额一分不动：余额是「平台里有多少钱」，
 * 持仓是「这些钱分配给了哪些产品」，市值涨跌只体现在浮动盈亏与未分配额度上。
 */
fun AppViewModel.updateHoldingQuote(
    holding: Holding,
    units: Double,
    netValue: Double,
    valueCents: Long,
    dateMillis: Long = System.currentTimeMillis()
) {
    scope.launch {
        runCatching {
            // v2.78.0：走 Repository，顺手在子账户流水里留一条「更新净值」
            repo().updateHoldingQuote(holding, units, netValue, valueCents, dateMillis)
            _snack.emit("已更新：${holding.name}")
        }.onFailure { _snack.emit(UserError.text("更新失败", it)) }
    }
}

/**
 * 卖出（v2.76.2）：落袋差额 + 到账互转 + 持仓缩水，三件事在同一个事务里
 * （口径见 `Repository.sellHolding`）。
 */
fun AppViewModel.sellHolding(
    holding: Holding,
    proceedsCents: Long,
    toAccountId: Long,
    allOut: Boolean,
    dateMillis: Long
) {
    scope.launch {
        runCatching {
            val ok = repo().sellHolding(holding, proceedsCents, toAccountId, allOut, dateMillis)
            val keep = toAccountId == 0L || toAccountId == holding.accountId
            _snack.emit(
                when {
                    !ok -> "卖出失败：请检查到账金额"
                    keep -> "已卖出 ${holding.name}，" + Money.withSymbol(proceedsCents) + " 留在账户里当现金"
                    else -> "已卖出 ${holding.name}，" + Money.withSymbol(proceedsCents) + " 已转入到账账户"
                }
            )
        }.onFailure { _snack.emit(UserError.text("卖出失败", it)) }
    }
}

/**
 * 分红（v2.76.2）：现金分红进余额并记「投资收益」；红利再投只加份额、不动钱。
 */
fun AppViewModel.addHoldingDividend(
    holding: Holding,
    amountCents: Long,
    reinvest: Boolean,
    dateMillis: Long
) {
    scope.launch {
        runCatching {
            val ok = repo().recordHoldingDividend(holding, amountCents, reinvest, dateMillis)
            _snack.emit(
                when {
                    !ok && reinvest -> "红利再投需要先填当前净值"
                    !ok -> "分红金额要大于 0"
                    reinvest -> "已按净值折算份额加入 ${holding.name}"
                    else -> "分红 " + Money.withSymbol(amountCents) + " 已到账"
                }
            )
        }.onFailure { _snack.emit(UserError.text("分红失败", it)) }
    }
}

/**
 * 加仓（v2.77.0）：从账户余额扣钱买份额，记一笔不计入统计的「投资买入」。
 *
 * ⚠️ 余额会真的减少（账实相符），所以这不是「改市值」那种纯展示操作。
 * 允许透支：余额不够也照买，未分配变负数（用户明确要求）。
 */
fun AppViewModel.addToHolding(
    holding: Holding,
    amountCents: Long,
    netValue: Double,
    dateMillis: Long
) {
    scope.launch {
        runCatching {
            val ok = repo().addPosition(holding, amountCents, netValue, dateMillis)
            _snack.emit(
                if (ok) "已加仓 " + Money.withSymbol(amountCents) + "：${holding.name}"
                else "加仓失败：金额要大于 0"
            )
        }.onFailure { _snack.emit(UserError.text("加仓失败", it)) }
    }
}

/**
 * 新建 / 修改定投（v2.77.0）。
 *
 * @param existing 传 null 表示新建；传旧计划表示改参数（下次扣款从下一个周期重算）
 */
fun AppViewModel.saveAutoInvest(
    existing: AutoInvest?,
    ledgerId: Long,
    holdingId: Long,
    amountCents: Long,
    period: String,
    dayOfPeriod: Int,
    allowOverdraft: Boolean
) {
    scope.launch {
        runCatching {
            if (existing == null) {
                val id = repo().createAutoInvest(
                    ledgerId = ledgerId,
                    holdingId = holdingId,
                    amountCents = amountCents,
                    period = period,
                    dayOfPeriod = dayOfPeriod,
                    allowOverdraft = allowOverdraft
                )
                _snack.emit(
                    if (id > 0L) "已开启定投：" + AutoInvest.periodName(period) + " " +
                        Money.withSymbol(amountCents)
                    else "定投开启失败：请检查金额"
                )
            } else {
                repo().updateAutoInvest(existing, amountCents, period, dayOfPeriod, allowOverdraft)
                _snack.emit("定投已更新")
            }
        }.onFailure { _snack.emit(UserError.text("定投保存失败", it)) }
    }
}

fun AppViewModel.toggleAutoInvest(plan: AutoInvest, enabled: Boolean) {
    scope.launch {
        runCatching {
            repo().setAutoInvestEnabled(plan, enabled)
            _snack.emit(if (enabled) "定投已恢复" else "定投已暂停")
        }.onFailure { _snack.emit(UserError.text("操作失败", it)) }
    }
}

fun AppViewModel.removeAutoInvest(plan: AutoInvest) {
    scope.launch {
        runCatching {
            repo().deleteAutoInvest(plan.id)
            _snack.emit("定投已终止")
        }.onFailure { _snack.emit(UserError.text("终止失败", it)) }
    }
}

/** 手动触发一次补跑（设置页 / 详情页调试用；正常由启动时自动执行） */
fun AppViewModel.runAutoInvestNow() {
    scope.launch {
        runCatching {
            val ran = repo().runDueAutoInvest()
            _snack.emit(if (ran > 0) "已补扣 $ran 期定投" else "暂时没有到期的定投")
        }.onFailure { _snack.emit(UserError.text("补扣失败", it)) }
    }
}

// ---------------- 基金分组（v2.79.0，和账户分类同一套做法） ----------------

fun AppViewModel.addHoldingGroup(name: String) {
    val n = name.trim()
    if (n.isEmpty()) {
        toast("请填写分组名称")
        return
    }
    if (holdingGroups.value.any { it.name == n }) {
        toast("已经有「$n」了")
        return
    }
    scope.launch {
        runCatching { repo().addHoldingGroup(_currentLedgerId.value, n) }
            .onSuccess { _snack.emit("已新建分组「$n」") }
            .onFailure { _snack.emit(UserError.text("新建失败", it)) }
    }
}

fun AppViewModel.renameHoldingGroup(group: HoldingGroup, newName: String) {
    val n = newName.trim()
    if (n.isEmpty()) {
        toast("请填写分组名称")
        return
    }
    if (n == group.name) return
    if (holdingGroups.value.any { it.name == n }) {
        toast("已经有「$n」了")
        return
    }
    scope.launch {
        runCatching { repo().renameHoldingGroup(group, n) }
            .onSuccess { _snack.emit("已重命名为「$n」") }
            .onFailure { _snack.emit(UserError.text("重命名失败", it)) }
    }
}

/** 上移 -1 / 下移 +1，只调分组顺序，组内持仓不动 */
fun AppViewModel.moveHoldingGroup(group: HoldingGroup, delta: Int) {
    val list = holdingGroups.value
    val from = list.indexOfFirst { it.id == group.id }
    val to = from + delta
    if (from < 0 || to !in list.indices) return
    val reordered = list.toMutableList().apply {
        val item = removeAt(from)
        add(to, item)
    }
    scope.launch {
        runCatching { repo().reorderHoldingGroups(reordered) }
            .onFailure { _snack.emit(UserError.text("排序失败", it)) }
    }
}

/** 删分组：组内持仓退回「未分组」，不会连带删子账户 */
fun AppViewModel.deleteHoldingGroup(group: HoldingGroup) {
    scope.launch {
        runCatching {
            repo().deleteHoldingGroup(group)
            _snack.emit("已删除分组「${group.name}」，里面的子账户回到未分组")
        }.onFailure { _snack.emit(UserError.text("删除失败", it)) }
    }
}

/** 把一只子账户挪进某个分组（0 = 未分组） */
fun AppViewModel.setHoldingGroup(holding: Holding, groupId: Long) {
    if (holding.groupId == groupId) return
    scope.launch {
        runCatching { repo().setHoldingGroup(holding, groupId) }
            .onFailure { _snack.emit(UserError.text("移动失败", it)) }
    }
}

// ---------------- 改 / 删子账户流水（v2.79.0） ----------------

/**
 * 改一条子账户流水，和改账单一样。
 *
 * Repository 会先删掉这条流水写的账单、按新数值重写，再从建仓开始重放整只子账户，
 * 把份额 / 成本 / 市值全部重算 —— 所以改完「账面 = 流水依次执行的结果」，不会对不上。
 */
fun AppViewModel.editHoldingLog(
    log: HoldingLog,
    amountCents: Long,
    netValue: Double,
    unitsAfter: Double,
    valueCents: Long,
    costCents: Long,
    dateMillis: Long,
    note: String
) {
    scope.launch {
        runCatching {
            val ok = repo().updateHoldingLog(
                log = log,
                amountCents = amountCents,
                netValue = netValue,
                unitsAfter = unitsAfter,
                valueCents = valueCents,
                costCents = costCents,
                dateMillis = dateMillis,
                note = note
            )
            _snack.emit(if (ok) "已修改这条流水" else "修改失败：金额不能为负")
        }.onFailure { _snack.emit(UserError.text("修改失败", it)) }
    }
}

fun AppViewModel.deleteHoldingLog(log: HoldingLog) {
    scope.launch {
        runCatching {
            val ok = repo().deleteHoldingLog(log)
            _snack.emit(if (ok) "已删除这条流水" else "建仓那条不能删，可以直接删子账户")
        }.onFailure { _snack.emit(UserError.text("删除失败", it)) }
    }
}
