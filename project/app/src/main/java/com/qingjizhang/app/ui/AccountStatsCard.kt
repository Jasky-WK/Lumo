package com.qingjizhang.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.qingjizhang.app.data.Account
import com.qingjizhang.app.data.CreditCard
import com.qingjizhang.app.data.CreditSummary
import com.qingjizhang.app.data.Repository
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.ui.components.CardBox
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.Money
import java.time.LocalDate
import java.time.YearMonth
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * 单账户统计卡（v2.41.0 · 总清单 §4.2）。
 *
 * 明细页原来只有「逐月流水 + 累计三个数字」。用户真正想知道的三个问题它都答不上：
 * ① 这卡这期刷了多少、还能刷多少；② 最近花钱是不是变猛了；③ 余额是在往上还是往下。
 * 这块卡就是为了把这三个问题前置到页面上，逐月流水仍是主体（往下滚就是）。
 *
 * 所有数据都是从传入的 [txns] 现算，不新建统计口径 ——
 * 与总览同一条铁律：别写第二套口径。
 *
 * v2.48.0：**默认收起**。这一块是全页最高的卡（14 天柱 + 半年来余额折线），
 * 摊开之后「逐月流水」被推到第二屏 —— 而流水才是这页的主体。
 * 收起时只留一行：本月支出 + 环比，想看细节点一下。
 */
@Composable
internal fun AccountStatsCard(
    account: Account,
    txns: List<Txn>,
    balanceCents: Long,
    modifier: Modifier = Modifier,
    defaultExpanded: Boolean = false
) {
    val today = remember { LocalDate.now() }
    val credit = remember(account, txns) { CreditCard.summary(account, txns, today) }
    val motion = LocalAppMotion.current
    // 每个账户各自记住展开状态：切到另一个账户时不继承上一个的
    var open by rememberSaveable(account.id) { mutableStateOf(defaultExpanded) }
    val arrow by animateFloatAsState(
        targetValue = if (open) 180f else 0f,
        animationSpec = motion.rotate(),
        label = "statsCardArrow"
    )

    Column(modifier.fillMaxWidth()) {
        if (credit != null) {
            CreditSummaryCard(credit)
            Spacer(Modifier.height(12.dp))
        }

        // ---------------- 花钱节奏：近 14 天 ----------------
        val days = remember(today) { (13 downTo 0).map { today.minusDays(it.toLong()) } }
        val perDay = remember(txns, days, account.id) {
            days.map { d ->
                val s = DateFmt.toMillis(d)
                val e = DateFmt.toMillis(d.plusDays(1))
                txns.filter {
                    it.accountId == account.id && it.type == TxnType.EXPENSE &&
                        it.dateMillis in s until e && Repository.countsInStats(it)
                }.sumOf { Repository.effectiveCents(it) }
            }
        }

        // 本月 vs 上月（同一个账户）
        val thisMonth = YearMonth.from(today)
        val lastMonth = thisMonth.minusMonths(1)
        val monthSum = remember(txns, thisMonth, account.id) {
            fun sum(ym: YearMonth): Long {
                val s = DateFmt.toMillis(ym.atDay(1))
                val e = DateFmt.toMillis(ym.plusMonths(1).atDay(1))
                return txns.filter {
                    it.accountId == account.id && it.type == TxnType.EXPENSE &&
                        it.dateMillis in s until e && Repository.countsInStats(it)
                }.sumOf { Repository.effectiveCents(it) }
            }
            sum(thisMonth) to sum(lastMonth)
        }
        val (curMonth, prevMonth) = monthSum

        // 期末余额（近 6 个月）：余额 = 当前余额 − 该月末之后的所有变化
        val balances = remember(txns, balanceCents, today, account.id) {
            (5 downTo 0).map { back ->
                val ym = YearMonth.from(today).minusMonths(back.toLong())
                val end = DateFmt.toMillis(ym.plusMonths(1).atDay(1))
                val future = txns.filter { it.dateMillis >= end }
                balanceCents - (Repository.accountDeltas(future)[account.id] ?: 0L)
            }
        }

        CardBox {
            Column(
                Modifier
                    .padding(14.dp)
                    // 高度变化走抽屉弹簧：卡片收放和全息卡抽出是同一套手感
                    .animateContentSize(motion.drawer())
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(ContShapes.of(Radius.sm))
                        .clickable { open = !open },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "这个账户",
                        fontSize = TypeScale.section,
                        fontWeight = FontWeight.Bold,
                        color = Ink
                    )
                    Spacer(Modifier.width(8.dp))
                    // 收起时也得看得见最要紧的那个数，否则「收纳」等于「藏起来」
                    Text(
                        "-" + Money.text(curMonth),
                        fontSize = TypeScale.sub,
                        fontWeight = FontWeight.Bold,
                        color = Expense
                    )
                    Spacer(Modifier.weight(1f))
                    if (prevMonth > 0L) {
                        val pct = (curMonth - prevMonth) * 100.0 / prevMonth
                        val up = pct >= 0
                        Text(
                            "本月比上月 " + (if (up) "+" else "") +
                                String.format(java.util.Locale.CHINA, "%.0f%%", pct),
                            fontSize = TypeScale.caption,
                            fontWeight = FontWeight.SemiBold,
                            color = if (curMonth > prevMonth) Expense else Income
                        )
                    } else if (curMonth > 0L) {
                        // 上月没有数据：不写「+100%」这种假数字
                        Text("上月无支出", fontSize = TypeScale.caption, color = Muted2)
                    }
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = if (open) "收起" else "展开",
                        tint = Sub,
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer { rotationZ = arrow }
                    )
                }

                if (!open) return@Column

                Spacer(Modifier.height(12.dp))

                Row {
                    MiniStat("本月支出", "-" + Money.text(curMonth), Expense, Modifier.weight(1f))
                    MiniStat(
                        "日均支出",
                        Money.text((curMonth / maxOf(today.dayOfMonth, 1))),
                        Sub2,
                        Modifier.weight(1f)
                    )
                    MiniStat(
                        "近 14 天",
                        Money.text(perDay.sum()),
                        Sub2,
                        Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(14.dp))

                // 14 天支出柱
                val maxDay = perDay.maxOrNull()?.coerceAtLeast(1L) ?: 1L
                Row(
                    Modifier.fillMaxWidth().height(64.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    perDay.forEachIndexed { i, v ->
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight((v.toFloat() / maxDay).coerceIn(0.04f, 1f))
                                .clip(ContShapes.of(Radius.xs))
                                .background(
                                    if (i == perDay.lastIndex) Expense
                                    else Expense.copy(alpha = 0.34f)
                                )
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth()) {
                    Text(
                        days.first().let { "${it.monthValue}/${it.dayOfMonth}" },
                        fontSize = TypeScale.caption,
                        color = Muted2
                    )
                    Spacer(Modifier.weight(1f))
                    Text("今天", fontSize = TypeScale.caption, color = Muted2)
                }

                Spacer(Modifier.height(14.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
                Spacer(Modifier.height(12.dp))

                // 余额趋势
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("近半年余额", fontSize = TypeScale.caption, color = Sub)
                    Spacer(Modifier.weight(1f))
                    Text(
                        Money.text(balanceCents),
                        fontSize = TypeScale.sub,
                        fontWeight = FontWeight.Bold,
                        color = if (balanceCents < 0) Expense else Ink
                    )
                }
                Spacer(Modifier.height(8.dp))
                BalanceSparkline(balances, Modifier.fillMaxWidth().height(56.dp))
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth()) {
                    Text("6 个月前", fontSize = TypeScale.caption, color = Muted2)
                    Spacer(Modifier.weight(1f))
                    Text("本月", fontSize = TypeScale.caption, color = Muted2)
                }
            }
        }
    }
}

