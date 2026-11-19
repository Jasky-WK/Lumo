package com.qingjizhang.app

import com.qingjizhang.app.widget.WidgetScheduler
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 小组件跨天刷新时刻（v2.73.0）。
 *
 * `updatePeriodMillis` 的系统下限是 30 分钟，过了 0 点桌面会挂着昨天的数字，
 * 所以额外排了一个 0:05 的本地闹钟。这里守住三件事：
 * 1. 还没到 0:05 → 排今天；
 * 2. 已经过了 → 排明天（不能排到过去，否则闹钟立刻触发、无限循环刷新）；
 * 3. 跨月 / 跨年 / 夏令时不靠 +86400000 硬加，走日历加一天。
 */
class WidgetSchedulerTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int): Long =
        LocalDateTime.of(y, m, d, h, min).atZone(zone).toInstant().toEpochMilli()

    private fun localOf(millis: Long): LocalDateTime =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDateTime()

    @Test
    fun `凌晨四点排今天的零点零五`() {
        val next = WidgetScheduler.nextTickAt(at(2026, 11, 19, 0, 4), zone)
        assertEquals(LocalDateTime.of(2026, 11, 19, 0, 5), localOf(next))
    }

    @Test
    fun `过了零点零五就排明天`() {
        val next = WidgetScheduler.nextTickAt(at(2026, 11, 19, 0, 6), zone)
        assertEquals(LocalDateTime.of(2026, 11, 20, 0, 5), localOf(next))
    }

    @Test
    fun `正好零点零五排明天而不是现在`() {
        // 相等时也排明天：排到「现在」会让闹钟立刻触发，形成刷新死循环
        val next = WidgetScheduler.nextTickAt(at(2026, 11, 19, 0, 5), zone)
        assertEquals(LocalDateTime.of(2026, 11, 20, 0, 5), localOf(next))
    }

    @Test
    fun `跨年排到次年一月一日`() {
        val next = WidgetScheduler.nextTickAt(at(2026, 12, 31, 23, 59), zone)
        assertEquals(LocalDateTime.of(2027, 1, 1, 0, 5), localOf(next))
    }

    @Test
    fun `跨月排到下月一日`() {
        val next = WidgetScheduler.nextTickAt(at(2026, 2, 28, 12, 0), zone)
        assertEquals(LocalDateTime.of(2026, 3, 1, 0, 5), localOf(next))
    }

    @Test
    fun `排出的时刻永远在未来`() {
        // 一整天逐小时扫一遍：任何时刻排出来的下一次都必须严格大于当前
        for (h in 0..23) {
            val now = at(2026, 6, 15, h, 30)
            val next = WidgetScheduler.nextTickAt(now, zone)
            assert(next > now) { "h=$h 排到了过去：$next <= $now" }
        }
    }
}
