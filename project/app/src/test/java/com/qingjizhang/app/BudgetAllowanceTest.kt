package com.qingjizhang.app

import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.vm.dailyAllowance
import com.qingjizhang.app.vm.daysLeftInclusive
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/**
 * v2.10.0：预算「剩余 / 日均可用」的口径测试。
 *
 * 剩余天数含今天（结束当天还能花），所以 1 月 15 日看 1 月 31 日结束的预算 = 17 天。
 * 日均向下取整：宁可少报 1 分，也不要让用户以为还能多花。
 */
class BudgetAllowanceTest {

    private fun ms(y: Int, m: Int, d: Int): Long = DateFmt.toMillis(LocalDate.of(y, m, d))

    private val today = LocalDate.of(2026, 1, 15)

    @Test
    fun `剩余天数含今天`() {
        assertEquals(17, daysLeftInclusive(ms(2026, 1, 31), today))
        assertEquals(1, daysLeftInclusive(ms(2026, 1, 15), today))
    }

    @Test
    fun `已结束的预算剩余天数为 0`() {
        assertEquals(0, daysLeftInclusive(ms(2026, 1, 14), today))
        assertEquals(0, daysLeftInclusive(ms(2025, 12, 31), today))
    }

    @Test
    fun `跨月正确`() {
        // 1 月 15 日到 2 月 28 日：17（1 月剩余）+ 28 = 45 天
        assertEquals(45, daysLeftInclusive(ms(2026, 2, 28), today))
    }

    @Test
    fun `日均向下取整`() {
        assertEquals(1000L, dailyAllowance(17000L, 17))
        // 10000 / 17 = 588.2 → 588
        assertEquals(588L, dailyAllowance(10000L, 17))
    }

    @Test
    fun `没有剩余或没有天数时为 0`() {
        assertEquals(0L, dailyAllowance(0L, 17))
        assertEquals(0L, dailyAllowance(-500L, 17))
        assertEquals(0L, dailyAllowance(1000L, 0))
        assertEquals(0L, dailyAllowance(1000L, -3))
    }

    @Test
    fun `剩余比天数还少时显示 0 而不是负数`() {
        assertEquals(0L, dailyAllowance(5L, 17))
    }
}
