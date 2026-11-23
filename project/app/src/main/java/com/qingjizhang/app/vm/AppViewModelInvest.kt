package com.qingjizhang.app.vm

import com.qingjizhang.app.data.Holding
import com.qingjizhang.app.util.UserError
import kotlinx.coroutines.launch

/**
 * 投资理财持仓的命令（v2.76.0）。
 *
 * 与攒钱计划不同，这里的写入**会直接改变账户余额**——账户余额就是持仓市值合计
 * （口径在 `Repository.balancesOf`）。但两种情况下都不写收支流水：
 * - 新增 / 改市值：投资不是消费，浮盈浮亏也不进收支统计；
 * - 删除持仓：只把市值从余额里拿掉，落袋那笔由用户自己记（见页面底部说明）。
 *
 * 所以这里没有「记账」逻辑，只有持仓本身的增删改。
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
