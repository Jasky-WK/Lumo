package com.qingjizhang.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.sin
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingjizhang.app.data.HeatMetric
import com.qingjizhang.app.ui.components.*
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.DayStat
import com.qingjizhang.app.vm.openTxnList
import java.time.LocalDate
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * v2.32.0：总览页「日历」视图段 —— 原来的收支日历页 + 报表页的记账热力图。
 *
 * 这两块本来就是同一个东西的两种密度（一天一格，一个有数、一个只有颜色深浅），
 * 合并后由区间条的「按年」决定形态：
 * - 按日 / 按月 / 自定义 → **月历格子**（高亮区间覆盖的日子）
 * - 按年 → **近一年热力图**（365 天独立口径，与所选年无关 —— 这是它唯一的意义）
 *
 * 月历固定按月看：它回答的是「这个月哪天花得多」，跟「最近 7 天」这种窗口没有关系，
 * 所以这里只取区间锚点 [_anchor] 所在的月份，不跟着区间长度变。
 */
@Composable
internal fun CalendarPane(
    vm: AppViewModel,
    onDrillDown: (com.qingjizhang.app.vm.TxnListSpec) -> Unit
) {
    val kind by vm.periodKind.collectAsStateWithLifecycle()
    val anchor by vm.anchor.collectAsStateWithLifecycle()

    if (kind == 2) {
        HeatPane(vm)
        return
    }

    val calendar by vm.calendarMonth.collectAsStateWithLifecycle()
    val ledgerId by vm.currentLedgerId.collectAsStateWithLifecycle()
    val today = LocalDate.now()
    val month = anchor.withDayOfMonth(1)
    val days = calendar?.daysFor(ledgerId, month)
    if (days == null) {
        Text("正在读取${month.monthValue}月账单…", fontSize = TypeScale.sub, color = Sub)
        return
    }

    val income = days.sumOf { it.incomeCents }
    val expense = days.sumOf { it.expenseCents }
    // v2.31.0：笔数只算「计入收支」的（总笔数 - 互转 / 借贷 / 不计收支），
    // 与概览数字带、排行视图的「共 N 笔」是同一个口径；
    // 格子里的圆点仍然只要有账单就亮（那是「这天有没有记账」，不是统计）。
    val count = days.sumOf { it.count - it.otherCount }
    val balance = income - expense

    val total = month.lengthOfMonth()
    val lead = month.withDayOfMonth(1).dayOfWeek.value - 1   // 周一为一周起始
    val rows = calendarGridRows(month)

    // v2.24：本月「繁忙阈值」= 非零支出日的 P95（最近秩法）。
    // 用最大值当分母的话，一笔房租就能把整月其余日子压成近白，
    // 「这个月哪天花得多」直接看不出来。
    val monthBusy = remember(days) {
        val nz = days.map { it.expenseCents }.filter { it > 0L }.sorted()
        if (nz.isEmpty()) 0L
        else nz[Math.floor((nz.size - 1) * 0.95).toInt().coerceIn(0, nz.size - 1)]
    }

    // 本月合计
    CardBox {
        Column(Modifier.padding(16.dp)) {
            Text(DateFmt.periodLabel(1, month) + " 整月合计", fontSize = TypeScale.caption, color = Sub)
            Spacer(Modifier.height(7.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    if (balance < 0) "-¥" else "¥",
                    fontSize = TypeScale.title,
                    color = Ink,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    Money.text(kotlin.math.abs(balance)),
                    fontSize = TypeScale.hero,
                    fontWeight = FontWeight.Bold,
                    color = if (balance < 0) Expense else Ink
                )
            }
            Row(Modifier.fillMaxWidth().padding(top = 13.dp)) {
                CalStat("收入", "+" + Money.text(income), Income, Modifier.weight(1f))
                CalStat("支出", "-" + Money.text(expense), Expense, Modifier.weight(1f))
                CalStat("账单笔数", "$count 笔", Ink, Modifier.weight(1f))
            }
        }
    }
    Spacer(Modifier.height(12.dp))

    // 月历 —— v2.95.0 加了两层「玻璃日历」的底：
    // ① 水波焦散（存根 07·3.7 的 `water.frag`）：三条对比度极低的涟漪，16 秒一周慢慢漂；
    // ② 超大幽灵月份数字：190sp / 8%，压在左上角、被格子盖住 —— 它给这张卡一个底色锚点，
    //    成本只有一次文字绘制，比任何装饰图都便宜。
    // 没做的部分：把卡换成真玻璃（28dp 圆角 + 半透明白格）。我们的格子用**底色深浅**
    // 表达「这天花了多少」（v2.24 热力分档），换成统一半透明白就丢了这个信息，
    // 所以只借它的底纹与幽灵数字，不动格子的语义。
    CardBox {
        Box(Modifier.fillMaxWidth().clip(ContShapes.card(16.dp))) {
            WaterCaustics(Modifier.matchParentSize())
            Text(
                month.monthValue.toString(),
                fontSize = GhostMonthSize,
                fontWeight = FontWeight.ExtraBold,
                color = Ink.copy(alpha = 0.055f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .clearAndSetSemantics {}
                    .offset(x = (-4).dp, y = (-34).dp)
            )
        Column(Modifier.padding(horizontal = 8.dp, vertical = 10.dp)) {
            Row(Modifier.fillMaxWidth()) {
                listOf("一", "二", "三", "四", "五", "六", "日").forEach {
                    Text(
                        "周$it",
                        fontSize = TypeScale.caption,
                        color = Sub,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f).padding(vertical = 4.dp)
                    )
                }
            }
            for (r in 0 until rows) {
                Row(Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
                    for (c in 0 until 7) {
                        val dayNum = r * 7 + c - lead + 1
                        if (dayNum in 1..total) {
                            val stat = days.getOrNull(dayNum - 1) ?: DayStat(dayNum)
                            val date = month.withDayOfMonth(dayNum)
                            CalDayCell(
                                stat = stat,
                                date = date,
                                isToday = date == today,
                                // v2.24：基准从「本月最高单日」改成「本月非零日的 P95」，
                                // 和近一年热力图用同一口径（见 HeatmapData）
                                busyExpense = monthBusy,
                                modifier = Modifier.weight(1f),
                                onClick = { onDrillDown(TxnListSpecs.day(date)) }
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        }
    }

    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CalLegendDot(Expense, "当天支出")
        Spacer(Modifier.width(14.dp))
        CalLegendDot(Income, "当天收入")
        Spacer(Modifier.width(14.dp))
        CalLegendDot(Sub, "仅互转 / 借贷")
    }
    Text(
        "浅蓝底 = 当天有账单，点日期看当天全部账单；月历固定按月看，与上方区间长度无关",
        fontSize = TypeScale.caption,
        color = Sub,
        modifier = Modifier.padding(top = 8.dp)
    )
}

/**
 * 近一年热力图（按年形态）。
 *
 * ⚠️ 走 [AppViewModel.heatmap] 自己的 365 天窗口，**绝不能复用它上面的区间取数**
 * ——按日模式下那个窗口只有 7 天，铺 365 格会全白（v2.24.0 踩过）。
 */
@Composable
private fun HeatPane(vm: AppViewModel) {
    val heatmap by vm.heatmap.collectAsStateWithLifecycle()
    var heatMetric by remember { mutableStateOf(HeatMetric.AMOUNT) }

    // v2.64.0：标题走 SubtitleTitle（四套小标题样式生效），右侧分段用 trailing 槽位
    SubtitleTitle(
        text = "近一年记账热力图",
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 16.dp, bottom = 7.dp),
        trailing = {
            // v2.71.0：底栏同款分段条。只有 124dp 宽，字号压到 caption，
            // 拉伸幅度在这个宽度上不明显，但材质和手感先跟全站统一。
            GlassSegBar(
                items = listOf("金额", "笔数"),
                selected = if (heatMetric == HeatMetric.AMOUNT) 0 else 1,
                onSelect = { idx -> heatMetric = if (idx == 0) HeatMetric.AMOUNT else HeatMetric.COUNT },
                modifier = Modifier.width(124.dp),
                height = 30.dp,
                fontSize = TypeScale.caption
            )
        }
    )
    CardBox {
        HeatmapChart(
            model = heatmap,
            metric = heatMetric,
            onDayClick = { vm.openTxnList(TxnListSpecs.day(it)) },
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        )
    }
    Text(
        "固定看今天往前 365 天，与所选区间无关；颜色越深表示当天花得越多（或笔数越多）",
        fontSize = TypeScale.caption,
        color = Muted2,
        modifier = Modifier.padding(top = 10.dp, start = 4.dp)
    )
}

@Composable
private fun CalStat(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, fontSize = TypeScale.caption, color = Sub)
        Spacer(Modifier.height(3.dp))
        Text(value, fontSize = TypeScale.body, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
private fun CalLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(8.dp)
                .clip(ContShapes.of(Radius.xs))
                .background(color)
        )
        Spacer(Modifier.width(5.dp))
        Text(label, fontSize = TypeScale.caption, color = Sub)
    }
}

@Composable
private fun CalDayCell(
    stat: DayStat,
    date: LocalDate,
    isToday: Boolean,
    busyExpense: Long,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    // v2.24 热力分档：ratio = 当天支出 / 繁忙阈值（P95），四等分取档，
    // level = clamp(floor(ratio*4), 0, 3) + 1，P95 及以上统一最深——
    // 与档案 05 §3.2 的 levelOf 一致，也和近一年热力图同一套颜色语义。
    // 用单色（支出红）深浅而不是红绿渐变：记账语境里绿色容易被读成「省钱」。
    val level = if (busyExpense > 0L && stat.expenseCents > 0L) {
        val ratio = stat.expenseCents.toFloat() / busyExpense.toFloat()
        (Math.min(3.0, Math.floor(ratio * 4.0))).toInt() + 1
    } else if (stat.expenseCents > 0L) 4 else 0
    val heat = when (level) {
        1 -> Expense.copy(alpha = 0.10f)
        2 -> Expense.copy(alpha = 0.24f)
        3 -> Expense.copy(alpha = 0.42f)
        4 -> Expense.copy(alpha = 0.64f)
        else -> Color.Transparent
    }
    val bg = when {
        heat != Color.Transparent -> heat
        isToday -> PrimaryBg
        stat.hasData -> FieldBg
        else -> Color.Transparent
    }
    Column(
        modifier = modifier
            .heightIn(min = 50.dp)
            .clip(ContShapes.of(Radius.md))
            .background(bg)
            .then(if (stat.hasData) Modifier.clickable(onClickLabel = "查看当日明细", onClick = onClick) else Modifier)
            .clearAndSetSemantics { contentDescription = dayDescription(date, stat, isToday) },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(5.dp))
        Text(
            stat.day.toString(),
            fontSize = TypeScale.sub,
            fontWeight = if (isToday || stat.hasData) FontWeight.Bold else FontWeight.Normal,
            color = if (isToday) Primary else Ink
        )
        if (stat.expenseCents > 0L) {
            Text("-" + compactYuan(stat.expenseCents), fontSize = TypeScale.caption, color = Expense, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (stat.incomeCents > 0L) {
            Text("+" + compactYuan(stat.incomeCents), fontSize = TypeScale.caption, color = Income, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (stat.expenseCents == 0L && stat.incomeCents == 0L && stat.otherCount > 0) {
            Text("${stat.otherCount} 笔", fontSize = TypeScale.caption, color = Sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** 月历需要的周行数（周一开头）：4 / 5 / 6 行，跨月边界只取决于该月第一天与天数。 */
internal fun calendarGridRows(month: LocalDate): Int {
    val first = month.withDayOfMonth(1)
    val lead = first.dayOfWeek.value - 1
    return (lead + month.lengthOfMonth() + 6) / 7
}

/**
 * 日历格子里的紧凑金额。
 *
 * v2.95.0：补上**千位档**（存根 07·3.8 的 `4.4k` / `1.4k`）。
 * 以前 1000~9999 是写全的（`4400`），格子里四位数字会把日期挤瘦；
 * 现在 1000 以上先缩 k，过万再缩 w —— 三种长度都控制在 4 个字符内。
 */
internal fun compactYuan(cents: Long): String {
    val yuan = cents / 100.0
    return when {
        cents in 1L..99L -> "<1"
        yuan >= 10000 -> String.format(java.util.Locale.US, "%.1fw", yuan / 10000).replace(".0w", "w")
        yuan >= 1000 -> String.format(java.util.Locale.US, "%.1fk", yuan / 1000).replace(".0k", "k")
        else -> Math.round(yuan).toString()
    }
}

/** 幽灵月份数字的字号。**装饰层，不属于正文档位** —— 别在别处照抄这个数 */
private val GhostMonthSize = 190.sp

internal fun dayDescription(date: LocalDate, stat: DayStat, isToday: Boolean): String = buildString {
    if (isToday) append("今天，")
    append("${date.year}年${date.monthValue}月${date.dayOfMonth}日")
    if (!stat.hasData) {
        append("，无账单")
        return@buildString
    }
    append("，共${stat.count}笔")
    if (stat.expenseCents != 0L) append("，支出${Money.withSymbol(stat.expenseCents)}")
    if (stat.incomeCents != 0L) append("，收入${Money.withSymbol(stat.incomeCents)}")
    if (stat.otherCount > 0) append("，其中${stat.otherCount}笔不计收支")
}

/**
 * 日历卡上的水波焦散（存根 07·3.7）。
 *
 * v2.95 是三条正弦曲线慢漂的近似；**v2.99.0 换成真 shader**（两层 Voronoi 焦散 + 四条方向波），
 * 见 `ui/theme/WaterCaustics.kt`：API ≥ 33 走 AGSL，26~32 与动效关闭档回落原来的正弦近似。
 */
