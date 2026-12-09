package com.qingjizhang.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingjizhang.app.data.BalanceForecast
import com.qingjizhang.app.data.BalanceForecaster
import com.qingjizhang.app.ui.components.AmountText
import com.qingjizhang.app.ui.components.GlassPageScaffold
import com.qingjizhang.app.ui.theme.Amber
import com.qingjizhang.app.ui.theme.CardWhite
import com.qingjizhang.app.ui.theme.ContShapes
import com.qingjizhang.app.ui.theme.Expense
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.LocalAppMotion
import com.qingjizhang.app.ui.theme.Radius
import com.qingjizhang.app.ui.theme.Sub
import com.qingjizhang.app.ui.theme.Sub2
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * 余额推演页（v2.99.0 · 09 台账「余额推演图」，08·1.5）。
 *
 * 存根那张卡的三件套照做：**虚线阈值 + 橙线预测曲线 + 拐点标注**。
 * 落点按台账写的「独立页」—— 账户页保持「一行一个账户」的读法，不再往上堆东西，
 * 入口只加一行。
 *
 * 推演口径全部在 [BalanceForecaster]，这一页只负责画。
 */
@Composable
fun BalanceForecastScreen(vm: AppViewModel, onBack: () -> Unit) {
    val net by vm.netWorth.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val txns by vm.txns.collectAsStateWithLifecycle()
    val rules by vm.rules.collectAsStateWithLifecycle()

    val today = remember { LocalDate.now() }
    // ⚠️ nowMillis 不能跟着每秒重算 —— 它只用来判断「哪些周期账单已经落过账」，
    // 进页面那一刻取一次就够；放进 key 里会让整条曲线每次重组都重算一遍
    val nowMillis = remember { System.currentTimeMillis() }
    val forecast = remember(today, nowMillis, net, accounts, txns, rules) {
        BalanceForecaster.build(
            today = today,
            startCents = net.netCents,
            accounts = accounts,
            txns = txns,
            rules = rules,
            nowMillis = nowMillis
        )
    }

    GlassPageScaffold(title = "余额推演", onBack = onBack) { topPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = topPadding, start = 14.dp, end = 14.dp)
                // 底栏是悬浮胶囊不占位，内容仍要从它底下穿过
                .padding(bottom = 96.dp)
        ) {
            SummaryCard(forecast)
            Spacer(Modifier.height(12.dp))
            ChartCard(forecast)
            Spacer(Modifier.height(12.dp))
            BasisCard(forecast)
        }
    }
}

/** 三个数：现在 / 到月末 / 期间最低。存根的三列数字卡在这里落成推演的摘要 */
@Composable
private fun SummaryCard(f: BalanceForecast) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(ContShapes.of(Radius.lg))
            .background(CardWhite)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StatCell("现在", f.startCents, Ink, Modifier.weight(1f))
        StatCell("到${f.end.monthValue}月${f.end.dayOfMonth}日", f.endCents, if (f.endCents < 0) Expense else Ink, Modifier.weight(1f))
        StatCell("期间最低", f.minCents, if (f.minCents < 0) Expense else Ink, Modifier.weight(1f))
    }
}

@Composable
private fun StatCell(label: String, cents: Long, color: Color, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, fontSize = TypeScale.caption, color = Sub)
        Spacer(Modifier.height(3.dp))
        AmountText(cents, color = color, fontSize = TypeScale.title, fontWeight = FontWeight.ExtraBold)
    }
}

