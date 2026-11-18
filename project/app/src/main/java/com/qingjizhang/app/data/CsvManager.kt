package com.qingjizhang.app.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.Money
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.time.LocalDate
import java.time.LocalTime

/**
 * 账单导入导出（CSV）。
 * 导出带 UTF-8 BOM，Excel 直接双击打开不乱码。
 */
object CsvManager {

    /**
     * 导出列（导入模板同款）。
     *
     * **前 8 列顺序永远不动**——2026-11 之前的导出文件都只有这 8 列，
     * 老文件导进来时后面的列自动视为空（见 [autoMap] 的 fallback）。
     * 后 8 列是 v2.24 补的：对方 / 手续费 / 优惠 / 退款 / 互转类型 / 标签 / 不计收支 / 不计预算。
     * 最后一列是 v2.37.0 补的：商家（老文件同样按空处理）。
     * v2.43.0 又在末尾追加了「到账金额」（互转两边不等额时才有值），
     * 规则不变：**新列只能追加末尾**，老文件读不到就是空 → `-1` 列号 → 按默认值处理。
     */
    val HEADER = listOf(
        "日期", "时间", "类型", "大类", "二级分类", "账户", "金额", "备注",
        "对方", "手续费", "优惠", "退款", "互转类型", "标签", "不计收支", "不计预算",
        "商家", "到账金额",
        // v2.71.0：「待报销 / 已报 ¥x」。只导出**状态**，导入时也只认「待报销」——
        // 已报金额是报销单派生出来的，导进来一笔账不该凭空造出「已经报过」。
        "报销状态"
    )

    /**
     * 报销状态导出文案（v2.71.0）。
     *
     * 「待报销」是**意图**（记一笔里按了那颗胶囊），「已报 ¥x」是**结果**（报销单已经生成）。
     * 两种情况可以同时成立（报了一半、剩下的接着攒），所以合起来写成
     * `待报销（已报 ¥80.00）`。导入只认开头是不是「待报销」，括号里的金额不读。
     */
    fun reimburseText(t: Txn): String {
        val reported = if (t.reimbursedCents > 0L) "已报 " + Money.text(t.reimbursedCents) else ""
        return when {
            t.reimburseMarked && reported.isNotBlank() -> "待报销（$reported）"
            t.reimburseMarked -> "待报销"
            else -> reported
        }
    }

    /** 老版本导出文件的列数（只有这 8 列时按「其余全空」处理） */
    private const val LEGACY_COLUMNS = 8

    data class ImportResult(val success: Int, val failed: Int, val message: String)

    private fun csvEscape(v: String): String =
        if (v.contains(',') || v.contains('"') || v.contains('\n')) {
            "\"" + v.replace("\"", "\"\"") + "\""
        } else v

    private fun row(cells: List<String>): String = cells.joinToString(",") { csvEscape(it) }

