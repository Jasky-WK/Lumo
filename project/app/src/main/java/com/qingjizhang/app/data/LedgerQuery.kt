package com.qingjizhang.app.data

import com.qingjizhang.app.util.Money
import com.qingjizhang.core.LedgerRules
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * v2.95.0 · **本机自然语言查询**（存根 05·P1）。
 *
 * 硬约束：**纯规则、不联网**（本应用没有 INTERNET 权限，这一条不能破）。
 * 所以这里不是「AI 问答」，而是一层**中文口语 → 结构化查询**的翻译：
 *
 * ```
 * 「上个月吃饭花了多少」→ Query(EXPENSE, 上月1..上月末, 分类=餐饮及其子类)
 * ```
 *
 * 支持的口语（8 类）：
 * 1. 上个月 / 这个月花了多少
 * 2. 这个月吃饭花了多少（带分类）
 * 3. 最近 7 天支出
 * 4. 今年收入多少
 * 5. 上周打车多少钱
 * 6. 最大一笔支出是多少
 * 7. 这个月几笔
 * 8. 余额还有多少（[Metric.BALANCE]，金额由调用方从净资产取，不在本文件里算）
 *
 * ⚠️ 解析只认**关键词**，不猜语义。听不懂就返回 null，UI 提示「换一种说法」，
 * 绝不硬套一个默认查询糊弄过去 —— 答错一个数，比答不上来更糟。
 */
object LedgerQuery {

    enum class Metric { EXPENSE, INCOME, COUNT, MAX, BALANCE }

    data class Query(
        val metric: Metric,
        val start: LocalDate,
        val end: LocalDate,
        /** 「上月」「最近 7 天」，拼在结论前面 */
        val periodLabel: String,
        /** 命中分类及其子类；空 = 不限分类 */
        val categoryIds: Set<Long> = emptySet(),
        /** 命中分类的显示名（一级优先） */
        val categoryLabel: String? = null
    ) {
        /** 用于调试与单测：一句话还原 */
        fun debugText(): String =
            "$metric $periodLabel ${start}..${end} cat=$categoryLabel$categoryIds"
    }

    data class Answer(
        /** 一句话结论，例如「上月餐饮支出 ¥1,234.56」 */
        val headline: String,
        /** 补充说明：笔数 / 日均 / 最大一笔 */
        val sub: String,
        /** 最多 5 条明细，按金额降序 */
        val txns: List<Txn>
    )

    /**
     * 口语 → 分类名的常见说法。
     *
     * 只覆盖「说人话和分类名不一样」的那几个高频词；命中不了就靠分类名本身匹配。
     * 故意不做模糊匹配（「吃」→ 餐饮），那会把「吃药」也算进餐饮。
     */
    private val ALIASES = mapOf(
        "吃饭" to "餐饮",
        "外卖" to "餐饮",
        "下馆子" to "餐饮",
        "打车" to "交通",
        "公交" to "交通",
        "地铁" to "交通",
        "加油" to "交通",
        "房租" to "居住",
        "水电" to "居住",
        "物业" to "居住",
        "看病" to "医疗",
        "买药" to "医疗",
        "话费" to "通讯",
        "流量" to "通讯",
        "工资" to "工资",
        "薪水" to "工资",
        "奖金" to "奖金"
    )

    // ---------------- 解析 ----------------

    fun parse(raw: String, today: LocalDate, categories: List<Category>): Query? {
        val input = raw.trim()
        if (input.isEmpty()) return null

        val (start, end, period) = periodOf(input, today)
        val metric = metricOf(input)
        val hit = categoryOf(input, categories)

        // 「余额」不需要分类；问了分类又问了余额，说明没听懂，按余额答
        if (metric == Metric.BALANCE) {
            return Query(Metric.BALANCE, start, end, period)
        }
        return Query(
            metric = metric,
            start = start,
            end = end,
            periodLabel = period,
            categoryIds = hit?.first ?: emptySet(),
            categoryLabel = hit?.second
        )
    }

