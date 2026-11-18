package com.qingjizhang.app

import com.qingjizhang.app.data.CsvManager
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.data.TransferKind
import com.qingjizhang.app.util.DateFmt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * v2.24：CSV 导出 → 导入 的往返测试。
 *
 * 背景：导出列原来只有 8 列（日期/时间/类型/大类/二级分类/账户/金额/备注），
 * 后来加的「不计收支 / 不计预算 / 标签 / 退款 / 手续费 / 优惠 / 对方 / 互转类型」
 * 既导不出去也导不进来——导出再导入等于把这几个字段静默丢掉。
 *
 * 两条硬约束：
 * 1. **前 8 列顺序不许动**，老导出文件必须照旧能导入；
 * 2. 新列留空 = 默认值，不因为「新列没填」把整行判成坏行。
 */
class CsvRoundTripTest {

    private fun ms(day: Int): Long = DateFmt.toMillis(LocalDate.of(2026, 3, day))

    private fun txn(
        id: Long,
        type: TxnType = TxnType.EXPENSE,
        amount: Long = 10000L,
        note: String = "耳机"
    ) = Txn(
        id = id,
        ledgerId = 1L,
        accountId = 1L,
        type = type,
        amountCents = amount,
        note = note,
        dateMillis = ms(10),
        counterparty = "京东",
        refundCents = 2000L,
        feeCents = 300L,
        discountCents = 500L,
        excludeFromStats = true,
        excludeFromBudget = true,
        transferKind = TransferKind.REPAY,
        // v2.37.0：商家（第 17 列）
        merchant = "京东自营"
    )

    private fun csvOf(vararg txns: Txn, tags: Map<Long, List<String>> = emptyMap()): String =
        CsvManager.buildCsv(
            txns = txns.toList(),
            accountName = { "信用卡" },
            categoryName = { "数码" },
            parentName = { "购物消费" },
            tagNames = { tags[it].orEmpty() }
        )

    @Test
    fun `表头前八列顺序保持不变`() {
        val legacy = listOf("日期", "时间", "类型", "大类", "二级分类", "账户", "金额", "备注")
        assertEquals("老列顺序必须原样保留，否则老文件全部错位", legacy, CsvManager.HEADER.take(8))
        assertEquals(19, CsvManager.HEADER.size)
        // 新列只能往末尾追加：v2.37.0 的商家、v2.43.0 的到账金额、v2.71.0 的报销状态
        assertEquals("商家", CsvManager.HEADER[16])
        assertEquals("到账金额", CsvManager.HEADER[17])
        assertEquals("报销状态", CsvManager.HEADER.last())
    }

    @Test
    fun `导出会把新增字段写进对应列`() {
        val lines = csvOf(txn(1), tags = mapOf(1L to listOf("数码", "报销")))
            .lineSequence().filter { it.isNotBlank() }.toList()
        val cells = CsvManager.parseCsv(lines[1]).first()
        assertEquals(19, cells.size)
        assertEquals("京东", cells[8])
        assertEquals("3.00", cells[9])
        assertEquals("5.00", cells[10])
        assertEquals("20.00", cells[11])
        assertEquals("数码,报销", cells[13])
        assertEquals("是", cells[14])
        assertEquals("是", cells[15])
        assertEquals("京东自营", cells[16])
        // v2.43.0：非互转的到账金额列恒为空
        assertEquals("", cells[17])
    }

    @Test
    fun `零值附加金额导出成空串而不是零`() {
        val plain = txn(2).copy(
            refundCents = 0L, feeCents = 0L, discountCents = 0L,
            excludeFromStats = false, excludeFromBudget = false
        )
        val cells = CsvManager.parseCsv(csvOf(plain).lineSequence().filter { it.isNotBlank() }.toList()[1])
            .first()
        assertEquals("", cells[9])
        assertEquals("", cells[10])
        assertEquals("", cells[11])
        assertEquals("", cells[14])
        assertEquals("", cells[15])
    }

