package com.qingjizhang.app.data

import java.time.LocalDate

/**
 * 月末结账提醒（v2.43.0 · 总清单 §8.10）。
 *
 * 想法很简单：**到月末了，这个月还有好几天一笔都没记** —— 大概率是忘了补，
 * 而不是那几天真的一分钱没花（连买菜坐车都没有，不太可能）。
 * 所以只在最后几天提一次，给一个「看本月账单」的入口让用户自己去补。
 *
 * 三条刻意的克制：
 * 1. **只在月末最后 3 天提醒**，不在次月补提醒 —— 次月打开 App 时看的是新月份，
 *    弹「上个月还有 8 天没记」既跳不到正确区间，也让人以为记账 App 在追债；
 * 2. **缺 5 天以上才提醒**：月末只剩两三天没记是很正常的（那几天还没过完 / 本来就没花钱），
 *    天天提示等于把提醒做成噪音；
 * 3. **纯函数、不落库**：输入「今天 + 已记账的日期集合」，输出要不要提醒。
 *    这样单测不用起数据库，也不会跟时区 / 系统时钟耦合。
 */
data class MonthCloseInfo(
    /** "2026-11"，用作通知的稳定 key（同一个月的提醒不会因为数字变化反复计入角标） */
    val monthKey: String,
    /** 展示用：「11 月」 */
    val label: String,
    /** 本月已过天数了、却一笔都没记的天数 */
    val missingDays: Int,
    /** 已记过账的天数（有账单就算，不论金额） */
    val recordedDays: Int
)

object MonthClose {

    /** 提醒窗口：本月最后 3 天（30 天的月份 = 28~30 号） */
    const val WINDOW_LAST_DAYS = 3

    /** 少于这么多天没记就不提（月末缺两三天是常态） */
    const val MIN_MISSING_DAYS = 5

    /**
     * 本月至少要记过这么多天才会提醒。
     *
     * 新装 App / 刚建的空账本，到月末一定是「30 天一笔没记」——
     * 这时候提示「还有 29 天没记」既是废话又像催债。真正该提醒的是
     * 「你平时天天记，这个月有几天漏了」。
     */
    const val MIN_RECORDED_DAYS = 3

    /** 今天是否落在「月末结账」窗口内 */
    fun inWindow(today: LocalDate): Boolean =
        today.dayOfMonth > today.lengthOfMonth() - WINDOW_LAST_DAYS

    /**
     * @param recorded 已经记过账的日期（账单日期，不是创建时间）
     * @return null = 不该提醒（不在窗口内，或空档天数没到门槛）
     */
    fun evaluate(today: LocalDate, recorded: Set<LocalDate>): MonthCloseInfo? {
        if (!inWindow(today)) return null
        val elapsed = today.dayOfMonth
        val inMonth = recorded.count {
            it.year == today.year && it.monthValue == today.monthValue && it.dayOfMonth <= elapsed
        }
        // 新账本 / 这个月几乎没用过：不提醒（见 MIN_RECORDED_DAYS 的说明）
        if (inMonth < MIN_RECORDED_DAYS) return null
        val missing = elapsed - inMonth
        if (missing < MIN_MISSING_DAYS) return null
        return MonthCloseInfo(
            monthKey = "%04d-%02d".format(today.year, today.monthValue),
            label = "${today.monthValue} 月",
            missingDays = missing,
            recordedDays = inMonth
        )
    }
}
