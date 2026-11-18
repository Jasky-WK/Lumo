package com.qingjizhang.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingjizhang.app.data.Budget
import com.qingjizhang.app.data.BudgetDirection
import com.qingjizhang.app.data.BudgetPeriod
import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.CategoryType
import com.qingjizhang.app.ui.components.*
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.util.orderedCategories
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.BudgetProgress
import com.qingjizhang.app.vm.deleteBudget
import com.qingjizhang.app.vm.saveBudget
import com.qingjizhang.app.vm.toggleBudgetEnabled
import java.time.LocalDate

/**
 * 预算中心（v2.62.0）。
 *
 * ## 为什么要单独一页
 * 以前预算散在三处：设置 →「月度预算」一个输入框、设置 →「自定义预算」一串列表、
 * 总览页一块只读进度。用户在首页看到「已用 1,890 / 3,000」，想改额度得先摸进设置，
 * 进去以后还要再找是哪一项。预算这件事有「一个总额 + 若干分类 + 若干时段」的层级关系，
 * 拆成三个入口就永远看不出这个关系。
 *
 * ## 三层结构
 * 1. **本月总预算** —— `ledger.monthlyBudgetCents`。全 App 唯一的月度总额，统计口径也用它
 *    （[AppViewModel.budgetUsedCents] 已排除「不计入预算」的账单）。
 * 2. **分类预算** —— 落在 `Budget` 表，`categoryId != 0 && recurKind == 每月`。
 *    这样自动按月滚动，不用每月重建；进度复用 [BudgetProgress]，和时段预算同一套账。
 * 3. **时段预算** —— 其余 `Budget`：自定义起止、每周 / 每年、不限分类的专项。
 *
 * 「分类预算」和「时段预算」在库里是同一张表，这里靠 `categoryId + 每月` 这一个条件分流。
 * 不做成两张表是因为用户随时可能把一条分类预算改成「只限这两个月」，
 * 那时它应该就地变成时段预算，而不是让用户删了重建。
 */
