package com.qingjizhang.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.ui.barStretchAxes
import com.qingjizhang.app.ui.theme.ClampedFontScale
import com.qingjizhang.app.ui.theme.IsDarkTheme
import com.qingjizhang.app.ui.theme.IsNeumorph
import com.qingjizhang.app.ui.theme.Bg
import com.qingjizhang.app.ui.theme.FieldBg
import com.qingjizhang.app.ui.theme.neuSunken
import com.qingjizhang.app.ui.theme.LocalAppMotion
import com.qingjizhang.app.ui.theme.Primary
import com.qingjizhang.app.ui.theme.rememberInteractiveGlass
import com.qingjizhang.app.ui.theme.PrimaryText
import com.qingjizhang.app.ui.theme.Sub
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt
import com.qingjizhang.app.ui.theme.TypeScale

/**
 * v2.70.0 · **底栏同款的分段切换条**。
 *
 * 之前项目里有两套分段条，样式和手感都不一样：
 * - `components.SegTabs`：玻璃底板 + `PrimaryBg` 色块（报销 / 应收应付 / 周期 / 分类在用）；
 * - `ui.SegTabs`：玻璃底板 + 44dp 自绘跟手光斑（总览六页签）。两者都不会动。
 *
 * 用户要的是「和底栏一样的手感」：**选中块是一颗会滑的珠子，拖动时整条按速度拉长压扁，
 * 松手弹回**。底栏那套在 `AppRoot.BottomBar`，但它和「路由 + 图标 + 珠子采样底栏图层」
 * 绑在一起，抽不出来；这里按同一套参数重写一遍纯文字的版本：
 *
 * | 细节 | 取值 | 来源 |
 * |---|---|---|
 * | 珠子跟随 | 拖动时直接写实时位置（零延迟） | 底栏 `dragXPx` |
 * | 松手吸附 | `spring(ζ=0.78, K=MediumLow)` | 底栏 `pillX.animateTo` |
 * | 点击滑行 | `tween(260)` | 底栏 `PILL_SLIDE_MS` |
 * | 拖动拉宽 | 珠子 `scaleX = 1.03` | 底栏 `pillStretch` |
 * | 惯性拉伸 | 速度低通 0.7/0.3 → `barStretchAxes` | 底栏 v2.44 / v2.56 |
 * | 跟手光斑 | `barGlass(pointer = touch)` | 顶栏那族材质 |
 *
 * 两条差异（页面内 vs 屏幕底）：
 * 1. **不做「阴影 ⇄ 玻璃珠」的材质互变**。底栏的珠子采的是「已经模糊过的底栏」，
 *    页面里没有可采的图层（采自己 = RenderThread 崩，v2.22 的教训），
 *    所以选中块直接做成一颗常驻的浅色玻璃片。少一层动画，换来的稳定性更重要。
 * 2. 拉伸原点用**中心**而不是底边：底栏贴着屏幕下沿，以底边为原点才不会飘起来；
 *    分段条在页面中间，以中心缩放才对称。
 *
 * @param height 控件高度（= 玻璃短边，材质浓度由 [barGlass] 从这个值算）
 * @param fontSize 文字字号。6 页签那种窄段传 13sp，2 段传 14sp。
 * @param slot v2.71.0：**底下的槽色**。白卡 / 白色弹窗里必须传（一般是 `FieldBg`），
 *   否则玻璃的白膜和背景差不到 4 个色阶，整条读成「什么都没有」。传了之后白膜自动压淡到 0.30。
 *   页面灰底上可以不传。
 */
