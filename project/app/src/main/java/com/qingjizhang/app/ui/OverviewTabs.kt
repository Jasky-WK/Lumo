package com.qingjizhang.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingjizhang.app.data.Category
import com.qingjizhang.app.ui.components.CardBox
import com.qingjizhang.app.ui.components.GravityBubbleChart
import com.qingjizhang.app.ui.components.IconBadge
import com.qingjizhang.app.ui.components.SectionTitle
import com.qingjizhang.app.ui.components.SegSmall
import com.qingjizhang.app.ui.components.barGlass
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.util.ReportCat
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.TxnListSpec
import com.qingjizhang.app.vm.setCatMode
import com.qingjizhang.app.vm.setFlowMode

/**
 * v2.53.0 · 总览页重构为「六个页签」。
 *
 * 照厘米记账的报表页做：**一页只回答一个问题**，每页 2~3 块，不再把九块内容摊成一条长页。
 * ```
 * 总览  金额 hero · 资金去向 · 每日净消费 · 分类/收入/商家排行 · 收支日历
 * 类别  三张彩卡 · 资金去向气泡 · 分类排行
 * 商家  三张彩卡 · 商家 TOP6 柱图 · 全部商家排行
 * 账户  三张彩卡 · 账户明细与流水
 * 标签  三张彩卡 · 标签 TOP6 柱图 · 全部标签排行
 * 趋势  环比 · 区间折线 · 累计 · 月度柱 · 分类逐月
 * ```
 * 这个文件放**页签本体 + 四个新页签**；总览页签复用 [OverviewPane]，趋势页签复用 [TrendPane]。
 */
enum class OverviewTab(val label: String) {
    OVERVIEW("总览"),
    CATEGORY("类别"),
    MERCHANT("商家"),
    ACCOUNT("账户"),
    TAG("标签"),
    TREND("趋势");

    companion object {
        val all = entries.toList()
        fun of(index: Int): OverviewTab = all.getOrElse(index) { OVERVIEW }
    }
}

/**
 * 页签条（v2.54.0：液态玻璃胶囊，和底栏同一族材质）。
 *
 * 之前是「白色容器 + 浅色胶囊」的实心条（厘米的做法），但我们的页面本身就是浅色，
 * 一条实心白条贴在上面会读成「给页签画了个框」，和底栏那颗浮起来的玻璃胶囊完全是两种东西。
 * 现在改成同一族的玻璃：**一颗浮在页面上的胶囊**，选中项是里面一颗玻璃珠。
 *
 * 高度 44dp（底栏约 58dp、右上角图标胶囊 40dp、区间胶囊 32dp）——
 * 一屏里四条玻璃，用高度差表达重要性：页签 > 图标 > 区间。
 *
 * ⚠️ 不能传 backdrop：页签条画在页面图层内部，采样自己所在的图层会让 RenderThread 递归崩掉
 * （v2.22.0 的教训）。走仿制路径，靠 [barGlass] 压低底色的透明度来贴近真玻璃。
 */
@Composable
internal fun SegTabs(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val motion = LocalAppMotion.current
    // 跟手高光：按住页签条时亮斑落在手指下面，和底栏胶囊同一手感（不消费事件）
    val touch = rememberInteractiveGlass()
    Row(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    touch.down(down.position)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        touch.move(ch.position)
                    }
                    touch.release()
                }
            }
            // 面积大，透一点更像玻璃；圆角是 stadium（CircleShape 在长条上按短边取半径）
            // 44dp 高：折射带 13dp（短边 30%），留得住 stadium 的圆角
            .barGlass(
                pointer = touch,
                pointerLight = 0.22f,
                alpha = 0.52f,
                refractionHeight = 13.dp
            )
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        labels.forEachIndexed { index, label ->
            val on = index == selected
            val bg by animateColorAsState(
                targetValue = if (on) Primary.copy(alpha = 0.16f) else Color.Transparent,
                animationSpec = motion.quick(160),
                label = "segTabBg$index"
            )
            val fg by animateColorAsState(
                targetValue = if (on) Primary else Sub,
                animationSpec = motion.quick(160),
                label = "segTabFg$index"
            )
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(bg)
                    .clickable { onSelect(index) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    fontSize = 13.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                    color = fg,
                    maxLines = 1
                )
            }
        }
    }
}

/** 三张彩卡里的一张（厘米叫 SummaryCard） */
internal data class StatCard(
    val title: String,
    val value: String,
    val accent: Color,
    /** 小标题下面那行补充，可为空 */
    val hint: String? = null
)

