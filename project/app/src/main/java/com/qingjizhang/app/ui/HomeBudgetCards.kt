package com.qingjizhang.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.ui.theme.Radius
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.data.SavingProgress
import com.qingjizhang.app.vm.BudgetProgress
import com.qingjizhang.app.vm.budgetAllocation
import com.qingjizhang.app.vm.isCategoryBudget

/**
 * 首页的两张半宽卡（v2.61.0，v2.63.0 补「归属说明」）。
 *
 * 为什么把预算卡从「整宽白卡 + 细进度条」改成「半宽色卡」：
 * 白卡只能靠数字传递「还剩多少」，一眼扫过去和账单卡没区别；色卡把**状态**放在颜色上
 * —— 蓝=够用、琥珀=快用完、红=超支，不用读数字就知道要不要收手。
 *
 * 两张卡同高（[CARD_H]）同骨架：标题行 → 大数字 → 细进度线 → 说明 + 分页点 → 归属行。
 *
 * v2.63.0：分类预算不再是并列的独立预算，pager 里翻到它时必须让人看出「这是月度总额的
 * 一部分」—— 标题后缀「· 占月度预算」，底部写「本月总额 3,000」；时段预算则写
 * 「独立预算，不占月度总额」。没有这一行，三页看起来就是三个平级预算。
 */

private val CARD_H = 114.dp

/**
 * 半宽卡里的金额：一万以内**只到元**（¥1,890），超过才用「万」。
 *
 * 不用 Money.text 是因为它带两位小数（¥1,890.00），9 个字符在 19sp 下正好顶到卡边；
 * 也不直接全用 Money.short，因为 3,200 会原样输出成带小数的长串。
 */
internal fun amountText(cents: Long): String {
    val yuan = Math.abs(cents) / 100
    return if (yuan >= 10_000) Money.short(cents)
    else String.format(java.util.Locale.CHINA, "%,d", yuan)
}

/** 预算三档色。**不用主题色**：主题可选黄色，黄底压白字读不出来 */
internal val BudgetOk = listOf(Color(0xFF3D74E8), Color(0xFF6390F0))
internal val BudgetWarn = listOf(Color(0xFFD08F1E), Color(0xFFE9B84A))
internal val BudgetOver = listOf(Color(0xFFD3543F), Color(0xFFEB7C67))

/** 攒钱固定绿：钱在攒起来，和被花掉是两件事。攒钱页（SavingScreen）共用同一组色 */
internal val SavingGreen = listOf(Color(0xFF2B8F62), Color(0xFF4BB684))

/**
 * 首页卡片行。
 *
 * 预算卡**常驻**：没设预算时是一张浅底卡，写「设置本月预算」。
 * 以前没预算就整张卡消失，结果首页连预算入口都没有 —— 用户想设预算得先摸进设置。
 */
@Composable
internal fun HomeCardsRow(
    monthBudget: Long,
    monthUsed: Long,
    customs: List<BudgetProgress>,
    saving: List<SavingProgress>,
    onOpenBudget: () -> Unit,
    onOpenSaving: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        BudgetPagerCard(
            modifier = Modifier.weight(1f),
            monthBudget = monthBudget,
            monthUsed = monthUsed,
            customs = customs,
            onClick = onOpenBudget
        )
        SavingCard(Modifier.weight(1f), saving, onOpenSaving)
    }
}

/**
 * 一页预算的数据。
 *
 * [notes] 是卡片最底下那行归属说明（v2.63.0）。为什么每页都要有一行：
 * 分类预算和本月总预算、时段预算并排翻页时，看不出「餐饮」到底是独立的第二个预算、
 * 还是总额里划出来的一块。这行字就是回答这个问题的唯一地方 ——
 * 分类页写「本月总额 3,000」，时段页写「独立预算」，总额页写「已分配 X · 未分配 Y」。
 */
private data class BudgetPage(
    val title: String,
    val used: Long,
    val total: Long,
    val notes: String = ""
)

@Composable
private fun BudgetPagerCard(
    modifier: Modifier,
    monthBudget: Long,
    monthUsed: Long,
    customs: List<BudgetProgress>,
    onClick: () -> Unit
) {
    val pages = remember(monthBudget, monthUsed, customs) {
        // 只翻「进行中且启用」的：已结束/暂停的翻出来只会看到空进度，没有决策价值
        val live = customs.filter { it.budget.enabled && it.phase != 2 }
        val catBudgets = live.filter { it.budget.isCategoryBudget() }
        val otherBudgets = live.filterNot { it.budget.isCategoryBudget() }
        val alloc = budgetAllocation(monthBudget, catBudgets)
        buildList {
            if (monthBudget > 0L) {
                add(
                    BudgetPage(
                        title = "本月预算",
                        used = monthUsed,
                        total = monthBudget,
                        notes = when {
                            alloc.allocated <= 0L -> ""
                            alloc.over -> "已分配 " + amountText(alloc.allocated) +
                                " · 超 " + amountText(alloc.overallocated)
                            else -> "已分配 " + amountText(alloc.allocated) +
                                " · 未分配 " + amountText(alloc.unallocated)
                        }
                    )
                )
            }
            catBudgets.forEach {
                add(
                    BudgetPage(
                        title = it.budget.name + " · 占月度预算",
                        used = it.usedCents,
                        total = it.totalCents,
                        notes = if (monthBudget > 0L) "本月总额 " + amountText(monthBudget)
                        else "独立上限（还没设总额）"
                    )
                )
            }
            otherBudgets.forEach {
                add(
                    BudgetPage(
                        title = it.budget.name,
                        used = it.usedCents,
                        total = it.totalCents,
                        notes = "独立预算，不占月度总额"
                    )
                )
            }
        }
    }

    if (pages.isEmpty()) {
        EmptyBudgetCard(modifier, onClick)
        return
    }

    val state = rememberPagerState { pages.size }
    Box(
        modifier
            .height(CARD_H)
            .clip(RoundedCornerShape(Radius.lg))
    ) {
        HorizontalPager(state = state, modifier = Modifier.fillMaxSize()) { i ->
            BudgetPageCard(pages[i], i, pages.size, onClick)
        }
    }
}

