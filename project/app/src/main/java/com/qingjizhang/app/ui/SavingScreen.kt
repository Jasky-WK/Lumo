package com.qingjizhang.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingjizhang.app.data.Account
import com.qingjizhang.app.data.AccountType
import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.CategoryType
import com.qingjizhang.app.data.SavingLogic
import com.qingjizhang.app.data.SavingPlan
import com.qingjizhang.app.data.SavingProgress
import com.qingjizhang.app.ui.components.*
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.util.orderedCategories
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.deleteSavingPlan
import com.qingjizhang.app.vm.saveSavingPlan
import com.qingjizhang.app.vm.toast
import com.qingjizhang.app.vm.toggleSavingDone
import java.time.LocalDate
import kotlinx.coroutines.launch

/**
 * 攒钱计划（v2.64.0）。
 *
 * ## 它是「归类」，不是「搬钱」
 * 一个计划 = 一组来源规则 + 一个目标。来源命中的进账累计起来就是「攒了多少」。
 * 不动账户余额、不生成任何流水 —— 真想搬钱，用户自己记一笔互转，
 * 那笔互转自然会被「转入指定账户」这条规则命中。
 *
 * ## 为什么要「来源」而不是「从某个账户扣」
 * 钱在 App 里就是流水，没有「这笔钱属于哪个目标」这种属性。硬要绑账户，
 * 就得在记账时多问一句「这笔算攒钱吗」，那是给每一笔日常消费加负担。
 * 按来源筛的好处是：计划建好之后再记的账也自动算进来，不用回头补标记。
 *
 * ## 时间有两层
 * - **统计时段**：算哪段时间的进账（默认本月，可改）；
 * - **目标日期**：只做倒计时提示，不参与筛选。
 */