@Composable
internal fun BudgetCenterScreen(
    vm: AppViewModel,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val ledger by vm.currentLedger.collectAsStateWithLifecycle()
    val monthUsed by vm.budgetUsedCents.collectAsStateWithLifecycle()
    val progress by vm.budgetProgress.collectAsStateWithLifecycle()

    var editMonth by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Budget?>(null) }
    var addingCategory by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Budget?>(null) }

    val monthBudget = ledger?.monthlyBudgetCents ?: 0L
    // 分类预算 = 挂了分类 + 每月循环；其余都算时段预算
    val categoryBudgets = remember(progress) {
        progress.filter { it.budget.categoryId != 0L && it.budget.recurKind == BudgetPeriod.MONTHLY }
    }
    val otherBudgets = remember(progress) {
        progress.filterNot { it.budget.categoryId != 0L && it.budget.recurKind == BudgetPeriod.MONTHLY }
    }

    if (editMonth) {
        InputDialog(
            title = "设置月度预算",
            initial = if (monthBudget > 0L) Money.text(monthBudget) else "",
            label = "预算金额（元），留空表示不设预算",
            numberOnly = true,
            onConfirm = { text ->
                vm.setBudget(if (text.isBlank()) 0L else (Money.parse(text) ?: 0L))
            },
            onDismiss = { editMonth = false }
        )
    }
    if (creating) {
        BudgetEditSheet(vm = vm, editing = null, onDismiss = { creating = false })
    }
    editing?.let { b ->
        BudgetEditSheet(vm = vm, editing = b, onDismiss = { editing = null })
    }
    if (addingCategory) {
        CategoryBudgetDialog(vm = vm, existing = categoryBudgets, onDismiss = { addingCategory = false })
    }
    deleting?.let { b ->
        ConfirmDialog(
            title = "删除预算「${b.name}」？",
            text = "只删除这条预算定义，历史账单、账户余额与收支统计都不受影响。",
            confirmText = "删除",
            danger = true,
            onConfirm = { vm.deleteBudget(b) },
            onDismiss = { deleting = null }
        )
    }

    Column(Modifier.fillMaxSize()) {
        BackTopBar(title = "预算中心", onBack = onBack)

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp)
                .padding(bottom = 24.dp)
        ) {
            MonthBudgetCard(
                budget = monthBudget,
                used = monthUsed,
                onClick = { editMonth = true }
            )

            // ---------------- 分类预算 ----------------
            SectionTitle(
                "分类预算",
                trailing = if (categoryBudgets.isEmpty()) "按月重复"
                else "共 ${categoryBudgets.size} 项 · 按月重复"
            )
            if (categoryBudgets.isEmpty()) {
                HintCard(
                    title = "还没有分类预算",
                    hint = "给「餐饮」「交通」这类一级分类各设一个上限，和总预算一起看才分得清钱被谁花了"
                ) {
                    AddRow("添加分类预算") { addingCategory = true }
                }
            } else {
                categoryBudgets.forEach { p ->
                    CardBox(Modifier.padding(bottom = 8.dp)) {
                        CategoryBudgetRow(
                            p = p,
                            onClick = { editing = p.budget },
                            onToggle = { vm.toggleBudgetEnabled(p.budget) },
                            onDelete = { deleting = p.budget }
                        )
                    }
                }
                CardBox {
                    AddRow("添加分类预算") { addingCategory = true }
                }
            }

            // ---------------- 时段预算 ----------------
            SectionTitle("时段预算", trailing = "自定义时间段 · 每周 / 每年")
            if (otherBudgets.isEmpty()) {
                HintCard(
                    title = "还没有时段预算",
                    hint = "适合「旅游基金」这类有明确起止的事情，也可以设成每周 / 每年自动续期"
                ) {
                    AddRow("新建时段预算") { creating = true }
                }
            } else {
                // 复用设置页那张卡：编辑 / 暂停 / 删除 / 层级缩进都已经在里面
                val flat = remember(otherBudgets) { flattenBudgetTree(otherBudgets) }
                flat.forEach { (p, indent) ->
                    CardBox(Modifier.padding(bottom = 8.dp)) {
                        BudgetCard(
                            p = p,
                            onEdit = { editing = p.budget },
                            onToggle = { vm.toggleBudgetEnabled(p.budget) },
                            onDelete = { deleting = p.budget },
                            indent = indent,
                            childCount = otherBudgets.count { it.budget.parentId == p.budget.id }
                        )
                    }
                }
                CardBox {
                    AddRow("新建时段预算") { creating = true }
                }
            }

            // ---------------- 提醒 ----------------
            SectionTitle("提醒")
            CardBox(Modifier.padding(top = 2.dp)) {
                Column {
                    CueRow(
                        icon = { Icon(Icons.Rounded.NotificationsActive, null, tint = Orange, modifier = Modifier.size(17.dp)) },
                        title = "预算预警线与超支提醒",
                        hint = "到线先提醒一次，真超支再提醒一次；每个自然月各最多一条",
                        onClick = onOpenSettings
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                "总预算与分类预算、时段预算并存，互不冲突：总预算管「这个月整体花多少」，" +
                    "分类和时段管「某一块花多少」。同一笔账单会同时计入两层，这是有意的 —— " +
                    "两层回答的是不同问题。",
                fontSize = TypeScale.caption,
                color = Sub,
                lineHeight = 17.sp,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
    }
}

/** 层级铺开：父在上、子缩进（与设置页同一套规则） */
internal fun flattenBudgetTree(list: List<BudgetProgress>): List<Pair<BudgetProgress, Boolean>> {
    val ids = list.mapTo(HashSet()) { it.budget.id }
    val out = ArrayList<Pair<BudgetProgress, Boolean>>(list.size)
    list.filter { it.budget.parentId == 0L || it.budget.parentId !in ids }
        .forEach { parent ->
            out += parent to false
            list.filter { it.budget.parentId == parent.budget.id }.forEach { out += it to true }
        }
    // 兜底：环 / 异常数据不能丢
    list.filter { p -> out.none { it.first.budget.id == p.budget.id } }.forEach { out += it to false }
    return out
}

/** 本月总预算：整宽色卡，颜色跟首页预算卡完全一致（同一档阈值，两处读同一个状态） */
@Composable
private fun MonthBudgetCard(budget: Long, used: Long, onClick: () -> Unit) {
    val ratio = if (budget > 0L) used.toFloat() / budget else 0f
    val over = budget > 0L && used > budget
    val colors = when {
        budget <= 0L -> listOf(Color(0xFF4C7DF0), Color(0xFF6D97F5))
        over -> BudgetOver
        ratio >= 0.8f -> BudgetWarn
        else -> BudgetOk
    }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .clip(RoundedCornerShape(Radius.lg))
            .background(Brush.linearGradient(colors))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 15.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.Flag,
                null,
                tint = Color.White.copy(alpha = 0.86f),
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                "本月总预算",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.88f)
            )
            Spacer(Modifier.weight(1f))
            Text(
                if (budget <= 0L) "点这里设置 ›" else "修改 ›",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.9f)
            )
        }
        Spacer(Modifier.height(8.dp))

        if (budget <= 0L) {
            Text(
                "还没设",
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.6).sp,
                color = Color.White
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "设一个整月上限，首页那张卡才有进度可看",
                fontSize = TypeScale.caption,
                color = Color.White.copy(alpha = 0.88f)
            )
        } else {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "¥" + amountText(used),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.6).sp,
                    color = Color.White
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    "/ " + amountText(budget),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.82f),
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White.copy(alpha = 0.28f))
            ) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(ratio.coerceIn(0f, 1f))
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.White)
                )
            }
            Spacer(Modifier.height(7.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (over) "已超 " + amountText(used - budget)
                    else "剩 " + amountText(budget - used),
                    fontSize = TypeScale.caption,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.92f)
                )
                Spacer(Modifier.weight(1f))
                Text(
                    (ratio * 100).toInt().toString() + "%",
                    fontSize = TypeScale.caption,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }
}