/**
 * 三张彩色汇总卡（厘米同款）。
 *
 * 底色是**白卡与强调色按 12% 相调**，而不是写死 `#ECFDF5` 这类浅色 ——
 * 我们支持四种主题色和深色模式，写死的浅绿在别的主题下会脏。
 */
@Composable
internal fun StatCardRow(cards: List<StatCard>, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        cards.forEach { card ->
            Column(
                Modifier
                    .weight(1f)
                    .height(74.dp)
                    .clip(RoundedCornerShape(Radius.md))
                    .background(lerp(CardWhite, card.accent, 0.12f))
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    card.title,
                    fontSize = TypeScale.caption,
                    color = card.accent.copy(alpha = 0.85f),
                    maxLines = 1,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    card.value,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = card.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (card.hint != null) {
                    Text(
                        card.hint,
                        fontSize = 10.sp,
                        color = card.accent.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** 竖柱图的一根柱 */
internal data class BarItem(val label: String, val value: Long, val valueText: String)

/**
 * 竖柱图（厘米的「商家支出 TOP 6 / 标签支出分布 TOP 6」）。
 *
 * 柱顶标数值、三条横向网格线、x 轴两行小字。
 * **不做厘米那种 45° 斜标签**：中文商家名斜排后第一根会飘出卡片边界，
 * 而且斜排本身就吃掉一半可视高度；两行 + 省略号在这里更稳。
 */
@Composable
internal fun VBarChart(
    items: List<BarItem>,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 116.dp
) {
    if (items.isEmpty()) return
    val maxV = items.maxOf { it.value }.coerceAtLeast(1L)
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(height)) {
            // 网格线：三等分，不画最底下的轴线
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                repeat(4) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Line.copy(alpha = 0.7f)))
                }
            }
            Row(
                Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                items.forEach { item ->
                    val frac = (item.value.toFloat() / maxV).coerceIn(0.03f, 1f)
                    Column(
                        Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            item.valueText,
                            fontSize = 10.sp,
                            color = Sub2,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Box(
                            Modifier
                                .width(16.dp)
                                .height((height - 20.dp) * frac)
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(color)
                        )
                        Spacer(Modifier.height(3.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items.forEach { item ->
                Text(
                    item.label,
                    fontSize = 10.sp,
                    color = Sub,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    lineHeight = 12.sp,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/**
 * 统一排行行（厘米同款）：图标 · 名称 · 金额(占比) · 笔数与均值 · 进度条。
 *
 * 以前四种排行各写一遍（分类表格 / 标签表格 / 账户行 / 商家行），
 * 行高、字号、进度条粗细都不一样，扫起来就是乱的。现在只有这一个。
 */
@Composable
internal fun RankRow(
    name: String,
    amountText: String,
    pctText: String?,
    subText: String?,
    fraction: Float,
    barColor: Color,
    icon: ImageVector?,
    iconTint: Color,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.sm))
            .clickable { onClick() }
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon ?: Icons.Rounded.Category, iconTint, size = 30.dp, iconSize = 16.dp, radius = 10.dp)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    name,
                    fontSize = TypeScale.body,
                    color = Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.weight(1f))
                Text(
                    amountText,
                    fontSize = TypeScale.body,
                    fontWeight = FontWeight.Bold,
                    color = Ink,
                    maxLines = 1
                )
                if (pctText != null) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        pctText,
                        fontSize = TypeScale.caption,
                        color = Sub,
                        modifier = Modifier.width(34.dp),
                        textAlign = TextAlign.End
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(Radius.xs))
                    .background(Track)
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(Radius.xs))
                        .background(barColor)
                )
            }
            if (subText != null) {
                Spacer(Modifier.height(3.dp))
                Text(
                    subText,
                    fontSize = 10.sp,
                    color = Muted2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(6.dp))
            trailing()
        }
    }
}

/** 排行卡：标题 + 若干行（行太宽时底部给一句备注） */
@Composable
private fun RankCard(
    title: String,
    trailing: String?,
    rows: List<RankRowData>,
    note: String? = null,
    footer: (@Composable () -> Unit)? = null
) {
    if (rows.isEmpty()) return
    SectionTitle(title, trailing = trailing)
    CardBox {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            rows.forEach { row ->
                RankRow(
                    name = row.name,
                    amountText = row.amountText,
                    pctText = row.pctText,
                    subText = row.subText,
                    fraction = row.fraction,
                    barColor = row.barColor,
                    icon = row.icon,
                    iconTint = row.iconTint,
                    onClick = row.onClick
                )
            }
            if (note != null) {
                Spacer(Modifier.height(6.dp))
                Text(note, fontSize = 10.sp, color = Muted2, lineHeight = 14.sp)
            }
            if (footer != null) {
                Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(1.dp).background(Line))
                footer()
            }
        }
    }
}