@Composable
fun GlassSegBar(
    items: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    fontSize: TextUnit = TypeScale.body,
    shape: Shape = CircleShape,
    slot: Color? = null
) {
    if (items.isEmpty()) return
    val motion = LocalAppMotion.current
    val dark = IsDarkTheme
    // v2.75.0：新拟态下分段条不做玻璃，改成「内凹槽 + 凸起珠」——
    // 玻璃的白膜压在同色底上只剩一层灰，选中的珠子会直接消失。
    val neu = IsNeumorph
    val accent = Primary
    val onFg = PrimaryText
    val offFg = Sub

    // 珠子：浅色是「一块压在玻璃上的白」，深色是「一层薄薄的白光」。
    // 珠子里再叠 6% 品牌色，选中态才和主题色有关系 —— 纯白珠在四种主题下都像 iOS。
    val pillFill = when {
        neu && dark -> Bg.copy(alpha = 0.96f)
        neu -> Color(0xFFF6F9FC)
        dark -> Color.White.copy(alpha = 0.13f)
        else -> Color.White.copy(alpha = 0.92f)
    }
    val pillSheen = Color.White.copy(alpha = if (dark) 0.05f else 0.75f)
    val pillEdge = if (dark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.035f)

    val touch = rememberInteractiveGlass()
    val pillX = remember { Animatable(0f) }
    // 拖动中的实时位置：手势作用域是 restricted 挂起，不能在里面 snapTo，只能写普通状态
    val dragPx = remember { mutableStateOf<Float?>(null) }
    val dragging = remember { mutableStateOf(false) }
    // 松手后先锁落点，等 selected 真的变过来再释放，避免「先弹回原地再滑过去」
    var settleIdx by remember { mutableStateOf<Int?>(null) }
    // 惯性拉伸的原始速度（归一化），只在拖动中喂给动画
    val stretchRaw = remember { mutableFloatStateOf(0f) }
    val stretch by animateFloatAsState(
        targetValue = if (dragging.value && motion.enabled) stretchRaw.floatValue else 0f,
        animationSpec = motion.track(),
        label = "segBarStretch"
    )

    val curSelected by rememberUpdatedState(selected)
    val selectState = rememberUpdatedState(onSelect)

    BoxWithConstraints(modifier.fillMaxWidth().height(height)) {
        val density = LocalDensity.current
        val insetPx = with(density) { 4.dp.toPx() }
        // 槽宽按「去掉左右 4dp 呼吸」算，和底栏一样与内容对齐
        val slotPx = ((with(density) { maxWidth.toPx() } - insetPx * 2f) / items.size)
            .coerceAtLeast(1f)
        val idx = selected.coerceIn(0, items.lastIndex)
        val idxState = rememberUpdatedState(idx)

        // 位置只有一个出口：不拖动时永远吸到「落点 / 当前项」
        LaunchedEffect(dragging.value, idx, settleIdx, slotPx) {
            if (dragging.value) return@LaunchedEffect
            var hadDrag = false
            dragPx.value?.let {
                pillX.snapTo(it)
                dragPx.value = null
                hadDrag = true
            }
            val target = slotPx * (settleIdx ?: idx)
            if (hadDrag) {
                pillX.animateTo(target, motion.tabSettle())
            } else {
                pillX.animateTo(target, motion.quick(260))
            }
        }
        // 首次组合直接到位，不让珠子从第一格滑进来
        LaunchedEffect(slotPx) {
            if (!dragging.value) pillX.snapTo(slotPx * (settleIdx ?: idx))
        }
        // 兜底：拖回原项时 idx 不变，落点锁得自己释放
        LaunchedEffect(settleIdx) {
            if (settleIdx != null) {
                delay(600)
                settleIdx = null
            }
        }

        // 拖动中按珠子位置算「预览选中项」：只有跨槽才通知重组
        val activeIdx by remember(slotPx, items.size) {
            derivedStateOf {
                if (!dragging.value) {
                    idxState.value
                } else {
                    val x = dragPx.value ?: pillX.value
                    ((x + slotPx / 2f) / slotPx).roundToInt().coerceIn(0, items.size - 1)
                }
            }
        }
        // 拖动时珠子被「拽」宽一点（只动 glass 层，不动布局）
        val pillStretch by animateFloatAsState(
            targetValue = if (dragging.value) 1.03f else 1f,
            animationSpec = motion.settle(),
            label = "segPillStretch"
        )

        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val (sx, sy) = barStretchAxes(stretch)
                    scaleX = sx
                    scaleY = sy
                    transformOrigin = TransformOrigin(0.5f, 0.5f)
                }
                // v2.71.0：槽画在 graphicsLayer **之后** —— 这样它和玻璃一起被拉伸，
                // 不会出现「珠子在动、槽不动」的穿帮
                .then(
                    when {
                        neu -> Modifier.neuSunken(radius = height / 2, fill = slot ?: FieldBg)
                        slot != null -> Modifier.background(slot, shape)
                        else -> Modifier
                    }
                )
                .pointerInput(items.size, slotPx) {
                    if (slotPx <= 0f) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        touch.down(down.position)
                        var moved = false
                        var abandoned = false
                        var lastX = down.position.x
                        var lastT = down.uptimeMillis
                        var vel = 0f
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) break
                            if (!moved && !abandoned) {
                                val dxTotal = ch.position.x - down.position.x
                                val dyTotal = ch.position.y - down.position.y
                                val slop = viewConfiguration.touchSlop
                                if (abs(dxTotal) > slop || abs(dyTotal) > slop) {
                                    // 只接管**明显横向**的手势：否则列表里想上下滚，
                                    // 手指稍微斜一点就会被分段条吃掉（1.2 是留给斜滑的余量）
                                    if (abs(dxTotal) > abs(dyTotal) * 1.2f) {
                                        moved = true
                                        dragging.value = true
                                    } else {
                                        abandoned = true
                                    }
                                }
                            }
                            if (moved) {
                                // 先算速度再更新 lastX —— 顺序反了 dx 恒为 0，拉伸永远不出现
                                val dx = ch.position.x - lastX
                                val dt = (ch.uptimeMillis - lastT).coerceAtLeast(1L)
                                vel = vel * 0.7f + (dx / dt) * 0.3f
                                stretchRaw.floatValue = (vel * 0.09f).coerceIn(-0.09f, 0.09f)
                                touch.move(ch.position)
                                dragPx.value = (ch.position.x - insetPx - slotPx / 2f)
                                    .coerceIn(0f, slotPx * (items.size - 1))
                                ch.consume()
                            }
                            lastX = ch.position.x
                            lastT = ch.uptimeMillis
                        }
                        touch.release()
                        stretchRaw.floatValue = 0f
                        if (moved) {
                            val picked = ((lastX - insetPx) / slotPx).roundToInt()
                                .coerceIn(0, items.size - 1)
                            settleIdx = picked
                            dragging.value = false
                            if (picked != curSelected) selectState.value(picked)
                        }
                    }
                }
                .then(
                    if (neu) Modifier
                    else Modifier.barGlass(
                        height = height,
                        shape = shape,
                        pointer = touch,
                        // 有槽时把白膜压淡，否则槽的灰被盖掉、整条消失在卡片里
                        fallbackAlpha = if (slot != null && !dark) 0.30f else null
                    )
                )
        ) {
            // ① 选中珠
            Box(
                Modifier
                    .offset { IntOffset(((dragPx.value ?: pillX.value) + insetPx).roundToInt(), 0) }
                    .width(with(density) { slotPx.toDp() })
                    .height(height - 8.dp)
                    .align(Alignment.CenterStart)
                    .graphicsLayer { scaleX = pillStretch }
                    .drawBehind {
                        val r = CornerRadius(size.height / 2f)
                        // v2.71.0：白珠压在浅灰槽上只差三四个色阶，读出来是「槽里有个白点」。
                        // 垫一层内缩的软影 + 一圈 0.6dp 细边，珠子才真的浮起来 ——
                        // 底栏那颗珠子靠真折射和挤压表达形状，页面里没有折射源，只能靠影子补。
                        if (!dark) {
                            val inset = 0.8.dp.toPx()
                            drawRoundRect(
                                color = Color.Black.copy(alpha = 0.05f),
                                topLeft = Offset(inset, inset * 2f),
                                size = Size(size.width - inset * 2f, size.height - inset * 2f),
                                cornerRadius = r
                            )
                        }
                        drawRoundRect(pillFill, cornerRadius = r)
                        // 品牌色薄薄一层，让「选中」在四种主题下都能读出来
                        drawRoundRect(accent.copy(alpha = if (dark) 0.10f else 0.07f), cornerRadius = r)
                        // 上亮下暗 = 一颗凸起的片子
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                0f to pillSheen,
                                0.55f to Color.Transparent,
                                1f to pillEdge
                            ),
                            cornerRadius = r
                        )
                        drawRoundRect(
                            color = if (dark) {
                                Color.White.copy(alpha = 0.10f)
                            } else {
                                Color.Black.copy(alpha = 0.05f)
                            },
                            cornerRadius = r,
                            style = Stroke(width = 0.6.dp.toPx())
                        )
                    }
            )

            // ② 文字（点击交给这一层；外面只负责横向拖动）
            Row(
                Modifier.fillMaxSize().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEachIndexed { i, label ->
                    val on = i == activeIdx
                    val fg by animateColorAsState(
                        targetValue = if (on) onFg else offFg,
                        animationSpec = motion.quick(160),
                        label = "segFg$i"
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            // 不要涟漪：玻璃底上半透明的波纹会糊成一块灰。
                            // 读屏语义：页签角色 + 选中态，读屏可播报「xx，已选中，标签页」。
                            .selectable(
                                selected = on,
                                role = Role.Tab,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { selectState.value(i) },
                        contentAlignment = Alignment.Center
                    ) {
                        // v2.74.0：条高写死 32~44dp，系统字体放大后这行字会被切 —— 文字单独锁一档
                        ClampedFontScale {
                            Text(
                                label,
                                fontSize = fontSize,
                                fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                                color = fg,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}