    @Test
    fun `互转类型只在互转时导出`() {
        val expense = CsvManager.parseCsv(
            csvOf(txn(3)).lineSequence().filter { it.isNotBlank() }.toList()[1]
        ).first()
        assertEquals("非互转不该带互转类型", "", expense[12])

        val transfer = CsvManager.parseCsv(
            csvOf(txn(4, type = TxnType.TRANSFER)).lineSequence().filter { it.isNotBlank() }.toList()[1]
        ).first()
        assertEquals(TransferKind.REPAY, transfer[12])
    }

    @Test
    fun `报销状态导出三种写法与导入只认待报销`() {
        // 没标记、没报过 → 空串（老文件也是空，语义一致）
        assertEquals("", CsvManager.reimburseText(txn(1)))
        // 打过标记
        assertEquals("待报销", CsvManager.reimburseText(txn(1).copy(reimburseMarked = true)))
        // 只报过一部分、没打标记
        assertEquals("已报 30.00", CsvManager.reimburseText(txn(1).copy(reimbursedCents = 3000L)))
        // 报了一半又打回标记（剩下的接着攒）
        assertEquals(
            "待报销（已报 30.00）",
            CsvManager.reimburseText(txn(1).copy(reimburseMarked = true, reimbursedCents = 3000L))
        )

        // 导出再导入：只有「待报销」能被认回来，已报金额不跟着落库
        val lines = csvOf(txn(1).copy(reimburseMarked = true))
            .lineSequence().filter { it.isNotBlank() }.toList()
        val cells = CsvManager.parseCsv(lines[1]).first()
        assertEquals("待报销", cells.last())
        // 老文件没有这一列 → 映射到 -1 → 空串 → 不标记
        val legacy = CsvManager.autoMap(
            listOf("日期", "时间", "类型", "大类", "二级分类", "账户", "金额", "备注"),
            hasHeader = true
        )
        assertEquals("", CsvManager.cell(listOf("2026-03-10", "", "", "", "", "", "", ""), legacy, CsvManager.Field.REIMBURSE))
        assertTrue(CsvManager.autoMap(CsvManager.HEADER, hasHeader = true)[CsvManager.Field.REIMBURSE]!! >= 0)
    }

    @Test
    fun `互转到账金额只在有差额时导出`() {
        // 等额互转：到账金额留空（存的是 0，表示与转出同额）
        val same = CsvManager.parseCsv(
            csvOf(txn(6, type = TxnType.TRANSFER)).lineSequence().filter { it.isNotBlank() }.toList()[1]
        ).first()
        assertEquals("", same[17])

        // 跨行手续费：转出 10.00、到账 9.80
        val gap = CsvManager.parseCsv(
            csvOf(txn(7, type = TxnType.TRANSFER).copy(amountCents = 1_000L, toAmountCents = 980L))
                .lineSequence().filter { it.isNotBlank() }.toList()[1]
        ).first()
        assertEquals("9.80", gap[17])
    }

    @Test
    fun `导出内容能原样映射回来`() {
        val text = csvOf(txn(5), tags = mapOf(5L to listOf("数码")))
        val all = CsvManager.parseCsv(text)
        val headers = all.first()
        val hasHeader = CsvManager.looksLikeHeader(headers)
        assertTrue("带新列的表头也要被认出来", hasHeader)
        val mapping = CsvManager.autoMap(headers, hasHeader)
        assertEquals(8, mapping[CsvManager.Field.COUNTERPARTY])
        assertEquals(13, mapping[CsvManager.Field.TAGS])
        assertEquals(15, mapping[CsvManager.Field.EXCLUDE_BUDGET])
        // v2.37.0：商家在第 17 列（索引 16），老文件没有这一列就是 -1
        assertEquals(16, mapping[CsvManager.Field.MERCHANT])
        // v2.43.0：到账金额追加在第 18 列（索引 17）
        assertEquals(17, mapping[CsvManager.Field.TO_AMOUNT])

        val preview = CsvManager.previewRows(all.drop(1), mapping, hasHeader)
        assertEquals(1, preview.size)
        assertNull(preview[0].error)
        assertTrue(preview[0].extraText.contains("京东"))
        assertTrue(preview[0].extraText.contains("#数码"))
        assertTrue(preview[0].extraText.contains("不计收支"))
        assertTrue(preview[0].extraText.contains("不计预算"))
    }