    private fun periodOf(input: String, today: LocalDate): Triple<LocalDate, LocalDate, String> {
        Regex("最近\\s*(\\d+)\\s*天").find(input)?.let { m ->
            val n = m.groupValues[1].toIntOrNull()?.coerceIn(1, 3650) ?: 7
            return Triple(today.minusDays((n - 1).toLong()), today, "最近 $n 天")
        }
        // ⚠️ 顺序：先短后长。「上个月」里也有「月」，不能先被「本月」抢走。
        if (input.contains("前天")) return Triple(today.minusDays(2), today.minusDays(2), "前天")
        if (input.contains("昨天")) return Triple(today.minusDays(1), today.minusDays(1), "昨天")
        if (input.contains("今天")) return Triple(today, today, "今天")
        if (input.contains("上周")) {
            val mon = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1)
            return Triple(mon, mon.plusDays(6), "上周")
        }
        if (input.contains("本周") || input.contains("这周")) {
            val mon = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            return Triple(mon, today, "本周")
        }
        if (input.contains("上个月") || input.contains("上月") || input.contains("上个 月")) {
            val first = today.withDayOfMonth(1).minusMonths(1)
            return Triple(first, first.withDayOfMonth(first.lengthOfMonth()), "上月")
        }
        if (input.contains("去年")) {
            val y = today.minusYears(1)
            return Triple(y.withMonth(1).withDayOfMonth(1), y.withMonth(12).withDayOfMonth(31), "去年")
        }
        if (input.contains("今年") || input.contains("本年")) {
            return Triple(today.withMonth(1).withDayOfMonth(1), today, "今年")
        }
        return Triple(today.withDayOfMonth(1), today, "本月")
    }

    private fun metricOf(input: String): Metric = when {
        Regex("余额|总资产|净资产|还有多少|剩多少").containsMatchIn(input) -> Metric.BALANCE
        Regex("几笔|多少笔|几单|几次|笔数").containsMatchIn(input) -> Metric.COUNT
        Regex("最大|最多|最贵|最高|最狠").containsMatchIn(input) -> Metric.MAX
        Regex("收入|赚|进账|收到|入账").containsMatchIn(input) -> Metric.INCOME
        else -> Metric.EXPENSE
    }

    /**
     * 命中的分类 + 它的全部子类。
     *
     * 为什么带子类：用户说「吃饭」，账记在「餐饮 / 午饭」上是常态；
     * 只匹配一级本身会返回 0 笔，而人不会觉得自己问错了。
     */
    private fun categoryOf(input: String, categories: List<Category>): Pair<Set<Long>, String>? {
        val normalized = buildString {
            append(input)
            ALIASES.forEach { (spoken, real) ->
                if (input.contains(spoken)) append(' ').append(real)
            }
        }
        // 最长优先：「网络」和「网络账户」同时命中时取长的那个
        val hit = categories
            .filter { it.name.length >= 2 && !it.hidden && normalized.contains(it.name) }
            .maxByOrNull { it.name.length }
            ?: return null
        val top = if (hit.parentId == 0L) hit else categories.firstOrNull { it.id == hit.parentId } ?: hit
        val ids = buildSet {
            add(top.id)
            categories.filter { it.parentId == top.id }.forEach { add(it.id) }
        }
        return ids to top.name
    }

    // ---------------- 回答 ----------------

    /** 与 `Repository.effectiveCents` 同一口径，统一委托到 `:core` 的 LedgerRules */
    fun effectiveCents(t: Txn): Long = LedgerRules.effectiveCents(
        t.type == TxnType.EXPENSE || t.type == TxnType.INCOME,
        t.amountCents, t.refundCents, t.discountCents, t.feeCents
    )

    fun answer(q: Query, txns: List<Txn>): Answer {
        if (q.metric == Metric.BALANCE) {
            return Answer("", "", emptyList())
        }
        val hit = txns.filter { matches(it, q) }
        val detail = hit.sortedByDescending { effectiveCents(it) }.take(5)
        return when (q.metric) {
            Metric.COUNT -> Answer(
                headline = "${q.periodLabel}共 ${hit.size} 笔",
                sub = if (hit.isEmpty()) "这段时间没有符合条件的账单" else
                    "支出合计 ¥" + Money.text(hit.sumOf { effectiveCents(it) }),
                txns = detail
            )
            Metric.MAX -> {
                val top = hit.maxByOrNull { effectiveCents(it) }
                Answer(
                    headline = if (top == null) "${q.periodLabel}没有支出" else
                        "${q.periodLabel}最大一笔 ¥" + Money.text(effectiveCents(top)),
                    sub = top?.let { "${it.note.ifBlank { "未填备注" }} · ${it.counterparty.ifBlank { "无对方" }}" }
                        ?: "",
                    txns = detail
                )
            }
            Metric.INCOME -> Answer(
                headline = "${q.periodLabel}${q.categoryLabel.orEmpty()}收入 ¥" +
                    Money.text(hit.sumOf { effectiveCents(it) }),
                sub = "共 ${hit.size} 笔",
                txns = detail
            )
            else -> {
                val sum = hit.sumOf { effectiveCents(it) }
                Answer(
                    headline = "${q.periodLabel}${q.categoryLabel.orEmpty()}支出 ¥" + Money.text(sum),
                    sub = if (hit.isEmpty()) "这段时间没有符合条件的账单" else
                        "共 ${hit.size} 笔 · 日均 ¥" +
                            Money.text((sum / daySpan(q).toLong()).coerceAtLeast(0L)),
                    txns = detail
                )
            }
        }
    }

    private fun daySpan(q: Query): Int =
        (q.end.toEpochDay() - q.start.toEpochDay() + 1).toInt().coerceAtLeast(1)

    // ---------------- 自由搜索（v2.96.0） ----------------

    /**
     * 剥掉「问句的外壳」，留下真正要找的那个词。
     *
     * 只剥**多字短语 + 数字 + 几个高频虚字**：
     * 单字动词（买 / 去 / 找 / 花）不能剥 —— 商户名里到处是它们（买手店、花店、去哪儿…），
     * 剥了就把关键词剥没了，搜出来 0 笔。
     */
    private val SHELL = Regex(
        "上个月|上个 月|这个月|本月|上月|本周|这周|上周|今年|去年|本年|最近|" +
            "前天|昨天|今天|多少钱|多少|几笔|几单|一笔|一共|总共|合计|总计|" +
            "花了|支出|收入|账单|记录|明细|帮我|查一下|查查|查询|找一下|搜一下|" +
            "看看|看一下|一下|有没有|还有|还剩|余额|净资产|总资产|" +
            "\\d+\\s*[天个号日]|\\d+"
    )

    fun keywordOf(raw: String): String? {
        val rest = raw.replace(SHELL, " ").trim()
        if (rest.length < 2) return null
        // 「星巴克 咖啡」这种被空格切开的，取最长的那截当关键词
        return rest.split(' ').filter { it.isNotBlank() }.maxByOrNull { it.length }
    }

    /**
     * 自由搜索：把整句里剩下的实词当关键词，搜备注 / 对方 / 分类名。
     *
     * 和 [parse] 的分工：
     * - 规则能认（有时间词、指标词、分类名）→ 本函数返回 null，交给 [answer] 出结论；
     * - 规则认不出（打了个商户名）→ 本函数接管，否则用户会收到一个莫名其妙的本月汇总。
     *
     * 时间：句子里**显式**说了区间就按区间收窄；只说了一个词就看全部历史 ——
     * 搜索的心智是「找那笔账」，不是「看这个月」。
     */
    fun freeSearch(
        raw: String,
        today: LocalDate,
        categories: List<Category>,
        txns: List<Txn>
    ): Answer? {
        val q = parse(raw, today, categories) ?: return null
        if (q.metric == Metric.MAX || q.metric == Metric.COUNT || q.metric == Metric.BALANCE) return null
        // 规则已经命中分类（「这个月吃饭」）→ 走规则，别抢
        if (q.categoryLabel != null) return null
        val kw = keywordOf(raw) ?: return null
        // 关键词本身就是分类名（「星巴克」没命中、但「餐饮」命中了）→ 也走规则
        if (categories.any { !it.hidden && it.name.contains(kw) }) return null

        val explicit = hasExplicitPeriod(raw)
        val typeOk = if (q.metric == Metric.INCOME) TxnType.INCOME else TxnType.EXPENSE
        val inRange: (Txn) -> Boolean = { t ->
            !explicit || run {
                val day = Instant.ofEpochMilli(t.dateMillis).atZone(ZoneId.systemDefault()).toLocalDate()
                !day.isBefore(q.start) && !day.isAfter(q.end)
            }
        }
        val hit = txns.filter { t ->
            if (t.excludeFromStats || t.type != typeOk) return@filter false
            if (!inRange(t)) return@filter false
            val catName = categories.firstOrNull { it.id == t.categoryId }?.name.orEmpty()
            t.note.contains(kw, ignoreCase = true) ||
                t.counterparty.contains(kw, ignoreCase = true) ||
                catName.contains(kw, ignoreCase = true)
        }
        val scope = if (explicit) q.periodLabel else "全部时间"
        if (hit.isEmpty()) {
            return Answer(
                headline = "没有找到含「$kw」的账单",
                sub = "换个词试试：备注里的字、对方名字、分类名",
                txns = emptyList()
            )
        }
        val detail = hit.sortedByDescending { effectiveCents(it) }.take(5)
        val sum = hit.sumOf { effectiveCents(it) }
        return Answer(
            headline = "含「$kw」共 ${hit.size} 笔 · ¥" + Money.text(sum),
            sub = "$scope · 平均每笔 ¥" + Money.text(sum / hit.size),
            txns = detail
        )
    }

    /** 句子里有没有**明说**时间；没说就是「搜全部」。 */
    private fun hasExplicitPeriod(raw: String): Boolean =
        Regex("上个月|上个 月|这个月|本月|上月|本周|这周|上周|今年|去年|本年|最近|前天|昨天|今天")
            .containsMatchIn(raw)

    private fun matches(t: Txn, q: Query): Boolean {
        if (t.excludeFromStats) return false
        val day = Instant.ofEpochMilli(t.dateMillis).atZone(ZoneId.systemDefault()).toLocalDate()
        if (day.isBefore(q.start) || day.isAfter(q.end)) return false
        val typeOk = when (q.metric) {
            Metric.INCOME -> t.type == TxnType.INCOME
            // 问「最大 / 几笔」时默认看支出：记账语境里「花了多少」是默认问题
            Metric.EXPENSE, Metric.MAX, Metric.COUNT -> t.type == TxnType.EXPENSE
            Metric.BALANCE -> false
        }
        if (!typeOk) return false
        if (q.categoryIds.isNotEmpty() && t.categoryId !in q.categoryIds) return false
        return true
    }
}