internal class RankRowData(
    val name: String,
    val amountText: String,
    val pctText: String?,
    val subText: String?,
    val fraction: Float,
    val barColor: Color,
    val icon: ImageVector?,
    val iconTint: Color,
    val onClick: () -> Unit
)

/** 把 [ReportCat] 行批量转成排行行（分类 / 账户 / 商家 / 标签共用） */
internal fun rankRowsOf(
    rows: List<ReportCat>,
    total: Long,
    color: Color,
    iconOf: (ReportCat) -> Pair<ImageVector?, Color>,
    amountOf: (Long) -> String = { "-" + Money.text(it) },
    subOf: (ReportCat) -> String = { "${it.count} 笔" },
    onClick: (ReportCat) -> Unit
): List<RankRowData> {
    if (rows.isEmpty()) return emptyList()
    val maxCents = rows.first().cents.coerceAtLeast(1L)
    val denom = if (total > 0L) total else 1L
    return rows.map { row ->
        val (icon, tint) = iconOf(row)
        RankRowData(
            name = row.name,
            amountText = amountOf(row.cents),
            pctText = String.format(java.util.Locale.CHINA, "%.0f%%", row.cents * 100.0 / denom),
            subText = subOf(row),
            fraction = row.cents.toFloat() / maxCents,
            barColor = color,
            icon = icon,
            iconTint = tint,
            onClick = { onClick(row) }
        )
    }
}

/** 分类排行（大类 / 明细两档），类别页与总览页共用 */
@Composable
internal fun CategoryRankSection(
    vm: AppViewModel,
    onDrillDown: (TxnListSpec) -> Unit,
    subLevel: Boolean,
    income: Boolean = false,
    title: String
) {
    val bundle by vm.statsBundle.collectAsStateWithLifecycle()
    val cats by vm.categories.collectAsStateWithLifecycle()
    val kind by vm.periodKind.collectAsStateWithLifecycle()
    val anchor by vm.anchor.collectAsStateWithLifecycle()
    val rs by vm.rangeStart.collectAsStateWithLifecycle()
    val re by vm.rangeEnd.collectAsStateWithLifecycle()
    val catById = androidx.compose.runtime.remember(cats) { cats.associateBy { it.id } }

    val rows = if (income) bundle.incomeCats else if (subLevel) bundle.expenseSubCats else bundle.expenseCats
    val total = if (income) bundle.incomeCents else bundle.expenseCents
    val color = if (income) Income else Expense
    if (rows.isEmpty()) return
    val filter = if (income) 2 else 1

    RankCard(
        title = title,
        trailing = "TOP ${minOf(rows.size, 8)} · 点一行看明细 ›",
        rows = rankRowsOf(
            rows = rows.take(8),
            total = total,
            color = color,
            iconOf = { r ->
                val c: Category? = catById[r.id]
                categoryIcon(c, r.name) to categoryColor(c, r.name)
            },
            amountOf = { if (income) "+" + Money.text(it) else "-" + Money.text(it) },
            subOf = { r ->
                val avg = if (r.count > 0) r.cents / r.count else 0L
                "${r.count} 笔 · 均 " + Money.withSymbol(avg)
            },
            onClick = { r ->
                onDrillDown(
                    TxnListSpecs.category(
                        kind, anchor, r.id, r.name, "¥" + Money.text(r.cents),
                        rangeStart = rs, rangeEnd = re, filter = filter
                    )
                )
            }
        )
    )
}

// ---------------------------------------------------------------- 类别页

