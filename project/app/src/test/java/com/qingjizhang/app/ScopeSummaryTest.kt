package com.qingjizhang.app

import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.CategoryTree
import com.qingjizhang.app.data.CategoryType
import com.qingjizhang.app.data.Repository
import com.qingjizhang.app.data.StatsPeriod
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.ui.TxnListSpecs
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.vm.StatsCaliber
import com.qingjizhang.app.vm.TxnListSpec
import com.qingjizhang.app.vm.buildScopeSummary
import com.qingjizhang.app.vm.buildStatsBundle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * v2.86.0 回归：**排行 / 下钻面板 / 整页明细，三处数字必须相等**。
 *
 * 用户报的两条现象：
 * 1. 「分类排行里有个『无』小类，好突兀」——占位子分类被当成了真分类；
 * 2. 「面板笔数合计都正确，点查看全部进入整页，最上大卡片金额笔数不正确，
 *    二级分类小计条目数据不正确」——两处各算一遍，且小计用的是原始金额。
 *
 * 这一组测试把三条路径钉在一起：`StatsBundle` 排行 → `buildScopeSummary`（面板/整页共用）。
 */
class ScopeSummaryTest {

    // ---- 分类树：两个一级，各带占位「无」，餐饮下多一个真二级 ----
    private val food = Category(id = 1, ledgerId = 1, name = "餐饮", type = CategoryType.EXPENSE)
    private val traffic = Category(id = 2, ledgerId = 1, name = "交通", type = CategoryType.EXPENSE)
    private val phFood = Category(
        id = 3, ledgerId = 1, name = Repository.PLACEHOLDER_CHILD,
        type = CategoryType.EXPENSE, parentId = 1, sortOrder = -1
    )
    private val phTraffic = Category(
        id = 4, ledgerId = 1, name = Repository.PLACEHOLDER_CHILD,
        type = CategoryType.EXPENSE, parentId = 2, sortOrder = -1
    )
    private val lunch = Category(id = 8, ledgerId = 1, name = "午饭", type = CategoryType.EXPENSE, parentId = 1)
    private val cats = listOf(food, traffic, phFood, phTraffic, lunch)
    private val catById = cats.associateBy { it.id }

    private val day = LocalDate.of(2026, 3, 15)
    private val nowMs = DateFmt.toMillis(day)
    private val period = StatsPeriod.month(day)

    private fun txn(
        id: Long,
        categoryId: Long,
        cents: Long,
        refund: Long = 0L,
        exclude: Boolean = false,
        accountId: Long = 10L
    ) = Txn(
        id = id, ledgerId = 1, accountId = accountId, categoryId = categoryId,
        type = TxnType.EXPENSE, amountCents = cents, dateMillis = nowMs,
        refundCents = refund, excludeFromStats = exclude
    )

    // A: 餐饮/无 10.00   B: 餐饮/午饭 20.00 退 5.00 → 实计 15.00
    // C: 直接记餐饮 30.00  D: 交通/无 5.00
    // E: 餐饮/午饭 8.00 不计收支   F: 餐饮/午饭 7.00 在「不计入净资产」账户
    private val a = txn(1, 3, 1000)
    private val b = txn(2, 8, 2000, refund = 500)
    private val c = txn(3, 1, 3000)
    private val d = txn(4, 4, 500)
    private val e = txn(5, 8, 800, exclude = true)
    private val f = txn(6, 8, 700, accountId = 99)

    private val list = listOf(a, b, c, d, e, f)
    private val excluded = setOf(99L)

    private fun bundle(caliber: StatsCaliber = StatsCaliber()) = buildStatsBundle(
        list = list.filter { Repository.inStatsAccountScope(it, excluded) },
        cats = cats,
        accs = emptyList(),
        period = period,
        flow = 0,
        catMode = 0,
        nowMs = nowMs,
        caliber = caliber
    )

    // ---------------- 意见 2：「无」不再单独成行 ----------------

