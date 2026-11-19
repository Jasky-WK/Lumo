package com.qingjizhang.app.widget

import android.content.Context
import android.view.View
import android.widget.RemoteViews
import com.qingjizhang.app.R
import com.qingjizhang.app.util.Money
import kotlinx.coroutines.runBlocking
import java.time.LocalDate

/**
 * 今日概览小组件的数据（v2.73.0，2×2）。
 *
 * 一张卡同时给「今天花了多少」和「本月还剩多少」：上面是今日收支（复用 [WidgetData]），
 * 下面是本月预算（复用 [BudgetData]），口径与 App 内完全一致，不另起一套。
 */
data class SquareSnapshot(
    val ledgerName: String,
    val dateLabel: String,
    val incomeCents: Long,
    val expenseCents: Long,
    val count: Int,
    val budgetCents: Long,
    val usedCents: Long
) {
    val hasBudget: Boolean get() = budgetCents > 0L

    /** 剩余 = 预算 − 已用，可以为负（超支） */
    val remainingCents: Long get() = budgetCents - usedCents

    /** 进度条千分比（0..1000），超支封顶 100% */
    val progressPermille: Int
        get() = if (!hasBudget) 0
        else ((usedCents * 1000.0) / budgetCents).toInt().coerceIn(0, 1000)
}

object SquareData {

    suspend fun load(context: Context): SquareSnapshot {
        val today = WidgetData.load(context)
        val budget = BudgetData.load(context)
        val now = LocalDate.now()
        return SquareSnapshot(
            ledgerName = today.ledgerName,
            dateLabel = now.monthValue.toString() + "/" + now.dayOfMonth,
            incomeCents = today.incomeCents,
            expenseCents = today.expenseCents,
            count = today.count,
            budgetCents = budget.budgetCents,
            usedCents = budget.usedCents
        )
    }

    /** 广播接收器里同步取一次数据（已经在子线程调用） */
    fun loadBlocking(context: Context): SquareSnapshot = runBlocking { load(context) }
}

object SquareViews {

    fun build(context: Context, snap: SquareSnapshot): RemoteViews =
        RemoteViews(context.packageName, R.layout.widget_square).apply {
            setTextViewText(R.id.w_sq_ledger, snap.ledgerName)
            setTextViewText(R.id.w_sq_date, snap.dateLabel)
            setTextViewText(R.id.w_sq_amount, Money.withSymbol(snap.expenseCents))
            setTextViewText(
                R.id.w_sq_footer,
                "收入 " + Money.text(snap.incomeCents) + " · " + snap.count + " 笔"
            )
            // 点空白回首页，点金额去本月明细（与「今日收支」组件同一落点）
            setOnClickPendingIntent(R.id.w_sq_root, WidgetIntents.openApp(context))
            setOnClickPendingIntent(R.id.w_sq_amount, WidgetIntents.openMonthTxns(context))

            if (snap.hasBudget) {
                val over = snap.remainingCents < 0L
                val percent = snap.progressPermille / 10
                setTextViewText(
                    R.id.w_sq_budget_label,
                    if (over) "本月已超支 · 已用 " + percent + "%" else "本月预算 · 已用 " + percent + "%"
                )
                setViewVisibility(R.id.w_sq_bar, View.VISIBLE)
                setProgressBar(R.id.w_sq_bar, 1000, snap.progressPermille, false)
                setOnClickPendingIntent(R.id.w_sq_budget_area, WidgetIntents.openOverview(context))
            } else {
                // 没设预算：进度条收起来，点这一段直接去设置
                setTextViewText(R.id.w_sq_budget_label, "未设置本月预算 · 点这里去设置")
                setViewVisibility(R.id.w_sq_bar, View.GONE)
                setOnClickPendingIntent(R.id.w_sq_budget_area, WidgetIntents.openBudget(context))
            }
        }
}

/** 今日概览小组件（v2.73.0，2×2） */
class SquareWidgetProvider : BaseSnapshotWidget<SquareSnapshot>() {

    override fun load(context: Context): SquareSnapshot = SquareData.loadBlocking(context)

    override fun build(context: Context, data: SquareSnapshot, widgetId: Int): RemoteViews =
        SquareViews.build(context, data)
}
