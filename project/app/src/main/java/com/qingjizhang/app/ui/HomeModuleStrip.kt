package com.qingjizhang.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.Muted
import com.qingjizhang.app.ui.theme.Radius
import com.qingjizhang.app.ui.theme.Sub
import kotlin.math.roundToInt

/**
 * v2.67.0 · **首页那条横向模块带**。
 *
 * 以前首页是「预算半宽卡 + 攒钱半宽卡」并排，其余的周期记账 / 应收应付 / 借贷只能从
 * 别处进去（账户页的往来款卡、设置的周期记账），首页第一屏反而看不到它们。
 * 现在照厘米记账「电子账户」的做法：**一条可左右滑的卡片带装下所有模块**，
 * 一屏露两张、第三张探出一点，标题行右侧可以整体收纳 / 编辑。
 *
 * ## 为什么卡片内部不再嵌 pager
 * v2.61~v2.66 的预算卡内部是个 `HorizontalPager`（本月总额 / 每个分类预算 / 时段预算各一页）。
 * 放进横滑带里，内层横向手势和外层横向滚动会互相抢 —— 用户往左滑想翻下一张卡，
 * 结果只把预算卡自己翻了一页。所以带子里的预算卡只讲**本月总额**这一件事，
 * 分类预算 / 时段预算的细节回到预算中心看（那里本来就是它们的主场）。
 *
 * ## 排序与显隐
 * 顺序 / 显隐是 VM 里的单一真相（[com.qingjizhang.app.vm.moveHomeModule]），这里只负责画。
 * 编辑态：长按卡片拖动排序（松手才落位，拖动过程中不写盘），点右上角圆钮切换显示 / 隐藏。
 */

/** 卡片尺寸：一屏 390dp 里正好两张 + 第三张探边 */
private val CARD_W = 160.dp
private val CARD_H = 114.dp
private val CARD_GAP = 11.dp

/** 首页模块。id 是持久化的键，别随便改（改了老用户的顺序就失效） */
internal enum class HomeModule(val id: String, val label: String) {
    BUDGET("budget", "本月预算"),
    SAVING("saving", "攒钱计划"),
    RECURRING("recurring", "周期记账"),
    ARAP("arap", "应收应付"),
    LEND("lend", "借贷"),
    REIMBURSE("reimburse", "报销管理");

    companion object {
        fun of(id: String): HomeModule? = entries.firstOrNull { it.id == id }
    }
}

/**
 * 一张卡要显示什么。
 *
 * [progress] 非空 = 这张卡有真实进度（预算 / 攒钱），画底部细进度条；
 * 为空 = 画右下角纹样占位（周期 / 应收应付 / 借贷 / 报销）。
 * 一眼能分出「能用」和「只是壳」。
 */
internal data class ModuleCard(
    val module: HomeModule,
    val amount: String,
    val sub: String,
    val progress: Float? = null,
    /** 预算超了：卡面直接切红，不用读数字（同 [BudgetOver] 那三档） */
    val over: Boolean = false,
    val beta: Boolean = false
)

private val RecurringColors = listOf(Color(0xFF8D7CF5), Color(0xFF6350D8))
private val ArApColors = listOf(Color(0xFF3FA3B5), Color(0xFF26808F))
private val LendColors = listOf(Color(0xFFDE6852), Color(0xFFBC4531))
private val ReimburseColors = listOf(Color(0xFFDDA13A), Color(0xFFB87B12))

/**
 * 六张卡的颜色。
 *
 * 不用主题色：主题可选黄色 / 粉色，卡面压白字会读不出来（同 [BudgetOk] 那组的老理由）。
 * 预算卡按用量换色是唯一例外 —— 那三档本身就承载「够用 / 快超 / 超了」的信息。
 */
