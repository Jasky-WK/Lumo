package com.qingjizhang.app.ui.theme

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/**
 * 全局「内容是否已向下滚动」状态（v2.11.0）。
 *
 * 由 AppRoot 提供，主页面把 [chromeCollapseOnScroll] 挂到滚动容器上；
 * 底栏读它做收缩（56 → 48dp），顶栏读它做玻璃浮现。
 *
 * 为什么用 CompositionLocal 而不是回调参数：`TopBar` 被 29 处调用，
 * 加参数会污染所有页面；这里只让「滚动容器」和「控件」两头感知状态。
 */
val LocalChromeCollapsed = compositionLocalOf<MutableState<Boolean>> { mutableStateOf(false) }

/**
 * 挂在滚动容器上：向上滑（内容往下走）→ 收起；一往回滑 → 立刻展开。
 *
 * 不消费位移（返回 Offset.Zero），只旁听，所以不会影响列表本身的滚动。
 */
fun Modifier.chromeCollapseOnScroll(): Modifier = composed {
    val collapsed = LocalChromeCollapsed.current
    val threshold = with(LocalDensity.current) { 8.dp.toPx() }
    var accumulated by remember { mutableFloatStateOf(0f) }
    nestedScroll(object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            val dy = available.y
            if (dy < 0f) {
                accumulated += -dy
                if (accumulated > threshold && !collapsed.value) collapsed.value = true
            } else if (dy > 0f) {
                accumulated = 0f
                if (collapsed.value) collapsed.value = false
            }
            return Offset.Zero
        }
    })
}
