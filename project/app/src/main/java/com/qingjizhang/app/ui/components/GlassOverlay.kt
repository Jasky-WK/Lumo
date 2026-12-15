package com.qingjizhang.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.qingjizhang.app.ui.theme.AppMotionLevel
import com.qingjizhang.app.ui.theme.GlassLevel
import com.qingjizhang.app.ui.theme.GlassShapes
import com.qingjizhang.app.ui.theme.LocalAppColors
import com.qingjizhang.app.ui.theme.LocalAppMotion
import com.qingjizhang.app.ui.theme.LocalGlassLocked
import com.qingjizhang.app.ui.theme.LocalGlassPerf
import com.qingjizhang.app.ui.theme.PerfPolicy
import com.qingjizhang.app.ui.theme.PerfScene
import com.qingjizhang.app.ui.theme.liquidGlass

/**
 * 浮层专用的真折射采样源（v2.26.0）。
 *
 * ### 为什么需要第二个 CompositionLocal
 *
 * `LocalGlassBackdrop` 被**故意锁死为 null**（v2.22.1 血泪教训）：页面内的控件画在
 * NavHost 那块 layer **内部**，一旦拿到它，就变成「图层里的东西采样包含自己的图层」
 * → 采样递归 → RenderThread 在 native 层崩，Java 层抓不到堆栈。
 *
 * 但**浮层画在那块 layer 外面**（`AppRoot` 里 NavHost 的兄弟节点，和底栏 / FAB 同一层），
 * 采样它是完全安全的 —— 底栏和 FAB 从 v2.17.1 起就一直这么干。
 *
 * 所以这里另开一个 local：**只在 [GlassOverlay] 的内容里 provide**，
 * 页面主体永远读不到它（读到的还是 null）。名字分开是刻意的 ——
 * 谁要是把它误 provide 到全局，至少不会和那个被锁死的 local 混为一谈。
 *
 * 用法：浮层里的 [GlassButton] / [GlassSlider] 不传 `backdrop` 参数时会自动读这里。
 */
val LocalOverlayBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * 跨页面弹玻璃浮层的通道（v2.26.0）。
 *
 * ### 为什么不直接在页面里写 `GlassOverlay`
 *
 * `GlassOverlay` 必须画在 NavHost 那块 layer **外面**才安全（见下面的说明）。
 * 而页面代码全都跑在 layer **里面** —— 页面里直接调用就等于「自己采自己」，必崩。
 *
 * 所以拆成两半：
 * - 页面只通过 [LocalGlassOverlay] 说「我要弹这个」；
 * - 真正绘制发生在 `AppRoot` 的 `Box` 里、NavHost 之后（和底栏同一层），
 *   由 [GlassOverlayHost] 完成。
 *
 * ### ⚠️ 唯一的硬约束
 *
 * [show] **只能在事件回调 / `LaunchedEffect` 里调用**，绝不能在组合过程中直接调用。
 * 在组合里调用会「改状态 → 重组 → 又调用 → 再改状态」死循环。
 *
 * ### 内容 lambda 里的 remember
 *
 * 内容按 [key] 重建组合，所以同一个 key 内 `remember` 是稳定的；
 * 换 key（弹另一个东西）才会重置。别在内容里依赖「页面那次组合的 remember」。
 */
class GlassOverlayController {
    internal var content by mutableStateOf<GlassOverlayContent?>(null)
        private set

    val isShowing: Boolean get() = content != null

    /** 当前浮层是不是 [key] 那份。用于「离开组合时只收掉自己，别误关别的弹窗」 */
    fun isShowingKey(key: String): Boolean = content?.key == key

    /**
     * 弹出浮层。[key] 相同则复用同一份组合状态；换 key 会重建。
     * **不可以在组合期间调用**。
     *
     * [onDismiss] 会在**用户点遮罩 / 按返回键**时调用 —— 千万别省。
     * 省略它不会崩，但会出现一个很隐蔽的 bug：浮层关掉了、页面那边「要不要显示」的状态
     * 还挂着 true，于是用户再点同一个入口时状态没变化、浮层不会重新出现，看起来像「点了没反应」。
     */
    fun show(
        key: String,
        onDismiss: () -> Unit = {},
        render: @Composable ColumnScope.() -> Unit
    ) {
        // 换 key = 上一个浮层被顶掉了（它的收起动画根本来不及跑），
        // 必须替它把 onDismiss 交掉，否则调用方那个「显示中」永远挂在 true，
        // 下一次点同一个入口状态没变化，看起来像「点了没反应」。
        val cur = content
        if (cur != null && cur.key != key) cur.onDismiss()
        content = GlassOverlayContent(key, onDismiss, render)
    }

