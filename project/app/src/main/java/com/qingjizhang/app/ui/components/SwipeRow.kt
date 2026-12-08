package com.qingjizhang.app.ui.components

import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.ui.theme.Radius
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.ui.theme.CardWhite
import com.qingjizhang.app.ui.theme.Expense
import com.qingjizhang.app.ui.theme.FieldBg
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.LocalAppMotion
import com.qingjizhang.app.ui.theme.Primary
import com.qingjizhang.app.ui.theme.PrimaryBg
import com.qingjizhang.app.ui.theme.Sub
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import com.qingjizhang.app.ui.theme.ContShapes

// ---- 左滑行几何与阈值（v2.52.0 手感重写）----

/** 动作区总宽度（两颗按钮各一半） */
private val ActionWidth = 140.dp

/** 单颗按钮宽度 */
private val ButtonWidth = 70.dp

/**
 * 甩速阈值（px/s）：松手速度超过它就认「甩」而不是「拖位置」。
 * 一次明确的拂动通常在 800~3000 px/s，600 是「轻轻快速划一下」的下限。
 */
private const val FlingVelocity = 600f

/** 位置阈值：慢拖滑过动作区宽度的这个比例就展开，不到就回位 */
private const val OpenRatio = 0.45f

/**
 * 左滑展开项的统一托管（F20）。
 *
 * 以前每行用自己私有的 `Animatable` 记展开状态，结果是：滚动列表不收、点别处不收、
 * 还能同时展开好几行。改成由列表持有一个「当前展开的是哪一行」，
 * 滚动开始时统一收起，天然做到同一时间最多一行展开。
 */
@Stable
class SwipeOpenState {
    var id by mutableStateOf<Long?>(null)
        private set

    fun isOpen(rowId: Long): Boolean = id == rowId

    /** 某行滑开 / 收起：滑开即把展开权抢过来（其它行自动收起），收起只影响自己 */
    fun setOpen(rowId: Long, open: Boolean) {
        id = if (open) rowId else id.takeIf { it != rowId }
    }

    fun close() {
        id = null
    }
}

/**
 * 记住左滑展开状态，并在列表开始滚动时自动收起。
 * [scrollInProgress] 传宿主的列表滚动状态（LazyListState / ScrollState 的 isScrollInProgress）。
 */
@Composable
fun rememberSwipeOpenState(scrollInProgress: Boolean): SwipeOpenState {
    val state = remember { SwipeOpenState() }
    LaunchedEffect(scrollInProgress) {
        if (scrollInProgress) state.close()
    }
    return state
}