    @Test
    fun `占位无并进它的一级分类，不单独成行`() {
        val b = bundle()
        // 明细档：只有「餐饮(未细分)」和「午饭」，没有一行叫「无」
        val names = b.expenseSubCats.map { it.name }
        assertFalse("明细排行里不该出现占位名「无」", names.contains("无"))
        // 两个一级的「无」不会再被并成同一行
        assertEquals(6000L, b.expenseCats.sumOf { it.cents })
        assertEquals(2, b.expenseCats.size)
    }

    @Test
    fun `一级直挂与它的占位无合并成同一个桶`() {
        val b = bundle()
        val foodRow = b.expenseSubCats.first { it.id == food.id }
        assertEquals("餐饮", foodRow.name)
        assertTrue("一级下没细分的部分要标 unrefined", foodRow.unrefined)
        // 10.00（无） + 30.00（直挂） = 40.00
        assertEquals(4000L, foodRow.cents)
        assertEquals(2, foodRow.count)
    }

    // ---------------- 意见 3：排行 = 面板 = 整页 ----------------

    @Test
    fun `点一级分类，整页汇总等于排行那一行`() {
        val b = bundle()
        val rankRow = b.expenseCats.first { it.id == food.id }
        val spec = TxnListSpecs.category(
            kind = 1, anchor = day, categoryId = food.id, name = food.name,
            amountText = "", filter = 1
        )
        val sum = buildScopeSummary(list, spec, catById, emptyMap(), excluded, StatsCaliber(), 1)

        assertEquals(rankRow.cents, sum.expenseCents)
        assertEquals(rankRow.count, sum.count)
        // 不计收支（E）与排除账户（F）都不该进来
        assertFalse(sum.rows.any { it.id == e.id })
        assertFalse(sum.rows.any { it.id == f.id })
    }

    @Test
    fun `二级小计合计必须等于大卡片支出`() {
        val spec = TxnListSpecs.category(
            kind = 1, anchor = day, categoryId = food.id, name = food.name,
            amountText = "", filter = 1
        )
        val sum = buildScopeSummary(list, spec, catById, emptyMap(), excluded, StatsCaliber(), 1)

        assertEquals(5500L, sum.expenseCents)
        assertEquals(
            "小计逐行相加必须等于卡片上的支出（以前小计用原始金额，差的就是退款 / 优惠 / 手续费）",
            sum.expenseCents,
            sum.subRows.sumOf { it.cents }
        )
        // 小计的金额也必须是实计金额：午饭 20.00 退 5.00 → 15.00
        assertEquals(1500L, sum.subRows.first { it.id == lunch.id }.cents)
        assertFalse(sum.subRows.first { it.id == lunch.id }.unrefined)
    }

    @Test
    fun `明细档排行每一行加起来等于总支出`() {
        val b = bundle()
        assertEquals(b.expenseCents, b.expenseSubCats.sumOf { it.cents })
        assertEquals(b.expenseCents, b.expenseCats.sumOf { it.cents })
    }

    @Test
    fun `全部账单页列出不计收支的账单，但金额不含它`() {
        val spec = TxnListSpecs.all()
        val sum = buildScopeSummary(list, spec, catById, emptyMap(), excluded, StatsCaliber(), 0)
        // 列表照常展示（含 E 不计收支、F 排除账户）
        assertTrue(sum.rows.any { it.id == e.id })
        assertTrue(sum.rows.any { it.id == f.id })
        // 但数字里没有它们
        assertEquals(6000L, sum.expenseCents)
    }

    // ---------------- 退款口径 ----------------

    @Test
    fun `退款计入收入时，支出不再扣退款、收入加回`() {
        val caliber = StatsCaliber(refundAsIncome = true)
        val b = bundle(caliber)
        // 餐饮 = 10.00 + 20.00（不扣退款）+ 30.00 = 60.00
        assertEquals(6000L, b.expenseCats.first { it.id == food.id }.cents)
        assertEquals(500L, b.incomeCents)
    }

    // ---------------- CategoryTree 自身 ----------------

