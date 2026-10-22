package com.qingjizhang.app.data

/**
 * 自动记账的文本解析（v2.13.0，阶段 1）。
 *
 * 输入是「通知正文 / 剪贴板文本 / 分享过来的文字」，输出是一笔**待确认的草稿**。
 * 设计原则：**宁可不识别，也不要识别错**——记错一笔账比漏记更糟，
 * 用户一旦发现账本不可信，这个功能就废了。所以置信度不够直接返回 null。
 *
 * 纯函数、不碰 Android API，可以直接单测。规则集中在本文件，后续调整只改这里。
 */
object AutoCapture {

    /** 捕获来源，仅用于在草稿上标注，不参与解析 */
    enum class Source { NOTIFICATION, CLIPBOARD, SHARE }

    data class Input(
        val title: String,
        val text: String,
        val source: Source,
        val happenedAt: Long = System.currentTimeMillis()
    )

    /**
     * 一笔待确认的账。
     *
     * [confidence] 0~100：越高越可信。低于 [MIN_CONFIDENCE] 不会走到这里（直接丢弃）。
     * 调用方应该在 UI 上把「识别到的」内容原样展示，让用户确认后再入账。
     */
    data class Draft(
        val amountCents: Long,
        val isExpense: Boolean,
        val merchant: String,
        val note: String,
        val happenedAt: Long,
        val confidence: Int,
        val source: Source,
        val rawText: String
    )

    /** 低于这个分数线就不认——宁可让用户手动记 */
    const val MIN_CONFIDENCE = 60

    // ---------------- 词表 ----------------

    /** 明确是「收钱」的说法（退款也算收入） */
    private val incomeWords = listOf(
        "收款成功", "收款", "到账", "已到账", "退款成功", "退款", "收入", "转入", "已收钱", "收到"
    )

    /** 明确是「付钱」的说法 */
    private val expenseWords = listOf(
        "支付成功", "付款成功", "已支付", "已付款", "支付", "付款", "消费", "扣款", "支出", "转出", "已扣款"
    )

    /** 命中这些词说明不是交易通知（优惠券、账单提醒、验证码……） */
    private val ignoreWords = listOf(
        "优惠券", "红包封面", "验证码", "登录", "账单已出", "还款提醒", "活动", "抽奖",
        "余额变动提醒开通", "理财", "基金", "账单分期"
    )

    // ---------------- 金额 ----------------

    /** 金额抽取：优先「¥/￥ + 数字」，其次「数字 + 元」，最后「人民币 + 数字」 */
    private val amountPatterns = listOf(
        Regex("""[¥￥]\s*(\d{1,7}(?:\.\d{1,2})?)"""),
        Regex("""(\d{1,7}(?:\.\d{1,2})?)\s*元"""),
        Regex("""(?:人民币|RMB)\s*(\d{1,7}(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)
    )

    /** 这些片段里的数字不是金额（时间、日期、卡号尾号、单号） */
    private val nonAmountHints = listOf(":", "：", "尾号", "单号", "订单号", "笔数", "月", "日")

    // ---------------- 商户 ----------------

    /** 抽取商户 / 对方名称 */
    private val merchantPatterns = listOf(
        Regex("""向(.{1,20}?)(?:支付|转账|付款|付款成功)"""),
        Regex("""(?:付款给|支付给|转账给)\s*([^\s\d¥￥]{1,20})"""),
        Regex("""(.{1,20}?)\s*[-－—]\s*[¥￥]"""),
        Regex("""【(.{1,20}?)】""")
    )

    // ---------------- 主流程 ----------------

    /**
     * 解析一段文本，能识别就返回草稿，识别不了返回 null。
     *
     * [Input.title] 与 [Input.text] 会被拼在一起判断（通知里商户常在标题、金额在正文）。
     */
    fun parse(input: Input): Draft? {
        val raw = (input.title + " " + input.text).trim()
        if (raw.length < 4) return null
        val text = normalize(raw)

        // 1) 排除非交易
        if (ignoreWords.any { text.contains(it) }) return null

        // 2) 判断方向：退款/收款优先于「支付」
        val income = incomeWords.any { text.contains(it) }
        val expense = expenseWords.any { text.contains(it) }
        if (!income && !expense) return null

        // 3) 提金额
        val amount = extractAmount(text) ?: return null
        if (amount <= 0L || amount > 100_000_00L) return null   // 上限 10 万元，异常值直接丢

        // 4) 提商户
        val merchant = extractMerchant(text)

        // 5) 打分：有 ¥ 符号 + 明确动词 = 高置信度
        var confidence = 55
        // 带 ¥ 的最可靠；只写「32.00 元」的（银行短信）也算可信，少给 10 分
        confidence += if (text.contains("¥") || text.contains("￥")) 20 else 10
        if (text.contains("支付成功") || text.contains("付款成功") || text.contains("已支付")) confidence += 15
        if (income && (text.contains("退款") || text.contains("收款"))) confidence += 10
        if (merchant.isNotEmpty()) confidence += 5
        if (confidence < MIN_CONFIDENCE) return null

        return Draft(
            amountCents = amount,
            isExpense = expense && !income,
            merchant = merchant,
            note = buildNote(text, merchant),
            happenedAt = input.happenedAt,
            confidence = confidence.coerceAtMost(100),
            source = input.source,
            rawText = raw
        )
    }

    // ---------------- 内部工具 ----------------

    /** 全角转半角、合并空白，统一符号 */
    private fun normalize(s: String): String = buildString {
        for (ch in s) {
            when {
                ch == '\uFF0E' || ch == '．' -> append('.')
                ch == '\uFFE5' -> append('¥')
                ch == '\uFF05' -> append('%')
                ch in '\uFF10'..'\uFF19' -> append('0' + (ch - '\uFF10'))
                ch == '\u00A0' || ch == '\u3000' -> append(' ')
                else -> append(ch)
            }
        }
    }.replace(Regex("""(?<=\d),(?=\d{3})"""), "")      // 千分位：12,345.67 → 12345.67
        .replace(Regex("""\s+"""), " ").trim()

    private fun extractAmount(text: String): Long? {
        // 先按优先级找「¥32.00」这种最可靠的形式
        amountPatterns.forEachIndexed { index, pattern ->
            pattern.findAll(text).forEach { m ->
                val value = m.groupValues[1].toDoubleOrNull() ?: return@forEach
                // 排除「19:31」「尾号1234」这类：看匹配位置前后 3 个字符
                val start = (m.range.first - 3).coerceAtLeast(0)
                val end = (m.range.last + 3).coerceAtMost(text.length - 1)
                val around = text.substring(start, end + 1)
                if (nonAmountHints.any { around.contains(it) } && index > 0) return@forEach
                val cents = Math.round(value * 100)
                if (cents > 0) return cents
            }
        }
        return null
    }

    private fun extractMerchant(text: String): String {
        merchantPatterns.forEach { pattern ->
            val m = pattern.find(text) ?: return@forEach
            val name = m.groupValues[1].trim()
                .removeSuffix("的")
                .removePrefix("您")
                .trim()
            if (name.isNotEmpty() && name.length <= 20 && !name.all { it.isDigit() }) return name
        }
        return ""
    }

    /** 备注：优先用商户，其次把原文压到 40 字 */
    private fun buildNote(text: String, merchant: String): String =
        if (merchant.isNotEmpty()) merchant else text.take(40)
}