/**
 * 左滑露出「修改 / 删除」。列表默认保持干净，不做常驻删除按钮。
 * [onLongPress] 用于长按进入多选模式（N28）。
 *
 * F20：展开状态由宿主统一托管（[expanded] / [anyExpanded] / [onExpand] / [onCollapse]），
 * 这样滚动列表、点击别处、或别的行被滑开时都能自动收回，不会留下挡着列表的按钮。
 *
 * ## v2.52.0 · 手感重写（用户：「滑一半还会卡住」，和厘米差距大）
 * 旧的实现有两个病根：
 * ① **跟手走协程** —— `onHorizontalDrag` 里每个手势事件都
 *    `scope.launch { Animatable.snapTo(...) }`。Animatable 内部有 MutatorMutex，
 *    并发 snap 会被串行化；且 AndroidUiDispatcher 的 dispatch 要等帧边界才执行。
 *    快速拖动时手势事件积压在锁和队列里，offset 滞后手指一到两帧，
 *    就是「滑一半卡住」。**现在手势里只写普通 state，零协程零锁，当帧生效。**
 * ② **松手没有速度判定** —— 只认位置阈值，慢拖过半和快速甩过半一样，
 *    少了「甩一下开、轻轻划关」的区分；落位还是 `tween(140)` 线性刹停。
 *    现在甩速优先（见 [FlingVelocity]），落位用 [AppMotion.settle] 的近临界阻尼弹簧。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SwipeRow(
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    /** 本行是否处于展开状态（由 [SwipeOpenState] 托管） */
    expanded: Boolean = false,
    /** 列表中是否有任意一行处于展开状态：用来实现「点其它行先收起、不误触详情」 */
    anyExpanded: Boolean = false,
    onExpand: () -> Unit = {},
    onCollapse: () -> Unit = {},
    onTap: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    /**
     * 整行的外形（v2.87.0）。默认 16dp 圆角；票根行传带上下缺口的 [TicketShape]，
     * 这样缺口会连按钮层一起剪掉，露出的是页面背景 —— 否则缺口里会透出左滑按钮的灰底。
     */
    shape: Shape = ContShapes.of(Radius.lg),
    /**
     * 内容层底色（v2.87.0）。传 [Color.Unspecified] 表示「内容自己画背景」，
     * 票根行的主区 / 存根是两个不同色，必须由内容负责。
     */
    contentBackground: Color = CardWhite,
    content: @Composable () -> Unit
) {
    val maxPx = with(LocalDensity.current) { ActionWidth.toPx() }
    val motion = LocalAppMotion.current

    // 唯一渲染源：跟手时由手势同步写，释放后由落位弹簧每帧写回。
    // ⚠️ 不要再改回「手势里 snapTo」——那正是「滑一半卡住」的来源（见 KDoc）。
    var offsetPx by remember { mutableFloatStateOf(if (expanded) -maxPx else 0f) }
    val settleAnim = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var settleJob by remember { mutableStateOf<Job?>(null) }
    var dragging by remember { mutableStateOf(false) }

    /** 从当前跟手位置无跳变地落到 [target]（手势、宿主管用都走这里） */
    fun settleTo(target: Float) {
        settleJob?.cancel()
        settleJob = scope.launch {
            settleAnim.snapTo(offsetPx)
            settleAnim.animateTo(target, motion.settle()) {
                offsetPx = value
            }
        }
    }

    // 展开状态跟着宿主走：滚动、点别处、别的行滑开，都会让本行动画收回。
    // 拖动中不抢 —— 手势自己会收尾。
    LaunchedEffect(expanded) {
        if (!dragging) settleTo(if (expanded) -maxPx else 0f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0xFF8C97AC))
    ) {
        // 背后按钮层
        Row(
            modifier = Modifier.matchParentSize(),
            horizontalArrangement = Arrangement.End
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(ButtonWidth)
                    .clickable {
                        // 先收起再动作：不然面板/对话框开后，回来看到行还张着
                        onCollapse()
                        onEdit()
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("修改", color = Color.White, fontSize = TypeScale.body, fontWeight = FontWeight.Bold)
            }
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(ButtonWidth)
                    .background(Expense)
                    .clickable {
                        onCollapse()
                        onDelete()
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("删除", color = Color.White, fontSize = TypeScale.body, fontWeight = FontWeight.Bold)
            }
        }

        // 内容层
        Box(
            modifier = Modifier
                .offset { IntOffset(offsetPx.roundToInt(), 0) }
                .then(
                    if (contentBackground == Color.Unspecified) Modifier
                    else Modifier.background(contentBackground)
                )
                // 横向拖拽：跟手只写状态、不进协程（见 KDoc：这是「滑一半卡住」的修复关键）。
                // 用 draggable 而不是 detectHorizontalDragGestures —— 后者的 onDragEnd
                // 拿不到甩速，做不出「甩一下开、轻轻划关」。
                .draggable(
                    state = rememberDraggableState { delta ->
                        offsetPx = (offsetPx + delta).coerceIn(-maxPx, 0f)
                    },
                    orientation = Orientation.Horizontal,
                    onDragStarted = {
                        // 手势接管：停掉落位弹簧/宿主动画，offsetPx 当前值就是起点
                        dragging = true
                        settleJob?.cancel()
                    },
                    onDragStopped = { velocity ->
                        dragging = false
                        // 甩速优先：向左甩过阈值直接开，向右甩直接关；
                        // 慢拖才看位置（滑过动作区 45% 开，不到就回）
                        val open = when {
                            velocity < -FlingVelocity -> true
                            velocity > FlingVelocity -> false
                            else -> offsetPx < -maxPx * OpenRatio
                        }
                        settleTo(if (open) -maxPx else 0f)
                        if (open != expanded) {
                            if (open) onExpand() else onCollapse()
                        }
                    }
                )
                // v2.30.0：整行按压反馈（只压暗不缩放 —— 列表行一缩就看出破绽）。
                // 放在 pointerInput 之后，手势顺序不变：先横向拖拽判定，再点击。
                .pressable(
                    onClick = {
                        // 已经展开了（自己或别的行）就先收起，避免误触详情
                        if (expanded || anyExpanded) onCollapse() else onTap?.invoke()
                    },
                    enabled = onTap != null || onLongPress != null,
                    shape = RectangleShape,
                    scale = false,
                    onLongClick = onLongPress
                )
        ) { content() }
    }
}

/** 账单行内容（图标 + 标题/副标题 + 金额/账户） */
@Composable
fun TxnRowContent(
    title: String,
    subtitle: String,
    amountCents: Long,
    amountColor: Color,
    bottomRight: String,
    /** 统计口径标记：不计收支 / 不计预算 */
    tag: String? = null,
    /**
     * 票根形态（v2.87.0）：左边的图标与文字是「主区」，金额落到右侧「存根」里，
     * 中间用锯齿 + 上下缺口隔开。调用方必须同时给 [TxnSelectableRow] 传 `ticket = true`
     * 拿到底座形状，否则缺口会被内容层的直角盖住。
     */
    ticket: Boolean = false,
    badge: @Composable () -> Unit
) {
    if (ticket) {
        TicketRow(
            modifier = Modifier.semantics(mergeDescendants = true) {},
            main = {
                Box(Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp)) { badge() }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            title,
                            fontSize = TypeScale.body,
                            fontWeight = FontWeight.SemiBold,
                            color = Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (tag != null) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                tag,
                                fontSize = TypeScale.caption,
                                fontWeight = FontWeight.SemiBold,
                                color = if (tag == "不计预算") Primary else Sub,
                                modifier = Modifier
                                    .clip(ContShapes.of(Radius.sm))
                                    .background(if (tag == "不计预算") PrimaryBg else FieldBg)
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        subtitle,
                        fontSize = TypeScale.caption,
                        color = Sub,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
            },
            stub = {
                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier.padding(end = 11.dp)
                ) {
                    AmountText(amountCents, color = amountColor, fontSize = TypeScale.title)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        bottomRight,
                        fontSize = TypeScale.caption,
                        color = Sub,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        )
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // v2.13.1step2：整行合成一句话给读屏（否则会被读成「早餐」「餐饮」「¥12.00」三段）
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        badge()
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    fontSize = TypeScale.body,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (tag != null) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        tag,
                        fontSize = TypeScale.caption,
                        fontWeight = FontWeight.SemiBold,
                        color = if (tag == "不计预算") Primary else Sub,
                        modifier = Modifier
                            .clip(ContShapes.of(Radius.sm))
                            .background(if (tag == "不计预算") PrimaryBg else FieldBg)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                subtitle,
                fontSize = TypeScale.caption,
                color = Sub,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            AmountText(amountCents, color = amountColor, fontSize = TypeScale.title)
            Spacer(Modifier.height(3.dp))
            Text(
                bottomRight,
                fontSize = TypeScale.caption,
                color = Sub,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
