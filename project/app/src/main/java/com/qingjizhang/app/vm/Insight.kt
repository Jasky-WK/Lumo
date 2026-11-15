package com.qingjizhang.app.vm

import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.HouseInsight
import com.qingjizhang.app.data.Repository
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.Money
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * 洞察 2.0（v2.39.0 · 总清单 §10）。
 *
 * 和老 `HouseInsight` 的区别，也正是这次要解决的四个问题：
 *
 * | 老 | 新 |
 * |---|---|
 * | 只算「本月」 | **跟着页面选的区间**（按日 / 按月 / 按年 / 自定义都是同一套规则） |
 * | 每行一句 `title` + 一句 `sub` | **三段式**：结论 + 为什么 + 能做什么 |
 * | `if (hasAny)` 数据少就整块消失 | 最少也给「区间概况」，永远有内容 |
 * | 看过就没了 | 「完整洞察」独立页，五段式，可复制 / 分享 |
 *
 * 设计原则沿用老的那条：**宁可不提示，也不要猜错**。每条洞察都带 [InsightEvidence]，
 * 点了能落到具体账单上 —— 不能下钻的结论，用户没法验证，也就不会信。
 */
internal enum class InsightGroup(val label: String) {
    /** 钱花在哪 */
    STRUCTURE("结构"),

    /** 和上一期比 */
    COMPARE("对比"),

    /** 时间上的规律 */
    RHYTHM("节奏"),

    /** 能马上做的 */
    ACTION("行动")
}

/**
 * 下钻凭据。`data` 层不依赖 UI 的 `TxnListSpec`，所以这里只存「原始信息」，
 * 由 UI 层翻译成具体规格（见 `InsightScreen` 的 `specOf`）。
 */
internal data class InsightEvidence(
    /** 0 区间 / 1 分类 / 2 标签 / 3 账户 / 4 商家 */
    val kind: Int = 0,
    val id: Long = 0L,
    val name: String = "",
    /** 0 全部 1 支出 2 收入 */
    val filter: Int = 0
)

internal data class InsightItem(
    /** 规则编号（A1 / B2 / C3…），单测与全文页都用它定位 */
    val ruleId: String,
    val group: InsightGroup,
    /** 一句话结论 */
    val title: String,
    /** 为什么这么说（带数字，用户能核对） */
    val reason: String,
    /** 能做什么；没有建议时为空 */
    val advice: String = "",
    /** 相关金额（0 = 不显示） */
    val cents: Long = 0L,
    val evidence: InsightEvidence? = null,
    /** 越大越靠前；摘要卡只取前 3 条 */
    val priority: Int = 0
)

/** 全文页的一段 */
internal data class InsightSection(
    val title: String,
    val lead: String,
    val items: List<InsightItem>
)

internal data class InsightReport(
    val periodLabel: String,
    /** 四组全部条目 */
    val items: List<InsightItem>,
    /** 摘要卡用：前 3 条 */
    val summary: List<InsightItem>,
    /** 全文页五段 */
    val sections: List<InsightSection>,
    /** 可复制的纯文本全文 */
    val fullText: String,
    /** 区间是否真的没有数据（空账本 / 空区间） */
    val empty: Boolean = false
)

/**
 * 生成一份洞察。
 *
 * @param b 当前区间的聚合（[StatsBundle]，口径与总览完全一致）
 * @param prevTxns 取数窗口内的全部账单（含上一期与 12 个月趋势），引擎自己切上一期
 * @param unassignedCount 没选账户的支出笔数
 * @param anomalyCount 疑似记错的账单数
 * @param recurringCount 可设为周期记账的候选数
 * @param noTagCount 本期支出里没打标签的笔数
 */
