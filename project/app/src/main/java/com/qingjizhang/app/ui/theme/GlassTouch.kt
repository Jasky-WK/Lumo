package com.qingjizhang.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset

/**
 * 玻璃面上的「手指位置」（v2.18.0 第四步）。
 *
 * 液态玻璃的镜面高光原本固定在左上 45°，真实玻璃被手指按上去时亮部会跟着手的方位走。
 * 这里只记一件事：**手按在控件的哪里**（像素坐标，控件局部坐标系，null = 没按）。
 *
 * 关键：这个状态只在**绘制阶段**被读（[LiquidGlass] 的 onDrawSurface 里），
 * 所以手指每移动 1px 只会触发**重绘**，不会触发重组 —— 拖底栏时不会有重组风暴。
 */
@Stable
class InteractiveGlassState {
    var pointer by mutableStateOf<Offset?>(null)
        private set

    val pressed: Boolean get() = pointer != null

    fun down(pos: Offset) {
        pointer = pos
    }

    fun move(pos: Offset) {
        pointer = pos
    }

    fun release() {
        pointer = null
    }
}

@Composable
fun rememberInteractiveGlass(): InteractiveGlassState = remember { InteractiveGlassState() }