private fun moduleColors(module: HomeModule, progress: Float?, over: Boolean): List<Color> = when {
    module == HomeModule.BUDGET && over -> BudgetOver
    module == HomeModule.BUDGET && (progress ?: 0f) >= 0.8f -> BudgetWarn
    module == HomeModule.BUDGET -> BudgetOk
    module == HomeModule.SAVING -> SavingGreen
    module == HomeModule.RECURRING -> RecurringColors
    module == HomeModule.ARAP -> ArApColors
    module == HomeModule.LEND -> LendColors
    else -> ReimburseColors
}

@Composable
internal fun HomeModuleStrip(
    /** 已按用户顺序排好、且只含「功能开着」的模块 */
    cards: List<ModuleCard>,
    hidden: Set<String>,
    editing: Boolean,
    onEditChange: (Boolean) -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
    onToggleVisible: (String, Boolean) -> Unit,
    onOpen: (HomeModule) -> Unit,
    /** 编辑态下没有任何可见模块时的兜底提示 */
    modifier: Modifier = Modifier
) {
    val visible = cards.filterNot { it.module.id in hidden }
    // 编辑态必须把隐藏的也摆出来，否则用户没法把它们拿回来
    val shown = if (editing) cards else visible
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val step = with(density) { (CARD_W + CARD_GAP).toPx() }

    var dragIndex by remember { mutableIntStateOf(-1) }
    var dragDx by remember { mutableFloatStateOf(0f) }

    Column(modifier.fillMaxWidth()) {
        // ---- 标题行 ----
        Row(
            Modifier.fillMaxWidth().height(30.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "我的模块",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp,
                color = Ink
            )
            Spacer(Modifier.width(8.dp))
            // 提示占满中间那段（weight），「编辑」始终贴右 —— 用两个 weight 平分的话
            // 提示只能拿一半宽度，编辑态那句长文案会被切成一截
            Text(
                if (editing) "长按拖动排序 · 圆钮隐藏" else "左右滑动",
                fontSize = 11.sp,
                color = Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                if (editing) "完成" else "编辑",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (editing) Ink else Sub,
                modifier = Modifier
                    .clip(RoundedCornerShape(Radius.xs))
                    .clickable { onEditChange(!editing) }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }

        Spacer(Modifier.height(8.dp))

        if (shown.isEmpty()) {
            // 全隐藏了：给一张虚线感的空卡把人引到编辑里，不然带子凭空消失
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(CARD_H)
                    .clip(RoundedCornerShape(Radius.lg))
                    .background(if (editing) Color.Transparent else Color.White.copy(alpha = 0.55f))
                    .clickable { onEditChange(true) },
                contentAlignment = Alignment.Center
            ) {
                Text("点「编辑」把模块放回来", fontSize = 12.sp, color = Sub)
            }
            return@Column
        }

        LazyRow(
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(CARD_GAP),
            contentPadding = PaddingValues(vertical = 2.dp)
        ) {
            itemsIndexed(shown, key = { _, c -> c.module.id }) { index, card ->
                val isHidden = card.module.id in hidden
                val dragging = dragIndex == index
                ModuleCardView(
                    card = card,
                    editing = editing,
                    isHidden = isHidden,
                    onClick = {
                        if (!editing) onOpen(card.module)
                    },
                    onToggle = { onToggleVisible(card.module.id, isHidden) },
                    modifier = Modifier
                        .animateItem()
                        .graphicsLayer {
                            if (dragging) {
                                translationX = dragDx
                                // 拖起来的那张浮在上面一点，别被邻居的阴影压住
                                scaleX = 1.03f
                                scaleY = 1.03f
                                shadowElevation = 8.dp.toPx()
                                shape = RoundedCornerShape(18.dp)
                                clip = false
                            }
                        }
                        .pointerInput(editing, index) {
                            if (!editing) return@pointerInput
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    dragIndex = index
                                    dragDx = 0f
                                },
                                onDrag = { change, drag ->
                                    change.consume()
                                    dragDx += drag.x
                                },
                                onDragEnd = {
                                    // 松手才落位：拖动过程中不写盘，也不重排列表
                                    val delta = (dragDx / step).roundToInt()
                                    if (delta != 0) {
                                        onMove(index, (index + delta).coerceIn(0, shown.lastIndex))
                                    }
                                    dragIndex = -1
                                    dragDx = 0f
                                },
                                onDragCancel = {
                                    dragIndex = -1
                                    dragDx = 0f
                                }
                            )
                        }
                )
            }
            if (!editing) {
                item { Spacer(Modifier.width(2.dp)) }
            }
        }
    }
}