@Composable
internal fun SavingScreen(
    vm: AppViewModel,
    onBack: () -> Unit
) {
    val progress by vm.savingProgress.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SavingPlan?>(null) }
    var deleting by remember { mutableStateOf<SavingPlan?>(null) }

    val active = progress.filter { !it.plan.done }
    val finished = progress.filter { it.plan.done }

    if (creating) SavingPlanSheet(vm = vm, editing = null, onDismiss = { creating = false })
    editing?.let { p ->
        SavingPlanSheet(vm = vm, editing = p, onDismiss = { editing = null })
    }
    deleting?.let { p ->
        ConfirmDialog(
            title = "删除攒钱计划「${p.name}」？",
            text = "只删除这条计划和它的进度；账单、账户余额与收支统计都不受影响。",
            confirmText = "删除",
            danger = true,
            onConfirm = { vm.deleteSavingPlan(p) },
            onDismiss = { deleting = null }
        )
    }

    // 与预算中心同一套骨架：顶栏钉住 + 模糊，内容从它下面穿过
    GlassPageScaffold(title = "攒钱计划", onBack = onBack) { top ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = top)
                .padding(horizontal = 14.dp)
                .padding(bottom = 24.dp)
        ) {
            TotalSavingCard(progress)

            SectionTitle(
                "进行中",
                trailing = if (active.isEmpty()) "还没建计划" else "共 ${active.size} 项"
            )
            if (active.isEmpty()) {
                CardBox {
                    InlineEmpty(
                        icon = Icons.Rounded.Savings,
                        title = "还没有进行中的攒钱计划",
                        hint = "挑一类进账（比如工资、或者每月转到某张卡的转账），设一个目标，" +
                            "之后这类钱会自动累计进来，不用每笔手动标记。"
                    )
                }
            } else {
                active.forEach { p ->
                    CardBox(Modifier.padding(bottom = 8.dp)) {
                        SavingRow(
                            p = p,
                            onClick = { editing = p.plan },
                            onToggleDone = { vm.toggleSavingDone(p.plan) }
                        )
                    }
                }
            }
            CardBox {
                AddSavingRow { creating = true }
            }

            if (finished.isNotEmpty()) {
                SectionTitle("已完成", trailing = "共 ${finished.size} 项")
                finished.forEach { p ->
                    CardBox(Modifier.padding(bottom = 8.dp)) {
                        SavingRow(
                            p = p,
                            onClick = { editing = p.plan },
                            onToggleDone = { vm.toggleSavingDone(p.plan) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                "进度按「命中的进账」累计，不看余额、不挪钱：这个月工资进账 8,000 就是攒了 8,000。" +
                    "删除计划不会影响任何账单；标记完成后进度条会停下来，之后进来的钱不再计入看板，" +
                    "但那一项本身仍可随时取消完成。",
                fontSize = TypeScale.caption,
                color = Sub,
                lineHeight = 17.sp,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}

/** 合计卡：所有**进行中**计划加起来的目标与已攒（已完成的算历史成绩，不占这个总数） */
@Composable
private fun TotalSavingCard(list: List<SavingProgress>) {
    val active = list.filter { !it.plan.done }
    val target = active.sumOf { it.targetCents }
    val saved = active.sumOf { it.savedCents }
    val ratio = if (target > 0L) (saved.toFloat() / target).coerceIn(0f, 1f) else 0f

    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .clip(RoundedCornerShape(Radius.lg))
            .background(Brush.linearGradient(SavingGreen))
            .padding(horizontal = 16.dp, vertical = 15.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.Savings,
                null,
                tint = Color.White.copy(alpha = 0.86f),
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                "进行中的计划",
                fontSize = TypeScale.caption,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.88f)
            )
            Spacer(Modifier.weight(1f))
            Text(
                if (active.isEmpty()) "—" else active.size.toString() + " 项",
                fontSize = TypeScale.caption,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.9f)
            )
        }
        Spacer(Modifier.height(8.dp))
        if (active.isEmpty()) {
            Text(
                "还没开始攒",
                fontSize = TypeScale.display,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.6).sp,
                color = Color.White
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "设一个目标，挑一类进账，进度会自己往前走",
                fontSize = TypeScale.caption,
                color = Color.White.copy(alpha = 0.88f)
            )
        } else {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "¥" + amountText(saved),
                    fontSize = TypeScale.display,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.6).sp,
                    color = Color.White
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    "/ " + amountText(target),
                    fontSize = TypeScale.body,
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
                        .fillMaxWidth(ratio)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.White)
                )
            }
            Spacer(Modifier.height(7.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (saved >= target) "已达成 " + amountText(saved - target) + " 超额"
                    else "还差 " + amountText(target - saved),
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
 * 一条计划的卡片行。
 *
 * 已完成的一律走灰色（进度条、金额、勾选图标），不再用绿色 ——
 * 「绿色进度条 + 已完成标记」两种信号会打架，用户会以为还在进行。
 */
@Composable
private fun SavingRow(
    p: SavingProgress,
    onClick: () -> Unit,
    onToggleDone: () -> Unit
) {
    val done = p.plan.done
    val barColor = when {
        done -> Muted
        p.reached -> SavingGreen.first()
        else -> Primary
    }
    val left = SavingLogic.daysLeft(p.plan, LocalDate.now())
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                p.plan.name,
                fontSize = TypeScale.body,
                fontWeight = FontWeight.SemiBold,
                color = if (done) Sub else Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            // v2.74.0：视觉还是 20dp 的圈，但触摸区撑到 36dp
            // —— 原来只有 20dp，拇指基本点不中（无障碍检查里是最小的一处）
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClickLabel = if (done) "取消完成" else "标记完成") { onToggleDone() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = if (done) "取消完成" else "标记完成",
                    tint = if (done) SavingGreen.first() else Muted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                "¥" + amountText(p.savedCents),
                fontSize = TypeScale.title,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.3).sp,
                color = if (done) Sub else Ink
            )
            Spacer(Modifier.width(4.dp))
            Text(
                "/ " + amountText(p.targetCents),
                fontSize = TypeScale.caption,
                color = Sub,
                modifier = Modifier.padding(bottom = 2.dp)
            )
            Spacer(Modifier.weight(1f))
            Text(
                p.percent.toString() + "%",
                fontSize = TypeScale.caption,
                fontWeight = FontWeight.Bold,
                color = if (done) Muted else Primary
            )
        }
        Spacer(Modifier.height(7.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (done) Line.copy(alpha = 0.6f) else Line)
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(p.ratio)
                    .clip(RoundedCornerShape(2.dp))
                    .background(barColor)
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                when {
                    done -> "已完成"
                    p.reached -> "已达成目标"
                    else -> "还差 " + amountText(p.remainingCents)
                },
                fontSize = TypeScale.caption,
                fontWeight = if (p.reached && !done) FontWeight.SemiBold else FontWeight.Normal,
                color = if (p.reached && !done) SavingGreen.first() else Sub
            )
            Spacer(Modifier.weight(1f))
            Text(
                targetDateText(left),
                fontSize = TypeScale.caption,
                color = if (left != null && left < 0 && !done) Expense else Muted
            )
        }
        if (p.hitCount > 0) {
            Spacer(Modifier.height(3.dp))
            Text(
                "共 " + p.hitCount + " 笔进账计入",
                fontSize = TypeScale.caption,
                color = Muted
            )
        }
    }
}

