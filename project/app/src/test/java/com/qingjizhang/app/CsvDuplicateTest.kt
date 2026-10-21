package com.qingjizhang.app

import com.qingjizhang.app.data.CsvManager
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
 * v2.10.0：CSV 导入的「疑似重复」判定测试。
 *
 * 规则：日期 + 金额 + 备注 三者都相同才算疑似重复（不带账户 / 分类，因为 CSV 里的叫法
 * 可能和账本里不一致，带上反而漏判）。重复行默认跳过，用户点一下仍然可以导。
 */
class CsvDuplicateTest {

    private fun ms(d: Int): Long = DateFmt.toMillis(LocalDate.of(2026, 1, d))

    private fun txn(id: Long, day: Int, amount: Long, note: String) = Txn(
        id = id,
        ledgerId = 1L,
        accountId = 1L,
        type = TxnType.EXPENSE,
        amountCents = amount,
        note = note,
        dateMillis = ms(day)
    )

    private val existing = CsvManager.existingKeysOf(
        listOf(
            txn(1, 15, 8800, "早餐"),
            txn(2, 16, 2500, "地铁")
        )
    )

    private val mapping = mapOf(
        CsvManager.Field.DATE to 0,
        CsvManager.Field.TYPE to 1,
        CsvManager.Field.CATEGORY to 2,
        CsvManager.Field.SUB to 3,
        CsvManager.Field.ACCOUNT to 4,
        CsvManager.Field.AMOUNT to 5,
        CsvManager.Field.NOTE to 6
    )

    private fun row(date: String, amount: String, note: String) =
        listOf(date, "支出", "餐饮", "早餐", "现金", amount, note)

    @Test
    fun `同日期同金额同备注生成同一个指纹`() {
        val k1 = CsvManager.duplicateKeyOf("2026-01-15", "88.00", "早餐")
        val k2 = CsvManager.duplicateKeyOf("2026-01-15", "88", " 早餐 ")
        assertEquals(k1, k2)
        assertTrue(k1!! in existing)
    }

    @Test
    fun `日期或金额或备注任一不同就不算重复`() {
        assertFalse(CsvManager.duplicateKeyOf("2026-01-16", "88.00", "早餐")!! in existing)
        assertFalse(CsvManager.duplicateKeyOf("2026-01-15", "89.00", "早餐")!! in existing)
        assertFalse(CsvManager.duplicateKeyOf("2026-01-15", "88.00", "晚饭")!! in existing)
    }

    @Test
    fun `读不出来的日期或金额返回 null`() {
        assertNull(CsvManager.duplicateKeyOf("看不懂", "88.00", "早餐"))
        assertNull(CsvManager.duplicateKeyOf("2026-01-15", "abc", "早餐"))
    }

    @Test
    fun `预览会把重复行标出来并默认排除`() {
        val preview = CsvManager.previewRows(
            listOf(
                row("2026-01-15", "88.00", "早餐"),   // 与已有账单完全一致
                row("2026-01-17", "88.00", "早餐"),   // 只差日期
                row("2026-01-15", "12.00", "午饭")    // 全新
            ),
            mapping,
            hasHeader = false,
            existingKeys = existing
        )
        assertTrue(preview[0].duplicate)
        assertFalse(preview[0].clean)
        assertFalse(preview[1].duplicate)
        assertTrue(preview[1].clean)
        assertFalse(preview[2].duplicate)
        assertTrue(preview[2].clean)
    }

    @Test
    fun `解析失败的行不算重复避免叠加两种提示`() {
        val preview = CsvManager.previewRows(
            listOf(listOf("2026-01-15", "支出", "餐饮", "早餐", "现金", "不是数字", "早餐")),
            mapping,
            hasHeader = false,
            existingKeys = existing
        )
        assertFalse(preview[0].ok)
        assertFalse(preview[0].duplicate)
    }

    @Test
    fun `没有已有账单时不会误判`() {
        val preview = CsvManager.previewRows(
            listOf(row("2026-01-15", "88.00", "早餐")),
            mapping,
            hasHeader = false,
            existingKeys = emptySet()
        )
        assertFalse(preview[0].duplicate)
        assertTrue(preview[0].clean)
    }
}