@Composable
private fun BudgetPageCard(page: BudgetPage, index: Int, count: Int, onClick: () -> Unit) {
    val ratio = if (page.total > 0L) page.used.toFloat() / page.total else 0f
    val over = page.used > page.total
    val colors = when {
        over -> BudgetOver
        ratio >= 0.8f -> BudgetWarn
        else -> BudgetOk
    }
    val bar = (ratio.coerceIn(0f, 1f))

    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(colors))
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.Flag,
                null,
                tint = Color.White.copy(alpha = 0.86f),
                modifier = Modifier.size(13.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                page.title,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.86f),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                // 半宽卡只有 ~135dp：分类页标题带「· 占月度预算」后缀，长分类名会顶出卡片。
                // 这一行只有一个带 weight 的子项，不会和别的 weight 抢宽度
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "¥" + amountText(page.used),
            fontSize = 19.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.4).sp,
            color = Color.White,
            maxLines = 1
        )
        Spacer(Modifier.weight(1f))
        Box(
            Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.White.copy(alpha = 0.28f))
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(bar)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White)
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (over) "超 " + amountText(page.used - page.total)
                else (ratio * 100).toInt().toString() + "% · 剩 " + amountText(page.total - page.used),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.9f),
                maxLines = 1
            )
            Spacer(Modifier.weight(1f))
            if (count > 1) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    repeat(count) { i ->
                        val on = i == index
                        Box(
                            Modifier
                                .width(if (on) 9.dp else 4.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = if (on) 0.95f else 0.4f))
                        )
                    }
                }
            }
        }
        if (page.notes.isNotEmpty()) {
            Spacer(Modifier.height(3.dp))
            Text(
                page.notes,
                fontSize = 9.5.sp,
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EmptyBudgetCard(modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .height(CARD_H)
            .clip(RoundedCornerShape(Radius.lg))
            .background(Color.White)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.Flag,
                null,
                tint = Color(0xFFB4BDCC),
                modifier = Modifier.size(13.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                "本月预算",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF8A93A5)
            )
        }
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF4C7DF0).copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Add,
                    null,
                    tint = Color(0xFF4C7DF0),
                    modifier = Modifier.size(13.dp)
                )
            }
            Spacer(Modifier.width(6.dp))
            Text(
                "设置本月预算",
                fontSize = TypeScale.body,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF4C7DF0)
            )
        }
        Spacer(Modifier.weight(1f))
    }
}

/**
 * 攒钱卡（v2.61 建，v2.64 接真数据）。
 *
 * 上一版是个纯入口（点开说明弹窗），现在显示**所有进行中计划的合计**：
 * 半宽卡放不下多条计划的明细，所以这里只回答「一共攒了多少 / 离目标还有多远」，
 * 明细进攒钱页看。没建计划时仍是绿色 CTA，但文案从「开始攒钱」改成能看出
 * 这一版真的会算数 —— 用户已经被 BETA 骗过一次，不能再给一个点开是说明页的入口。
 */
@Composable
private fun SavingCard(
    modifier: Modifier,
    plans: List<SavingProgress>,
    onClick: () -> Unit
) {
    val active = plans.filter { !it.plan.done }
    val target = active.sumOf { it.targetCents }
    val saved = active.sumOf { it.savedCents }
    val ratio = if (target > 0L) (saved.toFloat() / target).coerceIn(0f, 1f) else 0f

    Column(
        modifier
            .height(CARD_H)
            .clip(RoundedCornerShape(Radius.lg))
            .background(Brush.linearGradient(SavingGreen))
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.Savings,
                null,
                tint = Color.White.copy(alpha = 0.86f),
                modifier = Modifier.size(13.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                "攒钱计划",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.86f)
            )
            Spacer(Modifier.weight(1f))
            if (active.isNotEmpty()) {
                Text(
                    active.size.toString() + " 项",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.8f)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        if (active.isEmpty()) {
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.24f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Add,
                        null,
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    "开始攒钱",
                    fontSize = TypeScale.body,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
            Spacer(Modifier.weight(1f))
        } else {
            Text(
                "¥" + amountText(saved),
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.4).sp,
                color = Color.White,
                maxLines = 1
            )
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.28f))
            ) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(ratio)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White)
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    (ratio * 100).toInt().toString() + "%",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.9f)
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "目标 " + amountText(target),
                    fontSize = 9.5.sp,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1
                )
            }
        }
    }
}