internal fun buildInsightReport(
    b: StatsBundle,
    cats: List<Category>,
    prevTxns: List<Txn> = emptyList(),
    nowMs: Long = System.currentTimeMillis(),
    unassignedCount: Int = 0,
    anomalyCount: Int = 0,
    recurringCount: Int = 0,
    noTagCount: Int = 0
): InsightReport {
    val period = b.period
    val items = mutableListOf<InsightItem>()
    val empty = b.txnCount == 0

    // 空账本也给一句话，别让用户以为功能坏了
    if (empty) {
        val item = InsightItem(
            ruleId = "A0",
            group = InsightGroup.STRUCTURE,
            title = "这段时间还没有记账",
            reason = "${period.label} 内没有任何账单，先记一笔再来看看。",
            priority = 100
        )
        return InsightReport(
            periodLabel = period.label,
            items = listOf(item),
            summary = listOf(item),
            sections = listOf(InsightSection("一、这个区间你花了什么", "还没有数据", listOf(item))),
            fullText = "${period.label}\n\n这段时间还没有记账。",
            empty = true
        )
    }

    structureRules(b, items)
    compareRules(b, cats, prevTxns, items)
    rhythmRules(b, items)
    actionRules(b, nowMs, unassignedCount, anomalyCount, recurringCount, noTagCount, items)

    val sorted = items.sortedByDescending { it.priority }
    val summary = sorted.take(3)

    val sections = listOf(
        InsightSection(
            "一、这个区间你花了什么",
            sectionLead(b, InsightGroup.STRUCTURE),
            sorted.filter { it.group == InsightGroup.STRUCTURE }
        ),
        InsightSection(
            "二、和上一期比，哪里变了",
            sectionLead(b, InsightGroup.COMPARE),
            sorted.filter { it.group == InsightGroup.COMPARE }
        ),
        InsightSection(
            "三、时间上的三个规律",
            sectionLead(b, InsightGroup.RHYTHM),
            sorted.filter { it.group == InsightGroup.RHYTHM }
        ),
        InsightSection(
            "四、可能记错的那几笔",
            if (anomalyCount > 0) "发现 $anomalyCount 条需要确认" else "没有发现明显异常",
            sorted.filter { it.ruleId == "D4" }
        ),
        InsightSection(
            "五、能马上做的",
            if (sorted.any { it.group == InsightGroup.ACTION }) "按影响从大到小排好了" else "暂时没有待办",
            sorted.filter { it.group == InsightGroup.ACTION }
        )
    )

    return InsightReport(
        periodLabel = period.label,
        items = sorted,
        summary = summary,
        sections = sections,
        fullText = renderFullText(b, sections)
    )
}

// ---------------------------------------------------------------- A 组 · 结构