/**
 * 分类预算的一行：分类名 + 额度、进度条、已用。
 *
 * 不复用 [BudgetCard] 是因为那边一行要塞「口径 / 循环 / 状态」三枚标签，
 * 分类预算这些标签全是同一个值（支出口径 · 每月 · 进行中），重复六遍纯属噪声。
 */
@Composable
private fun CategoryBudgetRow(
    p: BudgetProgress,
    onClick: () -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit
) {
    val b = p.budget
    val barColor = when {
        !b.enabled -> Muted
        p.overspent -> Expense
        p.ratio >= 0.8f -> Orange
        else -> Primary
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                b.name,
                fontSize = TypeScale.body,
                fontWeight = FontWeight.SemiBold,
                color = if (b.enabled) Ink else Sub,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                // ⚠️ 只能有一个 weight：名字占满剩余空间（超长省略），金额自然贴右。
                // 名字这里写 `weight(1f, fill = false)` 再加一个 `Spacer(weight(1f))` 的话，
                // 第一段就已经把可用宽度分配完了，第二个 weight 只能分到 0
                modifier = Modifier.weight(1f)
            )
            if (!b.enabled) {
                Spacer(Modifier.width(6.dp))
                BudgetPausedTag()
            }
            Spacer(Modifier.width(8.dp))
            Text(
                amountText(p.usedCents) + " / " + amountText(p.totalCents),
                fontSize = TypeScale.body,
                fontWeight = FontWeight.Bold,
                color = if (p.overspent) Expense else Ink
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (b.enabled) Line else Line.copy(alpha = 0.6f))
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(if (b.enabled) p.ratio else 0f)
                    .clip(RoundedCornerShape(2.dp))
                    .background(barColor)
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (!b.enabled) "已暂停" else if (p.overspent)
                    "超 " + amountText(p.overspentCents) else "剩 " + amountText(p.remainingCents),
                fontSize = TypeScale.caption,
                color = if (p.overspent && b.enabled) Expense else Sub
            )
            Spacer(Modifier.weight(1f))
            // 暂停 / 删除：分类预算不用长按，两个动作直接摊在这里
            Text(
                if (b.enabled) "暂停" else "启用",
                fontSize = TypeScale.caption,
                color = Sub,
                modifier = Modifier
                    .clip(RoundedCornerShape(Radius.xs))
                    .clickable { onToggle() }
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            )
            Spacer(Modifier.width(2.dp))
            Text(
                "删除",
                fontSize = TypeScale.caption,
                color = Sub,
                modifier = Modifier
                    .clip(RoundedCornerShape(Radius.xs))
                    .clickable { onDelete() }
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun BudgetPausedTag() {
    Box(
        Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Muted.copy(alpha = 0.14f))
            .padding(horizontal = 5.dp, vertical = 1.dp)
    ) {
        Text("已暂停", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Sub)
    }
}

@Composable
private fun HintCard(title: String, hint: String, action: @Composable () -> Unit) {
    CardBox {
        Column {
            Row(
                Modifier.padding(horizontal = 15.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(PrimaryBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Flag, null, tint = Primary, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(11.dp))
                Column {
                    Text(title, fontSize = TypeScale.body, color = Ink)
                    Spacer(Modifier.height(3.dp))
                    Text(hint, fontSize = TypeScale.caption, color = Sub, lineHeight = 15.sp)
                }
            }
            RowDivider()
            action()
        }
    }
}

@Composable
private fun AddRow(text: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Rounded.Add, null, tint = Primary, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, fontSize = TypeScale.body, color = Primary, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CueRow(
    icon: @Composable () -> Unit,
    title: String,
    hint: String,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 15.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon()
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = TypeScale.body, color = Ink)
            Spacer(Modifier.height(3.dp))
            Text(hint, fontSize = TypeScale.caption, color = Sub, lineHeight = 15.sp)
        }
        Text("›", fontSize = 17.sp, color = Muted)
    }
}