    /** 生成导出内容（不含 BOM） */
    fun buildCsv(
        txns: List<Txn>,
        accountName: (Long) -> String,
        categoryName: (Long) -> String,
        parentName: (Long) -> String,
        /** 某笔账单的标签名（导出成「早餐,出差」）；不传就是空 */
        tagNames: (Long) -> List<String> = { emptyList() }
    ): String {
        val sb = StringBuilder()
        sb.append('\uFEFF') // BOM
        sb.append(row(HEADER)).append("\r\n")
        txns.sortedBy { it.dateMillis }.forEach { t ->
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
                // 借贷同样写成「资金账户 → 借贷账户」，导出再导入不会丢一端
                TxnType.LEND_BORROW -> {
                    val (from, to) = Repository.lendEndpoints(t)
                    accountName(from) + " → " + accountName(to)
                }
                else -> accountName(t.accountId)
            }
            sb.append(
                row(
                    listOf(
                        DateFmt.isoDate(t.dateMillis),
                        DateFmt.time(t.dateMillis),
                        typeText,
                        cat,
                        sub,
                        acc,
                        Money.text(t.amountCents),
                        t.note,
                        // ---- v2.24 新增 8 列 ----
                        t.counterparty,
                        // 0 导出成空串而不是 "0.00"：Excel 里一列 0 看着像脏数据
                        if (t.feeCents > 0L) Money.text(t.feeCents) else "",
                        if (t.discountCents > 0L) Money.text(t.discountCents) else "",
                        if (t.refundCents > 0L) Money.text(t.refundCents) else "",
                        // 互转子类型只在互转时有意义，其余留空
                        if (t.type == TxnType.TRANSFER) t.transferKind else "",
                        tagNames(t.id).joinToString(","),
                        if (t.excludeFromStats) "是" else "",
                        if (t.excludeFromBudget) "是" else "",
                        // ---- v2.37.0：商家（老文件没这列，导入时按空处理）----
                        t.merchant,
                        // ---- v2.43.0：互转到账金额（其余类型留空，读回来也是 0）----
                        if (t.type == TxnType.TRANSFER && t.toAmountCents > 0L) {
                            Money.text(t.toAmountCents)
                        } else "",
                        // ---- v2.71.0：报销状态 ----
                        reimburseText(t)
                    )
                )
            ).append("\r\n")
        }
        return sb.toString()
    }

    /** 导入模板（含示例行） */
    fun buildTemplate(): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(row(HEADER)).append("\r\n")
        // 老 8 列示例（后面的列留空，代表「这些留空就是默认值」）
        sb.append(row(listOf("2026-09-21", "12:30", "支出", "餐饮美食", "午餐", "支付宝", "38.00", "公司楼下") + List(11) { "" })).append("\r\n")
        sb.append(row(listOf("2026-09-21", "09:00", "收入", "工资薪资", "月薪", "储蓄卡", "12000.00", "9 月工资") + List(11) { "" })).append("\r\n")
        sb.append(row(listOf("2026-09-20", "20:00", "互转", "账户互转", "", "支付宝 → 储蓄卡", "500.00", "转到储蓄卡", "", "", "", "", "账户互转", "", "", "", "", "", ""))).append("\r\n")
        // 新列示例：带标签、优惠、退款、不计收支、商家
        sb.append(
            row(
                listOf(
                    "2026-09-19", "19:30", "支出", "购物消费", "数码", "信用卡", "1000.00", "耳机",
                    "京东", "0", "50.00", "0", "", "数码,报销", "", "", "京东自营", "", "待报销"
                )
            )
        ).append("\r\n")
        sb.append(
            row(
                listOf(
                    "2026-09-18", "08:00", "互转", "账户互转", "", "储蓄卡 → 信用卡", "2000.00", "还信用卡",
                    "", "", "", "", "还款", "", "是", "是", "", "", ""
                )
            )
        ).append("\r\n")
        return sb.toString()
    }

    /** 保存文本到「下载」目录 */
    suspend fun saveToDownloads(context: Context, name: String, content: String): String =
        saveToDownloads(context, name, content.toByteArray(Charsets.UTF_8), "text/csv")

    /**
     * 保存二进制到「下载」目录（Excel 导出用，N58）。
     * Android 10+ 走 MediaStore（不需要存储权限）；更早的版本写公共 Download 目录。
     */
    suspend fun saveToDownloads(context: Context, name: String, bytes: ByteArray, mime: String): String =
        withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name)
                    put(MediaStore.Downloads.MIME_TYPE, mime)
                    put(
                        MediaStore.Downloads.RELATIVE_PATH,
                        Environment.DIRECTORY_DOWNLOADS + "/" + BackupManager.FOLDER
                    )
                }
                val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val uri = context.contentResolver.insert(collection, values)
                    ?: error("无法写入下载目录")
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                "下载/" + BackupManager.FOLDER + "/" + name
            } else {
                @Suppress("DEPRECATION")
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    BackupManager.FOLDER
                )
                if (!dir.exists()) dir.mkdirs()
                FileOutputStream(File(dir, name)).use { it.write(bytes) }
                "下载/" + BackupManager.FOLDER + "/" + name
            }
        }

    /** 读取 CSV 文本（自动识别 UTF-8 / GBK 编码） */
    suspend fun readText(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("无法读取所选文件")
        decodeText(bytes)
    }

    /** 文件名（显示在导入预览页顶部） */
    fun displayName(context: Context, uri: Uri): String {
        val fromProvider = runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
            }
        }.getOrNull()
        return fromProvider?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "导入文件.csv"
    }

    /**
     * 解码 CSV 字节。Excel / WPS 在中文环境下常把文件存成 GBK（ANSI），
     * 直接按 UTF-8 读会整片乱码导致表头与"支出/收入"都认不出来，所以这里做兼容。
     */
    fun decodeText(bytes: ByteArray): String {
        val hasBom = bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        val body = if (hasBom) bytes.copyOfRange(3, bytes.size) else bytes
        if (hasBom) return String(body, Charsets.UTF_8)
        // 先严格按 UTF-8 解，失败再按 GB18030（GBK 超集）
        return runCatching {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(body))
                .toString()
        }.getOrElse {
            runCatching { String(body, charset("GB18030")) }.getOrElse { String(body, Charsets.UTF_8) }
        }
    }

    /** 自动识别分隔符：逗号 / 分号 / 制表符（不同区域设置的 Excel 会存成不同分隔符） */
    fun detectDelimiter(text: String): Char {
        val line = text.lineSequence().firstOrNull { it.isNotBlank() } ?: return ','
        val best = listOf(',', ';', '\t', '，')
            .maxByOrNull { c -> line.count { it == c } }
        return if (best != null && line.count { it == best } > 0) best else ','
    }

    private fun normalizeDigits(s: String): String = s.map { ch ->
        if (ch.code in 0xFF10..0xFF19) (ch.code - 0xFF10 + '0'.code).toChar() else ch
    }.joinToString("")

    /** 宽松解析日期：兼容 2026-09-21 / 2026/9/21 / 2026.9.21 / 2026年9月21日 / 2026-09-21 12:30 */
    fun parseDate(raw: String): LocalDate? {
        var s = raw.trim()
        if (s.isEmpty()) return null
        s = normalizeDigits(s).substringBefore(' ').substringBefore('T').substringBefore('，')
        s = s.replace("年", "-").replace("月", "-").replace("日", "").replace("/", "-").replace(".", "-")
        val parts = s.split('-').filter { it.isNotBlank() }
        if (parts.size != 3) return null
        return runCatching { LocalDate.of(parts[0].toInt(), parts[1].toInt(), parts[2].toInt()) }.getOrNull()
    }

    /** 宽松解析时间：兼容 12:30 / 9:05 / 12:30:00 / 1230；空值返回 null（导入时按 00:00 处理） */
    fun parseTime(raw: String): LocalTime? {
        val s = normalizeDigits(raw.trim())
        if (s.isEmpty()) return null
        return runCatching {
            when {
                s.contains(':') || s.contains('：') -> {
                    val p = s.replace('：', ':').split(':')
                    LocalTime.of(p[0].toInt(), p.getOrNull(1)?.toInt() ?: 0, p.getOrNull(2)?.toInt() ?: 0)
                }
                s.length == 4 && s.all { it.isDigit() } ->
                    LocalTime.of(s.substring(0, 2).toInt(), s.substring(2, 4).toInt())
                else -> null
            }
        }.getOrNull()
    }

    /** 宽松解析金额：兼容 ¥38 / 1,200.00 / -38 / (38) / 38 元 / 全角数字；返回 (分, 是否为负) */
    fun parseAmount(raw: String): Pair<Long, Boolean>? {
        var s = normalizeDigits(raw.trim())
            .replace("¥", "").replace("￥", "").replace("$", "")
            .replace(",", "").replace("，", "").replace("元", "")
            .replace(" ", "").replace("\u00A0", "")
        if (s.isEmpty() || s == ".") return null
        val negative = s.startsWith("-") || s.startsWith("−") || (s.startsWith("(") && s.endsWith(")"))
        s = s.removePrefix("-").removePrefix("−").removePrefix("(").removeSuffix(")")
        val d = s.toDoubleOrNull() ?: return null
        if (d.isNaN() || d.isInfinite()) return null
        return Math.round(d * 100) to negative
    }

    // ---------------- M2：导入预览 + 逐行手动映射 ----------------

    /** 可映射的字段 */
    enum class Field(val label: String) {
        DATE("日期"), TIME("时间"), TYPE("类型"),
        CATEGORY("大类"), SUB("二级分类"), ACCOUNT("账户"),
        AMOUNT("金额"), NOTE("备注"),
        // ---- v2.24 新增（老文件没有这些列时映射到 -1，不影响导入）----
        COUNTERPARTY("对方"), FEE("手续费"), DISCOUNT("优惠"), REFUND("退款"),
        TRANSFER_KIND("互转类型"), TAGS("标签"),
        EXCLUDE_STATS("不计收支"), EXCLUDE_BUDGET("不计预算"),
        // ---- v2.37.0 新增（放在最后，老文件没有这列就映射到 -1）----
        MERCHANT("商家"),
        // ---- v2.43.0 新增：互转实际到账（0 = 与转出同额）----
        TO_AMOUNT("到账金额"),
        // ---- v2.71.0 新增：待报销 / 已报 ¥x ----
        REIMBURSE("报销状态")
    }

    /** 单行预览：解析出来的关键字段 + 这一行为什么导不进来 */
    data class RowPreview(
        val lineNo: Int,
        val dateText: String,
        val typeText: String,
        val catText: String,
        val subText: String,
        val accText: String,
        val amountText: String,
        val noteText: String,
        val error: String?,
        /** v2.10.0：与账本里已有账单「同日期 + 同金额 + 同备注」——疑似重复导入 */
        val duplicate: Boolean = false,
        /** v2.24：对方 / 标签 / 互转类型的摘录，给预览行做副标题 */
        val extraText: String = ""
    ) {
        val ok: Boolean get() = error == null
        /** 能导入且不是疑似重复 */
        val clean: Boolean get() = ok && !duplicate
    }

    /** 导入草稿：先看再导，中途可以改列映射、可以逐行跳过 */
    data class Draft(
        val fileName: String,
        val headers: List<String>,
        val rows: List<List<String>>,
        val hasHeader: Boolean,
        val delimiter: Char,
        val mapping: Map<Field, Int>,
        val excluded: Set<Int>,
        val preview: List<RowPreview>,
        /** v2.10.0：账本里已有账单的指纹（日期|金额|备注），用于把疑似重复的行默认跳过 */
        val existingKeys: Set<String> = emptySet()
    ) {
        val includedCount: Int get() = preview.filterIndexed { i, p -> p.ok && i !in excluded }.size
        val duplicateCount: Int get() = preview.count { it.duplicate }
    }

    private val knownHeaderNames = listOf(
        "日期", "时间", "类型", "大类", "一级分类", "二级分类", "小类", "账户", "金额", "备注",
        "对方", "商户", "手续费", "优惠", "折扣", "退款", "报销",
        "互转类型", "转账类型", "标签", "不计收支", "不计入收支", "不计预算", "不计入预算"
    )

    /** 表头里能认出 3 个以上列名，就按列名定位；否则认为文件没有表头 */
    fun looksLikeHeader(firstRow: List<String>): Boolean =
        firstRow.count { it.trim() in knownHeaderNames } >= 3

    /** 自动猜测列映射 */
    fun autoMap(headers: List<String>, hasHeader: Boolean): Map<Field, Int> {
        fun pick(vararg names: String, fallback: Int): Int {
            if (hasHeader) {
                names.forEach { n ->
                    val p = headers.indexOfFirst { it.trim() == n }
                    if (p >= 0) return p
                }
                return -1
            }
            return if (fallback < headers.size) fallback else -1
        }
        return mapOf(
            Field.DATE to pick("日期", fallback = 0),
            Field.TIME to pick("时间", fallback = 1),
            Field.TYPE to pick("类型", fallback = 2),
            Field.CATEGORY to pick("大类", "一级分类", fallback = 3),
            Field.SUB to pick("二级分类", "小类", fallback = 4),
            Field.ACCOUNT to pick("账户", fallback = 5),
            Field.AMOUNT to pick("金额", fallback = 6),
            Field.NOTE to pick("备注", fallback = 7),
            Field.COUNTERPARTY to pick("对方", "商户", fallback = 8),
            Field.FEE to pick("手续费", fallback = 9),
            Field.DISCOUNT to pick("优惠", "折扣", fallback = 10),
            Field.REFUND to pick("退款", "报销", fallback = 11),
            Field.TRANSFER_KIND to pick("互转类型", "转账类型", fallback = 12),
            Field.TAGS to pick("标签", fallback = 13),
            Field.EXCLUDE_STATS to pick("不计收支", "不计入收支", fallback = 14),
            Field.EXCLUDE_BUDGET to pick("不计预算", "不计入预算", fallback = 15),
            // v2.37.0：商家。**必须放在最后**，老 16 列文件在无表头时 fallback=16 会越界 → -1
            Field.MERCHANT to pick("商家", "商户名", fallback = 16),
            Field.TO_AMOUNT to pick("到账金额", "实际到账", fallback = 17),
            // v2.71.0：报销状态。列名和「退款」的别名「报销」不同，不会互相抢
            Field.REIMBURSE to pick("报销状态", "报销标记", fallback = 18)
        )
    }

    /** 按映射取某一列的值；-1 表示这个字段没有对应列 */
    fun cell(row: List<String>, mapping: Map<Field, Int>, field: Field): String {
        val i = mapping[field] ?: -1
        return if (i < 0) "" else row.getOrNull(i)?.trim().orEmpty()
    }

    /** 逐行解析预览（只做校验，不写库） */
    fun previewRows(
        rows: List<List<String>>,
        mapping: Map<Field, Int>,
        hasHeader: Boolean,
        existingKeys: Set<String> = emptySet()
    ): List<RowPreview> = rows.mapIndexed { i, r ->
        val cellOf = { f: Field -> cell(r, mapping, f) }
        val amountText = cellOf(Field.AMOUNT)
        val dateText = cellOf(Field.DATE)
        val typeText = cellOf(Field.TYPE)
        val amount = parseAmount(amountText)
        // v2.24：手续费 / 优惠 / 退款三列是「附加金额」，留空 = 0，填了就必须读得出来
        val feeText = cellOf(Field.FEE)
        val discountText = cellOf(Field.DISCOUNT)
        val refundText = cellOf(Field.REFUND)
        val fee = parseExtraCents(feeText)
        val discount = parseExtraCents(discountText)
        val refund = parseExtraCents(refundText)
        val error = when {
            amountText.isBlank() -> "金额为空"
            amount == null -> "金额「$amountText」读不出来"
            amount.first <= 0L -> "金额必须大于 0"
            feeText.isNotBlank() && fee == null -> "手续费「$feeText」读不出来"
            discountText.isNotBlank() && discount == null -> "优惠「$discountText」读不出来"
            refundText.isNotBlank() && refund == null -> "退款「$refundText」读不出来"
            // 退款 + 优惠超过原价，实收会变成负数（effectiveCents 会兜到 0），是明显录错
            (refund ?: 0L) + (discount ?: 0L) > amount.first -> "退款 + 优惠大于金额"
            dateText.isBlank() -> "日期为空"
            parseDate(dateText) == null -> "日期「$dateText」读不出来（建议写成 2026-09-21）"
            parseTime(cellOf(Field.TIME)) == null && cellOf(Field.TIME).isNotBlank() ->
                "时间「${cellOf(Field.TIME)}」读不出来"
            typeText.isNotBlank() && !isKnownType(typeText) ->
                "类型「$typeText」不认识（填 支出 / 收入 / 互转 / 借出 / 借入）"
            else -> null
        }
        RowPreview(
            lineNo = i + if (hasHeader) 2 else 1,
            dateText = dateText,
            typeText = typeText.ifBlank { if (amount?.second == true) "支出" else "收入" },
            catText = cellOf(Field.CATEGORY),
            subText = cellOf(Field.SUB),
            accText = cellOf(Field.ACCOUNT),
            amountText = amountText,
            noteText = cellOf(Field.NOTE),
            error = error,
            // 只在能正常解析时判断重复：坏行另有 error 提示，不叠加噪音
            duplicate = error == null &&
                duplicateKeyOf(dateText, amountText, cellOf(Field.NOTE))?.let { it in existingKeys } == true,
            extraText = extraTextOf(cellOf, fee, discount, refund)
        )
    }

    /** 预览行副标题：只挑「用户填了的」那几项，避免每行都挂一串占位 */
    private fun extraTextOf(
        cellOf: (Field) -> String,
        fee: Long?,
        discount: Long?,
        refund: Long?
    ): String {
        val parts = mutableListOf<String>()
        cellOf(Field.COUNTERPARTY).takeIf { it.isNotBlank() }?.let { parts += it }
        if ((fee ?: 0L) > 0L) parts += "手续费 " + Money.text(fee!!)
        if ((discount ?: 0L) > 0L) parts += "优惠 " + Money.text(discount!!)
        if ((refund ?: 0L) > 0L) parts += "退款 " + Money.text(refund!!)
        cellOf(Field.TRANSFER_KIND).takeIf { it.isNotBlank() }?.let { parts += it }
        cellOf(Field.TAGS).takeIf { it.isNotBlank() }?.let { parts += "#" + it.replace(",", " #") }
        if (parseFlag(cellOf(Field.EXCLUDE_STATS))) parts += "不计收支"
        if (parseFlag(cellOf(Field.EXCLUDE_BUDGET))) parts += "不计预算"
        // v2.37.0：商家（第 17 列，老文件为 -1 → 空串，不会显示）
        cellOf(Field.MERCHANT).takeIf { it.isNotBlank() }?.let { parts += "商家 " + it }
        return parts.joinToString(" · ")
    }

    /**
     * 附加金额（手续费 / 优惠 / 退款）：留空返回 0，填了但读不出来返回 null。
     * 负号一律当 0 处理——这三项语义上恒为正，「-50」是填错而不是减 50。
     */
    fun parseExtraCents(raw: String): Long? {
        if (raw.isBlank()) return 0L
        val parsed = parseAmount(raw) ?: return null
        // parseAmount 会把负号剥掉、只留绝对值 + 一个 negative 标记，这里必须看那个标记，
        // 否则「-50」会被当成「手续费 50」，正好反了
        if (parsed.second) return 0L
        return parsed.first
    }

    /** 「是 / 1 / true / ✔ / Y / 对」都算真；空串与「否 / 0 / false」算假 */
    fun parseFlag(raw: String): Boolean {
        val s = raw.trim().lowercase()
        if (s.isEmpty()) return false
        return s in setOf("是", "1", "true", "y", "yes", "对", "✓", "√", "✔", "不计")
    }

    /**
     * v2.10.0：一条账单的「重复指纹」= 日期 + 金额（分）+ 备注。
     *
     * 为什么不带账户 / 分类：CSV 里的名字可能和账本里的叫法不一样（「支付宝」vs「支付宝余额」），
     * 带上反而漏判；而「同一天、同一金额、同一个备注」已经足够可疑，交给用户决定导不导。
     */
    fun duplicateKeyOf(dateText: String, amountText: String, note: String): String? {
        val date = parseDate(dateText) ?: return null
        val amount = parseAmount(amountText)?.first ?: return null
        return date.toString() + "|" + amount + "|" + note.trim()
    }

    /** 把账本里已有账单转成指纹集合（供 [previewRows] 判断重复） */
    fun existingKeysOf(txns: List<Txn>): Set<String> = txns.mapTo(mutableSetOf()) { t ->
        DateFmt.dateOf(t.dateMillis).toString() + "|" + t.amountCents + "|" + t.note.trim()
    }

    fun isKnownType(text: String): Boolean = when (text) {
        "支出", "expense", "Expense", "收入", "income", "Income",
        "互转", "转账", "transfer", "借贷", "借出", "借入", "lend" -> true
        else -> false
    }

    /** 解析 CSV（支持双引号转义与自定义分隔符） */
    fun parseCsv(text: String, delimiter: Char = ','): List<List<String>> {
        val clean = text.removePrefix("\uFEFF")
        val rows = mutableListOf<List<String>>()
        val current = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < clean.length) {
            val c = clean[i]
            when {
                inQuotes -> {
                    if (c == '"') {
                        if (i + 1 < clean.length && clean[i + 1] == '"') {
                            sb.append('"'); i++
                        } else inQuotes = false
                    } else sb.append(c)
                }
                c == '"' -> inQuotes = true
                c == delimiter -> {
                    current += sb.toString(); sb.clear()
                }
                c == '\r' -> Unit
                c == '\n' -> {
                    current += sb.toString(); sb.clear()
                    if (current.any { it.isNotBlank() }) rows += current.toList()
                    current.clear()
                }
                else -> sb.append(c)
            }
            i++
        }
        if (sb.isNotEmpty() || current.isNotEmpty()) {
            current += sb.toString()
            if (current.any { it.isNotBlank() }) rows += current.toList()
        }
        return rows
    }
}
