package com.qingjizhang.app.vm

import java.time.LocalDate

internal data class CalendarMonth(val ledgerId: Long, val month: LocalDate, val days: List<DayStat>) {
    fun daysFor(ledger: Long, anchor: LocalDate): List<DayStat>? =
        days.takeIf { ledgerId == ledger && month == anchor.withDayOfMonth(1) }
}
