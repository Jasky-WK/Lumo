package com.qingjizhang.app

import com.qingjizhang.app.data.Account
import com.qingjizhang.app.data.AnomalyDetector
import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.CategoryType
import com.qingjizhang.app.data.StatsPeriod
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.vm.InsightGroup
import com.qingjizhang.app.vm.StatsBundle
import com.qingjizhang.app.vm.StatsCaliber
import com.qingjizhang.app.vm.buildInsightReport
import com.qingjizhang.app.vm.buildNotices
import com.qingjizhang.app.vm.buildStatsBundle
import com.qingjizhang.app.vm.badgeCount
import com.qingjizhang.app.vm.NoticeLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * v2.39.0 · §10 洞察 2.0 + §9 通知中心。
 *
 * 两件事在这里一起钉住：
 * 1. **洞察不许猜**：每条结论都要有数字依据（`reason` 非空），能下钻的必须带凭据；
 * 2. **角标不许常年红**：「发现」类不计角标，已读之后清零，否则用户会学会无视它。
 */
class InsightReportTest {

    private val today = LocalDate.of(2026, 11, 15)
    private val ledgerId = 1L

    private fun ms(d: LocalDate): Long = DateFmt.toMillis(d)

    private val cats = listOf(
        Category(id = 10L, ledgerId = ledgerId, name = "餐饮", type = CategoryType.EXPENSE),
        Category(id = 12L, ledgerId = ledgerId, name = "交通", type = CategoryType.EXPENSE),
        Category(id = 20L, ledgerId = ledgerId, name = "工资", type = CategoryType.INCOME)
    )
    private val accs = listOf(Account(id = 1L, ledgerId = ledgerId, name = "现金"))

    private fun txn(
        id: Long,
        type: TxnType = TxnType.EXPENSE,
        cents: Long = 1000L,
        date: LocalDate = LocalDate.of(2026, 11, 5),
        categoryId: Long = 10L
    ) = Txn(
        id = id,
        ledgerId = ledgerId,
        accountId = 1L,
        categoryId = categoryId,
        type = type,
        amountCents = cents,
        dateMillis = ms(date)
    )

    private fun bundle(
        list: List<Txn>,
        budget: Long = 0L,
        tagMap: Map<Long, List<String>> = emptyMap()
    ) = buildStatsBundle(
        list = list,
        cats = cats,
        accs = accs,
        period = StatsPeriod.month(today),
        flow = 0,
        catMode = 0,
        nowMs = ms(today),
        monthlyBudgetCents = budget,
        ledgerName = "测试账本",
        tagMap = tagMap,
        caliber = StatsCaliber()
    )

    private fun report(
        list: List<Txn>,
        budget: Long = 0L,
        unassigned: Int = 0,
        anomaly: Int = 0,
        recurring: Int = 0,
        noTag: Int = 0
    ) = buildInsightReport(
        b = bundle(list, budget),
        cats = cats,
        prevTxns = list,
        nowMs = ms(today),
        unassignedCount = unassigned,
        anomalyCount = anomaly,
        recurringCount = recurring,
        noTagCount = noTag
    )

    // ---------------------------------------------------------------- 空账本

    @Test
    fun `空区间也给一条 而不是整块消失`() {
        val r = report(emptyList())
        assertTrue(r.empty)
        assertEquals(1, r.items.size)
        assertEquals("A0", r.items.single().ruleId)
        assertTrue(r.fullText.contains("还没有记账"))
    }

    // ---------------------------------------------------------------- A 组 · 结构

    @Test
    fun `最大分类占比超四分之一时点名`() {
        val r = report(
            listOf(
                txn(1, cents = 6000, categoryId = 10L),
                txn(2, cents = 4000, categoryId = 12L)
            )
        )
        val a1 = r.items.first { it.ruleId == "A1" }
        assertTrue(a1.title.contains("餐饮"))
        assertTrue(a1.title.contains("60%"))
        // 能下钻：凭据带分类 id，且方向是支出
        assertNotNull(a1.evidence)
        assertEquals(10L, a1.evidence!!.id)
        assertEquals(1, a1.evidence!!.filter)
    }

