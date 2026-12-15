package com.qingjizhang.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.ui.theme.CardWhite
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.IsNeumorph
import com.qingjizhang.app.ui.theme.Primary
import com.qingjizhang.app.ui.theme.PrimaryBg
import com.qingjizhang.app.ui.theme.Track
import com.qingjizhang.app.ui.theme.neuRaised
import com.qingjizhang.app.ui.theme.LocalAppMotion
import com.qingjizhang.app.ui.theme.Muted
import com.qingjizhang.app.ui.theme.Radius
import com.qingjizhang.app.ui.theme.Sub
import com.qingjizhang.app.ui.theme.Sub2
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.ui.theme.ContShapes
import com.qingjizhang.app.ui.theme.Expense

/**
 * v2.67.0 · **首页那条横向模块带**。
 *
 * 首页是「预算半宽卡 + 攒钱半宽卡」并排，其余的周期记账 / 应收应付 / 借贷只能从
 * 别处进去（账户页的往来款卡、设置的周期记账），首页第一屏反而看不到它们。
 * 现在照厘米记账「电子账户」的做法：**一条可左右滑的卡片带装下所有模块**，
 * 一屏露两张、第三张探出一点。
 *
 * ## 卡片内的翻页（v2.68）
 * 预算卡要能翻页看每个分类预算，但内层 `HorizontalPager` 与外层横滑**同轴向**，
 * 而 Compose 的手势是子节点先吃 —— v2.61~v2.66 就是「想滑下一张卡，结果只把预算卡翻了一页」。
 *
 * 解法：pager 保留（翻页有真实的横向滑动动画），但 `userScrollEnabled = false`
 * 把手势让给外层，翻页只认标题行右侧那个 `‹ 1/4 ›` 点按控件。
 * 手势零竞争，翻页观感不变。
 *
 * ## 折叠
 * 和账户页的往来款卡同一套习惯：点标题行收起，只留一行摘要。
 * 状态在 [com.qingjizhang.app.vm.setHomeModulesOpen]（VM 单一真相 + prefs），
 * 不在这里 remember —— v2.66 账户折叠就是「remember + prefs 两份」写坏的。
 *
 * ## 排序
 * 不在这里做。160dp 宽的卡上长按拖动要精确横移，和外层滚动抢手势，第 5 张还得先滑过去才能拖；
 * 改成 [HomeModuleSheet] 里的竖排列表 + 上下箭头。
 */

/** 卡片尺寸：一屏 390dp 里正好两张 + 第三张探边 */
private val CARD_W = 160.dp
private val CARD_H = 114.dp
private val CARD_GAP = 11.dp

/** 折叠后那一行摘要的高度 */
private val SUMMARY_H = 42.dp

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
 * 卡片里的一页（v2.68）。目前只有预算卡有第二页起的内容：
 * 本月总额 → 每个分类预算 → 每个时段预算。
 *
 * 每页自带 [progress] / [over]，所以翻页时**卡面颜色会跟着换**（够用 / 快超 / 超了），
 * 这是旧版半宽预算卡就有的效果，别统一成一种颜色。
 */
internal data class ModulePage(
    val title: String,
    val amount: String,
    val sub: String,
    val progress: Float,
    val over: Boolean
)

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
    val beta: Boolean = false,
    /** 非空且多于一项 = 这张卡可点按翻页（目前只有预算） */
    val pages: List<ModulePage>? = null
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

/** 摘要行里那个小圆点的颜色：取卡面渐变的深色端。排序面板也用同一颗点 */
internal fun moduleAccent(module: HomeModule): Color = moduleColors(module, null, false).first()