/**
 * 添加分类预算：选一个一级支出分类 + 填额度。
 *
 * 为什么不复用 [BudgetEditSheet]：那里面板有名称、起止、方向、账户、关键词、循环、结转、
 * 上级预算八组控件，而「分类预算」只关心两件事。八个控件里选一个分类，新用户会以为
 * 自己漏填了什么。这里两个动作做完，剩下七个字段全部走默认值（每月循环、支出口径、不限账户）。
 */
@Composable
private fun CategoryBudgetDialog(
    vm: AppViewModel,
    existing: List<BudgetProgress>,
    onDismiss: () -> Unit
) {
    val categories by vm.categories.collectAsStateWithLifecycle()
    val ledgerId by vm.currentLedgerId.collectAsStateWithLifecycle()

    // 只列一级支出分类；已经设过预算的分类不再出现（再设一条同名的只会两套进度打架）
    val used = remember(existing) { existing.mapTo(HashSet()) { it.budget.categoryId } }
    val options = remember(categories, used) {
        orderedCategories(categories)
            .filter { it.parentId == 0L && it.type == CategoryType.EXPENSE && !it.hidden && it.id !in used }
    }

    var picked by remember { mutableStateOf<Category?>(options.firstOrNull()) }
    var amount by remember { mutableStateOf("") }

    val thisMonth = remember { DateFmt.monthRange(LocalDate.now()) }
    val valid = picked != null && (Money.parse(amount) ?: 0L) > 0L

    AppDialog(
        onDismissRequest = onDismiss,
        // 带输入框必须走独立 Window：玻璃浮层画在主 Window 里，键盘一弹就会把浮层顶走
        keyboard = true,
        title = { Text("添加分类预算", fontSize = TypeScale.title, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                if (options.isEmpty()) {
                    Text(
                        "所有一级支出分类都已经有预算了。要改额度，直接点列表里那一行。",
                        fontSize = TypeScale.body,
                        color = Ink,
                        lineHeight = 20.sp
                    )
                } else {
                    Text("选一个分类", fontSize = TypeScale.caption, color = Sub)
                    Spacer(Modifier.height(7.dp))
                    // 分类可能二十多个，横向滑动比换行铺开省一半高度
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        options.forEach { c ->
                            val on = picked?.id == c.id
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(Radius.pill))
                                    .background(if (on) PrimaryBg else Bg.copy(alpha = 0.9f))
                                    .clickable { picked = c }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    c.name,
                                    fontSize = TypeScale.body,
                                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                                    color = if (on) Primary else Ink
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("每月上限（元）", fontSize = TypeScale.caption, color = Sub)
                    Spacer(Modifier.height(6.dp))
                    androidx.compose.material3.OutlinedTextField(
                        value = amount,
                        onValueChange = { t ->
                            // 只留数字与小数点，避免用户粘进来带单位的文本
                            amount = t.filter { it.isDigit() || it == '.' }
                        },
                        singleLine = true,
                        placeholder = { Text("例如 1500", fontSize = TypeScale.body, color = Muted) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "存下来是一条「每月自动续期」的预算，每月 1 号自动进入新一期，不用重建。",
                        fontSize = TypeScale.caption,
                        color = Sub,
                        lineHeight = 15.sp
                    )
                }
            }
        },
        confirmButton = {
            if (options.isNotEmpty()) {
                androidx.compose.material3.TextButton(
                    onClick = {
                        val c = picked ?: return@TextButton
                        vm.saveBudget(
                            Budget(
                                ledgerId = ledgerId,
                                name = c.name,
                                startMillis = thisMonth.first,
                                endMillis = thisMonth.second - 1L,
                                amountCents = Money.parse(amount) ?: 0L,
                                direction = BudgetDirection.EXPENSE,
                                categoryId = c.id,
                                recurKind = BudgetPeriod.MONTHLY,
                                enabled = true
                            ),
                            isNew = true
                        )
                        onDismiss()
                    },
                    enabled = valid
                ) {
                    Text(
                        "保存",
                        color = if (valid) Primary else Muted,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text("取消", color = Sub)
            }
        }
    )
}
