package com.qingjizhang.app.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.qingjizhang.app.ui.theme.LocalAppMotion
import androidx.compose.animation.core.Animatable
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.ui.theme.Radius
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.ui.theme.Chevron
import com.qingjizhang.app.ui.theme.Expense
import com.qingjizhang.app.ui.theme.FieldBg
import com.qingjizhang.app.ui.theme.Income
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.Sub
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.util.ReportMonth
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * 环形图/图例的一片。
 * [id] 与 [isAccount] 只服务于「点图例下钻」（F17）：带上被点对象的真实 id 去过滤明细，
 * 不再用名字反查（小类 / 账户名都能对上，也不会重名串数据）。
 *
 * [drillable] = false 只给「其他」这种**多类合并出来的桶**（v2.86.1）。
 * 以前靠 `id == 0` 判断，可 0 同时也是「未分类」桶的 id —— 点「未分类」会跳成
 * 「当期全部账单」，点「其他」也一样，两个都不对。现在分开表达：
 * id = 0 且 drillable = true → 未分类；drillable = false → 不可下钻。
 */
data class DonutSlice(
    val label: String,
    val valueCents: Long,
    val color: Color,
    val id: Long = 0L,
    val isAccount: Boolean = false,
    val drillable: Boolean = true
)

/**
 * 环形图每片的最小可见角度（度）。
 *
 * 6° 在 118dp 的环上约 5dp 弧长，肉眼能看出「有这么一块」，又不会把大块挤变形。
 * 太小（2~3°）仍然像噪点；太大（12°）会让「其他」那种碎片撑得比它还大。
 */
internal const val DONUT_MIN_DEG = 6f

/**
 * 环形图相邻两片之间的**间隙**（度）。v2.56.0，照厘米 `reportDonutSegments(gap = 4f)`。
 *
 * 没有间隙时，两个同色系的相邻分类会连成一片，边界只能靠颜色差分辨 ——
 * 4° 在 118dp 的环上约 4dp 弧长，看着像被切开，又不至于把环打散。
 */
internal const val DONUT_GAP_DEG = 4f

/**
 * 环形图最多画几段（v2.56.0）。超过就截成「Top（n-1）+ 其他」，厘米是 8。
 *
 * 定这个数不是随便取的：调色板 [com.qingjizhang.app.ui.theme.Palette] 正好 8 色，
 * 第 9 段开始循环取色，相邻两段会同色 —— 看图的人会以为是一块。
 */
internal const val DONUT_MAX_SLICES = 8

/**
 * v2.44.0：把各片金额换算成**角度**，保证每片能吃到的都至少 [minDeg] 度。
 *
 * 为什么需要：以前是 `value/total*360` 直接算。一个占比 0.5% 的「话费」只有 1.8°，
 * 在 118dp 的环上约等于 1.5 个像素 —— 视觉上就是**消失了**，可图例里明明列着它，
 * 用户点进去也有数据，于是怀疑是不是环图画错了。
 *
 * 做法（约束型比例分配，收敛式）：
 * 1. 先按金额比例分；
 * 2. 把不足 [minDeg] 的片**钉死**在 [minDeg]，它们的角度从剩余额度里让出来；
 * 3. 剩下的片按原比例**重新分**剩余角度，再检查有没有新掉到 [minDeg] 以下的；
 * 4. 重复到没有新片被钉死为止（每轮至少钉死一片，最多 n 轮）。
 *
 * 守恒：所有片加起来恒等于 [totalDeg]（浮点尾差补到最大的那一片）。
 * 0 或负金额的片恒为 0°——它们本来就不该画。
 *
 * @param values 各片金额（分）。顺序即绘制顺序。
 * @param minDeg 每片保底角度。片数太多（n * minDeg > 360）时自动缩到 360/n，
 *               否则会「保底角度加起来就超一圈」，画出重叠。
 */