private fun structureRules(b: StatsBundle, out: MutableList<InsightItem>) {
    val expense = b.expenseCents
    val top = b.expenseCats.firstOrNull()

    // A1 最大分类
    if (top != null && expense > 0L) {
        val pct = pctOf(top.cents, expense)
        if (pct >= 25) {
            out += InsightItem(
                ruleId = "A1",
                group = InsightGroup.STRUCTURE,
                title = "${top.name}占了 $pct%，是最大的支出项",
                reason = "${expenseText(top.cents)}，共 ${top.count} 笔，占本期支出的 $pct%。",
                advice = if (pct >= 40) "单一分类超过 40% 时最值得看看明细：是不是有可以省的一两项。" else "",
                cents = top.cents,
                evidence = InsightEvidence(kind = 1, id = top.id, name = top.name, filter = 1),
                priority = 70
            )
        }
    }

    // A2 Top3 集中度
    if (b.expenseCats.size >= 3 && expense > 0L) {
        val top3 = b.expenseCats.take(3).sumOf { it.cents }
        val pct = pctOf(top3, expense)
        out += InsightItem(
            ruleId = "A2",
            group = InsightGroup.STRUCTURE,
            title = "前三类占了 $pct% 的支出",
            reason = b.expenseCats.take(3).joinToString("、") { it.name } +
                "合计 ${expenseText(top3)}，其余 ${b.expenseCats.size - 3} 类分摊剩下的 ${100 - pct}%。",
            cents = top3,
            priority = 50
        )
    }

    // A3 最大单笔
    if (b.maxExpenseCents > 0L) {
        val pct = pctOf(b.maxExpenseCents, expense)
        out += InsightItem(
            ruleId = "A3",
            group = InsightGroup.STRUCTURE,
            title = "最大的一笔是 " + Money.withSymbol(b.maxExpenseCents),
            reason = buildString {
                append(b.maxExpenseNote.ifBlank { "一笔支出" })
                if (pct > 0) append("，占本期支出的 $pct%")
                append("；本期共 ${b.txnCount} 笔账单，平均每笔 ")
                append(expenseText(if (b.txnCount > 0) expense / b.txnCount else 0L))
                append("。")
            },
            cents = b.maxExpenseCents,
            evidence = InsightEvidence(kind = 0, filter = 1),
            priority = 40
        )
    }

    // A4 收入结构（有收入才说）
    if (b.incomeCents > 0L) {
        val topIncome = b.incomeCats.firstOrNull()
        out += InsightItem(
            ruleId = "A4",
            group = InsightGroup.STRUCTURE,
            title = "收入 " + Money.withSymbol(b.incomeCents) + "，结余 " + Money.withSymbol(b.balanceCents),
            reason = if (topIncome != null) {
                "主要来自「${topIncome.name}」${expenseText(topIncome.cents)}" +
                    "（占收入 ${pctOf(topIncome.cents, b.incomeCents)}%）；" +
                    "本期支出率 ${pctOf(b.expenseCents, b.incomeCents)}%。"
            } else {
                "本期支出率 ${pctOf(b.expenseCents, b.incomeCents)}%。"
            },
            cents = b.incomeCents,
            evidence = InsightEvidence(kind = 0, filter = 2),
            priority = 35
        )
    }

    // A5 口径说明（只有真有钱在退 / 打折 / 收手续费时才出现）
    if (b.refundCents > 0L || b.discountCents > 0L || b.feeCents > 0L) {
        val delta = b.feeCents - b.discountCents - (if (b.refundAsIncome) 0L else b.refundCents)
        out += InsightItem(
            ruleId = "A5",
            group = InsightGroup.STRUCTURE,
            title = "记账金额和统计金额差 " + Money.withSymbol(abs(delta)),
            reason = buildString {
                if (b.refundCents > 0) {
                    append("退款 ").append(Money.withSymbol(b.refundCents))
                    append(if (b.refundAsIncome) "（计入收入）" else "（冲减支出）")
                }
                if (b.discountCents > 0) append("，优惠 ").append(Money.withSymbol(b.discountCents))
                if (b.feeCents > 0) append("，手续费 ").append(Money.withSymbol(b.feeCents))
                append("。所以支出按实付算，不是把记账金额直接相加。")
            },
            cents = abs(delta),
            priority = 20
        )
    }
}

// ---------------------------------------------------------------- B 组 · 对比