@Composable
internal fun HomeModuleStrip(
    /** 已按用户顺序排好、且只含「功能开着」的模块 */
    cards: List<ModuleCard>,
    hidden: Set<String>,
    /** 展开 / 折叠（VM 单一真相） */
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    /** 点「排序」——打开 [HomeModuleSheet] */
    onOpenEditor: () -> Unit,
    onOpen: (HomeModule) -> Unit,
    /** 预算卡当前翻到第几页（提到调用方存，卡被 LazyRow 回收后不会跳回第一页） */
    budgetPage: Int,
    onBudgetPageChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val visible = cards.filterNot { it.module.id in hidden }
    val motion = LocalAppMotion.current

    Column(
        modifier
            .fillMaxWidth()
            // ⚠️ animateContentSize 的容器必须常驻：写在 if (open) 里会让折叠直接跳变
            .animateContentSize(motion.expand())
    ) {
        // ---- 标题行：整行可点折叠（和账户页往来款卡同一套习惯）----
        Row(
            Modifier
                .fillMaxWidth()
                .height(30.dp)
                .clip(ContShapes.of(Radius.sm))
                .clickable { onOpenChange(!open) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "我的模块",
                fontSize = TypeScale.body,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp,
                color = Ink
            )
            Spacer(Modifier.width(8.dp))
            Text(
                when {
                    !open -> if (visible.isEmpty()) "全部收起" else visible.size.toString() + " 个模块"
                    else -> "左右滑动"
                },
                fontSize = TypeScale.caption,
                color = Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            // 「排序」是独立点击区（子节点先吃事件，不会连带把整行折叠掉）
            Text(
                "排序",
                fontSize = TypeScale.caption,
                fontWeight = FontWeight.SemiBold,
                color = Sub,
                modifier = Modifier
                    .clip(ContShapes.of(Radius.xs))
                    .clickable(onClick = onOpenEditor)
                    .padding(horizontal = 6.dp, vertical = 5.dp)
            )
            Icon(
                if (open) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = if (open) "收起" else "展开",
                tint = Sub2,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(2.dp))
        }

        // ---- 折叠态：一行摘要 + 色点。留一行是让用户记得「东西还在这儿」 ----
        if (!open) {
            Spacer(Modifier.height(8.dp))
            SummaryRow(visible = visible, onClick = { onOpenChange(true) })
            return@Column
        }

        Spacer(Modifier.height(8.dp))

        if (visible.isEmpty()) {
            // 全隐藏了：给一张浅底卡把人引到排序面板，不然这条带子凭空消失
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(CARD_H)
                    .clip(ContShapes.of(Radius.lg))
                    .background(Color.White.copy(alpha = 0.55f))
                    .clickable(onClick = onOpenEditor),
                contentAlignment = Alignment.Center
            ) {
                Text("点「排序」把模块放回来", fontSize = TypeScale.caption, color = Sub)
            }
            return@Column
        }

        LazyRow(
            state = rememberLazyListState(),
            horizontalArrangement = Arrangement.spacedBy(CARD_GAP),
            contentPadding = PaddingValues(vertical = 2.dp)
        ) {
            itemsIndexed(visible, key = { _, c -> c.module.id }) { _, card ->
                ModuleCardView(
                    card = card,
                    page = budgetPage,
                    onPageChange = onBudgetPageChange,
                    onClick = { onOpen(card.module) },
                    modifier = Modifier.animateItem()
                )
            }
            // 滑到末尾时最后一张卡与屏幕边缘之间留一点气口
            item { Spacer(Modifier.width(2.dp)) }
        }
    }
}

/**
 * 折叠态的摘要行。
 *
 * 只放三样东西：模块色点（顺序就是用户排的顺序）、第一张卡的名字与数字、向下的箭头。
 * 显示第一张卡而不是「6 个模块」这类计数 —— 用户把它排到第一位，就是最关心它。
 */
@Composable
private fun SummaryRow(visible: List<ModuleCard>, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(SUMMARY_H)
            .clip(ContShapes.of(Radius.lg))
            .background(CardWhite.copy(alpha = 0.9f))
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            visible.take(6).forEach { c ->
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(moduleAccent(c.module))
                )
            }
        }
        Spacer(Modifier.width(9.dp))
        if (visible.isEmpty()) {
            Text("没有显示的模块", fontSize = TypeScale.caption, color = Muted)
        } else {
            val first = visible.first()
            Text(
                first.module.label,
                fontSize = TypeScale.caption,
                color = Sub,
                maxLines = 1
            )
            Spacer(Modifier.weight(1f))
            Text(
                first.amount,
                fontSize = TypeScale.body,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
                color = Ink,
                maxLines = 1
            )
        }
        Spacer(Modifier.width(6.dp))
        Icon(
            Icons.Rounded.KeyboardArrowDown,
            contentDescription = null,
            tint = Sub2,
            modifier = Modifier.size(14.dp)
        )
    }
}

