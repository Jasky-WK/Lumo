package com.qingjizhang.app

import com.qingjizhang.app.data.Account
import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.CategoryType
import com.qingjizhang.app.data.StatsPeriod
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.vm.StatsCaliber
import com.qingjizhang.app.vm.buildStatsBundle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * v2.39.0 · §5.3 排行多维度 + §5.1 退款口径。
 *
 * 这一组测试的目的只有一个：**四个维度的合计必须和顶部数字对得上**。
 * 维度多了以后最容易出的问题不是「没算出来」，而是「每个维度各算一套」——
 * 那就又回到三页数字打架的老路上去了。
 */
class RankDimensionTest {

    private val today = LocalDate.of(2026, 11, 15)
    private val ledgerId = 1L

    private fun ms(d: LocalDate): Long = DateFmt.toMillis(d)

    private val cats = listOf(
        Category(id = 10L, ledgerId = ledgerId, name = "餐饮", type = CategoryType.EXPENSE),
        Category(id = 11L, ledgerId = ledgerId, name = "早餐", type = CategoryType.EXPENSE, parentId = 10L),
        Category(id = 12L, ledgerId = ledgerId, name = "交通", type = CategoryType.EXPENSE),
        Category(id = 20L, ledgerId = ledgerId, name = "工资", type = CategoryType.INCOME)
    )

    private val accs = listOf(
        Account(id = 1L, ledgerId = ledgerId, name = "现金"),
        Account(id = 3L, ledgerId = ledgerId, name = "储蓄")
    )

    private fun txn(
        id: Long,
        type: TxnType = TxnType.EXPENSE,
        cents: Long = 1000L,
        date: LocalDate = LocalDate.of(2026, 11, 5),
        accountId: Long = 1L,
        categoryId: Long = 10L,
        merchant: String = "",
        refund: Long = 0L,
        discount: Long = 0L,
        fee: Long = 0L
    ) = Txn(
        id = id,
        ledgerId = ledgerId,
        accountId = accountId,
        categoryId = categoryId,
        type = type,
        amountCents = cents,
        dateMillis = ms(date),
        merchant = merchant,
        refundCents = refund,
        discountCents = discount,
        feeCents = fee
    )

    private fun bundle(
        list: List<Txn>,
        tagMap: Map<Long, List<String>> = emptyMap(),
        caliber: StatsCaliber = StatsCaliber()
    ) = buildStatsBundle(
        list = list,
        cats = cats,
        accs = accs,
        period = StatsPeriod.month(today),
        flow = 0,
        catMode = 0,
        nowMs = ms(today),
        tagMap = tagMap,
        caliber = caliber
    )

    // ---------------------------------------------------------------- 合计对齐

    @Test
    fun `账户与商家两个维度的一对一合计等于支出`() {
        val list = listOf(
            txn(1, cents = 3000, accountId = 1L, merchant = "京东"),
            txn(2, cents = 2000, accountId = 3L, merchant = "罗森"),
            txn(3, cents = 1000, accountId = 1L, merchant = "京东")
        )
        val b = bundle(list)
        assertEquals(b.expenseCents, b.accountCats.sumOf { it.cents })
        assertEquals(b.expenseCents, b.merchantCats.sumOf { it.cents })
        // 京东两笔合并为 4000
        assertEquals(4000L, b.merchantCats.first { it.name == "京东" }.cents)
    }

    /**
     * 标签是**一对多**：一笔挂两个标签，两个标签各记全额。
     * 所以标签维度的合计**允许**大于总支出 —— 这是维度本身的性质，不是算错。
     * 这里把这条性质钉住，避免以后有人「顺手归一化」把它改坏。
     */
    @Test
    fun `标签一对多时合计大于支出是正常的`() {
        val list = listOf(
            txn(1, cents = 3000),
            txn(2, cents = 2000)
        )
        val b = bundle(list, tagMap = mapOf(1L to listOf("报销", "孩子"), 2L to listOf("报销")))
        assertEquals(3000L, b.tagCats.first { it.name == "孩子" }.cents)
        assertEquals(5000L, b.tagCats.first { it.name == "报销" }.cents)
        assertEquals(8000L, b.tagCats.sumOf { it.cents })
        assertTrue(b.tagCats.sumOf { it.cents } > b.expenseCents)
    }