    /**
     * 弹一块**从锚点长出来**的面板（v2.46.0）。
     *
     * 和 [show] 的区别只有一处：这里多带一份 [GlassPanelSpec]（锚点矩形 + 目标尺寸 + 贴哪一侧），
     * 绘制端会改画 `AnchorPanel`（morph + 真折射玻璃），而不是居中对话框。
     *
     * 为什么要绕到浮层来：页面内画的面板拿不到 `LocalGlassBackdrop`（采样递归会崩 RenderThread），
     * 只能出仿制玻璃 —— 而用户要的是「和删除账单弹窗同一种玻璃」。浮层画在 NavHost 那块
     * layer 外面，采得到页面内容，于是同一组 `Thin` 档参数就能给出一模一样的材质。
     */
    fun showPanel(
        key: String,
        spec: GlassPanelSpec,
        onDismiss: () -> Unit = {},
        onClosing: () -> Unit = {},
        render: @Composable ColumnScope.() -> Unit
    ) {
        // 同 [show]：换 key 顶掉旧浮层时替它交 onDismiss。
        val cur = content
        if (cur != null && cur.key != key) cur.onDismiss()
        content = GlassOverlayContent(key, onDismiss, render, spec, onClosing)
    }

    fun dismiss() {
        content = null
    }

    /**
     * 面板的锚点/尺寸变了（比如顶栏图标重新布局）时同步过去（v2.46.0）。
     *
     * 只换 spec 与内容，**不重建组合**（key 没变），所以 morph 动画与内容里的
     * `remember`（滚动位置等）都不会被重置。
     */
    fun updatePanel(
        key: String,
        spec: GlassPanelSpec,
        render: @Composable ColumnScope.() -> Unit
    ) {
        val cur = content ?: return
        if (cur.key != key) return
        content = GlassOverlayContent(key, cur.onDismiss, render, spec, cur.onClosing)
    }

    /**
     * 仅当当前浮层就是这个 [key] 时，替换它的内容（v2.27.0）。
     *
     * 给 [AppDialog] 这类「声明式挂载」的调用方用：它们的参数（比如一段文字、一个列表）
     * 每次父级重组都可能变，必须把新的 render 推上来，否则浮层上会一直显示第一次那份内容
     * —— 因为 render 是 lambda，捕获的是旧的值。
     *
     * **带 key 检查是必须的**：同一页面里若有两个 `if (x) AppDialog(...)` 同时挂载，
     * 它们会互相覆盖。没有这道检查就是「A 写 → 重组 → B 写 → 重组 → A 写 …」的无限抖动。
     * 加上之后后挂的那个拥有浮层，前一个的更新被忽略（也符合「同时只显示一个」的预期）。
     *
     * 注意：**不要在组合期间直接调**，用 `SideEffect` 包一层。
     */
    fun update(key: String, render: @Composable ColumnScope.() -> Unit) {
        val cur = content ?: return
        if (cur.key != key) return
        // 保留 panel / onClosing 字段：普通浮层的 update 不该把面板模式踩回居中对话框
        content = GlassOverlayContent(key, cur.onDismiss, render, cur.panel, cur.onClosing)
    }
}

/**
 * 锚点面板的几何参数（v2.46.0）。
 *
 * [anchor] 用**浮层根坐标**（= 主 Window 坐标 = `Modifier.onGloballyPositioned` 的
 * `boundsInRoot()`），不是相对某个页面 Box 的坐标 —— 面板现在画在 AppRoot 根 Box 里。
 */
data class GlassPanelSpec(
    val anchor: Rect,
    val width: Dp,
    val height: Dp,
    val side: AnchorSide = AnchorSide.End
)

internal data class GlassOverlayContent(
    val key: String,
    /** 用户主动关掉浮层时回调给调用方，用来清掉它自己那份「显示中」的状态 */
    val onDismiss: () -> Unit,
    val render: @Composable ColumnScope.() -> Unit,
    /** 非 null = 画成从 [GlassPanelSpec.anchor] 长出来的面板，而不是居中对话框 */
    val panel: GlassPanelSpec? = null,
    /** 锚点面板收起**动画尾段**（背板已贴回锚点）时回调 —— 宿主借它提前把锚点亮回来 */
    val onClosing: () -> Unit = {}
)

val LocalGlassOverlay = staticCompositionLocalOf<GlassOverlayController?> { null }