/** 目标日期那行文案：没设 / 还剩 N 天 / 今天到期 / 已过期 N 天 */
private fun targetDateText(daysLeft: Long?): String = when {
    daysLeft == null -> "不设目标日期"
    daysLeft > 0L -> "还剩 " + daysLeft + " 天"
    daysLeft == 0L -> "今天到期"
    else -> "已过期 " + (-daysLeft) + " 天"
}

@Composable
private fun AddSavingRow(onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Rounded.Add, null, tint = SavingGreen.first(), modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            "新建攒钱计划",
            fontSize = TypeScale.body,
            color = SavingGreen.first(),
            fontWeight = FontWeight.Bold
        )
    }
}

// ---------------------------------------------------------------- 编辑面板

private const val PERIOD_MONTH = 0
private const val PERIOD_QUARTER = 1
private const val PERIOD_YEAR = 2
private const val PERIOD_ALL = 3
private const val PERIOD_CUSTOM = 4

/**
 * 新建 / 编辑攒钱计划。
 *
 * 面板顺序按「用户心里的顺序」排：叫什么 → 攒多少 → 攒到什么时候 → 算哪些进账 → 备注。
 * 时段放在目标日期后面，是因为它属于「怎么算」而不是「要达成什么」，前面三行才是目标本身。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SavingPlanSheet(
    vm: AppViewModel,
    editing: SavingPlan?,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val ledgerId by vm.currentLedgerId.collectAsStateWithLifecycle()

    val today = remember { LocalDate.now() }
    var name by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var targetDate by remember { mutableStateOf<LocalDate?>(null) }
    var periodIndex by remember { mutableStateOf(PERIOD_MONTH) }
    var startDate by remember { mutableStateOf(DateFmt.dateOf(DateFmt.monthRange(today).first)) }
    var endDate by remember { mutableStateOf(today) }
    var includeIncome by remember { mutableStateOf(true) }
    var includeTransfer by remember { mutableStateOf(false) }
    var pickedCats by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var pickedAccounts by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var note by remember { mutableStateOf("") }
    var showsStart by remember { mutableStateOf(false) }
    var showsEnd by remember { mutableStateOf(false) }
    var showsTarget by remember { mutableStateOf(false) }

    LaunchedEffect(editing) {
        val e = editing ?: return@LaunchedEffect
        name = e.name
        amount = Money.text(e.targetCents)
        targetDate = if (e.targetDateMillis > 0L) DateFmt.dateOf(e.targetDateMillis) else null
        startDate = DateFmt.dateOf(e.startMillis)
        endDate = DateFmt.dateOf(e.endMillis)
        periodIndex = PERIOD_CUSTOM
        includeIncome = e.includeIncome
        includeTransfer = e.includeTransfer
        pickedCats = SavingLogic.csvIds(e.categoryIdsCsv)
        pickedAccounts = SavingLogic.csvIds(e.toAccountIdsCsv)
        note = e.note
    }

    fun applyPeriod(i: Int) {
        periodIndex = i
        val month = DateFmt.monthRange(today)
        when (i) {
            PERIOD_MONTH -> {
                startDate = DateFmt.dateOf(month.first)
                endDate = today
            }
            PERIOD_QUARTER -> {
                startDate = today.withDayOfMonth(1).minusMonths(2)
                endDate = today
            }
            PERIOD_YEAR -> {
                startDate = today.withDayOfYear(1)
                endDate = today
            }
            PERIOD_ALL -> {
                startDate = LocalDate.of(2000, 1, 1)
                endDate = today
            }
        }
    }

    fun close() {
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
    }

    fun save() {
        val cents = Money.parse(if (amount.isBlank()) "0" else amount) ?: 0L
        when {
            name.isBlank() -> vm.toast("给这个计划起个名字")
            cents <= 0L -> vm.toast("请输入目标金额")
            !includeIncome && !includeTransfer -> vm.toast("至少要选一种进账来源")
            includeTransfer && pickedAccounts.isEmpty() ->
                vm.toast("选了「转入账户」但没选账户，这条来源不会命中任何账单")
            endDate.isBefore(startDate) -> vm.toast("统计时段的结束日期不能早于开始")
            else -> {
                val plan = SavingPlan(
                    id = editing?.id ?: 0L,
                    ledgerId = editing?.ledgerId ?: ledgerId,
                    name = name.trim(),
                    targetCents = cents,
                    startMillis = DateFmt.toMillis(startDate),
                    endMillis = DateFmt.toMillis(endDate),
                    targetDateMillis = targetDate?.let { DateFmt.toMillis(it) } ?: 0L,
                    categoryIdsCsv = SavingLogic.toCsv(pickedCats),
                    toAccountIdsCsv = SavingLogic.toCsv(pickedAccounts),
                    includeIncome = includeIncome,
                    includeTransfer = includeTransfer,
                    note = note.trim(),
                    done = editing?.done ?: false,
                    doneAtMillis = editing?.doneAtMillis ?: 0L,
                    sortOrder = editing?.sortOrder ?: 0,
                    createdAt = editing?.createdAt ?: System.currentTimeMillis()
                )
                vm.saveSavingPlan(plan, isNew = editing == null)
                close()
            }
        }
    }

    // 只列一级收入分类：绑一级含其下所有小类，选小类再选大类等于重复
    val incomeCats = remember(categories) {
        orderedCategories(categories)
            .filter { it.parentId == 0L && it.type == CategoryType.INCOME && !it.hidden }
    }
    // 转入目标不能是借贷账户：借出去不是攒钱
    val transferTargets = remember(accounts) {
        accounts.filter { it.deletedAt == 0L && it.type != AccountType.LEND }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CardWhite
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 22.dp)
        ) {
            Text(
                if (editing == null) "新建攒钱计划" else "编辑攒钱计划",
                fontSize = TypeScale.title,
                fontWeight = FontWeight.Bold,
                color = Ink
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "挑一类进账当来源，之后这类钱自动累计，不用每笔记账都去标记。不动余额、不生成流水。",
                fontSize = TypeScale.caption,
                color = Sub,
                lineHeight = 17.sp
            )

            Spacer(Modifier.height(12.dp))
            SavingInputRow("计划名称", name, "如：换新手机", { name = it })
            RowDivider()
            SavingInputRow("目标金额", amount, "元，如 8000", { amount = it }, numberOnly = true)

            Spacer(Modifier.height(14.dp))
            Text("目标日期", fontSize = TypeScale.section, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    PickerField(
                        text = targetDate?.let { DateFmt.isoDate(DateFmt.toMillis(it)) } ?: "不设",
                        muted = targetDate == null
                    ) { showsTarget = true }
                }
                if (targetDate != null) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "清除",
                        fontSize = TypeScale.caption,
                        color = Sub,
                        modifier = Modifier
                            .clip(RoundedCornerShape(Radius.xs))
                            .clickable { targetDate = null }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "只用来算「还剩几天」，不影响统计哪段时间的进账",
                fontSize = TypeScale.caption,
                color = Muted,
                lineHeight = 15.sp
            )

            Spacer(Modifier.height(14.dp))
            Text("统计时段", fontSize = TypeScale.section, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(6.dp))
            // v2.71.0：底栏同款分段条（面板是白底，必须给槽色）
            GlassSegBar(
                items = listOf("本月", "近三月", "今年", "不限", "自定义"),
                selected = periodIndex.coerceIn(0, 4),
                onSelect = { applyPeriod(it) },
                height = 36.dp,
                fontSize = TypeScale.sub,
                slot = FieldBg
            )
            if (periodIndex == PERIOD_CUSTOM) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) {
                        PickerField(DateFmt.isoDate(DateFmt.toMillis(startDate)), false) { showsStart = true }
                    }
                    Box(Modifier.weight(1f)) {
                        PickerField(DateFmt.isoDate(DateFmt.toMillis(endDate)), false) { showsEnd = true }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                savingPeriodHint(periodIndex, startDate, endDate),
                fontSize = TypeScale.caption,
                color = Sub,
                lineHeight = 15.sp
            )

            Spacer(Modifier.height(14.dp))
            Text("进账来源", fontSize = TypeScale.section, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(2.dp))
            Text(
                "多个来源之间是「或」：命中任何一个都算攒进来",
                fontSize = TypeScale.caption,
                color = Muted
            )

            Spacer(Modifier.height(8.dp))
            SourceToggleRow(
                title = "收入进账",
                hint = if (pickedCats.isEmpty()) "所有收入分类都算" else "已选 ${pickedCats.size} 个分类",
                checked = includeIncome,
                onChange = { includeIncome = it }
            )
            if (includeIncome) {
                Spacer(Modifier.height(7.dp))
                if (incomeCats.isEmpty()) {
                    Text(
                        "还没有收入分类。先去「设置 → 分类管理」加一个，比如「工资」。",
                        fontSize = TypeScale.caption,
                        color = Sub,
                        lineHeight = 15.sp
                    )
                } else {
                    MultiChips(incomeCats.map { it.id to it.name }, pickedCats) { id ->
                        pickedCats = if (id in pickedCats) pickedCats - id else pickedCats + id
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (pickedCats.isEmpty()) "一个都不选 = 所有收入分类都算"
                        else "选中的大类连同它下面的小类一起算",
                        fontSize = TypeScale.caption,
                        color = Muted
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            SourceToggleRow(
                title = "转入指定账户",
                hint = if (pickedAccounts.isEmpty()) "选账户后才生效" else "已选 ${pickedAccounts.size} 个账户",
                checked = includeTransfer,
                onChange = { includeTransfer = it }
            )
            if (includeTransfer) {
                Spacer(Modifier.height(7.dp))
                if (transferTargets.isEmpty()) {
                    Text(
                        "还没有可选的账户。",
                        fontSize = TypeScale.caption,
                        color = Sub
                    )
                } else {
                    MultiChips(transferTargets.map { it.id to it.name }, pickedAccounts) { id ->
                        pickedAccounts = if (id in pickedAccounts) pickedAccounts - id else pickedAccounts + id
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "记一笔「转账」到这些账户时会自动计入；自己账户之间的搬运，不指定账户就不算",
                        fontSize = TypeScale.caption,
                        color = Muted,
                        lineHeight = 14.sp
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            SavingInputRow("备注", note, "选填", { note = it })

            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth()) {
                if (editing != null) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                vm.deleteSavingPlan(editing)
                                close()
                            },
                        shape = RoundedCornerShape(Radius.lg),
                        color = Expense.copy(alpha = 0.10f)
                    ) {
                        Text(
                            "删除",
                            modifier = Modifier.padding(vertical = 12.dp),
                            textAlign = TextAlign.Center,
                            fontSize = TypeScale.body,
                            fontWeight = FontWeight.SemiBold,
                            color = Expense
                        )
                    }
                    Spacer(Modifier.width(9.dp))
                }
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { close() },
                    shape = RoundedCornerShape(Radius.lg),
                    color = FieldBg
                ) {
                    Text(
                        "取消",
                        modifier = Modifier.padding(vertical = 12.dp),
                        textAlign = TextAlign.Center,
                        fontSize = TypeScale.body,
                        color = Sub2
                    )
                }
                Spacer(Modifier.width(9.dp))
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { save() },
                    shape = RoundedCornerShape(Radius.lg),
                    color = SavingGreen.first()
                ) {
                    Text(
                        if (editing == null) "建计划" else "保存",
                        modifier = Modifier.padding(vertical = 12.dp),
                        textAlign = TextAlign.Center,
                        fontSize = TypeScale.body,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }

    if (showsTarget) {
        DateOnlyPickerDialog(
            initial = targetDate ?: today.plusMonths(3),
            onDismiss = { showsTarget = false },
            onConfirm = {
                targetDate = it
                showsTarget = false
            }
        )
    }
    if (showsStart) {
        DateOnlyPickerDialog(
            initial = startDate,
            onDismiss = { showsStart = false },
            onConfirm = {
                startDate = it
                periodIndex = PERIOD_CUSTOM
                showsStart = false
            }
        )
    }
    if (showsEnd) {
        DateOnlyPickerDialog(
            initial = endDate,
            onDismiss = { showsEnd = false },
            onConfirm = {
                endDate = it
                periodIndex = PERIOD_CUSTOM
                showsEnd = false
            }
        )
    }
}

private fun savingPeriodHint(index: Int, start: LocalDate, end: LocalDate): String = when (index) {
    PERIOD_ALL -> "从最早的一笔算到今天 —— 「我已经攒了多少」用这个"
    PERIOD_CUSTOM -> DateFmt.isoDate(DateFmt.toMillis(start)) + " 至 " +
        DateFmt.isoDate(DateFmt.toMillis(end)) + "（含首尾两天）"
    else -> "从 " + DateFmt.isoDate(DateFmt.toMillis(start)) + " 到今天，月初自动往前推"
}

@Composable
private fun SourceToggleRow(
    title: String,
    hint: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.md))
            .background(FieldBgAlt)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = TypeScale.body, color = Ink)
            Spacer(Modifier.height(2.dp))
            Text(hint, fontSize = TypeScale.caption, color = Sub)
        }
        Spacer(Modifier.width(10.dp))
        ToggleSwitch(checked = checked, onChange = onChange)
    }
}

/** 多选胶囊：分类与账户共用同一套外观（id + 显示名），选中态与「设置」里的胶囊一致 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MultiChips(
    items: List<Pair<Long, String>>,
    selected: Set<Long>,
    onToggle: (Long) -> Unit
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        items.forEach { (id, label) ->
            val on = id in selected
            Box(
                Modifier
                    .clip(RoundedCornerShape(Radius.lg))
                    .background(if (on) PrimaryBg else FieldBg)
                    .clickable { onToggle(id) }
                    .padding(horizontal = 11.dp, vertical = 7.dp)
            ) {
                Text(
                    label,
                    fontSize = TypeScale.sub,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                    color = if (on) Primary else Ink,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun PickerField(text: String, muted: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.md))
            .background(FieldBg)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            fontSize = TypeScale.body,
            color = if (muted) Muted else Ink,
            modifier = Modifier.weight(1f)
        )
        Text("›", fontSize = TypeScale.body, color = Muted)
    }
}

@Composable
private fun SavingInputRow(
    label: String,
    value: String,
    placeholder: String,
    onChange: (String) -> Unit,
    numberOnly: Boolean = false
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = TypeScale.body, color = Sub, modifier = Modifier.width(88.dp))
        TextField(
            value = value,
            onValueChange = { t ->
                onChange(if (numberOnly) t.filter { it.isDigit() || it == '.' } else t)
            },
            singleLine = true,
            placeholder = { Text(placeholder, fontSize = TypeScale.body, color = Muted) },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent
            ),
            textStyle = androidx.compose.ui.text.TextStyle(
                fontSize = TypeScale.body,
                color = Ink
            ),
            modifier = Modifier.weight(1f)
        )
    }
}