@Composable
private fun ModuleCardView(
    card: ModuleCard,
    page: Int,
    onPageChange: (Int) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pages = card.pages.orEmpty()
    val count = pages.size
    val safe = if (count > 1) page.coerceIn(0, count - 1) else 0
    // v2.75.0：新拟态卡不铺彩色渐变，改成与底色同色的凸起片（见 CardFace 内部）
    val neu = IsNeumorph

    Box(
        modifier
            .width(CARD_W)
            .height(CARD_H)
            .then(if (neu) Modifier.neuRaised(Radius.chip) else Modifier)
            .clip(ContShapes.of(Radius.chip))
            .clickable(onClick = onClick)
    ) {
        when {
            count > 1 -> {
                val state = rememberPagerState(initialPage = safe) { count }
                // 页码是外部状态：点箭头改外面、这里跟着滚；卡被回收重建也从这一页开始
                LaunchedEffect(safe) {
                    if (state.currentPage != safe) state.animateScrollToPage(safe)
                }
                HorizontalPager(
                    state = state,
                    // ⚠️ 手势必须关掉。开着就是 v2.66 那个 bug：子节点先吃，
                    // 想滑下一张卡却只把预算卡翻了一页
                    userScrollEnabled = false,
                    modifier = Modifier.fillMaxSize()
                ) { i ->
                    val p = pages[i]
                    CardFace(
                        module = card.module,
                        title = p.title,
                        amount = p.amount,
                        sub = p.sub,
                        progress = p.progress,
                        over = p.over,
                        hasBar = true,
                        // 标题右侧要让给页码控件，不然长分类名会顶到 ‹ › 底下
                        titleEndPadding = 70.dp
                    )
                }
                PagerStepper(
                    index = safe,
                    count = count,
                    onPick = onPageChange,
                    modifier = Modifier.align(Alignment.TopEnd).padding(end = 9.dp, top = 9.dp)
                )
            }

            count == 1 -> {
                val p = pages[0]
                CardFace(
                    module = card.module,
                    title = p.title,
                    amount = p.amount,
                    sub = p.sub,
                    progress = p.progress,
                    over = p.over,
                    hasBar = true,
                    showArrow = true
                )
            }

            else -> CardFace(
                module = card.module,
                title = card.module.label,
                amount = card.amount,
                sub = card.sub,
                progress = card.progress ?: 0f,
                over = card.over,
                hasBar = card.progress != null,
                beta = card.beta,
                showArrow = true
            )
        }

        // 没有进度的四张：右下角放一组圆角方块纹样（照厘米的卡面纹样）
        if (count == 0 && card.progress == null) {
            Artwork(Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 10.dp))
        }
    }
}

/** 一页卡面（单页卡与翻页卡共用） */
@Composable
private fun CardFace(
    module: HomeModule,
    title: String,
    amount: String,
    sub: String,
    progress: Float,
    over: Boolean,
    hasBar: Boolean,
    beta: Boolean = false,
    /** 标题右侧那个「可点进去」的小箭头。翻页卡不用它 —— 位置让给页码控件 */
    showArrow: Boolean = false,
    titleEndPadding: Dp = 0.dp
) {
    // v2.75.0：新拟态下模块卡换成「同底色 + 墨色字」的浮雕片，
    // 识别色只留在进度条和 BETA 徽标上；彩色渐变会在这一套材质里显得很突兀。
    val neu = IsNeumorph
    val grad = if (neu) Brush.linearGradient(listOf(CardWhite, CardWhite))
    else Brush.linearGradient(moduleColors(module, progress, over))
    val fgStrong = if (neu) Ink else Color.White
    val fgSoft = if (neu) Sub else Color.White.copy(alpha = 0.82f)
    val fgTitle = if (neu) Ink else Color.White.copy(alpha = 0.95f)

    Box(
        Modifier
            .fillMaxSize()
            .background(grad)
    ) {
        // 右上角高光：卡面不是纯色块，有一道很淡的斜光（和底栏玻璃同一套观感）。
        // 新拟态靠卡外的双侧光影表达，卡内再叠白光会变「塑料」。
        if (!neu) {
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
        }

        Column(Modifier.padding(start = 13.dp, end = 13.dp, top = 11.dp, bottom = 11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    fontSize = TypeScale.caption,
                    fontWeight = FontWeight.SemiBold,
                    color = fgTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(end = titleEndPadding)
                )
                if (beta) {
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "BETA",
                        fontSize = TypeScale.caption,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.4.sp,
                        color = fgSoft,
                        modifier = Modifier
                            .clip(ContShapes.of(4.dp))
                            .background(if (neu) PrimaryBg else Color.White.copy(alpha = 0.18f))
                            .padding(horizontal = 3.dp, vertical = 1.dp)
                    )
                }
                if (showArrow) {
                    // 箭头统一用图标（规范：只有说明性文案里才写「›」）
                    Spacer(Modifier.width(1.dp))
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = if (neu) Sub2 else Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(11.dp)
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            Text(
                amount,
                fontSize = TypeScale.display,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.7).sp,
                color = fgStrong,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                sub,
                fontSize = TypeScale.caption,
                color = fgSoft,
                letterSpacing = (-0.1).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )

            if (hasBar) {
                // v2.95.0：预算卡改成**双块**（存根 07·3.4）——
                // 左边已花（实色、宽度 = 真实比例）、右边还剩（45° 斜纹），
                // 块本身就是进度条，两个数字各自待在自己那一半里，不用再引线标注。
                // 其余模块仍用 3dp 细条：攒钱/应收这些的「进度」不是二分的，切成两块反而困惑。
                if (module == HomeModule.BUDGET) {
                    BudgetDualBar(progress = progress, neu = neu, over = over)
                } else {
                    // 进度条：白底 28% 的槽 + 92% 的填充，短到 3dp 才不抢数字
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 7.dp)
                            .height(3.dp)
                            .clip(ContShapes.of(2.dp))
                            .background(if (neu) Track else Color.White.copy(alpha = 0.28f))
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(progress.coerceIn(0f, 1f))
                                .height(3.dp)
                                .clip(ContShapes.of(2.dp))
                                .background(if (neu) Primary else Color.White.copy(alpha = 0.92f))
                        )
                    }
                }
            } else {
                // 没有进度条：补出同样的高度，四张卡的大数字才和预算 / 攒钱同一基线
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

/**
 * 卡右上角的页码控件：`‹ 1/4 ›`。
 *
 * 为什么不让人直接滑：内层手势和外层带子同轴向，抢起来必然有一边失灵（v2.66 是外层失灵）。
 * 所以翻页只认这里 —— 点箭头翻一页，到边界那一侧变淡且不可点。
 */
@Composable
private fun PagerStepper(
    index: Int,
    count: Int,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier
            .height(18.dp)
            .clip(ContShapes.of(Radius.pill))
            .background(Color.White.copy(alpha = 0.18f)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StepperArrow(Icons.Rounded.ChevronLeft, index > 0) { onPick(index - 1) }
        Text(
            (index + 1).toString() + "/" + count,
            fontSize = TypeScale.caption,
            fontWeight = FontWeight.SemiBold,
            color = Color.White.copy(alpha = 0.95f),
            maxLines = 1
        )
        StepperArrow(Icons.Rounded.ChevronRight, index < count - 1) { onPick(index + 1) }
    }
}

@Composable
private fun StepperArrow(icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(width = 17.dp, height = 18.dp)
            .clip(ContShapes.of(Radius.pill))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = Color.White.copy(alpha = if (enabled) 0.92f else 0.32f),
            modifier = Modifier.size(11.dp)
        )
    }
}

