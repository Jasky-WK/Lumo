package com.qingjizhang.app

import com.qingjizhang.app.data.Account
import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.CategoryType
import com.qingjizhang.app.data.StatsPeriod
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.buildStatsBundle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * v2.53.0 · 六页签带来的三处新口径。
 *
 * 这一组测试钉住三件事：
 * 1. **已删账户的名字要能取到**，而且两个不同的已删账户各自成行（不能并成同一个「未知账户」）；
 * 2. **标签页的「已标记 / 未标记」按账单去重**，不能拿 `tagCats` 求和（标签是一对多）；
 * 3. **每日净消费 = 支出 − 收入**，与折线用同一个分桶，点位必须对齐。
 */
class OverviewTabDataTest {

    private val today = LocalDate.of(2026, 11, 15)
    private val ledgerId = 1L

    private fun ms(d: LocalDate): Long = DateFmt.toMillis(d)

    private val cats = listOf(
        Category(id = 10L, ledgerId = ledgerId, name = "餐饮", type = CategoryType.EXPENSE),
        Category(id = 11L, ledgerId = ledgerId, name = "早餐", type = CategoryType.EXPENSE, parentId = 10L),
        Category(id = 20L, ledgerId = ledgerId, name = "工资", type = CategoryType.INCOME)
    )

    private fun acc(id: Long, name: String, deleted: Boolean = false) = Account(
        id = id,
        ledgerId = ledgerId,
        name = name,
        deletedAt = if (deleted) 1_700_000_000_000L else 0L
    )

    private fun txn(
        id: Long,
        type: TxnType = TxnType.EXPENSE,
        cents: Long = 1000L,
        date: LocalDate = LocalDate.of(2026, 11, 5),
        accountId: Long = 1L,
        categoryId: Long = 10L
    ) = Txn(
        id = id,
        ledgerId = ledgerId,
        accountId = accountId,
        categoryId = categoryId,
        type = type,
        amountCents = cents,
        dateMillis = ms(date)
    )

    private fun bundle(
        list: List<Txn>,
        accs: List<Account>,
        tagMap: Map<Long, List<String>> = emptyMap()
    ) = buildStatsBundle(
        list = list,
        cats = cats,
        accs = accs,
        period = StatsPeriod.month(today),
        flow = 0,
        catMode = 0,
        nowMs = ms(today),
        tagMap = tagMap
    )

    @Test
    fun `两个已删账户各自成行且名字带已删除标记`() {
        val accs = listOf(
            acc(1L, "工资卡", deleted = true),
            acc(2L, "旧农行", deleted = true),
            acc(3L, "现金")
        )
        val b = bundle(
            listOf(
                txn(1, cents = 3000, accountId = 1L),
                txn(2, cents = 2000, accountId = 2L),
                txn(3, cents = 1000, accountId = 3L)
            ),
            accs
        )
        val names = b.accountCats.map { it.name }
        assertTrue(names.contains("工资卡（已删除）"))
        assertTrue(names.contains("旧农行（已删除）"))
        assertTrue(names.contains("现金"))
        // 以前一律 "未知账户"，两个已删账户会被合并成一桶
        assertTrue(names.none { it == "未知账户" })
        assertEquals(3, b.accountCats.size)
        assertEquals(b.expenseCents, b.accountCats.sumOf { it.cents })
    }

    @Test
    fun `服务端真的悬空时才叫已删除账户`() {
        val b = bundle(listOf(txn(1, accountId = 999L)), listOf(acc(1L, "现金")))
        assertEquals("已删除账户", b.accountCats.single().name)
    }

    @Test
    fun `已标记与未标记按账单去重`() {
        // 第一笔挂了两个标签：两个标签各记 3000，但「已标记支出」只算一次 3000
        val tagMap = mapOf(1L to listOf("出差", "报销"))
        val b = bundle(
            listOf(txn(1, cents = 3000), txn(2, cents = 2000)),
            listOf(acc(1L, "现金")),
            tagMap
        )
        assertEquals(3000L, b.taggedExpenseCents)
        assertEquals(2000L, b.untaggedExpenseCents)
        // 标签维度本身仍是一对多（否则这条性质就被「顺手归一化」改坏了）
        assertEquals(6000L, b.tagCats.sumOf { it.cents })
        // 两者相加必须等于总支出
        assertEquals(b.expenseCents, b.taggedExpenseCents + b.untaggedExpenseCents)
    }

    @Test
    fun `每日净消费等于支出减收入且点位对齐`() {
        val b = bundle(
            listOf(
                txn(1, cents = 3000, date = LocalDate.of(2026, 11, 2)),
                txn(2, type = TxnType.INCOME, cents = 1000, date = LocalDate.of(2026, 11, 2), categoryId = 20L),
                txn(3, cents = 500, date = LocalDate.of(2026, 11, 3))
            ),
            listOf(acc(1L, "现金"))
        )
        // 净消费有自己的分桶：按月区间是「按天」，与 trendValues（近 6 个月）长度不同
        assertEquals(b.netTrendLabels.size, b.netTrendValues.size)
        assertEquals(6, b.trendValues.size)
        // 11 月共 30 天，2 号净 2000、3 号净 500，其余为 0
        assertEquals(30, b.netTrendValues.size)
        assertEquals(2000L, b.netTrendValues[1])
        assertEquals(500L, b.netTrendValues[2])
        assertEquals(b.expenseCents - b.incomeCents, b.netTrendValues.sum())
    }

    @Test
    fun `紧凑金额按万与亿缩写`() {
        assertEquals("6.50", Money.short(650L))
        assertEquals("1.3万", Money.short(1_300_000L))
        assertEquals("1.2亿", Money.short(12_000_000_000L))
        assertEquals("-1.3万", Money.short(-1_300_000L))
    }
}