internal fun donutSweepAngles(
    values: List<Long>,
    totalDeg: Float = 360f,
    minDeg: Float = DONUT_MIN_DEG,
    gapDeg: Float = DONUT_GAP_DEG
): List<Float> {
    val n = values.size
    if (n == 0) return emptyList()
    val alive = values.indices.filter { values[it] > 0L }
    // 全是 0：平分（调用方通常不会走到，但不留 NaN）
    if (alive.isEmpty()) return List(n) { totalDeg / n }

    // 只有一片时独占整圈、不留缝（厘米同款特判 `if (size == 1) return [0f, 360f]`）。
    // 少了这条，单分类的月份会在环上留一个 4° 的缺口，看着像「还有一块没画出来」。
    if (alive.size == 1) return List(n) { if (values[it] > 0L) totalDeg else 0f }

    // 间隙先扣掉（厘米 `remaining = 360 - n * gap`）：剩下来的才是分给扇区的额度。
    // 用 alive.size 而不是 values.size —— 0 金额的片不画，也就不占缝。
    val usableDeg = (totalDeg - gapDeg * alive.size).coerceAtLeast(0f)

    // 片多到放不下保底角度时，保底角度退化为「平分」
    val floorDeg = minDeg.coerceAtMost(usableDeg / alive.size)
    val pinned = BooleanArray(n)
    val out = FloatArray(n)

    while (true) {
        var fixedSum = 0f
        var freeValue = 0.0
        for (i in 0 until n) {
            when {
                values[i] <= 0L -> Unit                       // 恒 0°，不占额度
                pinned[i] -> fixedSum += floorDeg              // 已钉死
                else -> freeValue += values[i].toDouble()
            }
        }
        val remain = (usableDeg - fixedSum).coerceAtLeast(0f)
        var newlyPinned = false
        for (i in 0 until n) {
            if (values[i] <= 0L) {
                out[i] = 0f
            } else if (pinned[i]) {
                out[i] = floorDeg
            } else {
                val raw = if (freeValue <= 0.0) remain / alive.size
                else (values[i] / freeValue * remain).toFloat()
                if (raw < floorDeg - 0.01f) {
                    pinned[i] = true
                    out[i] = floorDeg
                    newlyPinned = true
                } else {
                    out[i] = raw
                }
            }
        }
        if (!newlyPinned) break
    }

    // 浮点尾差补到最大片，保证「角度和恒等于一圈（减去间隙）」
    val sum = out.sum()
    val tail = usableDeg - sum
    if (kotlin.math.abs(tail) > 0.001f) {
        val big = out.indices.maxByOrNull { out[it] } ?: 0
        out[big] = (out[big] + tail).coerceAtLeast(0f)
    }
    return out.toList()
}

/**
 * 环形图一段弧的起止（度）：绘制与单测共用的纯几何。
 *
 * 与 [donutSweepAngles] 保持一致：0 / 负金额的切片不占角度，也不占间隙——
 * 否则中间夹一个 0 值切片会让后续扇区多空出一段，最后一片还会和第一片重叠。
 */
internal data class DonutArc(val startDeg: Float, val sweepDeg: Float)

internal fun donutArcLayout(
    values: List<Long>,
    progress: Float = 1f,
    totalDeg: Float = 360f,
    minDeg: Float = DONUT_MIN_DEG,
    gapDeg: Float = DONUT_GAP_DEG
): List<DonutArc> {
    val angles = donutSweepAngles(values, totalDeg, minDeg, gapDeg)
    var start = -90f
    return values.indices.map { i ->
        val sweep = angles.getOrElse(i) { 0f } * progress
        val arc = DonutArc(startDeg = start, sweepDeg = sweep)
        start += sweep
        if (values.getOrElse(i) { 0L } > 0L) start += gapDeg * progress
        arc
    }
}