@Composable
internal fun CategoryTab(vm: AppViewModel, onDrillDown: (TxnListSpec) -> Unit) {
    val bundle by vm.statsBundle.collectAsStateWithLifecycle()
    val catMode by vm.catMode.collectAsStateWithLifecycle()
    val flowMode by vm.flowMode.collectAsStateWithLifecycle()
    val kind by vm.periodKind.collectAsStateWithLifecycle()
    val anchor by vm.anchor.collectAsStateWithLifecycle()
    val rs by vm.rangeStart.collectAsStateWithLifecycle()
    val re by vm.rangeEnd.collectAsStateWithLifecycle()

    val top = bundle.expenseSubCats.firstOrNull()
    StatCardRow(
        listOf(
            StatCard("支出", Money.withSymbol(bundle.expenseCents), Expense),
            StatCard("分类数量", "${bundle.expenseCats.size} 个", Primary),
            StatCard(
                "最大支出",
                top?.name ?: "—",
                WarnFg,
                hint = top?.let {
                    String.format(
                        java.util.Locale.CHINA, "%.0f%%",
                        if (bundle.expenseCents > 0) it.cents * 100.0 / bundle.expenseCents else 0.0
                    )
                }
            )
        )
    )

    // 资金去向气泡（厘米：只画前几名，气泡大小表示占比）
    SectionTitle(
        if (flowMode == 1) "资金来源分布" else "资金去向分布",
        trailing = if (bundle.slices.isEmpty()) "这段时间没有记录" else "点气泡看明细 ›"
    )
    CardBox {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(148.dp)) {
                    SegSmall(listOf("支出", "收入"), flowMode) { vm.setFlowMode(it) }
                }
                Spacer(Modifier.weight(1f))
                SegSmall(listOf("大类", "明细"), catMode) { vm.setCatMode(it) }
            }
            Spacer(Modifier.height(12.dp))
            if (bundle.slices.isEmpty()) {
                Box(
                    Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("这段时间没有${bundle.flowLabel}记录", fontSize = TypeScale.body, color = Sub)
                }
            } else {
                GravityBubbleChart(
                    slices = bundle.slices,
                    height = 236.dp,
                    onSliceClick = { id ->
                        bundle.slices.firstOrNull { it.id == id }?.let { slice ->
                        when {
                            slice.isAccount -> onDrillDown(
                                TxnListSpecs.account(
                                    kind, anchor, slice.id, slice.label, "",
                                    rangeStart = rs, rangeEnd = re,
                                    filter = if (flowMode == 1) 2 else 1
                                )
                            )
                            slice.id == 0L -> onDrillDown(
                                TxnListSpecs.period(
                                    kind, anchor, if (flowMode == 1) 2 else 1,
                                    rangeStart = rs, rangeEnd = re
                                )
                            )
                            else -> onDrillDown(
                                TxnListSpecs.category(
                                    kind, anchor, slice.id, slice.label, "",
                                    rangeStart = rs, rangeEnd = re,
                                    filter = if (flowMode == 1) 2 else 1
                                )
                            )
                        }
                        }
                    }
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "气泡大小表示金额占比 · 共 ${bundle.slices.size} 类",
                    fontSize = 10.sp,
                    color = Muted2
                )
            }
        }
    }
    CategoryRankSection(
        vm = vm,
        onDrillDown = onDrillDown,
        subLevel = catMode == 1,
        title = if (catMode == 1) "明细排行" else "分类排行"
    )
}

// ---------------------------------------------------------------- 商家页

@Composable
internal fun MerchantTab(vm: AppViewModel, onDrillDown: (TxnListSpec) -> Unit) {
    val bundle by vm.statsBundle.collectAsStateWithLifecycle()
    val kind by vm.periodKind.collectAsStateWithLifecycle()
    val anchor by vm.anchor.collectAsStateWithLifecycle()
    val rs by vm.rangeStart.collectAsStateWithLifecycle()
    val re by vm.rangeEnd.collectAsStateWithLifecycle()

    val merchantTotal = bundle.merchantCats.sumOf { it.cents }
    val top = bundle.merchantCats.maxByOrNull { it.count }
    StatCardRow(
        listOf(
            StatCard("商家支出", Money.withSymbol(merchantTotal), Expense),
            StatCard("商家数量", "${bundle.merchantCats.size} 家", Primary),
            StatCard(
                "最常光顾",
                top?.name ?: "—",
                WarnFg,
                hint = top?.let { "${it.count} 次" }
            )
        )
    )

    val bars = bundle.merchantCats.take(6)
    if (bars.isNotEmpty()) {
        SectionTitle("商家支出 TOP ${bars.size}", trailing = "柱高按第一名归一")
        CardBox {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                VBarChart(
                    items = bars.map {
                        BarItem(
                            label = it.name,
                            value = it.cents,
                            valueText = Money.short(it.cents)
                        )
                    },
                    color = Primary
                )
            }
        }
        }

    MerchantRankSection(vm = vm, onDrillDown = onDrillDown, title = "全部商家排行")
}

