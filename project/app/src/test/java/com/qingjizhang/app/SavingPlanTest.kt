package com.qingjizhang.app

import com.qingjizhang.app.data.SavingLogic
import com.qingjizhang.app.data.SavingPlan
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.util.DateFmt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * 攒钱计划的口径（v2.64.0）。
 *
 * 攒钱计划是「给已经发生的进账打归类」，所以这里钉的全是**筛选边界**：
 *
 * 1. 收入分类绑**一级**时必须含其下二级（和预算同一个坑，v2.63.1 刚修过一遍）；
 * 2. 收入分类**一个都不选 = 所有收入**，而转入账户一个都不选 **= 不命中**
 *    （自己账户之间搬钱，不指定账户就是在数左手倒右手）；
 * 3. 统计时段含首尾两天，边界外的账不算；
 * 4. 「不计入净资产」账户的流水不算，与预算 / 统计同一套；
 * 5. 支出、借贷永远不算 —— 攒钱只看进账；
 * 6. 目标日期只影响倒计时，不参与筛选。
 */
class SavingPlanTest {

    private val today = LocalDate.of(2026, 11, 18)
    private val monthStart = DateFmt.dateOf(DateFmt.monthRange(today).first)
    private val monthEndDay = DateFmt.dateOf(DateFmt.monthRange(today).second).minusDays(1)

    private val catSalary = 1L   // 一级：工资
    private val catBonus = 2L    // 二级：奖金（挂在工资下）
    private val catOther = 3L    // 一级：其他收入
    private val parents = mapOf(catBonus to catSalary)

    private fun plan(
        categories: String = "",
        accounts: String = "",
        includeIncome: Boolean = true,
        includeTransfer: Boolean = false,
        start: LocalDate = monthStart,
        end: LocalDate = monthEndDay,
        targetDate: LocalDate? = null,
        target: Long = 100_000L
    ) = SavingPlan(
        ledgerId = 1L,
        name = "测试计划",
        targetCents = target,
        startMillis = DateFmt.toMillis(start),
        endMillis = DateFmt.toMillis(end),
        targetDateMillis = targetDate?.let { DateFmt.toMillis(it) } ?: 0L,
        categoryIdsCsv = categories,
        toAccountIdsCsv = accounts,
        includeIncome = includeIncome,
        includeTransfer = includeTransfer
    )

    private var nextId = 1L

    private fun txn(
        type: TxnType = TxnType.INCOME,
        cents: Long = 10_000L,
        categoryId: Long = 0L,
        date: LocalDate = today,
        accountId: Long = 10L,
        toAccountId: Long = 0L
    ) = Txn(
        id = nextId++,
        ledgerId = 1L,
        accountId = accountId,
        categoryId = categoryId,
        transferToAccountId = toAccountId,
        type = type,
        amountCents = cents,
        dateMillis = DateFmt.toMillis(date),
        createdAt = 0L
    )

    @Test
    fun `绑一级收入分类时包含其二级`() {
        val p = plan(categories = "$catSalary")
        val txns = listOf(
            txn(categoryId = catSalary, cents = 500_000L),   // 直接挂工资
            txn(categoryId = catBonus, cents = 100_000L),    // 挂在工资下的奖金
            txn(categoryId = catOther, cents = 999_999L)     // 别的一级，不该算
        )
        assertEquals(600_000L, SavingLogic.savedCents(p, txns, emptySet(), parents))
        assertEquals(2, SavingLogic.hitCount(p, txns, emptySet(), parents))
    }

    @Test
    fun `收入分类一个都不选等于所有收入`() {
        val p = plan(categories = "")
        val txns = listOf(
            txn(categoryId = catSalary, cents = 100L),
            txn(categoryId = catOther, cents = 200L),
            txn(categoryId = 0L, cents = 300L)   // 未分类的收入也算
        )
        assertEquals(600L, SavingLogic.savedCents(p, txns, emptySet(), parents))
    }