@Composable
fun DonutChart(
    slices: List<DonutSlice>,
    totalCents: Long,
    centerLabel: String,
    modifier: Modifier = Modifier,
    size: Dp = 118.dp,
    ring: Dp = 20.dp
) {
    // v2.13.1step2：读屏也能"看到"这张图——不然视障用户滑过去只听到「图片」
    val donutDesc = buildString {
        append(centerLabel)
        append("，合计 ").append(Money.withSymbol(totalCents))
        append("，共 ").append(slices.size).append(" 项")
        slices.maxByOrNull { it.valueCents }?.let {
            append("，占比最高：").append(it.label).append(" ").append(pct(it.valueCents, totalCents))
        }
    }
    Box(
        modifier = modifier.size(size).clearAndSetSemantics { contentDescription = donutDesc },
        contentAlignment = Alignment.Center
    ) {
        val motion = LocalAppMotion.current
        val donutProgress = remember(motion.level) { Animatable(if (motion.enabled) 0f else 1f) }
        LaunchedEffect(donutProgress, slices) {
            if (motion.enabled && slices.isNotEmpty()) {
                donutProgress.snapTo(0f)
                donutProgress.animateTo(1f, motion.quick(320))
            }
        }

    // v2.44.0：角度不再「比例直接乘 360」——小占比片保底 [DONUT_MIN_DEG] 度，
    // 否则 0.5% 的分类只有 1.8°，在环上就是看不见（图例里却列着，很像画错了）
    Canvas(Modifier.fillMaxSize()) {
            val stroke = ring.toPx()
            val inset = stroke / 2f
            val arcs = donutArcLayout(slices.map { it.valueCents }, donutProgress.value)
            slices.forEachIndexed { index, s ->
                val arc = arcs.getOrNull(index) ?: return@forEachIndexed
                if (arc.sweepDeg > 0f) {
                    drawArc(
                        color = s.color,
                        startAngle = arc.startDeg,
                        sweepAngle = arc.sweepDeg,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = Size(size.toPx() - stroke, size.toPx() - stroke),
                        style = Stroke(width = stroke, cap = StrokeCap.Butt)
                    )
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(centerLabel, fontSize = TypeScale.caption, color = Sub, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            val text = Money.text(totalCents)
            Text(
                text,
                fontSize = if (text.length > 7) TypeScale.caption else TypeScale.body,
                fontWeight = FontWeight.Bold,
                color = Ink,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun LegendList(
    slices: List<DonutSlice>,
    totalCents: Long,
    modifier: Modifier = Modifier,
    onSliceClick: ((DonutSlice) -> Unit)? = null
) {
    Column(modifier) {
        slices.forEach { s ->
            // v2.44.0：图例行换成 PressLens（原来只有 ripple）。可点的行才装手势，
            // 不可点的行传 null 且不开 visualOnly —— 绝不会出现「看起来能点却没反应」
            PressLens(
                modifier = Modifier.fillMaxWidth(),
                shape = ContShapes.of(Radius.sm),
                onClick = onSliceClick?.let { cb -> { cb(s) } }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(s.color))
                Spacer(Modifier.width(8.dp))
                Text(
                    s.label,
                    fontSize = TypeScale.sub,
                    color = Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    Money.text(s.valueCents),
                    fontSize = TypeScale.sub,
                    fontWeight = FontWeight.Bold,
                    color = Ink,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    pct(s.valueCents, totalCents),
                    fontSize = TypeScale.caption,
                    color = Sub,
                    modifier = Modifier.widthIn(min = 34.dp),
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.End
                )
                if (onSliceClick != null) {
                    Icon(
                        androidx.compose.material.icons.Icons.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = Chevron,
                        modifier = Modifier.size(12.dp)
                    )
                }
                }
            }
        }
    }
}

/** 收支对比条（每行可点击下钻） */
@Composable
fun CompareBars(
    rows: List<Triple<String, Long, Color>>,
    modifier: Modifier = Modifier,
    onRowClick: ((Int) -> Unit)? = null
) {
    val max = rows.maxOfOrNull { Math.abs(it.second) }?.coerceAtLeast(1L) ?: 1L
    val compareDesc = buildString {
        append("对比图，共 ").append(rows.size).append(" 项")
        rows.maxByOrNull { Math.abs(it.second) }?.let {
            append("，数值最大：").append(it.first).append(" ").append(Money.withSymbol(Math.abs(it.second)))
        }
    }
    Column(
        modifier = modifier.fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 15.dp)
            .semantics { contentDescription = compareDesc }
    ) {
        rows.forEachIndexed { index, (label, value, color) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (onRowClick != null) Modifier
                            .clip(ContShapes.of(Radius.sm))
                            .clickable { onRowClick(index) }
                        else Modifier
                    )
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, fontSize = TypeScale.body, color = com.qingjizhang.app.ui.theme.Sub2, modifier = Modifier.width(40.dp))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(9.dp)
                        .clip(ContShapes.of(Radius.xs))
                        .background(FieldBg)
                ) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth((Math.abs(value).toFloat() / max).coerceIn(0f, 1f))
                            .clip(ContShapes.of(Radius.xs))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(color.copy(alpha = 0.75f), color)
                                )
                            )
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    Money.text(Math.abs(value)),
                    fontSize = TypeScale.body,
                    fontWeight = FontWeight.Bold,
                    color = color,
                    modifier = Modifier.width(84.dp)
                )
                if (onRowClick != null) {
                    Icon(
                        androidx.compose.material.icons.Icons.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = Chevron,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

/**
 * 面积折线趋势图。
 *
 * v2.55.0：**支持负值**。「每日净消费」是「支出 − 收入」，有收入的日子是负数；
 * 老版本按 `v / max * usableH` 算 y，负值直接落到画布外面被裁掉 ——
 * 折线冲出去再从底下钻回来，看着就是**断层/断线**。
 *
 * 现在按 `[min, max]` 的真实区间线性映射，零线在中间：
 * - 全正 → 区间 `[0, max]`，行为与以前完全一致；
 * - 有负 → 区间 `[min, max]`，零线画一条淡基准线，面积填到零线而不是画布底。
 *
 * 这样每个点都落在画布内，曲线自然连续；也不做任何「按最大值压扁其它点」的处理 ——
 * 比例是线性的，一个月里哪天花得多一眼就能比出来。
 */
@Composable
fun TrendChart(
    values: List<Long>,
    modifier: Modifier = Modifier,
    height: Dp = 104.dp,
    lineColor: Color = Expense,
    /**
     * v2.95.0：数据变化时让曲线从零线「长出来」（#16 曲线增删）。
     *
     * 以前换区间 / 删掉一笔之后，线是**瞬间**跳到新形状的 —— 眼睛抓不到「哪里变了」。
     * 现在按零线做纵向插值：增长 0→1，删除时 1→0（因为列表变短会重建，等于重播一遍）。
     * 小组件与导出图传 false：那些地方是一次性绘制，动画等于永远画在中间帧。
     */
    animate: Boolean = true
) {
    val motion = LocalAppMotion.current
    val grow = remember(animate, motion.level) { Animatable(if (animate && motion.enabled) 0f else 1f) }
    LaunchedEffect(values, grow) {
        if (animate && motion.enabled && values.size > 1) {
            grow.snapTo(0f)
            grow.animateTo(1f, motion.quick(260))
        }
    }
    if (values.size < 2) {
        Box(modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
            Text(
                values.firstOrNull()?.let { "仅一个数据点  ${Money.withSymbol(it)}" } ?: "暂无趋势数据",
                color = Sub,
                fontSize = TypeScale.sub
            )
        }
        return
    }
    // 折线末端圆点用卡片底色镂空：深色下不能写死白色，否则卡片上会冒出一个亮斑
    val dotFill = com.qingjizhang.app.ui.theme.colors.card
    val zeroLine = com.qingjizhang.app.ui.theme.colors.line
    val trendDesc = buildString {
        append("趋势图，共 ").append(values.size).append(" 个数据点")
        append("，最高 ").append(Money.withSymbol(values.max()))
        append("，最低 ").append(Money.withSymbol(values.min()))
    }
    Canvas(modifier.fillMaxWidth().height(height).semantics { contentDescription = trendDesc }) {
        val maxRaw = values.maxOrNull() ?: 0L
        val minRaw = values.minOrNull() ?: 0L
        // 上限 / 下限各自留 15% 余量；全正时下限就是 0（零线贴底，和旧版一致）
        val hi = if (maxRaw > 0L) maxRaw.toFloat() * 1.15f else 1f
        val lo = if (minRaw < 0L) minRaw.toFloat() * 1.15f else 0f
        val span = (hi - lo).coerceAtLeast(1f)
        val padX = 6.dp.toPx()
        val top = 8.dp.toPx()
        val usableH = (size.height - 22.dp.toPx()).coerceAtLeast(1f)
        val step = (size.width - padX * 2) / (values.size - 1)
        fun yOf(v: Float): Float = top + (hi - v) / span * usableH
        val zeroY = yOf(0f)
        // 生长插值：所有点相对零线按 grow 缩放（grow=0 时全部贴在零线上）
        val g = grow.value
        val pts = values.mapIndexed { i, v ->
            val target = yOf(v.toFloat())
            Offset(padX + i * step, zeroY + (target - zeroY) * g)
        }
        val path = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            for (i in 0 until pts.size - 1) {
                val p0 = pts[if (i - 1 < 0) 0 else i - 1]
                val p1 = pts[i]
                val p2 = pts[i + 1]
                val p3 = pts[if (i + 2 > pts.size - 1) pts.size - 1 else i + 2]
                cubicTo(
                    p1.x + (p2.x - p0.x) / 6f, p1.y + (p2.y - p0.y) / 6f,
                    p2.x - (p3.x - p1.x) / 6f, p2.y - (p3.y - p1.y) / 6f,
                    p2.x, p2.y
                )
            }
        }
        // 面积填到**零线**：有负值时零线在中间，填到画布底会把负区间涂成一片，看不出正负
        val area = Path().apply {
            addPath(path)
            lineTo(pts.last().x, zeroY)
            lineTo(pts.first().x, zeroY)
            close()
        }
        drawPath(
            path = area,
            brush = Brush.verticalGradient(
                listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0f)),
                startY = if (lo < 0f) pts.minOf { it.y } else zeroY,
                endY = if (lo < 0f) zeroY else size.height
            )
        )
        // 有负值才需要基准线，否则它就是画布下沿，画了也是多余的一条
        if (lo < 0f) {
            drawLine(
                zeroLine,
                Offset(0f, zeroY),
                Offset(size.width, zeroY),
                strokeWidth = 1.dp.toPx()
            )
        }
        drawPath(path = path, color = lineColor, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        if (values.last() != 0L) {
            drawCircle(dotFill, radius = 4.dp.toPx(), center = pts.last())
            drawCircle(
                lineColor,
                radius = 4.dp.toPx(),
                center = pts.last(),
                style = Stroke(width = 2.4.dp.toPx())
            )
        }
    }
}

@Composable
fun XAxis(labels: List<String>, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        labels.forEach { Text(it, fontSize = TypeScale.caption, color = Sub) }
    }
}