/** 阈值虚线 + 橙线预测曲线 + 拐点标注 */
@Composable
private fun ChartCard(f: BalanceForecast) {
    val breach = f.breach
    Column(
        Modifier
            .fillMaxWidth()
            .clip(ContShapes.of(Radius.lg))
            .background(CardWhite)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.ShowChart, contentDescription = null, tint = Amber, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("到月末的净资产走势", fontSize = TypeScale.title, fontWeight = FontWeight.Bold, color = Ink)
        }
        Spacer(Modifier.height(4.dp))
        // 图例：两行小字把「虚线是什么、橙线是什么」说清楚，不靠猜
        Row(verticalAlignment = Alignment.CenterVertically) {
            LegendDot(Sub, dashed = true)
            Text("余额阈值 ${Money.withSymbol(f.thresholdCents)}", fontSize = TypeScale.caption, color = Sub)
            Spacer(Modifier.width(14.dp))
            LegendDot(Amber)
            Text("预测曲线", fontSize = TypeScale.caption, color = Sub)
        }
        Spacer(Modifier.height(12.dp))
        ForecastChart(
            forecast = f,
            modifier = Modifier
                .fillMaxWidth()
                .height(184.dp)
        )
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            Text("今天", fontSize = TypeScale.caption, color = Sub2)
            Spacer(Modifier.weight(1f))
            Text("${f.end.monthValue}月${f.end.dayOfMonth}日", fontSize = TypeScale.caption, color = Sub2)
        }
        if (breach != null) {
            Spacer(Modifier.height(12.dp))
            BreachCallout(f)
        }
    }
}

@Composable
private fun LegendDot(color: Color, dashed: Boolean = false) {
    Canvas(Modifier.size(width = 16.dp, height = 10.dp)) {
        val y = size.height / 2f
        if (dashed) {
            drawLine(
                color,
                Offset(0f, y),
                Offset(size.width, y),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
            )
        } else {
            drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
        }
    }
    Spacer(Modifier.width(5.dp))
}

