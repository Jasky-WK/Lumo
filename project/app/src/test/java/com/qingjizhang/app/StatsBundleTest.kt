package com.qingjizhang.app

import com.qingjizhang.app.data.Account
import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.CategoryType
import com.qingjizhang.app.data.Direction
import com.qingjizhang.app.data.StatsPeriod
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.vm.buildStatsBundle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * v2.31.0 三合一 Step 1 的硬指标：**总览 / 报表 / 日历三页数字必须完全一致**。
 *
 * 以前三个页面各扫一遍账单（`buildStats` / `buildReport` / `calDays`），
 * 日历那份还没过「不计入净资产」账户的口径，所以同一段时间能给出三种结果。
 * 现在它们读同一个 [buildStatsBundle]，这里把「一致」这件事钉成测试，
 * 以后谁再往某个页面里塞一套私有算法，这条会立刻红。
 */
class StatsBundleTest {

    private val today = LocalDate.of(2026, 11, 15)
    private val ledgerId = 1L

    private fun ms(d: LocalDate): Long = DateFmt.toMillis(d)

    private val cats = listOf(
        Category(id = 10L, ledgerId = ledgerId, name = "餐饮", type = CategoryType.EXPENSE),
        Category(id = 11L, ledgerId = ledgerId, name = "早餐", type = CategoryType.EXPENSE, parentId = 10L),
        Category(id = 20L, ledgerId = ledgerId, name = "工资", type = CategoryType.INCOME)
    )

    /** 账户 2 勾了「不计入净资产」：它的流水不进任何统计 */
    private val accs = listOf(
        Account(id = 1L, ledgerId = ledgerId, name = "现金"),
        Account(id = 2L, ledgerId = ledgerId, name = "私房钱", countInNetWorth = false),
        Account(id = 3L, ledgerId = ledgerId, name = "储蓄")
    )
    private val excluded = setOf(2L)

    private fun txn(
        type: TxnType,
        cents: Long,
        date: LocalDate,
        accountId: Long = 1L,
        categoryId: Long = 10L,
        refund: Long = 0L,
        excludeFromStats: Boolean = false,
        direction: Direction = Direction.NONE,
        toAccountId: Long = 0L
    ) = Txn(
        ledgerId = ledgerId,
        accountId = accountId,
        transferToAccountId = toAccountId,
        categoryId = categoryId,
        type = type,
        direction = direction,
        amountCents = cents,
        dateMillis = ms(date),
        excludeFromStats = excludeFromStats,
        refundCents = refund
    )

    /** 覆盖 2025-06 ~ 2026-11 的样例账单（含退款、不计收支、互转、排除账户） */
    private val all = listOf(
        txn(TxnType.EXPENSE, 3000, LocalDate.of(2026, 11, 1)),                    // 本月
        txn(TxnType.EXPENSE, 5000, LocalDate.of(2026, 11, 15), refund = 1000),    // 本月，实计 4000
        txn(TxnType.INCOME, 20000, LocalDate.of(2026, 11, 10), categoryId = 20L), // 本月
        txn(TxnType.EXPENSE, 99900, LocalDate.of(2026, 11, 5), excludeFromStats = true), // 不计收支
        txn(TxnType.TRANSFER, 8000, LocalDate.of(2026, 11, 6), toAccountId = 3L),  // 互转（留在口径内，但不进收支）
        txn(TxnType.EXPENSE, 77700, LocalDate.of(2026, 11, 7), accountId = 2L),     // 排除账户
        txn(TxnType.EXPENSE, 6000, LocalDate.of(2026, 10, 12)),                    // 上月同期
        txn(TxnType.EXPENSE, 4100, LocalDate.of(2026, 9, 3)),                      // 9 月
        txn(TxnType.EXPENSE, 2500, LocalDate.of(2025, 12, 20)),                    // 12 个月前
        txn(TxnType.EXPENSE, 1800, LocalDate.of(2025, 11, 20))                     // 13 个月前（窗口外）
    )

    /** 复刻 AppViewModel.statsTxns 的取数：按 fetchRange 取，再按排除账户过滤 */
    private fun fetched(period: StatsPeriod): List<Txn> =
        all.filter { it.dateMillis in period.fetchRange.first until period.fetchRange.second }
            .filter { t ->
                t.accountId !in excluded &&
                    (t.type != TxnType.TRANSFER || t.transferToAccountId !in excluded)
            }

    private fun bundle(period: StatsPeriod, flow: Int = 0, catMode: Int = 0) = buildStatsBundle(
        list = fetched(period),
        cats = cats,
        accs = accs,
        period = period,
        flow = flow,
        catMode = catMode,
        nowMs = ms(today),
        monthlyBudgetCents = 500000L,
        ledgerName = "测试账本"
    )

    private val periods = listOf(
        StatsPeriod.day(today),
        StatsPeriod.week(today),
        StatsPeriod.month(today),
        StatsPeriod.year(today),
        StatsPeriod.custom(LocalDate.of(2026, 9, 1), LocalDate.of(2026, 11, 15))
    )

    // ---------------------------------------------------------------- 三页一致

    @Test
    fun `总览与报表的数字完全一致`() {
        periods.forEach { p ->
            val b = bundle(p)
            val overview = b.toPeriodStats()
            val report = b.toReportStats()
            assertEquals("${p.kind} 收入", b.incomeCents, overview.incomeCents)
            assertEquals("${p.kind} 收入", b.incomeCents, report.incomeCents)
            assertEquals("${p.kind} 支出", b.expenseCents, overview.expenseCents)
            assertEquals("${p.kind} 支出", b.expenseCents, report.expenseCents)
            assertEquals("${p.kind} 结余", b.balanceCents, report.balanceCents)
            assertEquals("${p.kind} 笔数", b.txnCount, report.count)
        }
    }

