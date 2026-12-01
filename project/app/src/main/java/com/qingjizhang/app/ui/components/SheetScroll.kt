package com.qingjizhang.app.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity

/**
 * 让「面板内部的滚动区」独占纵向手势，**不再把剩下的位移交给 ModalBottomSheet**。
 *
 * ## 为什么需要这个（v2.82.0，用户反馈「记一笔往上滑页面会抽」）
 *
 * Material3 的 `ModalBottomSheet` 自己挂了一条 nestedScroll 连接：
 * - `onPreScroll`（往上滑，delta < 0）：把位移交给 sheet 的 anchoredDraggable；
 * - `onPostScroll`（往下滑，delta > 0）：**内层滚动区没吃掉的位移全给 sheet**，
 *   sheet 就跟着手指往下走，松手再弹回 Expanded —— 视觉上就是整块面板「抽一下」。
 *
 * 所以只要内层滚动区能滚，用户每划一下都可能顺带把整块面板拖下去再弹回来。
 * 记一笔的内容区经常「内容不满一屏」（`verticalScroll` 的滚动范围是 0），
 * 这种时候**每一段纵向位移都会漏给 sheet**，抽搐最明显。
 *
 * ## 做法
 *
 * 在内层滚动区和 sheet 之间再插一条连接，把**内层吃剩的纵向位移全部吃掉**：
 * ```
 * ModalBottomSheet（自己的连接，最外）
 *   └─ consumeSheetDrag()   ← 新增：把剩下的纵向位移归零
 *        └─ verticalScroll  ← 内层先滚，滚不动才轮到上面
 * ```
 * 净效果：**在滚动区里怎么划，面板都不动**；要收起面板仍然可以拖顶部的标题区 / 拖柄、
 * 点遮罩、按返回键 —— 那几处不走 nestedScroll，直接进 sheet 的 draggable。
 *
 * ⚠️ 只能挂在**滚动容器自己**身上（`Modifier.consumeSheetDrag().verticalScroll(state)`，
 * 顺序不能反 —— 写在 verticalScroll 后面就是内层，收不到它派发的位移）。
 */
fun Modifier.consumeSheetDrag(): Modifier = nestedScroll(SheetDragGuard)

private object SheetDragGuard : NestedScrollConnection {

    /** 内层滚完还剩多少，就吃多少（只吃纵向，横滑条不受影响） */
    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource
    ): Offset = if (available.y == 0f) Offset.Zero else Offset(0f, available.y)

    /** 惯性同理：不把松手后的速度甩给 sheet，否则照样会「抽」一下 */
    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
        if (available.y == 0f) Velocity.Zero else Velocity(0f, available.y)
}
