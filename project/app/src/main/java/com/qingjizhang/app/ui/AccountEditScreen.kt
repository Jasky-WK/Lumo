package com.qingjizhang.app.ui

import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.data.Account
import com.qingjizhang.app.ui.components.*
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.addAccountType
import com.qingjizhang.app.vm.adjustAccountBalance
import com.qingjizhang.app.vm.balanceOfAccount
import com.qingjizhang.app.vm.deleteAccount
import com.qingjizhang.app.vm.saveAccount
import com.qingjizhang.app.vm.toast
import com.qingjizhang.app.vm.txnCountOfAccount
import com.qingjizhang.app.ui.components.GlassPageScaffold
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * 编辑账户：
 * - 账户备注（浅灰小字显示在名称后面）
 * - 账户类型
 * - 适用于哪些账本（可多选）
 * - 是否计入净资产 / 是否隐藏
 * - 设置账户余额（N31）：确认弹窗底部可选「是否生成账单记录」，默认关闭 ——
 *   关闭时只调整余额（不生成任何账单），开启时按差额生成一笔「漏记款 · 余额调整」账单
 */
@Composable
fun AccountEditScreen(
    vm: AppViewModel,
    accountId: Long,
    onBack: () -> Unit
) {
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    // v2.13.1step：账本过滤查不到时，退一步用「全量账户」——避免关联表缺行时误报「账户不存在」
    val accountsUnfiltered by vm.accountsUnfiltered.collectAsStateWithLifecycle()
    val ledgers by vm.ledgers.collectAsStateWithLifecycle()
    val ledgerId by vm.currentLedgerId.collectAsStateWithLifecycle()
    // 账户类型（N19）：按账本独立，这里读当前账本的类型列表
    val typeList by vm.accountTypes.collectAsStateWithLifecycle()
    val isNew = accountId <= 0L
    val existing = accounts.firstOrNull { it.id == accountId }
        ?: accountsUnfiltered.firstOrNull { it.id == accountId }
    val account = existing ?: Account(ledgerId = ledgerId, name = "", sortOrder = accounts.size)

    var name by remember(account) { mutableStateOf(if (isNew) "" else account.name) }
    var note by remember(account) { mutableStateOf(if (isNew) "" else account.note) }
    var type by remember(account) { mutableStateOf(if (isNew) "" else account.type) }
    var inNetWorth by remember(account) { mutableStateOf(if (isNew) true else account.countInNetWorth) }
    var hidden by remember(account) { mutableStateOf(if (isNew) false else account.hidden) }
    var chosenLedgers by remember(account) {
        mutableStateOf(if (isNew) setOf(ledgerId) else account.ledgerIds.toSet())
    }
    var newBalanceText by remember(account) { mutableStateOf("") }
    // v2.13.1step2：余额填了但没应用时，保存前先问一句
    var showSaveWithBalanceConfirm by remember(account) { mutableStateOf(false) }
    // v2.15.1：卡面样式（0 = 自动）
    var cardStyle by remember(account) { mutableStateOf(account.cardStyle) }
    // v2.15.2：自定义卡面色（0 = 不用自定义）；与 cardStyle 二选一，谁生效看这个值
    var cardColor by remember(account) { mutableStateOf(account.cardColorArgb) }
    // v2.15.17：纹理（-1 = 跟随样式自动）
    var cardTexture by remember(account) { mutableStateOf(account.cardTexture) }
    var showHexInput by remember { mutableStateOf(false) }
    // v2.15.16：卡面来源（0 = 自己搭配，1 = 用我的卡面图）
    var cardMode by remember(account) {
        mutableStateOf(if (account.cardImagePath.isNotBlank()) 1 else 0)
    }
    var cardImagePath by remember(account) { mutableStateOf(account.cardImagePath) }
    var cropSource by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    val editCtx = androidx.compose.ui.platform.LocalContext.current
    val pickCardImage = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            cropSource = com.qingjizhang.app.data.CardImageStore.decodeForCrop(editCtx, uri)
        }
    }

    // v2.15.3：卡号（可空，只用于卡面展示后 4 位）
    var cardNumber by remember(account) { mutableStateOf(account.cardNumber) }
    var showCardNoInput by remember { mutableStateOf(false) }
    // N24：新建账户时可直接填初始余额（默认 0），创建后余额 = 初始余额 + 流水净影响
    var initialBalanceText by remember(account) { mutableStateOf("") }
    var adjustNote by remember(account) { mutableStateOf("余额调整") }
    // N31：调整余额的确认弹窗 + 「是否生成账单记录」开关（需求要求默认关闭）
    var showAdjustConfirm by remember { mutableStateOf(false) }
    var generateTxnOnAdjust by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var showNewType by remember { mutableStateOf(false) }
    var showTypeManager by remember { mutableStateOf(false) }
    // N52：信用卡还款日 / 还款前一天提醒（非信用卡账户不显示、也不参与保存）
    var creditDueDay by remember(account) { mutableStateOf(if (isNew) 0 else account.creditDueDay) }
    var creditRemind by remember(account) { mutableStateOf(if (isNew) false else account.creditRemind) }
    var showDueDayPicker by remember { mutableStateOf(false) }
    // v2.41.0 · §4.2：信用卡额度与账单日（账单日 ≠ 还款日，前者决定「哪一段消费算本期」）
    var creditLimitText by remember(account) {
        mutableStateOf(
            if (isNew || account.creditLimitCents <= 0L) "" else Money.text(account.creditLimitCents).replace(",", "")
        )
    }
    var creditStatementDay by remember(account) { mutableStateOf(if (isNew) 0 else account.creditStatementDay) }
    var showStatementDayPicker by remember { mutableStateOf(false) }
    var showLimitInput by remember { mutableStateOf(false) }

    if (showLimitInput) {
        InputDialog(
            title = "信用额度",
            initial = creditLimitText,
            label = "单位：元，留空表示不设",
            numberOnly = true,
            onConfirm = {
                creditLimitText = it.trim().replace(",", "").replace("¥", "")
                showLimitInput = false
            },
            onDismiss = { showLimitInput = false }
        )
    }

    if (showDueDayPicker) {
        DueDayPickerDialog(
            selected = creditDueDay,
            onPick = { creditDueDay = it; showDueDayPicker = false },
            onDismiss = { showDueDayPicker = false }
        )
    }
    if (showStatementDayPicker) {
        DueDayPickerDialog(
            selected = creditStatementDay,
            title = "每月账单日",
            maxDay = 28,
            onPick = { creditStatementDay = it; showStatementDayPicker = false },
            onDismiss = { showStatementDayPicker = false }
        )
    }

    // 新建账户时默认落在第一个类型上（类型列表是异步来的，晚到也能补上）
    LaunchedEffect(typeList) {
        if (type.isBlank() && typeList.isNotEmpty()) type = typeList.first().name
    }

    // 可选类型名：当前类型不在列表里时也保留，避免编辑已有账户时被强行改类型
    val typeNames = typeList.map { it.name }.let { names ->
        if (type.isNotBlank() && type !in names) names + type else names
    }

    if (!isNew && existing == null) {
        GlassPageScaffold(title = "账户", onBack = onBack) { chromeTop ->
            Column(Modifier.fillMaxSize().padding(top = chromeTop)) {
                EmptyState(Icons.Rounded.SearchOff, "这个账户已经不存在了")
            }
        }
        return
    }

    val currentBalance = vm.balanceOfAccount(account)
    val parsedBalance = newBalanceText.trim().replace(",", "").replace("¥", "")
        .toDoubleOrNull()?.let { Math.round(it * 100) }
    val diff = parsedBalance?.let { it - currentBalance }
    // N24：初始余额（元 → 分）。留空 / 非法输入按 0 处理
    val initialBalanceCents = initialBalanceText.trim().replace(",", "").replace("¥", "")
        .toDoubleOrNull()?.let { Math.round(it * 100) } ?: 0L

    // v2.13.1step2：保存账户。initialCents 由调用方决定——
    // 「一起保存余额调整」时必须传调整后的值，否则保存会用旧的初始余额把刚做的调整覆盖掉。
    val doSaveAccount: (Long) -> Unit = { initialCents ->
        val savedImage = if (cardMode == 1) cardImagePath else ""
        val previousImage = account.cardImagePath
        vm.saveAccount(
            account.copy(
                name = name.trim(),
                note = note.trim(),
                type = type,
                countInNetWorth = inNetWorth,
                hidden = hidden,
                creditDueDay = if (type.contains("信用")) creditDueDay else 0,
                creditRemind = if (type.contains("信用")) creditRemind else false,
                creditLimitCents = if (type.contains("信用")) {
                    creditLimitText.trim().replace(",", "").replace("¥", "")
                        .toDoubleOrNull()?.let { Math.round(it * 100) } ?: 0L
                } else 0L,
                creditStatementDay = if (type.contains("信用")) creditStatementDay else 0,
                ledgerIdsCsv = if (chosenLedgers.isEmpty()) {
                    account.ledgerId.toString()
                } else chosenLedgers.joinToString(","),
                initialBalanceCents = if (isNew) initialBalanceCents else initialCents,
                cardStyle = cardStyle,
                cardColorArgb = cardColor,
                cardNumber = cardNumber,
                cardTexture = cardTexture,
                cardImagePath = savedImage
            ),
            isNew = isNew,
            onSaved = {
                if (previousImage.isNotBlank() && previousImage != savedImage) {
                    com.qingjizhang.app.data.CardImageStore.delete(editCtx, previousImage)
                }
                onBack()
            }
        )
    }

    if (showDelete) {
        // N35：删除前显示该账户下的账单数量，让用户选「保留账单」还是「删除账单」
        DeleteAccountDialog(
            accountName = account.name,
            txnCount = vm.txnCountOfAccount(account),
            onKeepTxns = {
                vm.deleteAccount(account, keepTxns = true)
                onBack()
            },
            onDeleteTxns = {
                vm.deleteAccount(account, keepTxns = false)
                onBack()
            },
            onDismiss = { showDelete = false }
        )
    }

    // N31：余额调整的确认弹窗，底部是「是否生成账单记录」开关（默认关闭）
    if (showAdjustConfirm && parsedBalance != null && diff != null && diff != 0L) {
        val up = diff > 0
        AppDialog(
            onDismissRequest = { showAdjustConfirm = false },
            title = { Text("确认调整余额？", fontSize = TypeScale.title, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        "「${account.name}」 " + Money.withSymbol(currentBalance) +
                            " → " + Money.withSymbol(parsedBalance),
                        fontSize = TypeScale.body,
                        color = Ink,
                        lineHeight = 20.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "差额 " + (if (up) "+" else "-") + Money.withSymbol(Math.abs(diff)),
                        fontSize = TypeScale.sub,
                        color = if (up) Income else Expense,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("是否生成账单记录", fontSize = TypeScale.body, color = Ink)
                            Spacer(Modifier.height(3.dp))
                            Text(
                                if (generateTxnOnAdjust)
                                    "按差额记一笔「漏记款 · 余额调整」" + (if (up) "收入" else "支出") +
                                        "，计入报表与统计"
                                else
                                    "只调整余额，不生成任何账单，不影响报表 / 统计 / 预算",
                                fontSize = TypeScale.caption,
                                color = Sub,
                                lineHeight = 16.sp
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        ToggleSwitch(checked = generateTxnOnAdjust, onChange = { generateTxnOnAdjust = it })
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.adjustAccountBalance(account, parsedBalance, adjustNote, generateTxnOnAdjust)
                    newBalanceText = ""
                    showAdjustConfirm = false
                }) {
                    Text("确认调整", color = Primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAdjustConfirm = false }) { Text("取消", color = Sub) }
            }
        )
    }

    // v2.13.1step2：余额填了却没点「保存余额调整」，直接保存会静默丢弃输入——这里拦一下
    if (showSaveWithBalanceConfirm && parsedBalance != null && diff != null) {
        val up = diff > 0
        AppDialog(
            onDismissRequest = { showSaveWithBalanceConfirm = false },
            title = { Text("余额还没应用", fontSize = TypeScale.title, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        "你填了 " + Money.withSymbol(parsedBalance) + "，但没有点上面的「保存余额调整」。",
                        fontSize = TypeScale.body,
                        color = Ink,
                        lineHeight = 20.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "直接保存账户的话，余额仍然是 " + Money.withSymbol(currentBalance) + "。",
                        fontSize = TypeScale.sub,
                        color = Sub,
                        lineHeight = 18.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "差额 " + (if (up) "+" else "-") + Money.withSymbol(Math.abs(diff)),
                        fontSize = TypeScale.sub,
                        color = if (up) Income else Expense,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showSaveWithBalanceConfirm = false
                    // 调整余额会改写初始余额；保存必须写同一个值，否则会被覆盖
                    val targetInitial =
                        if (generateTxnOnAdjust) account.initialBalanceCents
                        else account.initialBalanceCents + diff
                    vm.adjustAccountBalance(account, parsedBalance, adjustNote, generateTxnOnAdjust)
                    doSaveAccount(targetInitial)
                    newBalanceText = ""
                }) { Text("一起保存", color = Primary, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        showSaveWithBalanceConfirm = false
                        newBalanceText = ""
                        doSaveAccount(account.initialBalanceCents)
                    }) { Text("丢弃余额", color = Sub) }
                    TextButton(onClick = { showSaveWithBalanceConfirm = false }) {
                        Text("返回", color = Sub)
                    }
                }
            }
        )
    }

    if (showNewType) {
        InputDialog(
            title = "新建账户类型",
            initial = "",
            label = "类型名称",
            onConfirm = {
                val n = it.trim()
                if (n.isNotEmpty()) {
                    vm.addAccountType(n)
                    // 建好直接选中，省得再点一次
                    type = n
                }
            },
            onDismiss = { showNewType = false }
        )
    }

    if (showTypeManager) {
        AccountTypeManagerSheet(vm) { showTypeManager = false }
    }

    // v2.65.0：顶栏钉住 + 模糊（表单页标题不再跟着内容滚走）
    GlassPageScaffold(
        title = if (isNew) "添加账户" else "编辑账户",
        onBack = onBack,
        actions = {
            if (!isNew) {
                IconAction(Icons.Rounded.DeleteOutline, { showDelete = true }, tint = Expense)
            }
        }
    ) { chromeTop ->
    Column(
        Modifier
            .fillMaxSize()
            // 键盘弹出时整体让出键盘高度，配合 verticalScroll 保证「设置账户余额」等输入框不被挡住
            .imePadding()
            .verticalScroll(rememberScrollState())
    ) {
        Column(Modifier.padding(horizontal = 14.dp).padding(top = chromeTop)) {

            // 名称 + 备注预览
            CardBox {
                Column(Modifier.padding(16.dp)) {
                    Text("账户名称", fontSize = TypeScale.caption, color = Sub, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextField(
                            value = name,
                            onValueChange = { name = it },
                            modifier = Modifier.weight(1f, fill = false),
                            singleLine = true,
                            textStyle = TextStyle(fontSize = TypeScale.title, fontWeight = FontWeight.Bold),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                cursorColor = Primary
                            )
                        )
                        if (note.isNotBlank()) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                note,
                                fontSize = TypeScale.caption,
                                color = Sub,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "备注会以浅灰小字显示在账户名后面，不影响列表阅读",
                        fontSize = TypeScale.caption,
                        color = Sub
                    )
                }
            }

            SectionTitle("账户备注")
            SettingsGroup {
                ListInputRow(
                    label = "备注",
                    hint = "选填，如「工资卡」「已停用」",
                    value = note,
                    placeholder = "未填写",
                    onChange = { note = it }
                )
            }

            SectionTitle("账户类型")
            CardBox {
                Column(Modifier.padding(12.dp)) {
                    typeNames.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                            row.forEach { t ->
                                val on = t == type
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 6.dp)
                                        .clip(ContShapes.of(Radius.md))
                                        .clickable { type = t },
                                    shape = ContShapes.of(Radius.md),
                                    color = if (on) Primary else FieldBg
                                ) {
                                    Text(
                                        t,
                                        fontSize = TypeScale.sub,
                                        color = if (on) OnPrimary else Sub2,
                                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(vertical = 9.dp)
                                    )
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            Modifier
                                .clip(ContShapes.of(Radius.sm))
                                .clickable { showNewType = true }
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Add, null, tint = Primary, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("新建类型", fontSize = TypeScale.sub, color = Primary, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.weight(1f))
                        Row(
                            Modifier
                                .clip(ContShapes.of(Radius.sm))
                                .clickable { showTypeManager = true }
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("管理类型", fontSize = TypeScale.sub, color = Sub2)
                            Icon(
                                Icons.Rounded.KeyboardArrowRight,
                                null,
                                tint = Chevron,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "类型按账本独立，可自定义；没有账户的类型在账户页不显示",
                        fontSize = TypeScale.caption,
                        color = Sub,
                        lineHeight = 16.sp
                    )
                }
            }

            // N52：只有信用卡类型的账户才显示还款日与提醒
            if (type.contains("信用")) {
                SectionTitle("信用卡")
                SettingsGroup {
                    SettingRow(
                        label = "信用额度",
                        value = if (creditLimitText.isBlank()) "未设置" else "¥" + creditLimitText,
                        onClick = { showLimitInput = true }
                    )
                    RowDivider()
                    SettingRow(
                        label = "每月账单日",
                        value = if (creditStatementDay in 1..28) "$creditStatementDay 号" else "未设置",
                        onClick = { showStatementDayPicker = true }
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "账单日决定「哪一段消费算本期」（只给到 28 号，避开 2 月缺日）；" +
                        "额度只用来算可用额度，不计入净资产 —— 那是银行的授信，不是你的钱",
                    fontSize = TypeScale.caption,
                    color = Sub,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Spacer(Modifier.height(14.dp))

                SectionTitle("信用卡还款")
                SettingsGroup {
                    SettingRow(
                        label = "每月还款日",
                        value = if (creditDueDay in 1..31) "$creditDueDay 号" else "未设置",
                        onClick = { showDueDayPicker = true }
                    )
                    RowDivider()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 15.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("还款日前一天提醒", fontSize = TypeScale.body, color = Ink)
                        Spacer(Modifier.weight(1f))
                        ToggleSwitch(checked = creditRemind, onChange = { creditRemind = it })
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "开启后会在还款日的前一天早上 9 点发一条本地通知（不联网）；" +
                        "还款日遇到当月没有的日期（如 31 号）按当月最后一天算",
                    fontSize = TypeScale.caption,
                    color = Sub,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            SectionTitle("卡面", trailing = if (cardMode == 0) "点颜色直接换 ›" else "用自己的卡面照片")
            CardBox {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    // v2.71.0：底栏同款分段条（卡片里是白底，给槽色）
                    GlassSegBar(
                        items = listOf("自己搭配", "用我的卡面"),
                        selected = cardMode.coerceIn(0, 1),
                        onSelect = { cardMode = it },
                        height = 36.dp,
                        fontSize = TypeScale.sub,
                        slot = FieldBg
                    )
                    Spacer(Modifier.height(12.dp))
                    if (cardMode == 1) {
                        CardImageSection(
                            imagePath = cardImagePath,
                            onPick = {
                                pickCardImage.launch(
                                    androidx.activity.result.PickVisualMediaRequest(
                                        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                                    )
                                )
                            },
                            onRemove = {
                                if (cardImagePath != account.cardImagePath) {
                                    com.qingjizhang.app.data.CardImageStore.delete(editCtx, cardImagePath)
                                }
                                cardImagePath = ""
                                cardMode = 0
                            }
                        )
                    } else {
                    // 预设样式
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CardStyle.values().forEach { st ->
                            val on = cardColor == 0L && cardStyle == st.ordinal
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    Modifier
                                        .size(width = 58.dp, height = 36.dp)
                                        .clip(ContShapes.of(Radius.sm))
                                        .background(
                                            if (st == CardStyle.AUTO) {
                                                Brush.linearGradient(listOf(Primary, PrimaryDeep))
                                            } else {
                                                Brush.linearGradient(listOf(st.start, st.end))
                                            }
                                        )
                                        .then(
                                            if (on) Modifier.border(2.dp, Ink, ContShapes.of(Radius.sm))
                                            else Modifier
                                        )
                                        .clickable {
                                            cardStyle = st.ordinal
                                            cardColor = 0L
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (on) Icon(
                                        Icons.Rounded.Check, st.label, tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    st.label,
                                    fontSize = TypeScale.caption,
                                    color = if (on) Ink else Sub,
                                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Text("更多颜色", fontSize = TypeScale.caption, color = Sub)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CardPalette.forEach { c ->
                            val argb = c.toArgb().toLong() and 0xFFFFFFFFL
                            val on = cardColor == argb
                            // v2.74.0：28 → 36dp 触摸区，色块仍画 28dp 居中
                            Box(
                                Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .clickable(onClickLabel = "卡面颜色") { cardColor = argb },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(c)
                                        .then(
                                            if (on) Modifier.border(2.dp, Ink, CircleShape) else Modifier
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (on) Icon(
                                        Icons.Rounded.Check, null, tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        // 自定义十六进制
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(FieldBg)
                                .clickable(onClickLabel = "自定义颜色") { showHexInput = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Colorize, "自定义颜色", tint = Sub, modifier = Modifier.size(18.dp))
                        }
                    }
                    if (cardColor != 0L) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "自定义色 #" + String.format("%06X", cardColor and 0xFFFFFFL),
                            fontSize = TypeScale.caption,
                            color = Sub
                        )
                    }

                    // v2.15.17：纹理自选（原来只能按样式自动配）
                    Spacer(Modifier.height(14.dp))
                    Text("纹理", fontSize = TypeScale.caption, color = Sub)
                    Spacer(Modifier.height(6.dp))
                    GlassSegBar(
                        items = listOf("自动", "无", "斜纹", "网格", "波纹"),
                        selected = (cardTexture + 1).coerceIn(0, 4),
                        onSelect = { idx -> cardTexture = idx - 1 },
                        height = 34.dp,
                        fontSize = TypeScale.sub,
                        slot = FieldBg
                    )
                    }
                }
            }

            cropSource?.let { src ->
                CardImageCropDialog(
                    source = src,
                    onCancel = { cropSource = null },
                    onConfirm = { cropped ->
                        val name = com.qingjizhang.app.data.CardImageStore.saveBitmap(editCtx, cropped)
                        if (name != null) {
                            if (cardImagePath.isNotBlank() && cardImagePath != account.cardImagePath) {
                                com.qingjizhang.app.data.CardImageStore.delete(editCtx, cardImagePath)
                            }
                            cardImagePath = name
                            cardMode = 1
                        }
                        cropSource = null
                    }
                )
            }

            if (showCardNoInput) {
                InputDialog(
                    title = "卡号（选填）",
                    initial = cardNumber,
                    label = "只用于卡面展示，界面上只显示后 4 位",
                    onConfirm = { text ->
                        // 只留数字，最多 19 位（银联/借记卡最长）
                        cardNumber = text.filter { it.isDigit() }.take(19)
                        showCardNoInput = false
                    },
                    onDismiss = { showCardNoInput = false }
                )
            }

            if (showHexInput) {
                InputDialog(
                    title = "自定义卡面颜色",
                    initial = if (cardColor != 0L) String.format("%06X", cardColor and 0xFFFFFFL) else "",
                    label = "十六进制，例如 FF5722 或 #FF5722",
                    onConfirm = { text ->
                        val v = parseHexColor(text)
                        if (v != 0L) cardColor = v else vm.toast("颜色格式不对，用 6 位十六进制，比如 FF5722")
                        showHexInput = false
                    },
                    onDismiss = { showHexInput = false }
                )
            }

            // v2.15.3：卡号（选填）
            CardBox {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { showCardNoInput = true }
                        .padding(horizontal = 15.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("卡号", fontSize = TypeScale.body, color = Ink)
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (cardNumber.isBlank()) "未填写（选填）"
                        else "•••• " + cardNumber.takeLast(4),
                        fontSize = TypeScale.sub,
                        color = if (cardNumber.isBlank()) Sub else Ink
                    )
                    if (cardNumber.isNotBlank()) {
                        Spacer(Modifier.width(6.dp))
                        Text("清除", fontSize = TypeScale.caption, color = Sub, modifier = Modifier.clickable { cardNumber = "" })
                    }
                }
            }

            SectionTitle("适用于哪些账本", trailing = "可多选")
            CardBox {
                Column(Modifier.padding(12.dp)) {
                    ledgers.chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                            row.forEach { l ->
                                val on = chosenLedgers.contains(l.id)
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                        .clip(ContShapes.of(Radius.md))
                                        .clickable {
                                            chosenLedgers = if (on) chosenLedgers - l.id
                                            else chosenLedgers + l.id
                                        },
                                    shape = ContShapes.of(Radius.md),
                                    color = if (on) Primary else FieldBg
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 11.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            if (on) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                            contentDescription = null,
                                            tint = if (on) OnPrimary else Chevron,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(7.dp))
                                        Text(
                                            l.name,
                                            fontSize = TypeScale.sub,
                                            color = if (on) OnPrimary else Sub2,
                                            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "勾选的账本里都能选到这个账户，账单与余额按账本各自统计",
                        fontSize = TypeScale.caption,
                        color = Sub,
                        lineHeight = 16.sp
                    )
                }
            }

            // N24：新建账户时可直接填初始余额（默认 0），创建后余额立即按它生效
            if (isNew) {
                SectionTitle("初始余额")
                CardBox {
                    Column(Modifier.padding(16.dp)) {
                        OutlinedTextField(
                            value = initialBalanceText,
                            onValueChange = { initialBalanceText = it },
                            label = { Text("初始余额（元）") },
                            placeholder = { Text("默认 0.00") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "创建后账户余额 = 初始余额 + 之后的流水；不填默认为 0，也可以填负数（如欠款）。",
                            fontSize = TypeScale.caption,
                            color = Sub,
                            lineHeight = 17.sp
                        )
                    }
                }
            }

            SectionTitle("统计与显示")
            SettingsGroup {
                SwitchRow(
                    title = "计入净资产",
                    subtitle = "关闭后这个账户的余额不计入净资产与总资产",
                    checked = inNetWorth,
                    onCheckedChange = { inNetWorth = it },
                    rowClickable = false,
                    horizontalPadding = 15.dp,
                    verticalPadding = 13.dp
                )
                RowDivider()
                SwitchRow(
                    title = "隐藏账户",
                    subtitle = "隐藏后账户列表默认看不到；在账户页长按净资产条可临时显示",
                    checked = hidden,
                    onCheckedChange = { hidden = it },
                    rowClickable = false,
                    horizontalPadding = 15.dp,
                    verticalPadding = 13.dp
                )
            }

            // 设置余额（新账户先创建，再设余额）
            if (!isNew) {
                SectionTitle("设置账户余额")
                CardBox {
                    Column(Modifier.padding(16.dp)) {
                        // v2.76.1：理财账户的余额一样可以手改 —— 余额只认「初始余额 + 流水」，
                        // 持仓市值只影响「已分配多少」，两者互不覆盖
                        if (account.isInvest) {
                            Text(
                                "这个账户的余额就是账户里实际有多少钱（转账进来会加、赎回转出会减），" +
                                    "可以在这里改；持仓市值只用来算「已分配多少」，不影响余额。",
                                fontSize = TypeScale.caption,
                                color = Sub,
                                lineHeight = 17.sp
                            )
                            Spacer(Modifier.height(10.dp))
                        }
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text("当前余额", fontSize = TypeScale.sub, color = Sub)
                            Spacer(Modifier.width(6.dp))
                            AmountText(currentBalance, fontSize = TypeScale.large, color = Ink)
                        }
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = newBalanceText,
                            onValueChange = { newBalanceText = it },
                            label = { Text("改为实际余额（元）") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (diff != null && diff != 0L) {
                            Spacer(Modifier.height(10.dp))
                            val up = diff > 0
                            TipBanner(
                                text = "差额 " + (if (up) "+" else "-") + Money.withSymbol(Math.abs(diff)) +
                                    "；默认只调整余额、不生成账单，也可在下一步选择生成「余额调整」账单",
                                icon = Icons.Rounded.ErrorOutline,
                                bg = WarnBg,
                                fg = Color(0xFFA9725A)
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = adjustNote,
                                onValueChange = { adjustNote = it },
                                label = { Text("生成账单时的备注（默认关闭生成）") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(12.dp))
                            Surface(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    // 先弹确认弹窗，由用户在弹窗里决定是否生成账单
                                    generateTxnOnAdjust = false
                                    showAdjustConfirm = true
                                },
                                shape = ContShapes.of(Radius.md),
                                color = Primary
                            ) {
                                Text(
                                    "保存余额调整",
                                    textAlign = TextAlign.Center,
                                    fontSize = TypeScale.body,
                                    fontWeight = FontWeight.Bold,
                                    color = OnPrimary,
                                    modifier = Modifier.padding(vertical = 12.dp)
                                )
                            }
                        } else {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "默认只把余额改成实际数字、不生成账单；想留一笔「余额调整」记录，可在确认弹窗里打开开关。",
                                fontSize = TypeScale.caption,
                                color = Sub,
                                lineHeight = 17.sp
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Row {
                Surface(
                    modifier = Modifier.weight(1f).clickable { onBack() },
                    shape = ContShapes.of(Radius.lg),
                    color = CardWhite
                ) {
                    Text(
                        "取消",
                        textAlign = TextAlign.Center,
                        fontSize = TypeScale.body,
                        color = Sub2,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
                Spacer(Modifier.width(11.dp))
                Surface(
                    modifier = Modifier.weight(1f).clickable {
                        if (name.isBlank()) {
                            vm.toast("请填写账户名称")
                        } else if (!isNew && parsedBalance != null && diff != null && diff != 0L) {
                            // v2.13.1step2：余额填了但没应用过，先问一句再保存
                            showSaveWithBalanceConfirm = true
                        } else {
                            // v2.13.1step：等数据库写完才返回，避免账户页读到关联表中间态
                            doSaveAccount(account.initialBalanceCents)
                        }
                    },
                    shape = ContShapes.of(Radius.lg),
                    color = Primary
                ) {
                    Text(
                        if (isNew) "创建账户" else "保存账户",
                        textAlign = TextAlign.Center,
                        fontSize = TypeScale.body,
                        fontWeight = FontWeight.Bold,
                        color = OnPrimary,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
            }
            Spacer(Modifier.height(30.dp))
        }
    }
    }
}

@Composable
private fun ListInputRow(
    label: String,
    hint: String,
    value: String,
    placeholder: String,
    onChange: (String) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.width(64.dp)) {
            Text(label, fontSize = TypeScale.body, color = Sub2)
        }
        TextField(
            value = value,
            onValueChange = onChange,
            placeholder = { Text(placeholder, fontSize = TypeScale.body, color = Muted) },
            modifier = Modifier.weight(1f),
            singleLine = true,
            supportingText = { Text(hint, fontSize = TypeScale.caption, color = Sub) },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                focusedTextColor = Ink,
                unfocusedTextColor = Ink,
                cursorColor = Primary
            ),
            textStyle = TextStyle(fontSize = TypeScale.body, textAlign = TextAlign.End)
        )
    }
}

/** N52：选择信用卡每月还款日（1~31，可取消设置） */
@Composable
private fun DueDayPickerDialog(
    selected: Int,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
    title: String = "每月还款日",
    /** 可选上限：还款日给到 31，账单日只给到 28 */
    maxDay: Int = 31
) {
    AppDialog(
        onDismissRequest = onDismiss,
        containerColor = CardWhite,
        shape = ContShapes.of(Radius.pill),
        title = { Text(title, fontSize = TypeScale.title, fontWeight = FontWeight.Bold, color = Ink) },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(ContShapes.of(Radius.md))
                        .clickable { onPick(0) }
                        .padding(horizontal = 6.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "不设置",
                        fontSize = TypeScale.body,
                        fontWeight = if (selected !in 1..maxDay) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected !in 1..maxDay) Primary else Ink
                    )
                }
                RowDivider()
                (1..maxDay).forEach { day ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(ContShapes.of(Radius.md))
                            .clickable { onPick(day) }
                            .padding(horizontal = 6.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "$day 号",
                            fontSize = TypeScale.body,
                            fontWeight = if (selected == day) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected == day) Primary else Ink
                        )
                        Spacer(Modifier.weight(1f))
                        if (selected == day) Text("已选", fontSize = TypeScale.caption, color = Primary)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消", color = Sub) } }
    )
}

/**
 * 「用我的卡面」区块（v2.15.16）：没图时是一个可点的空态框，有图时显示缩略图 + 重新选择 / 移除。
 */
@Composable
private fun CardImageSection(
    imagePath: String,
    onPick: () -> Unit,
    onRemove: () -> Unit
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    if (imagePath.isBlank()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(104.dp)
                .clip(ContShapes.of(Radius.md))
                .background(FieldBg)
                .clickable { onPick() },
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.Rounded.AddPhotoAlternate,
                    contentDescription = null,
                    tint = Sub,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(Modifier.height(6.dp))
                Text("从相册选一张银行卡照片", fontSize = TypeScale.sub, color = Sub)
                Spacer(Modifier.height(3.dp))
                Text("会裁成 1.752:1 的卡片比例", fontSize = TypeScale.caption, color = Muted)
            }
        }
        return
    }

    val thumb by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(null, imagePath) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.qingjizhang.app.data.CardImageStore.load(ctx, imagePath, 400)
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .width(118.dp)
                .aspectRatio(CARD_ASPECT)
                .clip(ContShapes.of(Radius.sm))
                .background(FieldBg)
        ) {
            thumb?.let {
                androidx.compose.foundation.Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Row {
                Text(
                    "重新选择",
                    fontSize = TypeScale.sub,
                    color = Primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(ContShapes.of(Radius.sm))
                        .clickable { onPick() }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    "移除",
                    fontSize = TypeScale.sub,
                    color = Sub,
                    modifier = Modifier
                        .clip(ContShapes.of(Radius.sm))
                        .clickable { onRemove() }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                "照片只存本机，不进备份",
                fontSize = TypeScale.caption,
                color = Muted,
                lineHeight = 15.sp
            )
        }
    }
}