/** 预算虚线的颜色：深浅模式下都可读的暖金色 */
private val BudgetLineColor = Color(0xFFB08A2E)

/**
 * v2.75.1：单调三次插值（Fritsch–Carlson）折线路径。
 *
 * 为什么不用趋势图那套 Catmull-Rom：累计曲线必须**单调不回头**，
 * Catmull-Rom 在「平台 → 跳升」的拐点会过冲，画出一段实际不存在的回落。
 * 这里对每段斜率做 Fritsch–Carlson 限制（`a²+b² > 9` 时按比例收回），
 * 拐点自然圆顺、平台保持平直、跳升不会被拉成假的缓坡。
 */
private fun monotonePath(pts: List<Offset>): Path {
    val n = pts.size
    val path = Path()
    path.moveTo(pts[0].x, pts[0].y)
    if (n < 3) {
        for (i in 1 until n) path.lineTo(pts[i].x, pts[i].y)
        return path
    }
    val dx = FloatArray(n - 1) { pts[it + 1].x - pts[it].x }
    val dy = FloatArray(n - 1) { i -> if (dx[i] == 0f) 0f else (pts[i + 1].y - pts[i].y) / dx[i] }
    val m = FloatArray(n)
    m[0] = dy[0]
    m[n - 1] = dy[n - 2]
    for (i in 1 until n - 1) m[i] = (dy[i - 1] + dy[i]) / 2f
    for (i in 0 until n - 1) {
        if (dy[i] == 0f) {
            // 这一水平段两侧切线归零 → 平台保持平，不会被邻居带出鼓包
            m[i] = 0f
            m[i + 1] = 0f
            continue
        }
        val a = m[i] / dy[i]
        val b = m[i + 1] / dy[i]
        val s = a * a + b * b
        if (s > 9f) {
            val tau = 3f / kotlin.math.sqrt(s)
            m[i] = tau * a * dy[i]
            m[i + 1] = tau * b * dy[i]
        }
    }
    for (i in 0 until n - 1) {
        val h = dx[i]
        path.cubicTo(
            pts[i].x + h / 3f, pts[i].y + m[i] * h / 3f,
            pts[i + 1].x - h / 3f, pts[i + 1].y - m[i + 1] * h / 3f,
            pts[i + 1].x, pts[i + 1].y
        )
    }
    return path
}