private fun compareRules(
    b: StatsBundle,
    cats: List<Category>,
    prevTxns: List<Txn>,
    out: MutableList<InsightItem>
) {
    val prevExpense = b.prevExpenseCents
    val curExpense = b.expenseCents

    // B1 支出环比
    if (prevExpense > 0L) {
        val delta = curExpense - prevExpense
        val pct = pctOf(abs(delta), prevExpense)
        val up = delta > 0
        if (pct >= 10 || abs(delta) >= 50_00L) {
            out += InsightItem(
                ruleId = "B1",
                group = InsightGroup.COMPARE,
                title = if (up) "比上一期多花了 " + Money.withSymbol(delta)
                else "比上一期少花了 " + Money.withSymbol(-delta),
                reason = "本期 ${expenseText(curExpense)}，上一期 ${expenseText(prevExpense)}，" +
                    (if (up) "多了" else "少了") + " $pct%。",
                advice = if (up && pct >= 30) "涨幅超过三成，往下看分类对比找原因。" else "",
                cents = abs(delta),
                evidence = InsightEvidence(kind = 0, filter = 1),
                priority = 80
            )
        }
    }

    // B2 / B3 分类层面涨跌（需要上一期明细）
    if (prevTxns.isNotEmpty()) {
        val prev = b.period.prev
        val prevList = prevTxns.filter {
            it.dateMillis in prev.startMs until prev.endMs && Repository.countsInStats(it)
        }
        val cur = b.expenseCats.associate { it.name to it.cents }
        val old = expenseByParent(prevList, cats)
        val changes = (cur.keys + old.keys).mapNotNull { name ->
            val c = cur[name] ?: 0L
            val p = old[name] ?: 0L
            if (c == p) return@mapNotNull null
            val d = c - p
            // 噪声过滤与老 HouseInsight 一致：不足 20 元、或不足上期的 15%，不值得提
            if (abs(d) < 20_00L) return@mapNotNull null
            if (p > 0 && abs(d).toDouble() / p < 0.15) return@mapNotNull null
            Triple(name, d, p)
        }.sortedByDescending { abs(it.second) }

        changes.firstOrNull { it.second > 0 }?.let { (name, d, p) ->
            out += InsightItem(
                ruleId = "B2",
                group = InsightGroup.COMPARE,
                title = "涨得最多的是「$name」",
                reason = "上一期 ${expenseText(p)}，本期 ${expenseText(p + d)}，" +
                    "多了 ${Money.withSymbol(d)}" + (if (p > 0) "（+${pctOf(d, p)}%）" else "（上期没有）") + "。",
                cents = d,
                priority = 75
            )
        }
        changes.firstOrNull { it.second < 0 }?.let { (name, d, p) ->
            out += InsightItem(
                ruleId = "B3",
                group = InsightGroup.COMPARE,
                title = "降得最多的是「$name」",
                reason = "上一期 ${expenseText(p)}，本期 ${expenseText(p + d)}，" +
                    "少了 ${Money.withSymbol(-d)}" + (if (p > 0) "（${pctOf(d, p)}%）" else "") + "。",
                cents = -d,
                priority = 55
            )
        }
    }

    // B4 结余变化
    if (b.prevIncomeCents > 0L || b.prevExpenseCents > 0L) {
        val prevBal = b.prevIncomeCents - b.prevExpenseCents
        val curBal = b.balanceCents
        if (prevBal != curBal) {
            out += InsightItem(
                ruleId = "B4",
                group = InsightGroup.COMPARE,
                title = "结余" + (if (curBal >= prevBal) "变多了 " else "变少了 ") +
                    Money.withSymbol(abs(curBal - prevBal)),
                reason = "上一期结余 ${Money.withSymbol(prevBal)}，本期 ${Money.withSymbol(curBal)}；" +
                    "收入 ${Money.withSymbol(b.incomeCents)}（上期 ${Money.withSymbol(b.prevIncomeCents)}）。",
                cents = abs(curBal - prevBal),
                priority = 45
            )
        }
    }
}

// ---------------------------------------------------------------- C 组 · 节奏

private fun rhythmRules(b: StatsBundle, out: MutableList<InsightItem>) {
    val days = b.period.dayCount
    if (days <= 0) return

    // C1 记账活跃度
    val pct = b.activeDays * 100 / days
    out += InsightItem(
        ruleId = "C1",
        group = InsightGroup.RHYTHM,
        title = "$days 天里有 ${b.activeDays} 天记了账",
        reason = "覆盖率 $pct%；日均支出 ${expenseText(b.avgPerDayCents)}，" +
            (if (b.activeDays > 0) "有记账的那几天平均 " +
                expenseText(b.expenseCents / b.activeDays) + "。" else "本期没有支出。"),
        priority = 30
    )

    // C2 花得最多的一天
    val peak = b.days.maxByOrNull { it.expenseCents }
    if (peak != null && peak.expenseCents > 0L && b.expenseCents > 0L) {
        val idx = b.days.indexOf(peak)
        val date = b.period.start.plusDays(idx.toLong())
        val p = pctOf(peak.expenseCents, b.expenseCents)
        out += InsightItem(
            ruleId = "C2",
            group = InsightGroup.RHYTHM,
            title = "花钱最多的一天是 ${date.monthValue}月${date.dayOfMonth}日",
            reason = "那天花了 ${Money.withSymbol(peak.expenseCents)}（${peak.count} 笔），" +
                "占本期支出的 $p%。",
            cents = peak.expenseCents,
            priority = 38
        )
    }

    // C3 周末 vs 工作日（按日期判断，不按记账日期猜）
    var weekend = 0L
    var weekday = 0L
    b.days.forEachIndexed { i, d ->
        val date = b.period.start.plusDays(i.toLong())
        val isWeekend = date.dayOfWeek.value >= 6
        if (isWeekend) weekend += d.expenseCents else weekday += d.expenseCents
    }
    if (weekend > 0L && weekday > 0L) {
        val weekendPct = pctOf(weekend, weekend + weekday)
        val weekendDays = (0 until days).count { b.period.start.plusDays(it.toLong()).dayOfWeek.value >= 6 }
        val weekdayDays = days - weekendDays
        val wdAvg = if (weekendDays > 0) weekend / weekendDays else 0L
        val wkAvg = if (weekdayDays > 0) weekday / weekdayDays else 0L
        if (weekendPct >= 45 || weekendPct <= 20) {
            out += InsightItem(
                ruleId = "C3",
                group = InsightGroup.RHYTHM,
                title = if (weekendPct > 50) "钱主要花在周末" else "钱主要花在工作日",
                reason = "周末合计 ${expenseText(weekend)}（占 $weekendPct%），" +
                    "日均 ${Money.withSymbol(wdAvg)}；" +
                    "工作日日均 ${Money.withSymbol(wkAvg)}。",
                cents = weekend,
                priority = 28
            )
        }
    }
}