/** 卡面右下角的装饰：2×2 圆角方块，模拟厘米那种「票据纹样」 */
@Composable
private fun Artwork(modifier: Modifier = Modifier) {
    // 新拟态卡上没有白底，纹样改用 Track 一类的浅灰，否则整块看不见
    val neu = IsNeumorph
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(2) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(2) { i ->
                    Box(
                        Modifier
                            .size(12.dp)
                            .clip(ContShapes.of(4.dp))
                            .background(
                                if (neu) Track.copy(alpha = if (i == 1) 0.7f else 1f)
                                else Color.White.copy(alpha = if (i == 1) 0.09f else 0.16f)
                            )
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

/**
 * v2.95.0 · 预算双块（存根 07·3.4）。
 *
 * 两块并排、宽度按**真实比例**切，中间直切、共用外层圆角 —— 它本身就是进度条，
 * 所以卡里不再需要第二条细线。右块是 45° 斜纹，代表「还没花的那部分」：
 * 斜纹是静态的（规格明确别做动画），动起来就不再像「额度」而像「加载中」。
 *
 * 为什么最低各留 2%：0% 或 100% 时另一块会整个消失，卡面就退化成一块纯色，
 * 「这是一条比例条」这件事本身也看不见了。
 */
@Composable
private fun BudgetDualBar(progress: Float, neu: Boolean, over: Boolean) {
    val leftW = progress.coerceIn(0f, 1f).coerceIn(0.02f, 0.98f)
    val fill = when {
        over -> Expense
        neu -> Primary
        else -> Color.White.copy(alpha = 0.92f)
    }
    val base = if (neu) Track else Color.White.copy(alpha = 0.24f)
    val hatch = if (neu) Primary.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.20f)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .height(20.dp)
            .clip(ContShapes.of(7.dp))
    ) {
        Box(
            Modifier
                .weight(leftW)
                .fillMaxHeight()
                .background(fill)
        )
        Box(
            Modifier
                .weight(1f - leftW)
                .fillMaxHeight()
                .background(base)
                .drawBehind {
                    // 45° 斜线：从左上往右下铺满，间隔 6dp、线宽 1.5dp
                    val step = 6.dp.toPx()
                    val w = 1.5.dp.toPx()
                    var x = -size.height
                    while (x < size.width) {
                        drawLine(
                            color = hatch,
                            start = androidx.compose.ui.geometry.Offset(x, size.height),
                            end = androidx.compose.ui.geometry.Offset(x + size.height, 0f),
                            strokeWidth = w
                        )
                        x += step
                    }
                }
        )
    }
}