/** 商家排行（商家页与总览页共用） */
@Composable
internal fun MerchantRankSection(
    vm: AppViewModel,
    onDrillDown: (TxnListSpec) -> Unit,
    title: String = "商家支出排行"
) {
    val bundle by vm.statsBundle.collectAsStateWithLifecycle()
    val kind by vm.periodKind.collectAsStateWithLifecycle()
    val anchor by vm.anchor.collectAsStateWithLifecycle()
    val rs by vm.rangeStart.collectAsStateWithLifecycle()
    val re by vm.rangeEnd.collectAsStateWithLifecycle()
    val merchantTotal = bundle.merchantCats.sumOf { it.cents }
    val storeTint = Primary
    RankCard(
        title = title,
        trailing = "共 ${bundle.merchantCats.size} 家 · 点一行看明细 ›",
        rows = rankRowsOf(
            rows = bundle.merchantCats.take(12),
            total = merchantTotal,
            color = Primary,
            iconOf = { Icons.Rounded.Storefront to storeTint },
            amountOf = { "-" + Money.text(it) },
            subOf = { r ->
                val avg = if (r.count > 0) r.cents / r.count else 0L
                "消费 ${r.count} 笔 · 客单 " + Money.withSymbol(avg)
            },
            onClick = { r ->
                onDrillDown(
                    TxnListSpecs.merchant(
                        kind, anchor, r.name, filter = 1,
                        rangeStart = rs, rangeEnd = re
                    )
                )
            }
        )
    )
}

// ---------------------------------------------------------------- 账户页

@Composable
internal fun AccountTab(vm: AppViewModel, onDrillDown: (TxnListSpec) -> Unit) {
    val bundle by vm.statsBundle.collectAsStateWithLifecycle()
    val kind by vm.periodKind.collectAsStateWithLifecycle()
    val anchor by vm.anchor.collectAsStateWithLifecycle()
    val rs by vm.rangeStart.collectAsStateWithLifecycle()
    val re by vm.rangeEnd.collectAsStateWithLifecycle()
    val accById by vm.accountById.collectAsStateWithLifecycle()

    val net = bundle.incomeCents - bundle.expenseCents
    StatCardRow(
        listOf(
            StatCard("总流入", "+" + Money.withSymbol(bundle.incomeCents), Income),
            StatCard("总流出", "-" + Money.withSymbol(bundle.expenseCents), Expense),
            StatCard(
                "净变化",
                (if (net >= 0) "+" else "") + Money.withSymbol(net),
                if (net >= 0) Income else Expense
            )
        )
    )

    // 两个维度各自一份，按账户 id 合并成一行「流入 / 流出」
    data class Flow(val id: Long, val name: String, val out: Long, val inc: Long, val count: Int)
    val flows = androidx.compose.runtime.remember(bundle) {
        val map = LinkedHashMap<Long, Flow>()
        bundle.accountCats.forEach {
            map[it.id] = Flow(it.id, it.name, it.cents, map[it.id]?.inc ?: 0L, it.count)
        }
        bundle.accountIncomeCats.forEach {
            val old = map[it.id]
            map[it.id] = Flow(it.id, it.name, old?.out ?: 0L, it.cents, (old?.count ?: 0) + it.count)
        }
        map.values.sortedByDescending { it.out + it.inc }
    }
    if (flows.isEmpty()) {
        Text(
            "这段时间没有账户流水",
            fontSize = TypeScale.body,
            color = Sub,
            modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
            textAlign = TextAlign.Center
        )
        return
    }
    val maxV = flows.maxOf { it.out + it.inc }.coerceAtLeast(1L)

    var hasCredit = false
    SectionTitle("账户明细与流水", trailing = "共 ${flows.size} 个账户 · 点一行看明细 ›")
    CardBox {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            flows.take(12).forEach { f ->
                val account = accById[f.id]
                val typeText = account?.type?.takeIf { it.isNotBlank() } ?: "账户"
                val isCredit = typeText.contains("信用") || typeText.contains("信用卡")
                if (isCredit) hasCredit = true
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(Radius.sm))
                        .clickable {
                            onDrillDown(
                                TxnListSpecs.account(
                                    kind, anchor, f.id, f.name, "",
                                    rangeStart = rs, rangeEnd = re, filter = 0
                                )
                            )
                        }
                        .padding(vertical = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            f.name,
                            fontSize = TypeScale.body,
                            fontWeight = FontWeight.SemiBold,
                            color = Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        val delta = f.inc - f.out
                        Text(
                            (if (delta >= 0) "净 +" else "净 -") + Money.text(kotlin.math.abs(delta)),
                            fontSize = TypeScale.sub,
                            fontWeight = FontWeight.Bold,
                            color = if (delta >= 0) Income else Expense
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "$typeText · ${f.count} 笔",
                            fontSize = 10.sp,
                            color = Muted2,
                            maxLines = 1
                        )
                        Spacer(Modifier.weight(1f))
                        if (f.inc > 0L) {
                            Text("入 " + Money.short(f.inc), fontSize = 10.sp, color = Income)
                            Spacer(Modifier.width(6.dp))
                        }
                        if (f.out > 0L) {
                            Text("出 " + Money.short(f.out), fontSize = 10.sp, color = Expense)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    // 双色条：绿=流入、红=流出，按最大账户归一
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(Radius.xs))
                            .background(Track)
                    ) {
                        Row(Modifier.fillMaxSize()) {
                            Box(
                                Modifier
                                    .weight(f.out.toFloat().coerceAtLeast(0.0001f))
                                    .fillMaxHeight()
                                    .background(Expense.copy(alpha = 0.8f))
                            )
                            Box(
                                Modifier
                                    .weight(f.inc.toFloat().coerceAtLeast(0.0001f))
                                    .fillMaxHeight()
                                    .background(Income.copy(alpha = 0.8f))
                            )
                            val rest = (maxV - f.out - f.inc).coerceAtLeast(0L)
                            if (rest > 0L) Box(Modifier.weight(rest.toFloat()).fillMaxHeight())
                        }
                    }
                }
            }
            if (hasCredit) {
                // 只有存在信用卡时才提一句，避免每一行都重复
                Spacer(Modifier.height(4.dp))
                Text(
                    "信用卡的「出」是本期消费，「入」是还款到账",
                    fontSize = 10.sp,
                    color = Muted2
                )
            }
        }
    }
}