/**
 * 主窗口的根 View（v2.37.0）。由 `AppRoot` 下发 `LocalView.current.rootView`。
 *
 * ### 为什么需要它
 *
 * `ModalBottomSheet` / `Dialog` / `Popup` 都是**独立 Window**，它们的内容虽然能继承
 * 外层的 CompositionLocal（所以里面读得到 [LocalGlassOverlay]），但画在**另一个窗口**里。
 * 而玻璃浮层画在主 Window 的 [GlassOverlayHost] 上 —— 层级永远低于那些窗口，
 * 结果就是「弹了、但被面板整个盖住」，用户看到的只有「点了没反应」。
 *
 * v2.35 / v2.36 是靠「每个调用点手写 `inSheet = true`」+ 「`provides null` 圈作用域」顶住的，
 * 漏一处就复发。这里换成**自动判定**：独立窗口的 `rootView` 是它自己的 DecorView，
 * 和主窗口那个引用不同，一比就知道。
 */
val LocalMainWindowRoot = staticCompositionLocalOf<android.view.View?> { null }

/**
 * 当前组合是不是还在主窗口里（v2.37.0）。
 *
 * `false` = 我在 `ModalBottomSheet` / `Dialog` / `Popup` 这类独立窗口里 —— 这时候
 * **绝不能**走玻璃浮层（会被那个窗口盖住），必须落回系统 Dialog。
 *
 * 拿不到 [LocalMainWindowRoot]（预览、单测、没包 `AppRoot` 的场景）时一律当 `true`，
 * 保持 v2.36 及之前的行为。
 */
@Composable
fun inMainWindow(): Boolean {
    val mainRoot = LocalMainWindowRoot.current ?: return true
    return LocalView.current.rootView === mainRoot
}

/**
 * 浮层的绘制端。**只能放在 `AppRoot` 的 `Box` 里、`NavHost` 之后。**
 */
@Composable
fun GlassOverlayHost(backdrop: Backdrop?, controller: GlassOverlayController) {
    val c = controller.content ?: return
    // 关掉浮层的唯一出口：先通知调用方清状态，再收掉浮层。顺序反了会让调用方那次重组
    // 看到「已经关了」而跳过自己的清理逻辑（两者其实都会执行，但先通知更容易读懂）。
    val dismiss = {
        c.onDismiss()
        controller.dismiss()
    }
    // key：内容随 key 重建，避免上一个浮层的 remember 状态串到下一个
    androidx.compose.runtime.key(c.key) {
        val panel = c.panel
        if (panel != null) {
            // v2.46.0：锚点面板。画在同一个浮层宿主上，所以拿得到真折射用的 backdrop，
            // 材质与「删除账单」那个 GlassOverlay 完全一致；差别只有形状与落点。
            AnchorPanel(
                anchor = panel.anchor,
                targetWidth = panel.width,
                targetHeight = panel.height,
                side = panel.side,
                backdrop = backdrop,
                onDismiss = dismiss,
                onClosing = c.onClosing
            ) {
                c.render(this)
            }
        } else {
            GlassOverlay(backdrop = backdrop, onDismiss = dismiss) {
                c.render(this)
            }
        }
    }
}


/**
 * 液态玻璃浮层（v2.26.0）。
 *
 * ### 和 `AppDialog` 的分工（重要，别乱换）
 *
 * | | `AppDialog`（系统 Dialog） | `GlassOverlay`（本组件） |
 * |---|---|---|
 * | 宿主 | 独立 Window | 主 Window 内的浮层 |
 * | 采得到背后内容 | ❌ 采不到 | ✅ 真折射 |
 * | 输入法 | ✅ 稳定 | ⚠️ 会顶飞 |
 * | 适用 | **任何带输入框的弹窗** | **纯展示 / 纯选择** |
 *
 * `AppDialog` 走的是「窗口背景模糊」补出来的 vibrancy（`DialogWindowBlur`），
 * 看着也不错，但**玻璃边缘不会把背景吸进去**。真正的折射只有本组件做得到。
 *
 * 所以：**凡是要弹键盘的，一律继续用 `AppDialog` / `InputDialog` / `TextInputSheet`。**
 * 只有「看一眼」「选一个」「确认一下子」这类浮层才换成这里。
 *
 * ### 放哪里
 *
 * 必须放在 `AppRoot` 的 `Box` 里、`NavHost` **之后**（也就是它的兄弟节点）：
 * ```kotlin
 * Box(Modifier.fillMaxSize()) {
 *     Scaffold { NavHost(Modifier.layerBackdrop(backdrop)) { ... } }
 *     if (showChrome) BottomBar(...)
 *     if (someDialogVisible) GlassOverlay(backdrop = backdrop, onDismiss = {...}) { ... }
 * }
 * ```
 * 放在 NavHost **里面**就退化成「自己采自己」，和 v2.22.0 的闪退是同一个错误。
 *
 * ### 视觉
 *
 * - 遮罩 22% 深墨：比系统默认 32% 浅。遮罩太黑的话背后被糊掉的东西看不见，玻璃感就没了
 *   （和 `AppDialog` 的 `dimAmount` 同一条理由）。
 * - 面板 `Thin` 档：透一点、阴影大而软（大浮层用薄材质，和 iOS 26 的分层一致）。
 * - 入场：整体 scale 0.94 → 1 + 淡入，弹簧收尾；**不做位移动画** ——
 *   浮层从下往上滑会和「面板已经在那儿」的玻璃质感打架。
 */
