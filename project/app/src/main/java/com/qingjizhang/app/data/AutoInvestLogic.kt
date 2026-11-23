package com.qingjizhang.app.data

import java.time.LocalDate
import java.time.ZoneId

/**
 * 定投的日期推算（v2.77.0），纯函数，方便单测。
 *
 * 只做三件事：算第一次扣款日、往后推一期、把「周期 + 日」说成人话。
 * 全部按**本地日历**算（不碰时区换算的坑），时间统一落在当天 9:00。
 *
 * ⚠️ 每月定投的日只允许 1~28：29/30/31 号在小月会找不到对应日子，
 * 各家的做法都是砍到 28，这里跟主流 App 一致（面板里也只给 1/5/10/15/20/25）。
 */
object AutoInvestLogic {

    private val WEEK_NAMES = listOf("一", "二", "三", "四", "五", "六", "日")

    /** 「每月 15 日」/「每周三」/「每两周五」 */
    fun label(period: String, day: Int): String = when (period) {
        AutoInvest.PERIOD_WEEKLY -> "每周" + weekName(day)
        AutoInvest.PERIOD_BIWEEKLY -> "每两周" + weekName(day)
        else -> "每月 " + clampDay(day) + " 日"
    }

    fun weekName(day: Int): String = WEEK_NAMES[(day.coerceIn(1, 7) - 1)]

    /** 每月扣款日的合法范围（28 号封顶，避免小月丢扣） */
    fun clampDay(day: Int): Int = day.coerceIn(1, 28)

    /**
     * 第一次扣款日：严格晚于 [from]。
     *
     * 今天是扣款日也顺延到下一期 —— 当天点「开启定投」不该立刻扣一笔，
     * 用户预期是「从下一个周期开始」。
     */
    fun firstDate(period: String, day: Int, from: LocalDate): LocalDate = when (period) {
        AutoInvest.PERIOD_WEEKLY, AutoInvest.PERIOD_BIWEEKLY -> {
            var d = from.plusDays(1)
            while (d.dayOfWeek.value != day.coerceIn(1, 7)) d = d.plusDays(1)
            d
        }
        else -> {
            val d = from.withDayOfMonth(clampDay(day))
            if (d.isAfter(from)) d else d.plusMonths(1)
        }
    }

    /** 往后推一期 */
    fun advance(date: LocalDate, period: String, day: Int): LocalDate = when (period) {
        AutoInvest.PERIOD_WEEKLY -> date.plusWeeks(1)
        AutoInvest.PERIOD_BIWEEKLY -> date.plusWeeks(2)
        else -> date.plusMonths(1).withDayOfMonth(clampDay(day))
    }

    /** 当天 9:00 的时间戳（毫秒） */
    fun atMorning(date: LocalDate): Long =
        date.atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun firstAtMillis(period: String, day: Int, from: LocalDate): Long =
        atMorning(firstDate(period, day, from))

    fun millisToDate(millis: Long): LocalDate =
        java.time.Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()

    /** 这一期按当前净值能买到多少份；没填净值时返回 0（由调用方决定按 0 处理） */
    fun unitsOf(amountCents: Long, netValue: Double): Double =
        if (netValue <= 0.0) 0.0 else amountCents / 100.0 / netValue
}
