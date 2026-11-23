package com.qingjizhang.app.vm

import com.qingjizhang.app.data.Holding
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