@Composable
private fun ModuleCardView(
    card: ModuleCard,
    editing: Boolean,
    isHidden: Boolean,
    onClick: () -> Unit,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = card.progress
    val grad = Brush.linearGradient(moduleColors(card.module, progress, card.over))
    val dim by animateFloatAsState(if (isHidden) 0.42f else 1f, label = "moduleDim")

    Box(
        modifier
            .width(CARD_W)
            .height(CARD_H)
            .alpha(dim)
            .clip(RoundedCornerShape(18.dp))
            .background(grad)
            .clickable(enabled = !editing, onClick = onClick)
    ) {
        // 右上角高光：卡面不是纯色块，有一道很淡的斜光（和底栏玻璃同一套观感）
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.26f), Color.Transparent),
                        radius = 320f
                    )
                )
        )

        Column(Modifier.padding(start = 13.dp, end = 13.dp, top = 11.dp, bottom = 11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    card.module.label,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.95f),
                    maxLines = 1
                )
                if (card.beta) {
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "BETA",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.4.sp,
                        color = Color.White.copy(alpha = 0.78f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.White.copy(alpha = 0.18f))
                            .padding(horizontal = 3.dp, vertical = 1.dp)
                    )
                }
                if (progress != null) {
                    // 箭头统一用图标（规范：只有说明性文案里才写「›」）
                    Spacer(Modifier.width(1.dp))
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(11.dp)
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            Text(
                card.amount,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.7).sp,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                card.sub,
                fontSize = 10.5.sp,
                color = Color.White.copy(alpha = 0.82f),
                letterSpacing = (-0.1).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )

            if (progress != null) {
                // 进度条：白底 28% 的槽 + 92% 的填充，短到 3dp 才不抢数字
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 7.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.28f))
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(progress.coerceIn(0f, 1f))
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.92f))
                    )
                }
            } else {
                // 没有进度的四张：右下角放一组圆角方块纹样（照厘米的卡面纹样），
                // 顺带给副文案留出视觉呼吸位
                Spacer(Modifier.height(10.dp))
            }
        }

        if (progress == null && !editing) {
            Artwork(Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 10.dp))
        }

        // 编辑态的显隐开关：右下角一颗小圆钮，比「眼睛放在左上角压住标题」更好点
        if (editing) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 9.dp, bottom = 9.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.24f))
                    .clickable(onClick = onToggle),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (isHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Check,
                    contentDescription = if (isHidden) "显示" else "隐藏",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

/** 卡面右下角的装饰：2×2 圆角方块，模拟厘米那种「票据纹样」 */
@Composable
private fun Artwork(modifier: Modifier = Modifier) {
    Column(modifier.alpha(0.16f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(2) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(2) { i ->
                    Box(
                        Modifier
                            .size(12.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.White.copy(alpha = if (i == 1) 0.55f else 1f))
                    )
                }
            }
        }
    }
}

/**
 * 按用户存的顺序重排卡片。
 *
 * 只排「这次真的建出来了的」那几张 —— 功能被关掉的模块压根不会进 [cards]，
 * 于是它在带子里消失，但**顺序记录仍然留着**：重新打开功能时它还回到原来的位置。
 */
internal fun sortModuleCards(order: List<String>, cards: List<ModuleCard>): List<ModuleCard> {
    val byId = cards.associateBy { it.module.id }
    val ordered = order.mapNotNull { byId[it] }
    // 兜底：order 里没有、但这次建出来的（比如老数据缺项），接在末尾，别把它弄丢
    val rest = cards.filterNot { c -> ordered.any { it.module == c.module } }
    return ordered + rest
}
