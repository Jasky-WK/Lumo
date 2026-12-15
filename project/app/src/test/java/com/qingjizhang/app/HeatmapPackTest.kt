package com.qingjizhang.app

import com.qingjizhang.app.data.HeatCell
import com.qingjizhang.app.data.HeatMetric
import com.qingjizhang.app.data.HeatmapData
import com.qingjizhang.app.data.HeatmapModel
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.ui.components.packBubbles
import com.qingjizhang.app.util.DateFmt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.hypot

/**
 * v2.24：一年热力图 + 气泡打包。
 *
 * 这两个都是「看起来只是画图」的东西，实际上一半的价值在算法：
 * - 热力图用 **P95** 而不是最大值做颜色分母，否则一笔房租压白整年；
 * - 气泡是**确定性圆打包**，同一份数据必须永远长一个样，且绝不能重叠。
 */
class HeatmapPackTest {

    private val today = LocalDate.of(2026, 11, 14) // 周六

    private fun txn(
        id: Long,
        date: LocalDate,
        amount: Long,
        type: TxnType = TxnType.EXPENSE,
        exclude: Boolean = false,
        deleted: Long = 0L
    ) = Txn(
        id = id,
        ledgerId = 1L,
        accountId = 1L,
        type = type,
        amountCents = amount,
        dateMillis = DateFmt.toMillis(date),
        excludeFromStats = exclude,
        deletedAt = deleted
    )

    // ---------------- 网格 ----------------

    @Test
    fun `网格从周一开始按行优先铺满`() {
        val m = HeatmapData.build(emptyList(), today)
        assertEquals(DayOfWeek.MONDAY, m.start!!.dayOfWeek)
        assertEquals(today, m.end)
        // 首行第 0 格一定是周一，第 6 格是周日
        assertEquals(DayOfWeek.MONDAY, m.cells[0].date.dayOfWeek)
        assertEquals(0, m.cells[0].day)
        assertEquals(6, m.cells[6].day)
        assertEquals(1, m.cells[7].week)
        // 365~371 天（看 today 落在周几）
        assertTrue("天数应在 365..371，实际 ${m.cells.size}", m.cells.size in 365..371)
        assertEquals(m.cells.size, m.cells.size)
        assertEquals((m.cells.size - 1) / 7 + 1, m.weeks)
    }

    @Test
    fun `未来账单不进网格`() {
        val future = today.plusDays(3)
        val m = HeatmapData.build(listOf(txn(1, future, 5000)), today)
        assertEquals(0L, m.totalAmountCents)
        assertEquals(0, m.totalCount)
        assertTrue(m.isEmpty)
    }

    @Test
    fun `不计收支与回收站的账单都不算`() {
        val d = today.minusDays(10)
        val m = HeatmapData.build(
            listOf(
                txn(1, d, 1000, exclude = true),
                txn(2, d, 2000, deleted = 123L)
            ),
            today
        )
        assertEquals(0L, m.totalAmountCents)
        assertEquals(0, m.totalCount)
    }

    @Test
    fun `收入只计笔数不计金额`() {
        val d = today.minusDays(3)
        val m = HeatmapData.build(
            listOf(
                txn(1, d, 3000, type = TxnType.INCOME),
                txn(2, d, 1000, type = TxnType.EXPENSE)
            ),
            today
        )
        assertEquals("金额只累加支出", 1000L, m.totalAmountCents)
        assertEquals("笔数把收入也算上", 2, m.totalCount)
    }

    @Test
    fun `活跃天数包含只有收入的日子 不计收支与转账不混入`() {
        val incomeDay = today.minusDays(2)
        val expenseDay = today.minusDays(4)
        val excludedDay = today.minusDays(6)
        val m = HeatmapData.build(
            listOf(
                txn(1, incomeDay, 3000, type = TxnType.INCOME),
                txn(2, expenseDay, 1000, type = TxnType.EXPENSE),
                txn(3, excludedDay, 5000, exclude = true),
                txn(4, excludedDay, 7000, type = TxnType.TRANSFER)
            ),
            today
        )
        assertEquals(2, m.activeDays)
        assertEquals(2, m.totalCount)
        assertEquals(1000L, m.totalAmountCents)
        assertEquals(0, m.cells.first { it.date == excludedDay }.count)
    }

    // ---------------- P95 ----------------