/** 信用卡摘要：本期账单 / 可用额度 / 距还款日 */
@Composable
private fun CreditSummaryCard(credit: CreditSummary) {
    CardBox {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("本期账单", fontSize = TypeScale.caption, color = Sub)
                Spacer(Modifier.weight(1f))
                Text(
                    DateFmt.isoDate(DateFmt.toMillis(credit.statementStart)) + " ~ " +
                        DateFmt.isoDate(DateFmt.toMillis(credit.statementEnd) - 1),
                    fontSize = TypeScale.caption,
                    color = Muted2
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                Money.text(credit.statementCents),
                fontSize = TypeScale.large,
                fontWeight = FontWeight.Bold,
                color = Ink
            )
            Spacer(Modifier.height(10.dp))
            Row {
                MiniStat(
                    "可用额度",
                    credit.availableCents?.let { Money.text(it) } ?: "未设额度",
                    if ((credit.availableCents ?: 1L) < 0) Expense else Income,
                    Modifier.weight(1f)
                )
                MiniStat("未出账", Money.text(credit.pendingCents), Sub2, Modifier.weight(1f))
                MiniStat(
                    if (credit.daysToDue == null) "还款日"
                    else if (credit.daysToDue <= 0) "今天还款" else "距还款",
                    when {
                        credit.daysToDue == null -> "未设置"
                        credit.daysToDue <= 0 -> "0 天"
                        else -> "${credit.daysToDue} 天"
                    },
                    if ((credit.daysToDue ?: 99) <= 3) Expense else Sub2,
                    Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, fontSize = TypeScale.caption, color = Sub)
        Spacer(Modifier.height(3.dp))
        Text(
            value,
            fontSize = TypeScale.sub,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1
        )
    }
}

/**
 * 余额迷你折线。自己画而不是复用 `TrendChart`：那个按 `max` 归一，
 * 余额为负时会把线画到画布外面；这里按 [min, max] 归一，负数余额也能看出来。
 */
@Composable
private fun BalanceSparkline(values: List<Long>, modifier: Modifier = Modifier) {
    val lineColor = if ((values.lastOrNull() ?: 0L) < 0L) Expense else Primary
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        val minV = values.min().toFloat()
        val maxV = values.max().toFloat()
        val span = (maxV - minV).coerceAtLeast(1f)
        val padY = 4.dp.toPx()
        val usableH = size.height - padY * 2
        val step = size.width / (values.size - 1)
        val pts = values.mapIndexed { i, v ->
            Offset(i * step, padY + (1f - (v - minV) / span) * usableH)
        }
        val line = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
        }
        val area = Path().apply {
            addPath(line)
            lineTo(pts.last().x, size.height)
            lineTo(pts.first().x, size.height)
            close()
        }
        drawPath(
            area,
            brush = Brush.verticalGradient(
                listOf(lineColor.copy(alpha = 0.22f), Color.Transparent)
            )
        )
        drawPath(line, color = lineColor, style = Stroke(width = 2.dp.toPx()))
        drawCircle(lineColor, radius = 3.dp.toPx(), center = pts.last())
    }
}