    @Test
    fun `没打标签的账单不出现在标签维度里`() {
        val b = bundle(listOf(txn(1, cents = 3000)), tagMap = emptyMap())
        assertTrue(b.tagCats.isEmpty())
        // 但商家维度仍然有「未填商家」这一桶，保证合计对得上
        assertEquals(3000L, b.merchantCats.single().cents)
        assertEquals("未填商家", b.merchantCats.single().name)
    }

    @Test
    fun `收入维度分开算 不会混进支出排行`() {
        val list = listOf(
            txn(1, cents = 3000, accountId = 1L),
            txn(2, type = TxnType.INCOME, cents = 20000, categoryId = 20L, accountId = 3L)
        )
        val b = bundle(list)
        assertEquals(3000L, b.accountCats.sumOf { it.cents })
        assertEquals(20000L, b.accountIncomeCats.sumOf { it.cents })
        assertEquals("储蓄", b.accountIncomeCats.single().name)
    }

    @Test
    fun `不计收支的账单不进任何维度`() {
        val excluded = txn(1, cents = 99900).copy(excludeFromStats = true)
        val b = bundle(listOf(excluded, txn(2, cents = 1000)))
        assertEquals(1000L, b.expenseCents)
        assertEquals(1000L, b.accountCats.sumOf { it.cents })
        assertEquals(1000L, b.merchantCats.sumOf { it.cents })
    }

    // ---------------------------------------------------------------- §5.1 口径

    @Test
    fun `口径透明化 三项原始值与开关无关`() {
        val list = listOf(
            txn(1, cents = 5000, refund = 1000, discount = 500, fee = 200),
            txn(2, cents = 3000)
        )
        listOf(StatsCaliber(false), StatsCaliber(true)).forEach { cal ->
            val b = bundle(list, caliber = cal)
            assertEquals(1000L, b.refundCents)
            assertEquals(500L, b.discountCents)
            assertEquals(200L, b.feeCents)
            assertEquals(1, b.refundCount)
        }
    }

    @Test
    fun `默认口径 退款冲减支出`() {
        val b = bundle(listOf(txn(1, cents = 5000, refund = 1000)))
        assertEquals(4000L, b.expenseCents)
        assertEquals(0L, b.incomeCents)
        assertEquals(false, b.refundAsIncome)
    }

    /**
     * 「计入收入」口径：支出不再扣退款，退款加到收入上。
     * **结余必须完全一样** —— 这是这个开关敢存在的前提，也是它最容易被改坏的地方。
     */
    @Test
    fun `退款计入收入口径下 结余与默认口径相同`() {
        val list = listOf(
            txn(1, cents = 5000, refund = 1000),
            txn(2, type = TxnType.INCOME, cents = 8000, categoryId = 20L)
        )
        val a = bundle(list, caliber = StatsCaliber(false))
        val b = bundle(list, caliber = StatsCaliber(true))
        assertEquals(4000L, a.expenseCents)
        assertEquals(8000L, a.incomeCents)
        assertEquals(4000L, a.balanceCents)

        assertEquals(5000L, b.expenseCents)   // 不扣退款
        assertEquals(9000L, b.incomeCents)    // 收入 8000 + 退款 1000
        assertEquals(4000L, b.balanceCents)   // 结余一致
        assertEquals(a.balanceCents, b.balanceCents)
    }

    @Test
    fun `退款计入收入时 日历与月度累计也要跟着走`() {
        val b = bundle(listOf(txn(1, cents = 5000, refund = 1000)), caliber = StatsCaliber(true))
        // 日历格子：支出 5000、收入 1000（退款算当天的一笔收入）
        assertEquals(5000L, b.days.sumOf { it.expenseCents })
        assertEquals(1000L, b.days.sumOf { it.incomeCents })
        // 月内累计同样
        assertEquals(5000L, b.cumExpense.lastOrNull())
        assertEquals(1000L, b.cumIncome.lastOrNull())
    }

    @Test
    fun `按月时 月度桶与合计一致`() {
        val b = bundle(listOf(txn(1, cents = 5000, refund = 1000)), caliber = StatsCaliber(true))
        assertEquals(b.incomeCents, b.months.sumOf { it.incomeCents })
        assertEquals(b.expenseCents, b.months.sumOf { it.expenseCents })
    }
}