/** 拐点标注。存根原文：「12月10日扣 Claude 时不够」 */
@Composable
private fun BreachCallout(f: BalanceForecast) {
    val b = f.breach ?: return
    val text = when {
        b.date == f.start -> "现在已经低于阈值（${Money.withSymbol(b.cents)}）"
        b.eventName != null ->
            "${b.date.monthValue}月${b.date.dayOfMonth}日扣「${b.eventName}」时不够"
        else -> "${b.date.monthValue}月${b.date.dayOfMonth}日余额不足"
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(ContShapes.of(Radius.md))
            .background(Expense.copy(alpha = 0.10f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Warning, contentDescription = null, tint = Expense, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, fontSize = TypeScale.body, color = Ink)
    }
}

/** 推演依据 —— 把「这条线怎么来的」写在图下面，别让用户以为是精确预测 */
@Composable
private fun BasisCard(f: BalanceForecast) {
    val daily = f.dailyNetCents
    val dailyText = if (daily < 0) {
        "近 ${BalanceForecaster.HISTORY_DAYS} 天手动记账日均净支出 ${Money.withSymbol(-daily)}"
    } else if (daily > 0) {
        "近 ${BalanceForecaster.HISTORY_DAYS} 天手动记账日均净流入 ${Money.withSymbol(daily)}"
    } else {
        "近 ${BalanceForecaster.HISTORY_DAYS} 天没有手动记账的收支"
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(ContShapes.of(Radius.lg))
            .background(CardWhite)
            .padding(16.dp)
    ) {
        Text("推演依据", fontSize = TypeScale.title, fontWeight = FontWeight.Bold, color = Ink)
        Spacer(Modifier.height(8.dp))
        BasisRow("起点", "当前净资产 ${Money.withSymbol(f.startCents)}（只算计入净资产的账户）")
        Spacer(Modifier.height(6.dp))
        BasisRow("日常", dailyText)
        Spacer(Modifier.height(6.dp))
        BasisRow("固定", if (f.events.isEmpty()) "这个月没有已登记的周期账单" else "已登记 ${f.events.size} 笔周期账单，按各自的日子落下")
        Spacer(Modifier.height(10.dp))
        Text(
            "只推演已登记的周期账单和近三个月的平均节奏。没建规则的房租、临时的大额支出都不会算进去。",
            fontSize = TypeScale.caption,
            color = Sub2
        )
    }
}

@Composable
private fun BasisRow(label: String, text: String) {
    Row {
        Text(label, fontSize = TypeScale.body, color = Sub, modifier = Modifier.width(40.dp))
        Text(text, fontSize = TypeScale.body, color = Ink, modifier = Modifier.weight(1f))
    }
}

/**
 * 自绘折线图。
 *
 * 画法照存根：横轴到月末、**虚线是阈值**、橙线是预测曲线、拐点处一根竖虚线加一个红点。
 * 曲线入场用「从左往右长出来」而不是淡入 —— 淡入看不出走势，长出来才像在推演。
 *
 * 读屏：整张图挂一条 [contentDescription]，把起止与最低点念出来（自绘图表没有可遍历的子节点）。
 */
@Composable
private fun ForecastChart(forecast: BalanceForecast, modifier: Modifier = Modifier) {
    val pts = forecast.points
    // ⚠️ Ink / Sub / Expense 是 @Composable getter，不能在 DrawScope 里读，先取出来
    val gridColor = Sub.copy(alpha = 0.12f)
    val dashColor = Sub.copy(alpha = 0.6f)
    val startDot = Ink
    val breachColor = Expense
    val motion = LocalAppMotion.current
    val reveal = remember(forecast) { Animatable(0f) }
    LaunchedEffect(forecast) {
        reveal.snapTo(0f)
        if (motion.enabled) reveal.animateTo(1f, motion.quick(520)) else reveal.snapTo(1f)
    }
    val desc = remember(forecast) {
        "净资产预测曲线：今天 ${Money.withSymbol(forecast.startCents)}，" +
            "${forecast.end.monthValue}月${forecast.end.dayOfMonth}日预计 ${Money.withSymbol(forecast.endCents)}，" +
            "期间最低 ${Money.withSymbol(forecast.minCents)}" +
            (forecast.breach?.let { "，${it.date.monthValue}月${it.date.dayOfMonth}日跌破阈值" } ?: "")
    }
    Canvas(modifier.semantics { contentDescription = desc }) {
        val n = pts.size
        if (n < 2) return@Canvas
        val lo = minOf(forecast.minCents, forecast.thresholdCents)
        val hi = maxOf(forecast.maxCents, forecast.thresholdCents)
        val span = (hi - lo).coerceAtLeast(1L).toFloat()
        val padY = size.height * 0.08f
        val plotH = size.height - padY * 2f

        fun xOf(i: Int): Float = size.width * i / (n - 1).toFloat()
        fun yOf(cents: Long): Float = size.height - padY - (cents - lo) / span * plotH

        // 网格：三条等距横线，只给走势一个参照，不标刻度（金额在上面三个数里）
        repeat(3) { k ->
            val y = padY + plotH * k / 2f
            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
        }

        // 阈值虚线
        val ty = yOf(forecast.thresholdCents)
        drawLine(
            dashColor,
            Offset(0f, ty),
            Offset(size.width, ty),
            strokeWidth = 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
        )

        // 曲线按 reveal 从左往右长出来
        val upto = ((n - 1) * reveal.value).roundToInt().coerceIn(1, n - 1)
        val line = Path()
        val area = Path()
        area.moveTo(xOf(0), size.height)
        for (i in 0..upto) {
            val x = xOf(i)
            val y = yOf(pts[i].cents)
            if (i == 0) line.moveTo(x, y) else line.lineTo(x, y)
            area.lineTo(x, y)
        }
        area.lineTo(xOf(upto), size.height)
        area.close()
        drawPath(
            area,
            Brush.verticalGradient(
                listOf(Amber.copy(alpha = 0.24f), Amber.copy(alpha = 0f)),
                startY = padY,
                endY = size.height
            )
        )
        drawPath(
            line,
            Amber,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // 拐点：竖虚线 + 红点
        forecast.breach?.let { b ->
            val i = pts.indexOfFirst { it.date == b.date }
            if (i in 0..upto) {
                val p = Offset(xOf(i), yOf(pts[i].cents))
                drawLine(
                    breachColor.copy(alpha = 0.55f),
                    p,
                    Offset(p.x, size.height),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
                )
                drawCircle(breachColor, 4.5.dp.toPx(), p)
            }
        }

        // 起点（今天）与线头
        drawCircle(startDot, 3.dp.toPx(), Offset(xOf(0), yOf(pts[0].cents)))
        drawCircle(Amber, 4.dp.toPx(), Offset(xOf(upto), yOf(pts[upto].cents)))
    }
}

/** 账户页那一行入口用的一句话摘要 */
internal fun forecastEntryHint(): String = "到月末会不会不够"
