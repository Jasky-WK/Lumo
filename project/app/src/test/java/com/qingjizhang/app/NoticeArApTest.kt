package com.qingjizhang.app

import com.qingjizhang.app.data.ArAp
import com.qingjizhang.app.data.ArApDirection
import com.qingjizhang.app.data.ArApStatus
import com.qingjizhang.app.vm.NoticeAction
import com.qingjizhang.app.vm.badgeCount
import com.qingjizhang.app.vm.buildNotices
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 通知中心 v2.49.0 新增三条来源的判定（总清单 §9.7）。
 *
 * 这三条都属于「派生通知」——不建表、不落库，判定必须能脱离 Android 跑单测，
 * 否则规则一改就得靠真机看（以前的异常账单就是这么漏掉的）。
 */
class NoticeArApTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val today: LocalDate = LocalDate.of(2026, 11, 16)

    private fun millisOf(daysAgo: Long): Long =
        today.minusDays(daysAgo).atStartOfDay(zone).toInstant().toEpochMilli()

    private fun arAp(
        daysAgo: Long,
        amount: Long,
        direction: ArApDirection = ArApDirection.RECEIVABLE,
        settled: Long = 0L
    ) = ArAp(
        direction = direction,
        status = ArApStatus.PENDING,
        amountCents = amount,
        dateMillis = millisOf(daysAgo),
        settledCents = settled
    )

    private fun build(arAp: List<ArAp> = emptyList(), setup: Boolean = false, healthy: Boolean = true) =
        buildNotices(
            catchUpCount = 0,
            unassignedCount = 0,
            anomalies = emptyList(),
            insights = emptyList(),
            arAp = arAp,
            setupNeeded = setup,
            integrityHealthy = healthy,
            today = today,
            zone = zone
        )

    @Test
    fun `挂满一个月的应收会出现通知`() {
        val list = build(listOf(arAp(daysAgo = 40, amount = 30_000)))
        val notice = list.firstOrNull { it.actionCode == NoticeAction.ARAP_DUE }
        assertTrue("超过 30 天应出现往来款提醒", notice != null)
        assertTrue(notice!!.title.contains("1 笔"))
        assertTrue("detail 要给出待收金额", notice.detail.contains("待收 ¥300.00"))
    }

    @Test
    fun `不到一个月的不打扰`() {
        val list = build(listOf(arAp(daysAgo = 10, amount = 30_000)))
        assertTrue(list.none { it.actionCode == NoticeAction.ARAP_DUE })
    }

    @Test
    fun `刚好 30 天算挂太久`() {
        // 边界：门槛是 >= 30 天，第 30 天就该提醒（早一天晚一天都能被这条钉住）
        val list = build(listOf(arAp(daysAgo = 30, amount = 100)))
        assertTrue(list.any { it.actionCode == NoticeAction.ARAP_DUE })
    }

    @Test
    fun `已结清的记录不算`() {
        val list = build(listOf(arAp(daysAgo = 90, amount = 30_000, settled = 30_000)))
        assertTrue(list.none { it.actionCode == NoticeAction.ARAP_DUE })
    }

    @Test
    fun `部分结清按剩余金额提醒`() {
        val list = build(listOf(arAp(daysAgo = 60, amount = 30_000, settled = 10_000)))
        val notice = list.first { it.actionCode == NoticeAction.ARAP_DUE }
        assertTrue(notice.detail.contains("待收 ¥200.00"))
    }

    @Test
    fun `应收应付两类分别汇总`() {
        val list = build(
            listOf(
                arAp(daysAgo = 45, amount = 10_000),
                arAp(daysAgo = 45, amount = 5_000, direction = ArApDirection.PAYABLE)
            )
        )
        val notice = list.first { it.actionCode == NoticeAction.ARAP_DUE }
        assertTrue(notice.detail.contains("待收 ¥100.00"))
        assertTrue(notice.detail.contains("待还 ¥50.00"))
    }

    @Test
    fun `没设预算与体检异常各出一条待办并计角标`() {
        val list = build(setup = true, healthy = false)
        assertTrue(list.any { it.actionCode == NoticeAction.SETUP })
        assertTrue(list.any { it.actionCode == NoticeAction.INTEGRITY })
        // 两条都是待办 → 都进角标
        assertEquals(2, badgeCount(list, emptySet()))
    }

    @Test
    fun `一切正常时不产生这两条`() {
        val list = build()
        assertFalse(list.any { it.actionCode == NoticeAction.SETUP })
        assertFalse(list.any { it.actionCode == NoticeAction.INTEGRITY })
        assertEquals(0, badgeCount(list, emptySet()))
    }
}