    @Test
    fun `转入账户必须指定才算`() {
        val all = listOf(
            txn(type = TxnType.TRANSFER, cents = 50_000L, toAccountId = 7L),
            txn(type = TxnType.TRANSFER, cents = 30_000L, toAccountId = 8L)
        )
        // 不指定账户 = 不命中（自己账户之间搬钱不算攒钱）
        assertEquals(0L, SavingLogic.savedCents(plan(accounts = "", includeTransfer = true), all))
        // 指定 7 号只算那一笔
        assertEquals(50_000L, SavingLogic.savedCents(plan(accounts = "7", includeTransfer = true), all))
        // 关掉这条来源，就算指定了也不算
        assertEquals(0L, SavingLogic.savedCents(plan(accounts = "7", includeTransfer = false), all))
    }

    @Test
    fun `两种来源是或的关系`() {
        val p = plan(categories = "$catSalary", accounts = "7", includeTransfer = true)
        val txns = listOf(
            txn(categoryId = catSalary, cents = 20_000L),
            txn(type = TxnType.TRANSFER, cents = 5_000L, toAccountId = 7L)
        )
        assertEquals(25_000L, SavingLogic.savedCents(p, txns, emptySet(), parents))
    }

    @Test
    fun `统计时段含首尾两天`() {
        val p = plan(start = monthStart, end = monthEndDay)
        val txns = listOf(
            txn(cents = 100L, date = monthStart),
            txn(cents = 200L, date = monthEndDay),
            txn(cents = 400L, date = monthStart.minusDays(1)),
            txn(cents = 800L, date = monthEndDay.plusDays(1))
        )
        assertEquals(300L, SavingLogic.savedCents(p, txns, emptySet(), parents))
    }

    @Test
    fun `支出与借贷永远不算`() {
        val p = plan(categories = "")
        val txns = listOf(
            txn(type = TxnType.EXPENSE, cents = 100L),
            txn(type = TxnType.LEND_BORROW, cents = 200L),
            txn(type = TxnType.INCOME, cents = 300L)
        )
        assertEquals(300L, SavingLogic.savedCents(p, txns, emptySet(), parents))
    }

    @Test
    fun `不计净资产的账户整笔排除`() {
        val p = plan(categories = "")
        val txns = listOf(
            txn(cents = 100L, accountId = 10L),
            txn(cents = 900L, accountId = 99L)
        )
        assertEquals(100L, SavingLogic.savedCents(p, txns, setOf(99L), parents))
    }

    @Test
    fun `目标日期只算倒计时`() {
        val p = plan(targetDate = today.plusDays(10))
        // 有无目标日期都不影响金额
        assertEquals(0L, SavingLogic.savedCents(p, emptyList()))
        assertEquals(10L, SavingLogic.daysLeft(p, today))
        assertEquals(-3L, SavingLogic.daysLeft(p, today.plusDays(13)))
        assertNull(SavingLogic.daysLeft(plan(targetDate = null), today))
    }

    @Test
    fun `进度与超额`() {
        val p = plan(categories = "", target = 1_000L)
        val txns = listOf(txn(cents = 1_500L))
        val pr = SavingLogic.progress(p, txns, emptySet(), parents)
        assertTrue(pr.reached)
        assertEquals(500L, pr.overCents)
        assertEquals(0L, pr.remainingCents)
        assertEquals(1f, pr.ratio, 0.0001f)   // 超额封顶 100%
        assertEquals(100, pr.percent)

        val half = SavingLogic.progress(plan(categories = "", target = 1_000L), listOf(txn(cents = 400L)))
        assertFalse(half.reached)
        assertEquals(600L, half.remainingCents)
        assertEquals(40, half.percent)
    }

    @Test
    fun `csv 解析容错`() {
        assertEquals(setOf(1L, 2L), SavingLogic.csvIds("1,2"))
        assertEquals(setOf(3L), SavingLogic.csvIds(" 3 , ,x"))
        assertEquals(emptySet<Long>(), SavingLogic.csvIds(""))
        assertEquals("1,2,5", SavingLogic.toCsv(listOf(5L, 1L, 2L, 2L, 0L)))
    }
}
