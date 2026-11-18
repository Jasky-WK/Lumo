package com.qingjizhang.app.vm

import com.qingjizhang.app.data.SavingPlan
import com.qingjizhang.app.util.UserError
import kotlinx.coroutines.launch

/**
 * 攒钱计划的命令（v2.64.0）。
 *
 * 三个动作都只改 `saving_plan` 自己：**不写账单、不动余额**。
 * 计划是对已有进账的归类视图，删一条计划也不该让任何账户的钱发生变化
 * —— 这条是攒钱计划能被放心用的前提。
 */

fun AppViewModel.saveSavingPlan(plan: SavingPlan, isNew: Boolean) {
    scope.launch {
        runCatching {
            if (isNew) repo().addSavingPlan(plan) else repo().updateSavingPlan(plan)
            _snack.emit(if (isNew) "已新建攒钱计划：${plan.name}" else "已保存：${plan.name}")
        }.onFailure { _snack.emit(UserError.text("保存失败", it)) }
    }
}

/** 勾选 / 取消「已完成」。金额达到目标也不自动勾 —— 钱够了和事情结束了是两件事 */
fun AppViewModel.toggleSavingDone(plan: SavingPlan) {
    scope.launch {
        runCatching {
            repo().setSavingDone(plan, !plan.done)
            _snack.emit(if (plan.done) "已重新打开「${plan.name}」" else "已标记完成：${plan.name}")
        }.onFailure { _snack.emit(UserError.text("操作失败", it)) }
    }
}

fun AppViewModel.deleteSavingPlan(plan: SavingPlan) {
    scope.launch {
        runCatching {
            repo().deleteSavingPlan(plan)
            _snack.emit("已删除攒钱计划「${plan.name}」")
        }.onFailure { _snack.emit(UserError.text("删除失败", it)) }
    }
}