    @Test
    fun `A1 只点名最大的那一类 不会每类都来一条`() {
        val r = report(
            listOf(
                txn(1, cents = 6000, categoryId = 12L),
                txn(2, cents = 3000, categoryId = 10L)
            )
        )
        val a1 = r.items.filter { it.ruleId == "A1" }
        assertEquals(1, a1.size)
        assertTrue(a1.single().title.contains("交通"))  // 交通 6000/9000 = 66%
    }

    @Test
    fun `每条洞察都必须有数字依据`() {
        val r = report(
            listOf(
                txn(1, cents = 6000, categoryId = 10L),
                txn(2, cents = 4000, categoryId = 12L),
                txn(3, type = TxnType.INCOME, cents = 30000, categoryId = 20L)
            ),
            budget = 20000L,
            unassigned = 2,
            anomaly = 1
        )
        r.items.forEach { item ->
            assertTrue("${item.ruleId} 没有依据", item.reason.isNotBlank())
            assertTrue("${item.ruleId} 没有结论", item.title.isNotBlank())
        }
    }

    // ---------------------------------------------------------------- B 组 · 对比

    @Test
    fun `支出环比变化足够大时会说`() {
        val list = listOf(
            txn(1, cents = 5000, date = LocalDate.of(2026, 11, 5)),
            txn(2, cents = 10000, date = LocalDate.of(2026, 10, 5))
        )
        val r = report(list)
        val b1 = r.items.firstOrNull { it.ruleId == "B1" }
        assertNotNull("多花一半必须有环比", b1)
        assertTrue(b1!!.title.contains("少花了")) // 本期 5000 < 上期 10000
    }

    @Test
    fun `上一期没有数据时不硬编环比`() {
        val r = report(listOf(txn(1, cents = 5000)))
        assertTrue(r.items.none { it.ruleId == "B1" })
    }

    // ---------------------------------------------------------------- C 组 · 节奏

    @Test
    fun `活跃天数按区间算 不是写死三十天`() {
        val r = report(
            listOf(
                txn(1, cents = 1000, date = LocalDate.of(2026, 11, 3)),
                txn(2, cents = 1000, date = LocalDate.of(2026, 11, 9))
            )
        )
        val c1 = r.items.first { it.ruleId == "C1" }
        assertEquals("30 天里有 2 天记了账", c1.title)
    }

    // ---------------------------------------------------------------- D 组 · 行动

    @Test
    fun `预算用到七成以上才提醒`() {
        val list = listOf(txn(1, cents = 8000))
        val over = report(list, budget = 10000L)
        assertTrue(over.items.any { it.ruleId == "D1" })

        val under = report(list, budget = 100000L)
        assertTrue(under.items.none { it.ruleId == "D1" })
    }

    @Test
    fun `未选账户与异常账单各自成条`() {
        val r = report(listOf(txn(1, cents = 1000)), unassigned = 3, anomaly = 2)
        assertTrue(r.items.any { it.ruleId == "D3" && it.title.contains("3 笔") })
        assertTrue(r.items.any { it.ruleId == "D4" && it.title.contains("2 笔") })
    }

    // ---------------------------------------------------------------- 摘要与全文

    @Test
    fun `摘要最多三条 且按优先级取`() {
        val r = report(
            listOf(
                txn(1, cents = 6000, categoryId = 10L),
                txn(2, cents = 4000, categoryId = 12L)
            ),
            budget = 500000L,
            unassigned = 1
        )
        assertTrue(r.summary.size <= 3)
        // 摘要第一条应该是「行动」类里优先级最高的未选账户（D3=90）
        assertEquals("D3", r.summary.first().ruleId)
    }