    @Test
    fun `P95 取最近秩不插值`() {
        val sorted = listOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0, 8.0, 9.0, 10.0)
        // floor((10-1)*0.95) = 8 → 第 9 个
        assertEquals(9.0, HeatmapData.percentile95(sorted), 0.0001)
        assertEquals(0.0, HeatmapData.percentile95(emptyList()), 0.0001)
    }

    @Test
    fun `一笔巨额不会把日常压成最浅档`() {
        // 20 天各 100 元 + 1 天 10 万（房租），P95 仍然落在「100 元」这一档
        val txns = (1..20).map { txn(it.toLong(), today.minusDays(it.toLong()), 10000) } +
            txn(99, today.minusDays(2), 10_000_000)
        val m = HeatmapData.build(txns, today)
        assertEquals("P95 应是日常水平 100 元", 10000L, m.busyAmountCents)
        val normal = m.cells.first { it.date == today.minusDays(5) }
        assertEquals("日常的那一天该落在最深档", 4, m.levelOf(normal, HeatMetric.AMOUNT))
    }

    @Test
    fun `分档边界按四等分`() {
        val model = HeatmapModel(busyAmountCents = 1000L, busyCount = 10)
        fun cell(amount: Long, count: Int = 0) = HeatCell(today, 0, 0, amount, count)

        assertEquals(0, model.levelOf(cell(0), HeatMetric.AMOUNT))
        assertEquals(1, model.levelOf(cell(240), HeatMetric.AMOUNT)) // ratio .24
        assertEquals(2, model.levelOf(cell(250), HeatMetric.AMOUNT)) // ratio .25
        assertEquals(3, model.levelOf(cell(500), HeatMetric.AMOUNT)) // ratio .50
        assertEquals(4, model.levelOf(cell(750), HeatMetric.AMOUNT)) // ratio .75
        assertEquals(4, model.levelOf(cell(99999), HeatMetric.AMOUNT)) // 超过 P95 全算最深
        // 阈值为 0 但有值 → 直接最深
        assertEquals(4, HeatmapModel(busyAmountCents = 0L).levelOf(cell(1), HeatMetric.AMOUNT))
        // 笔数档走同一套
        assertEquals(2, model.levelOf(cell(0, 3), HeatMetric.COUNT)) // 3/10 = .3
    }

    @Test
    fun `月份标记过近时丢掉第一个`() {
        // 42 天 = 6 周，跨 1 月 / 2 月 / 3 月：1 月只占 1 周、2 月占 4 周、3 月占 1 周
        val start = LocalDate.of(2026, 1, 26) // 周一
        val cells = (0 until 42).map { i ->
            HeatCell(start.plusDays(i.toLong()), i / 7, i % 7, 0L, 0)
        }
        val marks = HeatmapData.monthMarks(cells, 6)
        // 「1月」和「2月」只隔 1 周，会把「1月」挤掉；「3月」离「2月」够远，保留
        assertTrue("开头那个挨太近的月份标记应被丢弃", marks.none { it.label == "1月" })
        assertEquals(listOf("2月", "3月"), marks.map { it.label })
    }

    // ---------------- 气泡打包 ----------------

    private val weights = listOf(0.33f, 0.21f, 0.14f, 0.11f, 0.08f, 0.06f, 0.04f, 0.03f)

    @Test
    fun `气泡互不重叠且都在画布内`() {
        val w = 1000f
        val h = 700f
        val out = packBubbles(weights, w, h, minRadius = 40f, maxRadius = 240f)
        assertEquals(weights.size, out.size)

        out.forEach { b ->
            assertTrue("左越界 r=${b.r} cx=${b.cx}", b.cx - b.r >= -0.5f)
            assertTrue("右越界 r=${b.r} cx=${b.cx}", b.cx + b.r <= w + 0.5f)
            assertTrue("上越界 r=${b.r} cy=${b.cy}", b.cy - b.r >= -0.5f)
            assertTrue("下越界 r=${b.r} cy=${b.cy}", b.cy + b.r <= h + 0.5f)
        }
        for (i in out.indices) {
            for (j in i + 1 until out.size) {
                val a = out[i]
                val b = out[j]
                val d = hypot(a.cx - b.cx, a.cy - b.cy)
                assertTrue(
                    "第 $i 与第 $j 个圆重叠：d=$d 应为 >= ${a.r + b.r}",
                    d >= a.r + b.r - 0.5f
                )
            }
        }
    }

    @Test
    fun `同一份数据打包结果完全一致`() {
        val a = packBubbles(weights, 900f, 600f, 30f, 200f)
        val b = packBubbles(weights, 900f, 600f, 30f, 200f)
        assertEquals(a, b)
    }

    @Test
    fun `占比大的圆半径也更大`() {
        val out = packBubbles(weights, 900f, 600f, 20f, 220f)
        assertTrue("最大分类的圆应明显大于最小分类", out[0].r > out.last().r)
    }

    @Test
    fun `极端窄画布也不崩且不返回空`() {
        val out = packBubbles(weights, 60f, 400f, minRadius = 10f, maxRadius = 30f)
        assertFalse(out.isEmpty())
        assertEquals(weights.size, out.size)
        out.forEach { assertTrue(it.cx - it.r >= -1f) }
    }

    @Test
    fun `单个分类也能放下`() {
        val out = packBubbles(listOf(1f), 600f, 400f, 20f, 160f)
        assertEquals(1, out.size)
        assertTrue(out[0].r > 20f)
    }
}
