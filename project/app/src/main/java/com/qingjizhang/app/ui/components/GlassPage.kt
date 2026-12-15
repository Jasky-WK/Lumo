package com.qingjizhang.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.qingjizhang.app.ui.theme.Bg
import com.qingjizhang.app.ui.theme.LocalGlassLocked
import com.qingjizhang.app.ui.theme.LocalGlassPerf
import com.qingjizhang.app.ui.theme.PageBackgroundLayer
import com.qingjizhang.app.ui.theme.PerfPolicy
import com.qingjizhang.app.ui.theme.PerfScene
import com.qingjizhang.app.ui.theme.pageBackdropLayer
import com.qingjizhang.app.ui.theme.rememberPageGlassBackdrop

/**
 * 二级页统一骨架（v2.64.0）：**钉住的玻璃顶栏 + 从它下面穿过的滚动内容**。
 *
 * ## 为什么要有这个
 * v2.63 之前只有首页 / 账户 / 总览三个主页面有顶栏模糊，二级页（设置、预算中心、攒钱、
 * 账单列表…）各写各的：有的顶栏跟着内容一起滚走（设置页滑两屏就不知道自己在哪），
 * 有的只有一层纯色 `BackTopBar`，内容从标题底下穿过去时是硬生生的重叠。
 * 同一件事在 8 个页面有 8 种做法 —— 这就是用户说的「UI 不统一」。
 *
 * ## 三层结构（与首页同一套，别自己再写一遍）
 * ```
 * Box
 * ├─ 内容层：调用方给的滚动容器，挂 pageBackdropLayer（录制自己的像素）
 * └─ chrome 层：模糊带 + 同色雾 + BackTopBar + [TopChromeFade] 透明留白
 * ```
 * ⚠️ `LocalBarGlassBackdrop` 只 provide 给 chrome 层。下发到内容层 = 自己采自己 = native 崩（无堆栈）。
 *
 * ⚠️ 雾必须在模糊之上。反过来（先雾后糊）白膜会被再糊一次，整条发灰。
 *
 * @param content 收到顶栏总高度（含渐隐带），调用方把它作为滚动容器的 `padding(top = )`。
 */
@Composable
fun GlassPageScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    /**
     * v3.0.1-beta7：这一页属于哪种性能场景（见 [PerfPolicy]）。
     * 长列表传 [PerfScene.LongList] —— 顶栏玻璃先砍折射，省一次全屏采样。
     */
    perfScene: PerfScene = PerfScene.Detail,
    content: @Composable (topPadding: Dp) -> Unit
) {
    val bg = Bg
    val backdrop = rememberPageGlassBackdrop(bg)
    // v2.67.0：页面从屏幕顶起笔，chrome 含状态栏高度 —— 初始值直接算上它，
    // 否则第一帧内容会少让 32dp、被 onSizeChanged 修正时抖一下
    val statusInsets = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    var chromeHeight by remember { mutableStateOf(statusInsets + 76.dp) }
    val density = LocalDensity.current
    val fadePx = with(density) { TopChromeFade.toPx() }

    Box(modifier.fillMaxSize().background(bg)) {
        // 内容层：自己录一层，顶栏玻璃才有东西可采
        // v3.0.1-beta8：底图必须画在**这一层里面** —— 顶栏玻璃采样的是这里的录制结果。
        // 放在外层（beta7 的写法）会让顶栏区域采不到图，往下拉时出现「顶栏一条纯色、下面有图」的断层
        Box(Modifier.fillMaxSize().pageBackdropLayer(backdrop)) {
            PageBackgroundLayer(bg)
            content(chromeHeight)
        }

        // chrome 层
        // v3.0.1-beta7：顶栏玻璃按场景分档（长列表先砍折射），只作用于 chrome，
        // 内容层不受影响 —— 内容层本来就没有玻璃
        // 手动锁定三档时不套场景策略（长列表也保持用户选的完整档）
        val basePerf = LocalGlassPerf.current
        val lockedPerf = LocalGlassLocked.current
        CompositionLocalProvider(
            LocalBarGlassBackdrop provides backdrop,
            LocalGlassPerf provides PerfPolicy.levelFor(perfScene, basePerf, lockedPerf)
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .zIndex(1f)
                    .onSizeChanged { chromeHeight = with(density) { it.height.toDp() } }
            ) {
                // ① 模糊（下沿渐变到 0）
                Box(Modifier.matchParentSize().topBarBlur())
                // ② 同色雾：压住模糊、保证标题对比。浓度与首页一致，末尾留一段渐隐到 0
                Box(
                    Modifier
                        .matchParentSize()
                        .drawBehind {
                            // v2.67.0：chrome 从屏幕第一行开始（状态栏也在里面），
                            // 所以这层雾是「状态栏 → 标题 → 渐隐」一条连续渐变，中间没有交界。
                            val barH = (size.height - fadePx).coerceAtLeast(0f)
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0f to bg.copy(alpha = 0.86f),
                                    0.45f to bg.copy(alpha = 0.76f),
                                    1f to bg.copy(alpha = 0.58f)
                                ),
                                size = Size(size.width, barH)
                            )
                            drawRect(
                                brush = Brush.verticalGradient(
                                    // v2.66.0：0.78 处归零，最后一段纯透明（同 Common.TopBar）
                                    0f to bg.copy(alpha = 0.58f),
                                    0.45f to bg.copy(alpha = 0.20f),
                                    BarGlassTailEnd to Color.Transparent,
                                    1f to Color.Transparent
                                ),
                                topLeft = Offset(0f, barH),
                                size = Size(size.width, fadePx)
                            )
                        }
                )
                // ③ 返回栏 + 透明渐隐带
                Column(Modifier.fillMaxWidth()) {
                    BackTopBar(title = title, onBack = onBack, scrim = false, actions = actions)
                    Spacer(Modifier.height(TopChromeFade))
                }
            }
        }
    }
}