/**
 * v2.9.0：月内累计曲线（收入 / 支出两条线 + 预算虚线）。
 *
 * 数据由 `AppViewModel.buildCumulativeSeries` 给出，两条线与当月已过天数等长。
 * 支出累计超过预算时，超出的那一小段描红加粗，让「按这个速度会不会超」一眼可见。
 */
@Composable
fun CumulativeChart(
    cumIncome: List<Long>,
    cumExpense: List<Long>,
    budgetCents: Long,
    modifier: Modifier = Modifier,
    height: Dp = 128.dp
) {
    // 主题色是 @Composable getter，必须在进入 Canvas 之前取出来
    val incomeColor = Income
    val expenseColor = Expense
    val fieldBg = FieldBg
    if (cumExpense.size < 2) {
        Box(modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
            Text("本月累计数据不足", fontSize = TypeScale.sub, color = Sub)
        }
        return
    }
    val cumDesc = buildString {
        append("累计曲线：收入累计 ").append(Money.withSymbol(cumIncome.lastOrNull() ?: 0L))
        append("，支出累计 ").append(Money.withSymbol(cumExpense.lastOrNull() ?: 0L))
        if (budgetCents > 0L) append("，预算 ").append(Money.withSymbol(budgetCents))
    }
    Canvas(modifier.fillMaxWidth().height(height).semantics { contentDescription = cumDesc }) {
        val maxV = maxOf(
            cumExpense.maxOrNull() ?: 0L,
            cumIncome.maxOrNull() ?: 0L,
            budgetCents
        ).toFloat().coerceAtLeast(1f) * 1.12f
        val bottom = size.height - 6.dp.toPx()
        val top = 6.dp.toPx()
        val usable = bottom - top
        val n = cumExpense.size
        val step = size.width / (n - 1).coerceAtLeast(1)

        fun yOf(v: Long): Float = bottom - (v / maxV) * usable
        fun xOf(i: Int): Float = i * step

        // 基线
        drawLine(fieldBg, Offset(0f, bottom), Offset(size.width, bottom), strokeWidth = 1.dp.toPx())

        // 预算虚线
        if (budgetCents > 0L) {
            val by = yOf(budgetCents)
            drawLine(
                BudgetLineColor,
                Offset(0f, by),
                Offset(size.width, by),
                strokeWidth = 1.6.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f))
            )
        }

        // 收入、支出两条折线
        // v2.75.1：从直线改为**单调三次**平滑。累计序列天生是「一段平台 + 一次跳升」，
        // 直连起来就是台阶状（用户反馈「不够缓和」）。不能用趋势图那套 Catmull-Rom：
        // 它会在跳点前后过冲，累计值往回弯是错的；Fritsch–Carlson 限制斜率，保证曲线单调。
        val incomePts = cumIncome.mapIndexed { i, v -> Offset(xOf(i), yOf(v)) }
        val expensePts = cumExpense.mapIndexed { i, v -> Offset(xOf(i), yOf(v)) }

        fun polyline(pts: List<Offset>, color: Color, width: Float) {
            if (pts.size < 2) return
            drawPath(monotonePath(pts), color, style = Stroke(width = width, cap = StrokeCap.Round))
            drawCircle(color, 3.4.dp.toPx(), pts.last())
        }
        polyline(incomePts, incomeColor, 1.8.dp.toPx())
        polyline(expensePts, expenseColor, 2.2.dp.toPx())

        // 超出预算的那一段加粗描红（从预算线与支出线的交点起到末端）
        if (budgetCents > 0L && (cumExpense.lastOrNull() ?: 0L) > budgetCents) {
            val startIdx = cumExpense.indexOfFirst { it > budgetCents }
            if (startIdx >= 0 && startIdx < n - 1) {
                // 用同一条平滑路径裁出后半段，否则加粗描红会和曲线错开
                clipRect(left = xOf(startIdx) - 1.dp.toPx()) {
                    drawPath(
                        monotonePath(expensePts),
                        expenseColor.copy(alpha = 0.55f),
                        style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }
        }
    }
}