@Composable
fun GlassOverlay(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    /** 真折射采样源。传 `AppRoot` 里那个 `backdrop`，不传就退化成仿制玻璃 */
    backdrop: Backdrop? = null,
    /** 内容区最大高度，超出内部滚动（窄屏 + 大字号时必备） */
    maxHeight: androidx.compose.ui.unit.Dp = 520.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalAppColors.current

    // 入场进度：0 = 起始（略小 + 全透明），1 = 到位
    // v2.30.0：时长 / 曲线跟随动效档位。「关闭」档下直接落 1，浮层瞬间出现
    val motion = LocalAppMotion.current
    val enter = remember { Animatable(if (motion.enabled) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (!motion.enabled) {
            enter.snapTo(1f)
            return@LaunchedEffect
        }
        // v2.56.0：改「按收敛时长反解刚度」（厘米 `K = (4.744/t)²`）。
        // 300ms 是给大浮层的量：它比原来 StiffnessMediumLow（实际 ≈237ms）
        // 慢一点点，目的是让浮层读起来「有重量」，而不是弹出来。
        // v3.0.1-beta3：换成手工关键帧轨道（`MotionTracks.MenuOpen`）——
        // 起步先微微回抽、200~250ms 冲过 3%、450ms 停住。弹簧做不出这个形状。
        // v3.0.1-beta9：轨道压到 320ms。450ms 是厘米**全屏菜单**的时长，
        // 居中对话框用它读起来「慢半拍」；曲线不变，只缩短总时长。
        enter.animateTo(1f, motion.menuIn(durationMs = 320))
    }

    // 返回键等同于点遮罩
    BackHandler(enabled = true) { onDismiss() }

    Box(modifier.fillMaxSize()) {
        // ---- 遮罩 ----
        // 底色按最终浓度给，整体 alpha 由进度驱动 —— 这样每帧只走绘制阶段，不重组
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = enter.value }
                .background(c.ink.copy(alpha = 0.22f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onDismiss() }
        )

        // ---- 面板 ----
        Box(
            Modifier
                .align(Alignment.Center)
                .padding(horizontal = 26.dp)
                .graphicsLayer {
                    val p = enter.value
                    scaleX = 0.94f + 0.06f * p
                    scaleY = 0.94f + 0.06f * p
                    alpha = p
                }
                .fillMaxWidth()
                .liquidGlass(
                    level = GlassLevel.Thin,
                    shape = GlassShapes.Dialog,
                    backdrop = backdrop,
                    // v3.0.1-beta6：浮层面积小、时间短，折射是它「是块玻璃」的唯一证据 ——
                    // 长列表把全局档降到「仅模糊」之后，浮层仍然给满折射（除非用户关掉了玻璃）；
                    // 手动锁定三档时保持用户选择，不改写为完整
                    perfOverride = PerfPolicy.levelFor(
                        PerfScene.Overlay,
                        LocalGlassPerf.current,
                        LocalGlassLocked.current
                    )
                )
                // 空点击：吃掉落在面板上的触摸，否则会穿透到下面的遮罩把浮层关掉
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { }
        ) {
            CompositionLocalProvider(LocalOverlayBackdrop provides backdrop) {
                Column(
                    Modifier
                        .heightIn(max = maxHeight)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 22.dp, vertical = 20.dp),
                    content = content
                )
            }
        }
    }
}

/**
 * 浮层里的分隔线。浮层底色是半透明的，直接用 `c.line` 会偏淡，
 * 用 ink 压 10% 在深浅两套主题下都能看清。
 */
@Composable
fun OverlayDivider(modifier: Modifier = Modifier) {
    val c = LocalAppColors.current
    Box(
        modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp)
            .heightIn(min = 1.dp)
            .background(if (c.isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.08f))
    )
}