// ---------------------------------------------------------------- D 组 · 行动

private fun actionRules(
    b: StatsBundle,
    nowMs: Long,
    unassignedCount: Int,
    anomalyCount: Int,
    recurringCount: Int,
    noTagCount: Int,
    out: MutableList<InsightItem>
) {
    val budget = b.budgetCents
    val used = b.budgetUsedCents

    // D1 预算用量
    if (budget > 0L) {
        val pct = pctOf(used, budget)
        if (pct >= 70) {
            out += InsightItem(
                ruleId = "D1",
                group = InsightGroup.ACTION,
                title = "预算已用 $pct%",
                reason = "预算 ${Money.withSymbol(budget)}，已用 ${Money.withSymbol(used)}，" +
                    "还剩 ${Money.withSymbol((budget - used).coerceAtLeast(0L))}。",
                advice = if (pct >= 100) "已经超了，接下来要么控制支出，要么调高预算。" else "按剩余天数摊一下，别在最后几天集中花。",
                cents = used,
                priority = 95
            )
        }
    }

    // D2 预算外推（只在本月且有预算时）
    if (budget > 0L && b.period.kind == com.qingjizhang.app.data.StatsPeriod.MONTH) {
        val (day, daysInMonth) = HouseInsight.today(nowMs)
        HouseInsight.forecast(used, budget, day, daysInMonth)?.let { f ->
            out += InsightItem(
                ruleId = "D2",
                group = InsightGroup.ACTION,
                title = "按这个速度，月底会超 " + Money.withSymbol(f.overspendCents),
                reason = "预测月末支出 ${Money.withSymbol(f.projectedCents)}，" +
                    "比预算多 ${Money.withSymbol(f.overspendCents)}；还剩 ${f.daysLeft} 天。",
                advice = "要么现在收一收，要么把预算调到更贴合实际的数。",
                cents = f.overspendCents,
                priority = 98
            )
        }
    }

    // D3 没选账户
    if (unassignedCount > 0) {
        out += InsightItem(
            ruleId = "D3",
            group = InsightGroup.ACTION,
            title = "有 $unassignedCount 笔支出没选账户",
            reason = "金额已计入统计，但没进任何账户余额，账户页的余额会偏大。",
            advice = "去「补账户」逐笔补一下，或者以后记账时顺手选上。",
            priority = 90
        )
    }

    // D4 异常账单
    if (anomalyCount > 0) {
        out += InsightItem(
            ruleId = "D4",
            group = InsightGroup.ACTION,
            title = "有 $anomalyCount 笔可能记错了",
            reason = "疑似重复扣款或金额明显偏高，看一眼就能确认。",
            advice = "在首页的通知中心逐条查看，确认没问题可以忽略。",
            priority = 88
        )
    }

    // D5 周期记账候选
    if (recurringCount > 0) {
        out += InsightItem(
            ruleId = "D5",
            group = InsightGroup.ACTION,
            title = "有 $recurringCount 笔固定支出可以设成周期记账",
            reason = "同一分类、同一金额每月出现，设好之后会自动补记，不用再手记。",
            advice = "去「周期记账」一键设成规则。",
            priority = 60
        )
    }

    // D6 大额支出占比
    if (b.expenseCents > 0L && b.maxExpenseCents >= 500_00L) {
        val big = b.expenseCents.coerceAtLeast(1L)
        val pct = pctOf(b.maxExpenseCents, big)
        if (pct >= 20) {
            out += InsightItem(
                ruleId = "D6",
                group = InsightGroup.ACTION,
                title = "单笔大额占了两成以上支出",
                reason = "最大一笔 ${Money.withSymbol(b.maxExpenseCents)}，占 $pct%；" +
                    "这类支出对「这个月花了多少」的影响比日常小钱大得多。",
                priority = 25
            )
        }
    }

    // D7 标签覆盖率（只有开了标签功能才可能 > 0）
    if (noTagCount > 0 && b.txnCount > 0) {
        val pct = noTagCount * 100 / b.txnCount
        if (pct >= 50) {
            out += InsightItem(
                ruleId = "D7",
                group = InsightGroup.ACTION,
                title = "$pct% 的账单还没打标签",
                reason = "本期 $noTagCount/${b.txnCount} 笔没有标签，按标签看排行时会漏掉这部分。",
                advice = "常用场景（报销、孩子、宠物）打上标签，以后按标签一筛就出来了。",
                priority = 15
            )
        }
    }
}