/**
 * v2.9.0：逐月收支双柱（按年视图用）。每个月两根：收入（绿）在左、支出（红）在右。
 */
@Composable
fun MonthBars(
    months: List<ReportMonth>,
    modifier: Modifier = Modifier,
    height: Dp = 118.dp,
    /** v2.10.0：点某根柱子/它的槽位 → 回调月份下标（用于下钻该月明细） */
    onBarClick: ((Int) -> Unit)? = null,
    /**
     * v2.95.0：哪一根是「还没过完」的月份（存根 07·3.8 的斜纹预估）。
     *
     * 这个月的数字只统计到今天，画成实色会让人以为「这个月就花了这么点」；
     * 换成斜纹就明确是「还在涨」。null = 全部实色。
     */
    forecastIndex: Int? = null
) {
    if (months.isEmpty()) return
    val incomeColor = Income
    val expenseColor = Expense
    val fieldBg = FieldBg
    // 命中区域按「槽位」而不是柱子本身：柱子很细，手指点不准
    val latestClick by rememberUpdatedState(onBarClick)
    val clickModifier = if (onBarClick == null) Modifier else Modifier.pointerInput(months) {
        detectTapGestures { offset ->
            val width = size.width.toFloat()
            val slot = width / months.size
            if (slot <= 0f) return@detectTapGestures
            val idx = (offset.x / slot).toInt().coerceIn(0, months.size - 1)
            latestClick?.invoke(idx)
        }
    }
    val barsDesc = buildString {
        append("月度柱状图，共 ").append(months.size).append(" 个月")
        months.maxByOrNull { it.expenseCents }?.let {
            append("，支出最高 ").append(it.label).append(" ").append(Money.withSymbol(it.expenseCents))
        }
        months.maxByOrNull { it.incomeCents }?.let {
            append("，收入最高 ").append(it.label).append(" ").append(Money.withSymbol(it.incomeCents))
        }
    }
    Canvas(
        modifier = modifier.fillMaxWidth().height(height)
            .then(clickModifier)
            .semantics {
                contentDescription = barsDesc
                if (onBarClick != null) {
                    customActions = months.mapIndexed { index, month ->
                        CustomAccessibilityAction(
                            "查看${month.label}明细，收入${Money.withSymbol(month.incomeCents)}，支出${Money.withSymbol(month.expenseCents)}"
                        ) {
                            onBarClick(index)
                            true
                        }
                    }
                }
            }
    ) {
        val maxV = months.maxOf { maxOf(it.incomeCents, it.expenseCents) }.coerceAtLeast(1L).toFloat()
        val bottom = size.height - 4.dp.toPx()
        val usable = bottom - 4.dp.toPx()
        val slot = size.width / months.size
        val barW = (slot * 0.26f).coerceAtLeast(2.dp.toPx())
        val corner = CornerRadius(barW / 2f, barW / 2f)
        drawLine(fieldBg, Offset(0f, bottom), Offset(size.width, bottom), strokeWidth = 1.dp.toPx())
        // v2.95.0：幽灵轨 —— 每个月一条全高的极浅柱，宽 = 两根柱 + 中间那道 2dp。
        // 它的作用是给「这个月有多少」一个上界参考，柱子短的时候不至于读成「图没画完」。
        val groupW = barW * 2f + 2.dp.toPx()
        val trackColor = fieldBg.copy(alpha = 0.55f)
        val trackCorner = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        months.forEachIndexed { i, _ ->
            val center = slot * i + slot / 2f
            drawRoundRect(
                trackColor,
                topLeft = Offset(center - groupW / 2f, bottom - usable),
                size = Size(groupW, usable),
                cornerRadius = trackCorner
            )
        }
        months.forEachIndexed { i, m ->
            val center = slot * i + slot / 2f
            val ih = (m.incomeCents / maxV) * usable
            val eh = (m.expenseCents / maxV) * usable
            val forecast = i == forecastIndex
            if (ih > 0.5f) {
                val tl = Offset(center - barW - 1.dp.toPx(), bottom - ih)
                if (forecast) hatchedBar(incomeColor, tl, barW, ih, corner)
                else drawRoundRect(incomeColor, topLeft = tl, size = Size(barW, ih), cornerRadius = corner)
            }
            if (eh > 0.5f) {
                val tl = Offset(center + 1.dp.toPx(), bottom - eh)
                if (forecast) hatchedBar(expenseColor, tl, barW, eh, corner)
                else drawRoundRect(expenseColor, topLeft = tl, size = Size(barW, eh), cornerRadius = corner)
            }
        }
    }
}