    @Test
    fun `树规则：名字、上卷、未细分判定`() {
        assertEquals("餐饮", CategoryTree.name(catById, phFood.id))
        assertEquals("未分类", CategoryTree.name(catById, 0L))
        assertEquals(food.id, CategoryTree.topId(catById, lunch.id))
        assertEquals(food.id, CategoryTree.topId(catById, food.id))
        assertEquals(food.id, CategoryTree.subId(catById, phFood.id))
        assertEquals(food.id, CategoryTree.subId(catById, food.id))
        assertEquals(lunch.id, CategoryTree.subId(catById, lunch.id))
        assertTrue(CategoryTree.isUnrefined(catById, food.id))
        assertTrue(CategoryTree.isUnrefined(catById, phFood.id))
        assertFalse(CategoryTree.isUnrefined(catById, lunch.id))
    }

    // ---------------- v2.86.1：两种专属下钻 ----------------

    @Test
    fun `未细分下钻等于排行那一行，不等于整棵树`() {
        val bundle = bundle()
        val row = bundle.expenseSubCats.first { it.id == food.id && it.unrefined }
        val spec = TxnListSpecs.category(
            kind = 1, anchor = day, categoryId = food.id, name = food.name,
            amountText = "", filter = 1, unrefined = true
        )
        val sum = buildScopeSummary(list, spec, catById, emptyMap(), excluded, StatsCaliber(), 1)

        assertEquals("只该包含一级直挂(30.00) + 占位无(10.00)", 4000L, sum.expenseCents)
        assertEquals(row.cents, sum.expenseCents)
        assertEquals(row.count, sum.count)
        assertFalse("「午饭」是真二级，不属于未细分", sum.rows.any { it.id == b.id })
        // 「未细分」本身就是一个桶，不再列二级小计
        assertTrue(sum.subRows.isEmpty())
    }

    @Test
    fun `未分类下钻只包含没有分类或分类已删的账单`() {
        val orphan = txn(7, 9_999L, 900)      // 分类 9999 不存在
        val noCat = txn(8, 0L, 700)           // 完全没选分类
        val local = list + orphan + noCat
        val b = buildStatsBundle(
            list = local.filter { Repository.inStatsAccountScope(it, excluded) },
            cats = cats, accs = emptyList(), period = period, flow = 0, catMode = 0, nowMs = nowMs
        )
        val row = b.expenseCats.first { it.id == 0L }
        val spec = TxnListSpecs.uncategorized(
            kind = 1, anchor = day, amountText = "", filter = 1
        )
        val sum = buildScopeSummary(local, spec, catById, emptyMap(), excluded, StatsCaliber(), 1)

        assertEquals(1600L, sum.expenseCents)
        assertEquals(row.cents, sum.expenseCents)
        assertEquals(row.count, sum.count)
        // 正常分类的账一笔都不该混进来
        assertFalse(sum.rows.any { it.categoryId in setOf(food.id, lunch.id, phFood.id) })
    }

    @Test
    fun `其他切片不可下钻，未分类切片可下钻`() {
        // 9 个一级分类各一笔 → 环形图截成 Top7 + 其他（DONUT_MAX_SLICES = 8）
        val many = (1..9).map { i ->
            Category(id = 100L + i, ledgerId = 1, name = "类$i", type = CategoryType.EXPENSE)
        }
        val manyCats = many + listOf(food, traffic)
        val manyTxns = many.mapIndexed { i, c ->
            txn(100L + i, c.id, 1000L * (i + 1))
        } + txn(200, 0L, 99_000L)   // 一笔未分类（金额最大，保证留在 Top7 里）
        val b = buildStatsBundle(
            list = manyTxns, cats = manyCats, accs = emptyList(),
            period = period, flow = 0, catMode = 0, nowMs = nowMs
        )
        val other = b.slices.first { it.label.startsWith("其他") }
        assertFalse("「其他」是多类合并，不能下钻", other.drillable)
        assertTrue("id 用 -1 表示，永不命中真实分类", other.id < 0L)
        val uncat = b.slices.first { it.label == "未分类" }
        assertTrue("未分类要能下钻", uncat.drillable)
        assertEquals(0L, uncat.id)
    }
}