    @Test
    fun `全文包含五段标题与三数字`() {
        val r = report(listOf(txn(1, cents = 6000), txn(2, cents = 4000)))
        assertEquals(5, r.sections.size)
        listOf("一、", "二、", "三、", "四、", "五、").forEach {
            assertTrue("缺段落 $it", r.fullText.contains(it))
        }
        assertTrue(r.fullText.contains("测试账本"))
        assertTrue(r.fullText.contains("支出"))
        assertTrue(r.fullText.contains("本地生成"))
    }

    @Test
    fun `四组的条目都落在对应段落里`() {
        val r = report(listOf(txn(1, cents = 6000), txn(2, cents = 4000)), unassigned = 1)
        r.sections.forEach { sec ->
            sec.items.forEach { item ->
                when (sec.title) {
                    "一、这个区间你花了什么" -> assertEquals(InsightGroup.STRUCTURE, item.group)
                    "二、和上一期比，哪里变了" -> assertEquals(InsightGroup.COMPARE, item.group)
                    "三、时间上的三个规律" -> assertEquals(InsightGroup.RHYTHM, item.group)
                    "五、能马上做的" -> assertEquals(InsightGroup.ACTION, item.group)
                }
            }
        }
    }

    // ---------------------------------------------------------------- §9 通知中心

    private fun flag(key: String, id: Long) = AnomalyDetector.Flag(
        key = key,
        kind = AnomalyDetector.Kind.DUPLICATE,
        txnIds = listOf(id),
        title = "可能重复扣款",
        detail = "两笔金额一样",
        latestAt = 0L
    )

    @Test
    fun `通知分三级 待办与提醒计角标 发现不计`() {
        val notices = buildNotices(
            catchUpCount = 2,
            unassignedCount = 3,
            anomalies = listOf(flag("a", 1L)),
            insights = listOf(
                com.qingjizhang.app.vm.InsightItem(
                    ruleId = "D1",
                    group = InsightGroup.ACTION,
                    title = "预算已用 90%",
                    reason = "还剩 100 元"
                ),
                com.qingjizhang.app.vm.InsightItem(
                    ruleId = "A1",
                    group = InsightGroup.STRUCTURE,
                    title = "餐饮占了 60%",
                    reason = "共 12 笔"
                )
            )
        )
        // 待办两条：周期补记 + 未选账户
        assertEquals(2, notices.count { it.level == NoticeLevel.TODO })
        assertEquals(2, notices.count { it.level == NoticeLevel.REMIND })  // 异常 1 + 预算 1
        assertEquals(1, notices.count { it.level == NoticeLevel.FIND })
        // 角标 = 待办 2 + 提醒 2，发现不算
        assertEquals(4, badgeCount(notices, emptySet()))
    }

    @Test
    fun `全部已读后角标清零 但条目还在`() {
        val notices = buildNotices(
            catchUpCount = 0,
            unassignedCount = 2,
            anomalies = emptyList(),
            insights = emptyList()
        )
        val acked = notices.map { it.key }.toSet()
        assertEquals(0, badgeCount(notices, acked))
        // 条目不会因为「已读」消失 —— 待办还是要做的
        assertEquals(1, notices.size)
        assertEquals(NoticeLevel.TODO, notices.single().level)
    }

    @Test
    fun `没有通知时角标为 0 而不是负数`() {
        val notices = buildNotices(0, 0, emptyList(), emptyList())
        assertTrue(notices.isEmpty())
        assertEquals(0, badgeCount(notices, emptySet()))
    }

    @Test
    fun `异常账单最多收三条`() {
        val notices = buildNotices(
            catchUpCount = 0,
            unassignedCount = 0,
            anomalies = (1..6).map { flag("a$it", it.toLong()) },
            insights = emptyList()
        )
        assertEquals(3, notices.count { it.level == NoticeLevel.REMIND })
    }

    @Test
    fun `空账本的通知列表也是安全的`() {
        val b = StatsBundle.empty(StatsPeriod.month(today))
        val r = buildInsightReport(b, emptyList())
        assertTrue(r.empty)
        assertFalse(r.items.isEmpty())
    }
}