/**
 * v2.95.0 · 斜纹柱（「这个月还没过完」）。
 *
 * 底上一层 18% 的色 + 45° 细斜线（5dp 间隔 / 1.2dp 线宽）+ 一圈实色描边。
 * 斜纹是静态的：它表达的是「未完成」，不是「加载中」，动起来语义就错了。
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.hatchedBar(
    color: Color,
    topLeft: Offset,
    w: Float,
    h: Float,
    corner: CornerRadius
) {
    val absPath = Path().apply {
        addRoundRect(
            androidx.compose.ui.geometry.RoundRect(
                androidx.compose.ui.geometry.Rect(topLeft.x, topLeft.y, topLeft.x + w, topLeft.y + h),
                corner
            )
        )
    }
    drawPath(absPath, color.copy(alpha = 0.18f))
    // 斜纹在「柱子本地坐标系」里画：平移到左上角后 clip 一条本地圆角路径，
    // 否则 clipPath 要拿绝对坐标的路径、translate 又会把它整体挪走
    val local = Path().apply {
        addRoundRect(
            androidx.compose.ui.geometry.RoundRect(
                androidx.compose.ui.geometry.Rect(0f, 0f, w, h),
                corner
            )
        )
    }
    translate(topLeft.x, topLeft.y) {
        clipPath(local) {
            var x = -h
            val step = 5.dp.toPx()
            while (x < w + h) {
                drawLine(color, Offset(x, h), Offset(x + h, 0f), 1.2.dp.toPx())
                x += step
            }
        }
    }
    drawPath(absPath, color, style = Stroke(1.dp.toPx()))
}