    @Test
    fun `日历格子求和的合计与总览完全一致`() {
        periods.forEach { p ->
            val b = bundle(p)
            assertEquals("${p.kind} 收入", b.incomeCents, b.days.sumOf { it.incomeCents })
            assertEquals("${p.kind} 支出", b.expenseCents, b.days.sumOf { it.expenseCents })
            // 计入收支的笔数 = 总笔数 - 互转 / 借贷 / 不计收支
            assertEquals(
                "${p.kind} 笔数",
                b.txnCount,
                b.days.sumOf { it.count - it.otherCount }
            )
        }
    }

    @Test
    fun `按月 三个页面都排除不计收支与排除账户`() {
        val b = bundle(StatsPeriod.month(today))
        assertEquals(3000L + 4000L, b.expenseCents) // 99900 不计收支、77700 排除账户都不算
        assertEquals(20000L, b.incomeCents)
        assertEquals(3, b.txnCount)
        // 日历格子：当天有互转也照样记一笔「其他」，但不进收支
        val transferDay = b.days[LocalDate.of(2026, 11, 6).dayOfMonth - 1]
        assertEquals(1, transferDay.otherCount)
        assertEquals(0L, transferDay.expenseCents)
    }

    // ---------------------------------------------------------------- 回归：以前恒为 0 的两处

    /**
     * 环比：自定义区间的上一期以前根本不在取数窗口里，`prevExpenseCents` 永远是 0。
     * 2026-10 的上一期 = 8/31 ~ 9/30，圈住 9/3 那笔 4100。
     */
    @Test
    fun `环比 自定义区间也能查到上一期`() {
        val p = StatsPeriod.custom(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31))
        val b = bundle(p)
        assertEquals(6000L, b.expenseCents)       // 10/12 那笔
        assertEquals(4100L, b.prevExpenseCents)   // 9/3 那笔，以前恒为 0
    }

    /**
     * v2.75.1 回归：环比「上月同期」以前取的是 `counted`，
     * 而 counted 已被裁成本月 → 与上月区间交集恒为空，
     * 界面上永远显示「上月同期无数据」。必须从 list（fetchRange 含上一期）里切。
     */
    @Test
    fun `环比 上月同期能查到数据`() {
        val b = bundle(StatsPeriod.month(today))
        // 今天 11-15 → 上月同期 = 10/1 ~ 10/15，圈住 10/12 那笔
        assertEquals(6000L, b.prevSameExpenseCents)
        assertEquals(0L, b.prevSameIncomeCents)   // 上月没有收入
    }

    /** 分类逐月趋势：以前「按月」窗口只给了 6 个月，12 个月里有 6 个月恒为 0 */
    @Test
    fun `分类逐月趋势 12 个月都在窗口内`() {
        val b = bundle(StatsPeriod.month(today))
        assertEquals(12, b.trendMonths.size)
        // 2026-11 是最后一个月，2025-12 是第 1 个（11 个月前）：12 个月前那笔 2500 必须看得见
        assertEquals(2500L, b.catTrend[10L]?.first())
        // 2025-12 + 2026-09 + 2026-10 + 2026-11 = 2500 + 4100 + 6000 + 7000
        assertEquals(19600L, b.catTrend[10L]?.sum())
    }

    @Test
    fun `按日 趋势是最近七天`() {
        val b = bundle(StatsPeriod.day(today))
        assertEquals("近 7 日支出", b.trendTitle)
        assertEquals(7, b.trendValues.size)
        assertEquals(4000L, b.trendValues.last()) // 今天那笔实计 4000
    }

    /**
     * v2.32.0 回归：v2.31 抽区间时把「按日」写成了 1 天，
     * 趋势图 7 个点、上面的合计只算当天，两个数字互相矛盾。
     * 决策 D3：按日 = 最近 7 天，合计要圈住 11-09 ~ 11-15。
     */
    @Test
    fun `按日 合计是最近七天而不是当天`() {
        val b = bundle(StatsPeriod.day(today))
        assertEquals(20000L, b.incomeCents)  // 11-10 工资
        assertEquals(4000L, b.expenseCents)  // 11-15 餐饮（5000 - 退款 1000）
        assertEquals(2, b.txnCount)
        // 日均按 7 天摊，不是按 1 天
        assertEquals(4000L / 7, b.avgPerDayCents)
    }

    @Test
    fun `图表口径切成收入时 切片与图例跟着走`() {
        val b = bundle(StatsPeriod.month(today), flow = 1)
        assertEquals("收入", b.flowLabel)
        assertEquals(20000L, b.flowCents)
        assertEquals(1, b.flowCount)
        assertEquals(20000L, b.slices.single().valueCents)
        assertTrue(b.legend.startsWith("收入"))
    }

    @Test
    fun `大类口径 小类上卷到一级分类`() {
        val b = bundle(StatsPeriod.month(today), catMode = 0)
        val food = b.slices.single { it.label == "餐饮" }
        assertEquals(7000L, food.valueCents) // 3000 + 4000（11 月两笔餐饮，子分类一起上卷）
        assertEquals(10L, food.id)
    }
}
