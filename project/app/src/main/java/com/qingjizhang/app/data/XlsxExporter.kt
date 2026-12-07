package com.qingjizhang.app.data

import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.XlsxWriter

/**
 * Excel（.xlsx）账单导出（N58）。
 *
 * ### v2.86.0：与 CSV 的列**不再要求一一对应**
 *
 * CSV 是「导出 → 改 → 导回来」的回环，列序必须锁死（`CsvManager.HEADER`，19 列）；
 * xlsx 是**给人对账用的**，用户会直接在上面拖筛选、写 SUM。以前两者共用一套表头，
 * 于是 Excel 里能求和的那一列是「账单原始金额」——
 * 有退款 / 优惠 / 手续费的账，和 App 的统计永远差那几笔（用户以为 App 算错了）。
 *
 * 现在 xlsx 自带表头，并且多一列 **实计金额**（= 金额 − 退款 − 优惠 + 手续费，
 * 与 `Repository.effectiveCents` 同一口径）。对账方法：
 * ```
 * 实计金额列求和 + 筛「不计收支」为空 + 筛日期区间 = App 里那个数字
 * ```
 * 「二级分类」列对**没细分**的账单写「未细分」（占位「无」与一级直挂都算），
 * 免得用户在 Excel 里看到一个叫「无」的分类。
 */
object XlsxExporter {

    /** xlsx 的 MIME（写 MediaStore 用） */
    const val MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    /** Excel 专用表头。顺序定下就别动：用户存过筛选和公式。 */
    val HEADER = listOf(
        "日期", "时间", "类型", "大类", "二级分类", "账户",
        "账单金额", "实计金额", "备注", "对方",
        "手续费", "优惠", "退款", "互转类型", "标签", "不计收支", "不计预算",
        "商家", "到账金额", "报销状态",
        // v2.86.1：App 的统计还排除了「不计入净资产」账户的流水。不标出来，
        // 用户对着「实计金额」求和永远比 App 大一点点，却找不到是哪几笔。
        "不计净资产"
    )

    fun build(
        txns: List<Txn>,
        accountName: (Long) -> String,
        categoryName: (Long) -> String,
        parentName: (Long) -> String,
        /** 某笔账单的标签名（v2.24 起导出到「标签」列）；不传就是空 */
        tagNames: (Long) -> List<String> = { emptyList() },
        /**
         * 二级分类列怎么写。默认退回 [categoryName]；
         * 调用方应传「没细分 → 未细分」的那一版（见 [CategoryTree.isUnrefined]）。
         */
        subLabel: (Long) -> String = categoryName,
        /**
         * v2.86.1：**实计金额的算法必须跟 App 当前口径一致**。
         *
         * 以前写死 `Repository.effectiveCents`（退款冲减支出）。用户在设置里切到
         * 「退款计入收入」之后，App 的支出 = 金额 − 优惠 + 手续费、退款另算收入，
         * 而 Excel 那一列还是减了退款 —— 同一批账单两个数，用户以为 App 算错了。
         * 调用方传 `StatsCaliber(refundAsIncome).cents`，两者才真正同源。
         */
        effectiveCents: (Txn) -> Long = { Repository.effectiveCents(it) },
        /** 不计入净资产的账户 id（v2.86.1）：命中就写进「不计净资产」列，方便对账筛选 */
        excludedAccountIds: Set<Long> = emptySet()
    ): ByteArray {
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
            val sub = if (t.type == TxnType.EXPENSE || t.type == TxnType.INCOME) subLabel(t.categoryId) else ""
            val acc = when (t.type) {
                TxnType.TRANSFER ->
                    accountName(t.accountId) + " → " + accountName(t.transferToAccountId)
                TxnType.LEND_BORROW -> {
                    val (from, to) = Repository.lendEndpoints(t)
                    accountName(from) + " → " + accountName(to)
                }
                else -> accountName(t.accountId)
            }
            val isFlow = t.type == TxnType.EXPENSE || t.type == TxnType.INCOME
            listOf(
                XlsxWriter.Cell.Text(DateFmt.isoDate(t.dateMillis)),
                XlsxWriter.Cell.Text(DateFmt.time(t.dateMillis)),
                XlsxWriter.Cell.Text(typeText),
                XlsxWriter.Cell.Text(cat),
                XlsxWriter.Cell.Text(sub),
                XlsxWriter.Cell.Text(acc),
                XlsxWriter.Cell.Num(t.amountCents / 100.0),
                // 实计金额：与 App 的统计同一口径。互转 / 借贷不计收支，这一格留空，
                // 免得用户一列求和把转账也算进去。
                if (isFlow) XlsxWriter.Cell.Num(effectiveCents(t) / 100.0)
                else XlsxWriter.Cell.Text(""),
                XlsxWriter.Cell.Text(t.note),
                XlsxWriter.Cell.Text(t.counterparty),
                XlsxWriter.Cell.Num(t.feeCents / 100.0),
                XlsxWriter.Cell.Num(t.discountCents / 100.0),
                XlsxWriter.Cell.Num(t.refundCents / 100.0),
                XlsxWriter.Cell.Text(if (t.type == TxnType.TRANSFER) t.transferKind else ""),
                XlsxWriter.Cell.Text(tagNames(t.id).joinToString(",")),
                XlsxWriter.Cell.Text(if (t.excludeFromStats) "是" else ""),
                XlsxWriter.Cell.Text(if (t.excludeFromBudget) "是" else ""),
                XlsxWriter.Cell.Text(t.merchant),
                XlsxWriter.Cell.Num(t.toAmountCents / 100.0),
                // v2.71.0：报销状态（与 CSV 同一套文案：待报销 / 已报 ¥x / 空）
                XlsxWriter.Cell.Text(CsvManager.reimburseText(t)),
                // v2.86.1：这笔是否落在「不计入净资产」的口径外（App 统计不含它）
                XlsxWriter.Cell.Text(
                    if (Repository.inStatsAccountScope(t, excludedAccountIds)) "" else "是"
                )
            )
        }
        // 列宽：内容最大宽度 + 2（中文按 2 个字符宽），夹在 8~40 之间
        val columns = HEADER.mapIndexed { i, header ->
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
