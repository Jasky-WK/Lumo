package com.qingjizhang.app.data

import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.XlsxWriter

/**
 * Excel（.xlsx）账单导出（N58）。
 *
 * 列与 CSV 导出完全一致（日期 / 时间 / 类型 / 大类 / 二级分类 / 账户 / 金额 / 备注），
 * 金额按「元」写数字单元格（Excel 里可以直接求和），表头加粗蓝底白字、首行冻结、
 * 列宽按内容估算（中文按 2 个字符宽）。零第三方依赖，见 [XlsxWriter]。
 */
object XlsxExporter {

    /** xlsx 的 MIME（写 MediaStore 用） */
    const val MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    fun build(
        txns: List<Txn>,
        accountName: (Long) -> String,
        categoryName: (Long) -> String,
        parentName: (Long) -> String,
        /** 某笔账单的标签名（v2.24 起导出到「标签」列）；不传就是空 */
        tagNames: (Long) -> List<String> = { emptyList() }
    ): ByteArray {
        val headers = CsvManager.HEADER
        val rows = txns.sortedBy { it.dateMillis }.map { t ->
            val typeText = when (t.type) {
                TxnType.EXPENSE -> "支出"
                TxnType.INCOME -> "收入"
                TxnType.TRANSFER -> "互转"
                TxnType.LEND_BORROW -> if (t.direction == Direction.BORROW) "借入" else "借出"
            }
            val cat = if (t.type == TxnType.TRANSFER) "账户互转"
            else if (t.type == TxnType.LEND_BORROW) "借贷"
            else parentName(t.categoryId)
            val sub = if (t.type == TxnType.EXPENSE || t.type == TxnType.INCOME) categoryName(t.categoryId) else ""
            val acc = when (t.type) {
                TxnType.TRANSFER ->
                    accountName(t.accountId) + " → " + accountName(t.transferToAccountId)
                TxnType.LEND_BORROW -> {
                    val (from, to) = Repository.lendEndpoints(t)
                    accountName(from) + " → " + accountName(to)
                }
                else -> accountName(t.accountId)
            }
            listOf(
                XlsxWriter.Cell.Text(DateFmt.isoDate(t.dateMillis)),
                XlsxWriter.Cell.Text(DateFmt.time(t.dateMillis)),
                XlsxWriter.Cell.Text(typeText),
                XlsxWriter.Cell.Text(cat),
                XlsxWriter.Cell.Text(sub),
                XlsxWriter.Cell.Text(acc),
                XlsxWriter.Cell.Num(t.amountCents / 100.0),
                XlsxWriter.Cell.Text(t.note),
                XlsxWriter.Cell.Text(t.counterparty),
                // 附加金额同样写成数字单元格（0 也写 0，Excel 里求和不会漏），
                // 与 CSV 的「空串」不同——xlsx 是拿来算账的，列必须齐
                XlsxWriter.Cell.Num(t.feeCents / 100.0),
                XlsxWriter.Cell.Num(t.discountCents / 100.0),
                XlsxWriter.Cell.Num(t.refundCents / 100.0),
                XlsxWriter.Cell.Text(if (t.type == TxnType.TRANSFER) t.transferKind else ""),
                XlsxWriter.Cell.Text(tagNames(t.id).joinToString(",")),
                XlsxWriter.Cell.Text(if (t.excludeFromStats) "是" else ""),
                XlsxWriter.Cell.Text(if (t.excludeFromBudget) "是" else ""),
                // v2.37.0：商家（与 CsvManager.HEADER 最后一列对齐）
                XlsxWriter.Cell.Text(t.merchant),
                // v2.43.0：互转到账金额（与 CSV 不同，这里 0 也写 0，保持列齐、求和不漏）
                XlsxWriter.Cell.Num(t.toAmountCents / 100.0),
                // v2.71.0：报销状态（与 CSV 同一套文案：待报销 / 已报 ¥x / 空）
                XlsxWriter.Cell.Text(CsvManager.reimburseText(t))
            )
        }
        // 列宽：内容最大宽度 + 2（中文按 2 个字符宽），夹在 8~40 之间
        val columns = headers.mapIndexed { i, header ->
            var width = displayWidth(header)
            rows.forEach { row ->
                val text = (row[i] as? XlsxWriter.Cell.Text)?.value ?: ""
                width = maxOf(width, displayWidth(text))
            }
            XlsxWriter.Column(header, (width + 2).toFloat().coerceIn(8f, 40f))
        }
        return XlsxWriter.write(XlsxWriter.Sheet("账单", columns, rows))
    }

    /** 显示宽度：中文 / 全角按 2，其余按 1 */
    private fun displayWidth(s: String): Int {
        var w = 0
        s.forEach { w += if (it.code > 0x2E80) 2 else 1 }
        return w.coerceAtLeast(4)
    }
}