// ---------------------------------------------------------------- 标签页

@Composable
internal fun TagTab(vm: AppViewModel, onDrillDown: (TxnListSpec) -> Unit) {
    val bundle by vm.statsBundle.collectAsStateWithLifecycle()
    val kind by vm.periodKind.collectAsStateWithLifecycle()
    val anchor by vm.anchor.collectAsStateWithLifecycle()
    val rs by vm.rangeStart.collectAsStateWithLifecycle()
    val re by vm.rangeEnd.collectAsStateWithLifecycle()

    StatCardRow(
        listOf(
            StatCard("已标记支出", Money.withSymbol(bundle.taggedExpenseCents), Primary),
            StatCard("活跃标签", "${bundle.tagCats.size} 个", Income),
            StatCard("未标记支出", Money.withSymbol(bundle.untaggedExpenseCents), WarnFg)
        )
    )

    val bars = bundle.tagCats.take(6)
    if (bars.isNotEmpty()) {
        SectionTitle("标签支出分布 TOP ${bars.size}", trailing = "柱高按第一名归一")
        CardBox {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                VBarChart(
                    items = bars.map {
                        BarItem(it.name, it.cents, Money.short(it.cents))
                    },
                    color = Income
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "同一笔账单可包含多个标签，标签金额不可直接相加",
                    fontSize = 10.sp,
                    color = Muted2,
                    lineHeight = 14.sp
                )
            }
        }
        }

    val tagTint = Income
    RankCard(
        title = "全部标签排行",
        trailing = "共 ${bundle.tagCats.size} 个 · 点一行看明细 ›",
        rows = rankRowsOf(
            rows = bundle.tagCats.take(12),
            total = bundle.taggedExpenseCents.coerceAtLeast(bundle.expenseCents),
            color = Income,
            iconOf = { Icons.Rounded.Sell to tagTint },
            amountOf = { "-" + Money.text(it) },
            subOf = { r ->
                val avg = if (r.count > 0) r.cents / r.count else 0L
                "${r.count} 笔 · 均 " + Money.withSymbol(avg)
            },
            onClick = { r ->
                onDrillDown(
                    TxnListSpecs.tagInRange(
                        kind, anchor, r.name, filter = 1,
                        rangeStart = rs, rangeEnd = re
                    )
                )
            }
        )
    )
}