// ---------------------------------------------------------------- 文案拼装

private fun sectionLead(b: StatsBundle, group: InsightGroup): String = when (group) {
    InsightGroup.STRUCTURE -> "支出 ${Money.withSymbol(b.expenseCents)}、收入 " +
        Money.withSymbol(b.incomeCents) + "，结余 " + Money.withSymbol(b.balanceCents) + "。"
    InsightGroup.COMPARE -> if (b.prevExpenseCents > 0L) {
        "上一期支出 ${Money.withSymbol(b.prevExpenseCents)}，本期 ${Money.withSymbol(b.expenseCents)}。"
    } else "上一期没有支出记录，暂时没法比。"
    InsightGroup.RHYTHM -> "区间共 ${b.period.dayCount} 天，有 ${b.activeDays} 天记了账。"
    InsightGroup.ACTION -> "下面这几件事做完，账本会更准、更好看。"
}

private fun renderFullText(b: StatsBundle, sections: List<InsightSection>): String = buildString {
    appendLine("${b.ledgerName} · ${b.period.label} 洞察")
    appendLine("支出 ${Money.withSymbol(b.expenseCents)} · 收入 ${Money.withSymbol(b.incomeCents)} · " +
        "结余 ${Money.withSymbol(b.balanceCents)} · 共 ${b.txnCount} 笔")
    appendLine()
    sections.forEach { sec ->
        appendLine("${sec.title}（${sec.lead}）")
        if (sec.items.isEmpty()) {
            appendLine("· 这一组没有需要说明的。")
        } else {
            sec.items.forEach { item ->
                appendLine("· ${item.title}")
                if (item.reason.isNotBlank()) appendLine("  ${item.reason}")
                if (item.advice.isNotBlank()) appendLine("  建议：${item.advice}")
            }
        }
        appendLine()
    }
    append("由 Lumo 本地生成，数据不出手机。")
}

// ---------------------------------------------------------------- 小工具

private fun pctOf(part: Long, total: Long): Int =
    if (total <= 0L) 0 else ((part.toDouble() / total) * 100).roundToInt()

private fun expenseText(cents: Long): String = Money.withSymbol(cents)

/** 上一期按「一级分类名」聚支出，和 [StatsBundle.expenseCats] 的口径对齐 */
private fun expenseByParent(list: List<Txn>, cats: List<Category>): Map<String, Long> {
    val byId = cats.associateBy { it.id }
    fun parentName(id: Long): String {
        val c = byId[id] ?: return "未分类"
        return if (c.parentId != 0L) byId[c.parentId]?.name ?: "未分类" else c.name
    }
    return list.asSequence()
        .filter { it.type == TxnType.EXPENSE }
        .groupBy { parentName(it.categoryId) }
        .mapValues { (_, ts) -> ts.sumOf { Repository.effectiveCents(it) } }
}

/** 供 UI 判断「这一天是几号」这类展示用 */
internal fun LocalDate.dayLabel(): String = "${monthValue}月${dayOfMonth}日"

/** 区间文案（全文页标题用） */
internal fun StatsBundle.insightRangeText(): String =
    DateFmt.isoDate(period.startMs) + " ~ " + DateFmt.isoDate(period.endMs - 1)