    @Test
    fun `老八列文件导入不受影响`() {
        val legacyText = "日期,时间,类型,大类,二级分类,账户,金额,备注\r\n" +
            "2026-03-10,12:30,支出,餐饮美食,午餐,支付宝,38.00,楼下\r\n"
        val all = CsvManager.parseCsv(legacyText)
        val headers = all.first()
        assertTrue(CsvManager.looksLikeHeader(headers))
        val mapping = CsvManager.autoMap(headers, true)
        // 新字段一个都映射不到，全部是 -1，导入逻辑按「空」处理
        assertEquals(-1, mapping[CsvManager.Field.COUNTERPARTY])
        assertEquals(-1, mapping[CsvManager.Field.TAGS])
        assertEquals(-1, mapping[CsvManager.Field.EXCLUDE_STATS])
        assertEquals(-1, mapping[CsvManager.Field.MERCHANT])

        val preview = CsvManager.previewRows(all.drop(1), mapping, true)
        assertEquals(1, preview.size)
        assertNull("老文件不该因为缺新列被判成坏行", preview[0].error)
        assertEquals("", preview[0].extraText)
    }

    @Test
    fun `没有表头的老八列文件按列序对应且不越界`() {
        val rows = listOf(listOf("2026-03-10", "12:30", "支出", "餐饮", "午餐", "支付宝", "38.00", "楼下"))
        val mapping = CsvManager.autoMap(rows.first().indices.map { "第 ${it + 1} 列" }, false)
        assertEquals(7, mapping[CsvManager.Field.NOTE])
        // 第 9 列起不存在，必须回落到 -1 而不是异常
        assertEquals(-1, mapping[CsvManager.Field.COUNTERPARTY])
        assertEquals(-1, mapping[CsvManager.Field.EXCLUDE_BUDGET])
        val preview = CsvManager.previewRows(rows, mapping, false)
        assertNull(preview[0].error)
    }

    @Test
    fun `退款加优惠超过金额会提示`() {
        val headers = CsvManager.HEADER
        val mapping = CsvManager.autoMap(headers, true)
        val row = listOf(
            "2026-03-10", "12:30", "支出", "餐饮", "午餐", "支付宝", "100.00", "楼下",
            "", "", "60.00", "60.00", "", "", "", ""
        )
        val preview = CsvManager.previewRows(listOf(row), mapping, true)
        assertFalse(preview[0].ok)
        assertTrue(preview[0].error!!.contains("退款"))
    }

    @Test
    fun `附加金额留空算零填错报错负号当零`() {
        assertEquals(0L, CsvManager.parseExtraCents(""))
        assertEquals(0L, CsvManager.parseExtraCents("   "))
        assertEquals(1200L, CsvManager.parseExtraCents("12"))
        assertEquals(1200L, CsvManager.parseExtraCents("¥12.00"))
        assertEquals("负号表示填错，不该当成扣款", 0L, CsvManager.parseExtraCents("-5"))
        assertNull(CsvManager.parseExtraCents("abc"))
    }

    @Test
    fun `开关列认得常见写法`() {
        listOf("是", "1", "true", "TRUE", "y", "对", "√").forEach {
            assertTrue("「$it」应判为真", CsvManager.parseFlag(it))
        }
        listOf("", "  ", "否", "0", "false", "n", "no").forEach {
            assertFalse("「$it」应判为假", CsvManager.parseFlag(it))
        }
    }

    @Test
    fun `模板表头与导出一致且每行列数对齐`() {
        val lines = CsvManager.buildTemplate().lineSequence().filter { it.isNotBlank() }.toList()
        val header = CsvManager.parseCsv(lines.first()).first()
        assertEquals(CsvManager.HEADER, header)
        lines.drop(1).forEach { line ->
            assertEquals("模板示例行必须与表头同列数：$line", header.size, CsvManager.parseCsv(line).first().size)
        }
    }
}
