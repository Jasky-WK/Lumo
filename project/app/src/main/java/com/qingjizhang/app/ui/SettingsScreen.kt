package com.qingjizhang.app.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.qingjizhang.app.data.Seed
import com.qingjizhang.app.ui.components.*
import com.qingjizhang.app.ui.theme.TitleStyle
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel
import kotlin.math.roundToInt
import com.qingjizhang.app.vm.addLedger
import com.qingjizhang.app.vm.beginCsvImport
import com.qingjizhang.app.vm.createDemoLedger
import com.qingjizhang.app.vm.deleteLedger
import com.qingjizhang.app.vm.downloadTemplate
import com.qingjizhang.app.vm.exportCsv
import com.qingjizhang.app.vm.exportExcel
import com.qingjizhang.app.vm.openTxnList
import com.qingjizhang.app.vm.renameLedger
import com.qingjizhang.app.vm.setBudgetRemindEnabled
import com.qingjizhang.app.vm.setKeySound
import com.qingjizhang.app.vm.setNoteMemoryEnabled
import com.qingjizhang.app.vm.iaMoveHintPending
import com.qingjizhang.app.vm.markIaMoveHintShown
import com.qingjizhang.app.vm.setReminderEnabled
import com.qingjizhang.app.vm.setThemeColor
import com.qingjizhang.app.vm.setSubtitleStyle
import com.qingjizhang.app.vm.setTitleStyle
import com.qingjizhang.app.vm.setThemeMode
import com.qingjizhang.app.vm.setVibrateFeedback
import com.qingjizhang.app.vm.switchLedger
import com.qingjizhang.app.vm.toast
import com.qingjizhang.app.vm.trashAllTxns
import com.qingjizhang.app.ui.theme.ContShapes

@Composable
fun SettingsScreen(
    vm: AppViewModel,
    onBack: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenRecurring: () -> Unit,
    /** v2.42.0 · §8.6：记账模板管理 */
    onOpenTemplates: () -> Unit,
    onOpenLedgers: () -> Unit,
    onOpenRecycle: () -> Unit,
    onOpenImportPreview: () -> Unit,
    onOpenHelp: () -> Unit,
    /** v2.95.0：自启动 / 后台保活引导（国产 ROM 的提醒被掐是高频问题） */
    onOpenAutostart: () -> Unit = {},
    /**
     * v3.0.1-beta2：卡面页（实验）。
     *
     * 那一页做了三版（v2.90 叠卡 / v2.99 抽卡 / v3.0.1 大卡+卡堆）都没做满意，
     * 账户页顶栏的入口已撤；这里留一条**藏在「关于」里**的路，想再看一眼随时能进，
     * 但不在主路径上碍事。
     */
    onOpenCards: () -> Unit = {},
    /** v2.62.0：预算中心（总预算 / 分类预算 / 时段预算） */
    onOpenBudget: () -> Unit = {},
    /** v2.64.0：攒钱计划独立页 */
    onOpenSaving: () -> Unit = {},
    /** v2.69.0：报销管理独立页 */
    onOpenReimburse: () -> Unit = {},
    /** N54：从标签管理点标签后跳到「该标签的账单列表」 */
    /** v2.7.0：二级页的区段 key（null = 设置首页菜单） */
    section: String? = null,
    /** 菜单点某一组 → 打开该组的二级页 */
    onOpenSection: (String) -> Unit = {}
) {
    val ledger by vm.currentLedger.collectAsStateWithLifecycle()
    val ledgers by vm.ledgers.collectAsStateWithLifecycle()
    val rules by vm.rules.collectAsStateWithLifecycle()
    val templates by vm.templates.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val themeColor by vm.themeColor.collectAsStateWithLifecycle()
    val themeMode by vm.themeMode.collectAsStateWithLifecycle()
    // v2.58.0：顶栏标题字体
    val titleStyle by vm.titleStyle.collectAsStateWithLifecycle()
    // v2.61.0：小标题写法（区块 / 账户分组 / 设置分组）
    val subtitleStyle by vm.subtitleStyle.collectAsStateWithLifecycle()
    // v2.16.0（P0-3）：总览分类图样式（0 环形 / 1 气泡）
    val chartStyle by vm.chartStyle.collectAsStateWithLifecycle()
    // v2.15.25：记一笔分类选择样式（0 胶囊 / 1 圆形网格）
    val catPickStyle by vm.catPickStyle.collectAsStateWithLifecycle()
    // v2.16.2：傻瓜模式（记一笔只留分类 / 金额 / 备注 / 时间）
    val simpleMode by vm.simpleMode.collectAsStateWithLifecycle()
    val noteMemoryOn by vm.noteMemoryEnabled.collectAsStateWithLifecycle()
    val vibrateOn by vm.vibrateFeedback.collectAsStateWithLifecycle()
    // N39：按键音（与振动反馈相互独立）
    val soundOn by vm.keySound.collectAsStateWithLifecycle()
    // P1：新增设置项的状态
    val warnPercent by vm.warnPercent.collectAsStateWithLifecycle()
    val suggestOn by vm.suggestEnabled.collectAsStateWithLifecycle()
    // v2.30.0：动效四档（关闭 / 精简 / 标准 / 完整），老的「减少动效」已由 VM 迁移过来
    val motionLevel by vm.motionLevel.collectAsStateWithLifecycle()
    // v2.27.0：液态玻璃总开关（关掉 = 普通界面，全部玻璃退成实心卡片）
    val glassEnabled by vm.glassEnabled.collectAsStateWithLifecycle()
    // v2.28.0：底栏 / 卡片两个面各自独立一档
    val glassBar by vm.glassBar.collectAsStateWithLifecycle()
    val glassCard by vm.glassCard.collectAsStateWithLifecycle()
    // v2.21.0：底栏选中态三档（0 互变 / 1 常驻玻璃珠 / 2 常驻淡阴影）
    val beadMode by vm.bottomBeadMode.collectAsStateWithLifecycle()
    // v2.22.2：玻璃性能档（Full / LensOff / Fake）。只降不升，所以要给一个「重新检测」出口
    val glassPerf = rememberGlassPerfState()
    // 标签（N38）：记账组里的「标签管理」入口
    val tags by vm.tags.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val motion = LocalAppMotion.current

    // CSV 账单导入：选完文件先到预览页确认列与逐行结果，再入库
    val importPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            vm.beginCsvImport(uri)
            onOpenImportPreview()
        }
    }
    // 周期提醒：Android 13+ 需要通知权限，先申请再开启
    val reminderOn by vm.reminderEnabled.collectAsStateWithLifecycle()
    val notifPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        vm.setReminderEnabled(granted)
        if (!granted) vm.toast("没有通知权限，发不出提醒；可在系统设置里手动打开")
    }
    // N57：预算超支提醒（独立申请通知权限，不与周期提醒互相顶掉）
    val budgetRemindOn by vm.budgetRemindEnabled.collectAsStateWithLifecycle()
    val notifPermissionBudget = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        vm.setBudgetRemindEnabled(granted)
        if (!granted) vm.toast("没有通知权限，发不出提醒；可在系统设置里手动打开")
    }
    val backups by vm.backups.collectAsStateWithLifecycle()
    val lastBackup by vm.lastBackupText.collectAsStateWithLifecycle()
    val allTxns by vm.txns.collectAsStateWithLifecycle()
    val txnCount = allTxns.size

    // N33：删除全部账单分两步 —— 先红色危险警示（含「去备份」入口），再二次确认才执行
    var showClear by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    // N38：标签管理面板（新建 / 重命名 / 删除）
    var showTagManager by remember { mutableStateOf(false) }

    if (showTagManager) {
        TagManagerSheet(
            vm = vm,
            onDismiss = { showTagManager = false },
            // N54：点标签主体 → 打开「标签账单页」，只显示带这个标签的账单
            onOpenTag = { t ->
                vm.openTxnList(TxnListSpecs.tag(t.name))
                showTagManager = false
            }
        )
    }

    // 第一步：红色危险警示 + 强制提醒先备份，并提供「去备份」直达备份页
    if (showClear) {
        AppDialog(
            onDismissRequest = { showClear = false },
            icon = { Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = Expense) },
            title = {
                Text("删除全部账单？", fontSize = TypeScale.title, fontWeight = FontWeight.Bold, color = Expense)
            },
            text = {
                Column {
                    Text(
                        "这是危险操作：当前账本的全部 $txnCount 笔账单都会被删除。",
                        fontSize = TypeScale.body,
                        color = Ink,
                        lineHeight = 20.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "账单会先进入回收站、保留 30 天，期间可以随时还原；超过 30 天自动彻底删除。" +
                            "删除后各账户余额会回退为初始余额。",
                        fontSize = TypeScale.sub,
                        color = Sub2,
                        lineHeight = 19.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "强烈建议先做一次完整备份：备份文件保存在手机本地，可随时恢复。",
                        fontSize = TypeScale.sub,
                        color = Expense,
                        lineHeight = 19.sp
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showClear = false
                    showClearConfirm = true
                }) {
                    Text("继续删除", color = Expense, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        showClear = false
                        onOpenBackup()
                    }) {
                        Text("去备份", color = Primary, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = { showClear = false }) { Text("取消", color = Sub) }
                }
            }
        )
    }
    // 第二步：二次确认后才真正执行（危险确认按钮用 Expense 红色）
    if (showClearConfirm) {
        ConfirmDialog(
            title = "再次确认：删除全部账单？",
            text = "当前账本共 $txnCount 笔账单将全部移入回收站（保留 30 天，可随时还原）。" +
                "确认后各账户余额会回退为初始余额。此操作请谨慎。",
            confirmText = "确认删除",
            danger = true,
            onConfirm = { vm.trashAllTxns() },
            onDismiss = { showClearConfirm = false }
        )
    }

    // P1 IA 重组：设置项改为「数据驱动的行」——顶部搜索才能直接过滤；
    // 分组从功能域改成用户场景：记账偏好（开关型）/ 账本与分类（入口型）/ 数据（任务型）/ 外观 / 关于
    var settingsQuery by remember { mutableStateOf("") }
    var showIaHint by remember { mutableStateOf(vm.iaMoveHintPending()) }
    // v2.8.0 高级功能开关
    val advArAp by vm.advArAp.collectAsStateWithLifecycle()
    val advLend by vm.advLend.collectAsStateWithLifecycle()
    val advCustomBudget by vm.advCustomBudget.collectAsStateWithLifecycle()
    val advTags by vm.advTags.collectAsStateWithLifecycle()
    val advReceipt by vm.advReceipt.collectAsStateWithLifecycle()
    val autoBackupOn by vm.autoBackupOn.collectAsStateWithLifecycle()
    val cardColorInList by vm.cardColorInList.collectAsStateWithLifecycle()
    // v2.39.0 · §5.1：退款口径（只影响统计，不影响余额）
    val refundAsIncome by vm.refundAsIncome.collectAsStateWithLifecycle()
    // v2.49.0 · §8.11：色弱友好配色
    val colorBlindOn by vm.colorBlind.collectAsStateWithLifecycle()

    // listOfNotNull：外观页的「玻璃质感」只在液态玻璃开着时才有意义，关掉就整项不出现
    // （留一个灰着的下拉只会让人更困惑）
    val settingsItems = listOfNotNull(
        // ---------------- 高级功能（v2.8.0）：傻瓜模式排在最前面 ----------------
        // ⚠️ group 必须等于 SETTINGS_SECTIONS 里的某个 title，否则整项不会渲染
        SettingItem("功能开关", "傻瓜模式", "极简 简易 简化 简单 新手 beta") {
            AdvSwitchRow(
                "傻瓜模式（Beta）",
                "开启后记一笔只剩一级分类、金额、备注、时间；账户不强制填，没填的会在首页提醒去补",
                simpleMode
            ) { vm.setSimpleMode(it) }
        },
        // ---------------- 高级功能（v2.8.0）：默认全开，只有一句话记账默认关 ----------------
        SettingItem("功能开关", "应收应付", "应收 应付 备忘 ar ap") {
            AdvSwitchRow("应收应付", "关掉后隐藏左侧栏与总览的入口", advArAp) { vm.setAdv("adv_arap", it) }
        },
        SettingItem("功能开关", "借贷汇总", "借出 借入 待还 待收") {
            AdvSwitchRow("借贷汇总", "关掉后隐藏总览的借贷卡片", advLend) { vm.setAdv("adv_lend", it) }
        },
        SettingItem("功能开关", "自定义预算", "分类预算 专项预算") {
            AdvSwitchRow("总览显示自定义预算", "关掉后总览页不再列自定义预算的进度；预算本身照常统计", advCustomBudget) { vm.setAdv("adv_custom_budget", it) }
        },
        SettingItem("功能开关", "标签", "标签 tag 标记") {
            AdvSwitchRow("标签", "关掉后记一笔里不再显示标签行", advTags) { vm.setAdv("adv_tags", it) }
        },
        SettingItem("功能开关", "小票附件", "小票 照片 图片 凭证") {
            AdvSwitchRow("小票附件", "关掉后账单详情里不再显示小票", advReceipt) { vm.setAdv("adv_receipt", it) }
        },
        // ---------------- 记账偏好（开关 / 数值，天天用） ----------------
        SettingItem("记账偏好", "退款口径", "退款 退货 冲减 计入收入 统计口径 公式", sub = "统计口径") {
            AdvSwitchRow(
                "退款计入收入",
                "关（默认）：退款从支出里扣掉；开：退款不冲减支出，单独算成一笔收入。" +
                    "两种口径的结余完全一样，只影响收入 / 支出的分法，也不影响账户余额。",
                refundAsIncome
            ) { vm.setRefundAsIncome(it) }
        },
        SettingItem("外观", "色弱模式", "色弱 色盲 红绿 配色 无障碍", sub = "主题") {
            AdvSwitchRow(
                "色弱友好配色",
                "开：支出用朱橙、收入用深蓝（Okabe-Ito 色盲安全配色），红绿色盲、蓝黄色盲都能分开；" +
                    "关：默认的珊瑚红 / 松绿。只改颜色，不改任何数字与口径。",
                colorBlindOn
            ) { vm.setColorBlind(it) }
        },
        // v2.62.0：月度预算挪进「预算中心」独立页 —— 这里只留一个入口，
        // 不再原地弹输入框。改额度只是预算中心里的一件事（还有分类预算、时段预算），
        // 在设置里弹个小窗改完就回不去，用户根本不知道别处还有什么
        SettingItem("预算与攒钱", "预算中心", "预算 金额 上限 分类预算 时段 月度 flag") {
            SettingRow(
                label = "预算中心",
                value = if ((ledger?.monthlyBudgetCents ?: 0L) > 0L)
                    "本月 ¥" + Money.text(ledger!!.monthlyBudgetCents) else "未设总预算",
                icon = Icons.Rounded.Flag,
                iconTint = Teal,
                onClick = onOpenBudget
            )
        },
        // v2.64.0：攒钱计划也是「一个独立页 + 设置里一个入口」，和预算中心同一套 IA
        SettingItem("预算与攒钱", "攒钱计划", "攒钱 目标 储蓄 存钱 saving 计划") {
            SettingRow(
                label = "攒钱计划",
                value = "按进账来源累计，不动余额",
                icon = Icons.Rounded.Savings,
                iconTint = Teal,
                onClick = onOpenSaving
            )
        },
        // v2.69.0：报销管理同样是一个独立页（选账单 → 报销 → 生成收入）
        SettingItem("预算与攒钱", "报销管理", "报销 发票 垫付 报销款 核销 reimburse") {
            SettingRow(
                label = "报销管理",
                value = "多选账单一起报，到账记为收入",
                icon = Icons.Rounded.Receipt,
                iconTint = Teal,
                onClick = onOpenReimburse
            )
        },
        // v2.26.0：从「弹窗里选 80 / 90 / 不预警」改成内嵌玻璃滑块（50~100，步进 5）。
        // 三个固定档位本来就别扭——有人想 75%，只能凑到 80。滑块一次拖到位，且不用开弹窗。
        SettingItem("预算与攒钱", "预算预警线", "预算 预警 提醒 80 90 到线 滑块 比例") {
            Column {
                SettingRow(
                    label = "预算预警线",
                    value = warnLineText(warnPercent),
                    icon = Icons.Rounded.Speed,
                    iconTint = Orange,
                    showArrow = false
                )
                GlassSlider(
                    value = ((warnPercent.coerceIn(50, 100) - 50) / 50f),
                    // 50..100 步进 5 = 11 个落点 = 10 段，所以 steps = 9
                    steps = 9,
                    onValueChange = { v -> vm.setWarnPercent(50 + (v * 50f).roundToInt()) },
                    valueLabel = { v ->
                        val p = 50 + (v * 50f).roundToInt()
                        if (p >= 100) "不预警" else "$p%"
                    },
                    stateDescription = warnLineText(warnPercent),
                    modifier = Modifier.padding(start = 15.dp, end = 15.dp, top = 2.dp)
                )
                Text(
                    "账单花到预算的这个比例时先提醒你一次（真的超支还会再提醒一次），每个自然月最多各一条。",
                    fontSize = TypeScale.caption,
                    color = Muted2,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(start = 15.dp, end = 15.dp, top = 4.dp, bottom = 12.dp)
                )
            }
        },
        SettingItem("预算与攒钱", "预算超支提醒", "预算 超支 通知 提醒") {
            SettingRow(
                label = "预算超支提醒",
                value = if (budgetRemindOn) "已开启 · 到线 / 超支时通知" else "未开启",
                icon = Icons.Rounded.Savings,
                iconTint = Income,
                onClick = {
                    val ctx = context
                    val needPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(
                            ctx, android.Manifest.permission.POST_NOTIFICATIONS
                        ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                    when {
                        budgetRemindOn -> vm.setBudgetRemindEnabled(false)
                        needPermission -> notifPermissionBudget.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        else -> vm.setBudgetRemindEnabled(true)
                    }
                }
            )
        },
        SettingItem("账本与分类", "周期提醒", "周期 到期 通知 自动", sub = "周期与模板") {
            SettingRow(
                label = "周期提醒",
                value = if (reminderOn) "已开启 · 到期前通知" else "未开启",
                icon = Icons.Rounded.NotificationsActive,
                iconTint = Orange,
                onClick = {
                    val ctx = context
                    val needPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(
                            ctx, android.Manifest.permission.POST_NOTIFICATIONS
                        ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                    when {
                        reminderOn -> vm.setReminderEnabled(false)
                        needPermission -> notifPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        else -> vm.setReminderEnabled(true)
                    }
                }
            )
        },
        SettingItem("记账偏好", "记账建议", "建议 预测 智能 推荐 分类", sub = "输入手感") {
            SettingRow(
                label = "记账建议",
                value = if (suggestOn) "已开启 · 按历史习惯推荐分类与账户" else "未开启",
                icon = Icons.Rounded.AutoAwesome,
                iconTint = Purple,
                onClick = { vm.setSuggestEnabled(!suggestOn) }
            )
        },
        SettingItem("记账偏好", "备注记忆", "备注 联想 记忆", sub = "输入手感") {
            SettingRow(
                label = "备注记忆",
                value = if (noteMemoryOn) "已开启 · 记过的备注可联想" else "未开启",
                icon = Icons.Rounded.History,
                iconTint = Sky,
                onClick = { vm.setNoteMemoryEnabled(!noteMemoryOn) }
            )
        },
        SettingItem("记账偏好", "振动反馈", "振动 触感 按键", sub = "键盘反馈") {
            SettingRow(
                label = "振动反馈",
                value = if (vibrateOn) "已开启 · 按键与选择分类轻振一下" else "未开启",
                icon = Icons.Rounded.Vibration,
                iconTint = Teal,
                onClick = { vm.setVibrateFeedback(!vibrateOn) }
            )
        },
        SettingItem("记账偏好", "按键音", "按键 音效 声音", sub = "键盘反馈") {
            SettingRow(
                label = "按键音",
                value = if (soundOn) "已开启 · 按键与选择分类轻响，静音时也响" else "未开启",
                icon = Icons.Rounded.MusicNote,
                iconTint = Purple,
                onClick = { vm.setKeySound(!soundOn) }
            )
        },

        // ---------------- 账本与分类（页面入口） ----------------
        SettingItem("账本与分类", "当前账本", "账本 切换 当前", sub = "账本") {
            SettingRow(
                label = "当前账本",
                value = ledger?.name ?: "—",
                icon = Icons.Rounded.MenuBook,
                onClick = onOpenLedgers
            )
        },
        SettingItem("账本与分类", "账本管理", "账本 新建 重命名 删除", sub = "账本") {
            SettingRow(
                label = "账本管理",
                value = "${ledgers.size} 个",
                icon = Icons.Rounded.LibraryBooks,
                iconTint = Purple,
                onClick = onOpenLedgers
            )
        },
        SettingItem("账本与分类", "分类管理", "分类 一级 二级 图标", sub = "分类与标签") {
            SettingRow(
                label = "分类管理",
                value = "${categories.count { it.parentId == 0L }} 个一级",
                icon = Icons.Rounded.Category,
                iconTint = Amber,
                onClick = onOpenCategories
            )
        },
        SettingItem("账本与分类", "标签管理", "标签 tag 多标签", sub = "分类与标签") {
            SettingRow(
                label = "标签管理",
                value = if (tags.isEmpty()) "未设置" else "${tags.size} 个标签",
                icon = Icons.Rounded.Label,
                iconTint = Pink,
                onClick = { showTagManager = true }
            )
        },
        SettingItem("账本与分类", "周期记账", "周期 规则 每月 自动记账", sub = "周期与模板") {
            SettingRow(
                label = "周期记账",
                value = "${rules.size} 条规则",
                icon = Icons.Rounded.Autorenew,
                onClick = onOpenRecurring
            )
        },
        SettingItem("账本与分类", "随手记", "模板 template 常用 一键", sub = "周期与随手记") {
            SettingRow(
                label = "随手记",
                value = if (templates.isEmpty()) "未设置" else "${templates.size} 条",
                icon = Icons.Rounded.Bookmark,
                iconTint = Teal,
                onClick = onOpenTemplates
            )
        },

        // ---------------- 数据（任务型；从抽屉搬过来） ----------------
        SettingItem("数据", "生成示例账本", "示例 演示 demo 体验 新手", sub = "清理") {
            SettingRow(
                label = "生成示例账本",
                value = "独立账本 · 可整本删除",
                icon = Icons.Rounded.Star,
                iconTint = Amber,
                onClick = { vm.createDemoLedger() }
            )
        },
        SettingItem("数据", "每月自动备份", "自动备份 提醒 保留 三份 安全", sub = "备份") {
            AdvSwitchRow(
                label = "每月自动备份",
                desc = "每月打开 App 时自动备份一次，存到 Documents/Lumo/自动备份；满 3 份提醒你删最旧的",
                checked = autoBackupOn,
                onChange = { vm.setAdv("auto_backup_on", it) }
            )
        },
        SettingItem("数据", "数据备份与恢复", "备份 恢复 bak 导入 导出", sub = "备份") {
            SettingRow(
                label = "数据备份与恢复",
                value = if (backups.isEmpty()) "尚未备份" else lastBackup,
                icon = Icons.Rounded.Restore,
                iconTint = Purple,
                onClick = onOpenBackup
            )
        },
        SettingItem("数据", "回收站", "回收站 还原 彻底删除", sub = "清理") {
            SettingRow(
                label = "回收站",
                value = "删除的账单 / 账户 / 账本保留 30 天",
                icon = Icons.Rounded.DeleteOutline,
                iconTint = Expense,
                onClick = onOpenRecycle
            )
        },
        SettingItem("数据", "导入账单 CSV", "导入 csv 账单 模板", sub = "导入导出") {
            SettingRow(
                label = "导入账单 CSV",
                value = "从下载的模板文件导入",
                icon = Icons.Rounded.Download,
                iconTint = Teal,
                onClick = { importPicker.launch(arrayOf("*/*")) }
            )
        },
        SettingItem("数据", "导出账单为 CSV", "导出 csv excel 表格", sub = "导入导出") {
            SettingRow(
                label = "导出账单为 CSV",
                value = "Excel 可直接打开",
                icon = Icons.Rounded.Upload,
                iconTint = Teal,
                onClick = { vm.exportCsv() }
            )
        },
        SettingItem("数据", "导出账单为 Excel", "导出 xlsx excel 求和", sub = "导入导出") {
            SettingRow(
                label = "导出账单为 Excel",
                value = ".xlsx · 金额可求和",
                icon = Icons.Rounded.TableChart,
                iconTint = Income,
                onClick = { vm.exportExcel() }
            )
        },
        SettingItem("数据", "下载导入模板", "模板 csv 下载", sub = "导入导出") {
            SettingRow(
                label = "下载导入模板",
                value = "CSV",
                icon = Icons.Rounded.Download,
                iconTint = Primary,
                onClick = { vm.downloadTemplate() }
            )
        },
        SettingItem("数据", "删除全部账单", "删除 清空 危险 全部账单", sub = "清理") {
            SettingRow(
                label = "删除全部账单",
                value = "危险操作 · 先备份",
                icon = Icons.Rounded.DeleteForever,
                onClick = { showClear = true },
                danger = true
            )
        },

        // ---------------- 外观 ----------------
        // v2.27.0：按 sub 切成四段。原来 9 项挤在一张卡片里，「主题色 / 卡面颜色 / 深浅模式 /
        // 分类图样式 / 分类选择样式 / 底栏选中效果 / 减弱视觉效果 / 玻璃效果 / 当前外观」全混着放，
        // 用户看不懂很正常 —— 更糟的是「减弱视觉效果」和「玻璃效果」语义重叠，
        // 「当前外观」只是把上面几项复述一遍、不提供任何操作。
        //
        // 现在：主题 → 液态玻璃 → 动效 → 界面细节。「当前外观」整项删掉。
        SettingItem("外观", "主题色", "主题 颜色 配色 蓝 绿 黄 白 黄色 鲨鱼", sub = "主题") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("主题色", fontSize = TypeScale.body, color = Ink)
                Spacer(Modifier.weight(1f))
                ThemeColor.displayOrder.forEach { c ->
                    val on = c == themeColor
                    // v2.80.0：色点从 5 个增到 7 个，命中区从 40dp 收到 36dp（触摸目标下限），
                    // 否则 360dp 宽屏上「黑白灰 / 莫兰迪 / 拟态」会挤到换行。视觉圆仍是 26dp。
                    // v2.95.0：点下去时一圈同色光从色点里涌出来。
                    // v2.99.0（09 台账 #9）：整页换肤扩散做出来了 —— 走 LocalThemeReveal：
                    // 先抓一张旧主题整窗快照、再换肤，然后用圆洞把新主题从**这个色点的中心**露出来。
                    // 色点自己的脉冲留着：抓帧要花一两帧，这一下是「点到了」的即时反馈。
                    // ⚠️ 外层不能 clip，否则波纹刚出圆就被切掉。
                    val reveal = LocalThemeReveal.current
                    var pulse by remember { mutableStateOf(0) }
                    var center by remember { mutableStateOf(Offset.Zero) }
                    val pulseP = remember { Animatable(0f) }
                    LaunchedEffect(pulse) {
                        if (pulse > 0) {
                            pulseP.snapTo(0f)
                            pulseP.animateTo(1f, motion.quick(420, easing = FastOutSlowInEasing))
                        }
                    }
                    Box(
                        Modifier
                            .size(36.dp)
                            .onGloballyPositioned {
                                center = it.positionInRoot() +
                                    Offset(it.size.width / 2f, it.size.height / 2f)
                            }
                            .clickable(onClickLabel = "主题色 " + c.label) {
                                pulse++
                                // 同一个色再点一次没什么可扩散的，直接跳过（否则会闪一帧全屏旧画面）
                                if (c == themeColor) return@clickable
                                if (reveal != null) {
                                    reveal.request(center) { vm.setThemeColor(c) }
                                } else {
                                    vm.setThemeColor(c)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (pulseP.value > 0f && pulseP.value < 1f) {
                            Canvas(Modifier.matchParentSize()) {
                                drawCircle(
                                    color = themeSwatch(c).copy(alpha = (1f - pulseP.value) * 0.45f),
                                    radius = size.minDimension / 2f * (1f + 1.6f * pulseP.value)
                                )
                            }
                        }
                        Box(
                            Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(themeSwatch(c)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (on) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = c.label,
                                    tint = themeSwatchCheck(c),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        SettingItem("外观", "深浅模式", "深色 浅色 跟随系统 夜间", sub = "主题") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("深浅模式", fontSize = TypeScale.body, color = Ink)
                Spacer(Modifier.weight(1f))
                ThemeMode.values().forEach { m ->
                    val on = m == themeMode
                    Text(
                        m.label,
                        fontSize = TypeScale.sub,
                        color = if (on) Primary else Sub,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .clip(ContShapes.of(Radius.pill))
                            .background(if (on) PrimaryBg else FieldBg)
                            .clickable { vm.setThemeMode(m) }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    )
                }
            }
        },

        // v2.27.0：总开关。关掉后底栏 / FAB / 浮层 / 玻璃按钮 / 玻璃滑块全部退成实心卡片，
        // 就是「普通界面」。放在这里而不是「关于」里，因为它是最外观的一件事。
        //
        // v2.28.0：总开关下面拆出两格 —— 底栏 / 卡片。
        // 底栏是**常驻**的（每帧都在采样背景），卡片只在你点开的那几秒存在，
        // 性能代价完全不同；有人就想要「底栏实心、弹窗有质感」，以前只能全开或全关。
        SettingItem(
            "外观", "液态玻璃",
            "液态玻璃 玻璃 开关 普通界面 实心 模糊 折射 材质 特效 关闭 底栏 卡片 弹窗 按钮 分开 独立",
            sub = "液态玻璃"
        ) {
            Column(Modifier.fillMaxWidth()) {
                AdvSwitchRow(
                    label = "液态玻璃",
                    desc = "关掉后底栏、弹窗、按钮都变成实心卡片（普通界面）。只影响外观，不碰任何数据",
                    checked = glassEnabled,
                    onChange = { vm.setGlassEnabled(it) }
                )
                // 总开关关着时下面两格没有意义，不摆出来（和「玻璃质感」同样的处理）
                if (glassEnabled) {
                    RowDivider(Modifier.padding(horizontal = 15.dp))
                    AdvSwitchRow(
                        label = "底栏玻璃",
                        desc = "底栏胶囊、悬浮加号、选中珠。关掉后底栏是实心卡片，选中项显示成主题色胶囊——" +
                            "常驻的玻璃最费电，只想要弹窗质感就关这一格",
                        checked = glassBar,
                        onChange = { vm.setGlassBar(it) }
                    )
                    RowDivider(Modifier.padding(horizontal = 15.dp))
                    AdvSwitchRow(
                        label = "卡片玻璃",
                        desc = "弹窗、玻璃按钮、滑块、分段轨道。关掉后这些全变实心卡片，弹窗同时退回系统窗口（更省事、键盘更稳）",
                        checked = glassCard,
                        onChange = { vm.setGlassCard(it) }
                    )
                }
            }
        },
        // v3.0.1-beta7：自定义页面底图。选图后只存 URI（长期读权限），不复制文件
        // v3.0.1-beta8：补「移除」；并读 PageBackground.version 让选完图后文案立刻更新
        SettingItem("外观", "自定义背景", "背景 壁纸 底图 图片 外观") {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val bgVersion = com.qingjizhang.app.ui.theme.PageBackground.version
            val current = remember(bgVersion) { com.qingjizhang.app.ui.theme.PageBackground.uri(ctx) }
            val pick = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
            ) { uri ->
                uri?.let {
                    com.qingjizhang.app.ui.theme.PageBackground.takePermission(ctx, it)
                    com.qingjizhang.app.ui.theme.PageBackground.save(ctx, it.toString())
                }
            }
            if (current == null) {
                SettingRow(
                    label = "自定义背景",
                    value = "选一张图做页面底图（会压暗，保证字看得清）",
                    icon = Icons.Rounded.Image,
                    iconTint = Primary,
                    onClick = { pick.launch(arrayOf("image/*")) }
                )
            } else {
                Column(Modifier.fillMaxWidth()) {
                    SettingRow(
                        label = "换一张背景",
                        value = "已设置 · 点一下从相册重选",
                        icon = Icons.Rounded.Image,
                        iconTint = Primary,
                        onClick = { pick.launch(arrayOf("image/*")) }
                    )
                    SettingRow(
                        label = "移除背景",
                        value = "恢复成纯色底",
                        icon = Icons.Rounded.RestartAlt,
                        iconTint = Sub,
                        onClick = { com.qingjizhang.app.ui.theme.PageBackground.save(ctx, null) }
                    )
                }
            }
        },
        // 玻璃关掉之后「质感」和「底栏选中效果」都没有可调的东西了，整项不出现
        if (glassEnabled) SettingItem(
            "外观", "玻璃质感",
            "玻璃 质感 性能 卡顿 掉帧 降级 流畅 折射 模糊 纯色 自动",
            sub = "液态玻璃"
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("玻璃质感", fontSize = TypeScale.body, color = Ink)
                    Spacer(Modifier.weight(1f))
                    Text(
                        // v3.0.1-beta4：把设备分级也说出来，用户反馈时能一眼看出「这台被当成什么机」
                        "当前 · " + glassPerf.deviceTier.label + " · " + glassPerf.level.shortLabel,
                        fontSize = TypeScale.caption,
                        color = if (glassPerf.level == GlassPerf.Full) Primary else Sub
                    )
                }
                Text(
                    "自动：卡了就自己降一档，不卡就保持完整。手动选了就一直按你选的来。",
                    fontSize = TypeScale.caption,
                    color = Sub,
                    lineHeight = 16.sp
                )
                Row(Modifier.padding(top = 10.dp)) {
                    GlassQuality.entries.forEach { q ->
                        val on = glassPerf.quality == q
                        Text(
                            q.label,
                            fontSize = TypeScale.sub,
                            color = if (on) Primary else Sub,
                            fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .clip(ContShapes.of(Radius.pill))
                                .background(if (on) PrimaryBg else FieldBg)
                                .clickable { glassPerf.choose(q) }
                                .padding(horizontal = 13.dp, vertical = 6.dp)
                        )
                    }
                }
                if (Build.VERSION.SDK_INT < 33) {
                    Text(
                        "本机是 Android " + Build.VERSION.RELEASE + "，系统还不支持玻璃折射（要 Android 13+），" +
                            "「完整」档实际只有模糊。",
                        fontSize = TypeScale.caption,
                        color = Sub,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                if (glassPerf.isAuto && glassPerf.level != GlassPerf.Full) {
                    Text(
                        "自动判定降过档。真机本来就流畅的话，点这里强制回到完整效果",
                        fontSize = TypeScale.caption,
                        color = Primary,
                        lineHeight = 16.sp,
                        modifier = Modifier
                            .padding(top = 10.dp)
                            .clip(ContShapes.of(Radius.pill))
                            .background(PrimaryBg)
                            .clickable { glassPerf.redetect() }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        } else null,
        if (glassEnabled) SettingItem(
            "外观", "底栏选中效果",
            "底栏 选中 玻璃 珠子 阴影 动画 动效 导航 特效",
            sub = "液态玻璃"
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 12.dp)) {
                Text("底栏选中效果", fontSize = TypeScale.body, color = Ink)
                Text(
                    "互变：点一下浮起玻璃珠、到站落回阴影；常驻：选中块始终保持同一种样子",
                    fontSize = TypeScale.caption,
                    color = Sub,
                    lineHeight = 16.sp
                )
                Row(Modifier.padding(top = 10.dp)) {
                    listOf(0 to "互变", 1 to "玻璃珠", 2 to "淡阴影").forEach { (value, label) ->
                        val on = beadMode == value
                        Text(
                            label,
                            fontSize = TypeScale.sub,
                            color = if (on) Primary else Sub,
                            fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .clip(ContShapes.of(Radius.pill))
                                .background(if (on) PrimaryBg else FieldBg)
                                .clickable { vm.setBottomBeadMode(value) }
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        } else null,

        // v2.30.0：一个布尔（原来只管全息倾斜）升级成四档，管页面转场 / 按压 / 展开收起 /
        // 全息倾斜全部。低端机选「精简」，晕动症选「关闭」。玻璃有自己的一档，两者独立。
        SettingItem(
            "外观", "动效",
            "动效 动画 速度 卡顿 低端机 晕动症 减少动效 全息 倾斜 关闭动画 精简 标准 完整",
            sub = "动效"
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 12.dp)) {
                Text("动效", fontSize = TypeScale.body, color = Ink)
                Text(
                    "管页面切换、按键按压、列表展开和全息卡倾斜。和玻璃是两回事，想关玻璃看上一条",
                    fontSize = TypeScale.caption,
                    color = Sub,
                    lineHeight = 16.sp
                )
                Row(Modifier.padding(top = 10.dp)) {
                    AppMotionLevel.entries.forEach { level ->
                        val on = motionLevel == level
                        Text(
                            level.label,
                            fontSize = TypeScale.sub,
                            color = if (on) Primary else Sub,
                            fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .clip(ContShapes.of(Radius.pill))
                                .background(if (on) PrimaryBg else FieldBg)
                                .clickable { vm.setMotionLevel(level) }
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
                Text(
                    motionLevel.desc,
                    fontSize = TypeScale.caption,
                    color = Sub2,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        },

        // v2.15.2：卡面颜色是否映射到列表
        // v2.58.0：顶栏标题字体。放在「界面细节」最前面 —— 它是一天里第一眼看到的东西。
        // 四行都渲染真实标题（用 PageTitle 而不是截图文案），改样式时这里立刻就能看出差别
        SettingItem(
            "外观", "顶栏标题",
            "顶栏 标题 字体 艺术字 首页 账户 总览 墨阶 流光 书刊 经典 字重 字距 样式",
            sub = "界面细节"
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 8.dp)) {
                TitleStyle.values().forEach { st ->
                    val on = st == titleStyle
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(ContShapes.of(Radius.md))
                            .clickable { vm.setTitleStyle(st) }
                            .background(if (on) PrimaryBg else Color.Transparent)
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 样品区固定宽度：四行左端对齐，才比得出字重 / 字距的差别
                        Box(Modifier.width(94.dp), contentAlignment = Alignment.CenterStart) {
                            PageTitle("账户", style = st, fontSize = TypeScale.title)
                        }
                        Column(Modifier.weight(1f).padding(start = 4.dp)) {
                            Text(
                                st.label,
                                fontSize = TypeScale.body,
                                color = Ink,
                                fontWeight = if (on) FontWeight.Bold else FontWeight.Normal
                            )
                            Text(
                                st.desc,
                                fontSize = TypeScale.caption,
                                color = Sub,
                                lineHeight = 15.sp
                            )
                        }
                        if (on) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Text(
                    "只换顶栏那一行标题的写法，不改任何数据。标题下面的模糊带也跟着开，内容从下面滚过时会被糊掉，不会和标题叠在一起",
                    fontSize = TypeScale.caption,
                    color = Sub,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(top = 6.dp, start = 2.dp)
                )
            }
        },
        // v2.61.0：小标题四套。样品直接用真实的 SubtitleTitle 渲染（标题 + 计数），
        // 不是截图文案 —— 改样式时这里立刻能看出差别
        SettingItem(
            "外观", "小标题",
            "小标题 区块 分组 账户 标题 样式 竖线 小标 衬线 胶囊 账户页 总览 设置",
            sub = "界面细节"
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 8.dp)) {
                SubtitleStyle.values().forEach { st ->
                    val on = st == subtitleStyle
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(ContShapes.of(Radius.md))
                            .clickable { vm.setSubtitleStyle(st) }
                            .background(if (on) PrimaryBg else Color.Transparent)
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.width(112.dp), contentAlignment = Alignment.CenterStart) {
                            CompositionLocalProvider(LocalSubtitleStyle provides st) {
                                SubtitleTitle(text = "网络账户", sup = "(3)")
                            }
                        }
                        Column(Modifier.weight(1f).padding(start = 6.dp)) {
                            Text(
                                st.label,
                                fontSize = TypeScale.body,
                                color = Ink,
                                fontWeight = if (on) FontWeight.Bold else FontWeight.Normal
                            )
                            Text(
                                st.desc,
                                fontSize = TypeScale.caption,
                                color = Sub,
                                lineHeight = 15.sp
                            )
                        }
                        if (on) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Text(
                    "管的是区块标题、账户页的分组名、设置页的分组名这类「小标题」，不影响账单和金额。四套只是写法不同，不改任何数据",
                    fontSize = TypeScale.caption,
                    color = Sub,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(top = 6.dp, start = 2.dp)
                )
            }
        },
        SettingItem("外观", "卡面颜色同步到列表", "账户颜色 卡面 映射 列表 徽标", sub = "界面细节") {
            AdvSwitchRow(
                label = "卡面颜色同步到列表",
                desc = "开启后，账户列表和记一笔选账户时，徽标与左侧色条用该账户的卡面颜色；关掉则仍按账户类型着色",
                checked = cardColorInList,
                onChange = { vm.setAdv("ui_card_color_in_list", it) }
            )
        },
        // v2.16.0（P0-3）：分类图样式。气泡图从「总览页的小按钮」升级成「设置里的显式选择」，
        // 默认环形——它是纯装饰性图表，却是 2.15.19~2.15.23 五个版本的主要 bug 源
        SettingItem("外观", "分类图样式", "总览 分类 环形 气泡 图表 样式", sub = "界面细节") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("分类图样式", fontSize = TypeScale.body, color = Ink)
                    Text(
                        "总览页「支出分类」的默认图；环形信息更密，气泡是装饰性动效",
                        fontSize = TypeScale.caption,
                        color = Sub
                    )
                }
                listOf(0 to "环形", 1 to "气泡").forEach { (value, label) ->
                    val on = chartStyle == value
                    Text(
                        label,
                        fontSize = TypeScale.sub,
                        color = if (on) Primary else Sub,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .clip(ContShapes.of(Radius.pill))
                            .background(if (on) PrimaryBg else FieldBg)
                            .clickable { vm.setChartStyle(value) }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    )
                }
            }
        },
        SettingItem("记账偏好", "分类选择样式", "记一笔 分类 胶囊 圆形 网格 图标 大小", sub = "输入手感") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("分类选择样式", fontSize = TypeScale.body, color = Ink)
                    Text(
                        "圆形网格：图标大、一眼认得出；胶囊：一行能塞更多，省高度",
                        fontSize = TypeScale.caption,
                        color = Sub
                    )
                }
                listOf(1 to "圆形", 0 to "胶囊").forEach { (value, label) ->
                    val on = catPickStyle == value
                    Text(
                        label,
                        fontSize = TypeScale.sub,
                        color = if (on) Primary else Sub,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .clip(ContShapes.of(Radius.pill))
                            .background(if (on) PrimaryBg else FieldBg)
                            .clickable { vm.setCatPickStyle(value) }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    )
                }
            }
        },

        // ---------------- 关于 ----------------
        SettingItem("关于", "帮助与反馈", "帮助 反馈 常见问题 更新日志") {
            SettingRow(
                label = "帮助与反馈",
                value = "常见问题 + 更新日志 + 本地数据说明",
                icon = Icons.Rounded.HelpOutline,
                iconTint = Primary,
                onClick = onOpenHelp
            )
        },
        SettingItem("关于", "隐私说明", "隐私 本地 不联网 权限 安全") {
            SettingRow(
                label = "隐私说明",
                value = "纯本地 · 不联网 · 无网络权限",
                icon = Icons.Rounded.Security,
                iconTint = Income,
                onClick = onOpenHelp
            )
        },
        SettingItem("关于", "自启动与提醒", "自启动 后台 保活 提醒 通知 收不到") {
            SettingRow(
                label = "自启动与提醒",
                value = "按手机品牌逐步开启，提醒才不会被系统掐掉",
                icon = Icons.Rounded.NotificationsActive,
                iconTint = WarnFg,
                onClick = onOpenAutostart
            )
        },
        SettingItem("关于", "关于Lumo", "版本 关于 更新") {
            SettingRow(
                label = "关于Lumo",
                value = "v" + com.qingjizhang.app.BuildConfig.VERSION_NAME + " · 本地数据说明",
                icon = Icons.Rounded.Info,
                iconTint = Sub,
                onClick = onOpenHelp
            )
        },
        // v3.0.1-beta2：卡面页的隐藏入口。不放在「外观」里，是因为它还没定型 ——
        // 放进主路径等于承诺它是成品，而它现在只是「还在试」。
        SettingItem("关于", "卡面（实验）", "卡面 实验 卡片 全息 钱包 抽卡") {
            SettingRow(
                label = "卡面（实验）",
                value = "整页一叠卡，还在试，效果不保证",
                icon = Icons.Rounded.CreditCard,
                iconTint = Sub,
                onClick = onOpenCards
            )
        }
    )

    val currentSection = SETTINGS_SECTIONS.firstOrNull { it.key == section }

    // v2.64.0：顶栏不再跟着内容滚走 —— 设置是十几屏的长页，滑到「关于」时
    // 光看内容根本不知道自己在设置里。统一走二级页骨架（钉住 + 模糊）
    GlassPageScaffold(title = currentSection?.title ?: "设置", onBack = onBack) { chromeTop ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = chromeTop)
        ) {
        Column(Modifier.padding(horizontal = 14.dp)) {

            // 搜索只在设置首页出现（二级页里没必要，组内就几行）
            if (currentSection == null) Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 12.dp),
                shape = ContShapes.of(Radius.lg),
                color = CardWhite,
                shadowElevation = 1.dp
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Search, null, tint = Sub, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    BasicTextField(
                        value = settingsQuery,
                        onValueChange = { settingsQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = TypeScale.body, color = Ink),
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 12.dp),
                        decorationBox = { inner ->
                            if (settingsQuery.isEmpty()) {
                                Text("搜索设置（导出 / 预算 / 主题 …）", fontSize = TypeScale.body, color = Muted)
                            }
                            inner()
                        }
                    )
                    if (settingsQuery.isNotEmpty()) {
                        IconAction(Icons.Rounded.Close, { settingsQuery = "" }, tint = Sub, size = 16.dp)
                    }
                }
            }

            // P1：改版一次性引导（导入导出与回收站从抽屉搬到这里）
            if (showIaHint) {
                TipBanner(
                    text = "导入导出、回收站、下载模板已收纳到下面「数据」组；左侧栏精简为 7 项，找东西更快。",
                    icon = Icons.Rounded.MoveDown
                )
                Text(
                    "知道了",
                    fontSize = TypeScale.sub,
                    color = Primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.End)
                        .clip(ContShapes.of(Radius.sm))
                        .clickable {
                            vm.markIaMoveHintShown()
                            showIaHint = false
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
                Spacer(Modifier.height(8.dp))
            }

            val query = settingsQuery.trim()

            if (currentSection == null) {
                // ---------- 设置首页：只列分组入口（v2.66 起 7 组，按「一组一件事」分）----------
                if (query.isEmpty()) {
                    SettingsGroupTitle("全部设置")
                    SettingsGroup {
                        SETTINGS_SECTIONS.forEachIndexed { index, sec ->
                            if (index > 0) RowDivider()
                            SettingRow(
                                label = sec.title,
                                value = sec.summary,
                                icon = sec.icon,
                                iconTint = sec.tint,
                                onClick = { onOpenSection(sec.key) }
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "共 ${settingsItems.size} 项设置，分成 ${SETTINGS_SECTIONS.size} 组；直接搜索也可以",
                        fontSize = TypeScale.caption,
                        color = Muted2,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                    Spacer(Modifier.height(30.dp))
                } else {
                    val results = settingsItems.filter {
                        it.label.contains(query, ignoreCase = true) ||
                            it.keywords.contains(query, ignoreCase = true)
                    }
                    if (results.isEmpty()) {
                        CardBox {
                            Text(
                                "没有匹配的设置项",
                                fontSize = TypeScale.body,
                                color = Sub,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        // 搜索结果：按组展示，点任意一条直接进对应二级页
                        results.groupBy { it.group }.forEach { (group, list) ->
                            SettingsGroupTitle(group)
                            SettingsGroup {
                                list.forEachIndexed { index, item ->
                                    if (index > 0) RowDivider()
                                    SettingRow(
                                        label = item.label,
                                        value = "去$group 里看 ›",
                                        onClick = {
                                            SETTINGS_SECTIONS.firstOrNull { it.title == group }
                                                ?.let { onOpenSection(it.key) }
                                        }
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(30.dp))
                }
            } else {
            // v2.66.0：组内顺序由 SETTINGS_SECTIONS.subs 决定，不再依赖源文件里的书写顺序。
            // 同一段内保持源顺序（sortedBy 是稳定排序），所以同一段的邻居还是老样子
            val shown = settingsItems
                .filter { it.group == currentSection.title }
                .let { list ->
                    val order = currentSection.subs
                    if (order.isEmpty()) list
                    else list.sortedBy { order.indexOf(it.sub ?: "") .let { i -> if (i < 0) order.size else i } }
                }
            if (shown.isEmpty()) {
                CardBox {
                    Text(
                        "这组里暂时没有设置项",
                        fontSize = TypeScale.body,
                        color = Sub,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }
            // 同一组的行装进同一张卡片，行与行之间加分隔线（与改造前视觉一致）
            // v2.27.0：组内再按 `sub` 切段 —— 段变了就换一张卡片并加一行小标题
            shown.groupBy { it.group }.forEach { (group, list) ->
                // 没设 sub 的页面（记账偏好 / 数据 / 关于）保持原样：一个组标题 + 一张卡片
                if (list.none { it.sub != null }) SettingsGroupTitle(group)
                var i = 0
                while (i < list.size) {
                    val sub = list[i].sub
                    var j = i
                    while (j < list.size && list[j].sub == sub) j++
                    val chunk = list.subList(i, j)
                    if (sub != null) SettingsGroupTitle(sub)
                    SettingsGroup {
                        chunk.forEachIndexed { index, item ->
                            if (index > 0) RowDivider()
                            item.render()
                        }
                    }
                    i = j
                }
                // v2.65.0：这里原来还内嵌了一整块「自定义预算」（列表 + 新建 + 编辑 + 暂停 + 删除），
                // 与预算中心完全重复，而且两套视觉（这里是白卡列表，预算中心是色卡 + 分配条）。
                // 预算只留一个管理入口：设置里那行「预算中心」→ 时段预算段。
            }

            Spacer(Modifier.height(30.dp))
            }
        }
        }
    }
}

/** 设置页里主题色的色点（用固定的主色常量，切换后一眼能看出差别） */
/** 预算预警线的文案：100% 表示「不预警」（只在真超支时提醒） */
private fun warnLineText(percent: Int): String =
    if (percent >= 100) "不预警（只在超支时提醒）" else "预算的 $percent%"

private fun themeSwatch(c: ThemeColor): Color = when (c) {
    ThemeColor.BLUE -> BrandBlue
    ThemeColor.GREEN -> Income
    ThemeColor.WHITE -> Color(0xFF5A6472)
    ThemeColor.YELLOW -> BrandYellow
    // v2.75.0 新拟态没有「主色点」可展示，用它的底色（略压深一档，否则在白卡上看不见）
    ThemeColor.NEUMORPH -> Color(0xFFDDE3EA)
    // v2.80.0：黑白灰用墨色点、莫兰迪用灰绿点
    ThemeColor.MONO -> Color(0xFF2D3542)
    ThemeColor.MORANDI -> Color(0xFF6B7F70)
}

/** 色点上的勾：明黄底用深墨，其余用白（白勾压黄只有 1.7:1，等于看不见） */
private fun themeSwatchCheck(c: ThemeColor): Color = when (c) {
    ThemeColor.YELLOW -> InkOnYellow
    ThemeColor.NEUMORPH -> Color(0xFF5A6472)
    else -> Color.White
}

@Composable
fun SettingsGroupTitle(text: String) {
    // v2.61.0：设置里的分组标题也跟「小标题」走，用紧凑档（四套各缩一档）
    SubtitleTitle(
        text = text,
        dense = true,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 18.dp, bottom = 8.dp)
    )
}

@Composable
fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    CardBox { Column(content = content) }
}

@Composable
fun LedgersScreen(
    vm: AppViewModel,
    onBack: () -> Unit
) {
    val ledgers by vm.ledgers.collectAsStateWithLifecycle()
    val current by vm.currentLedgerId.collectAsStateWithLifecycle()
    var showAdd by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf<com.qingjizhang.app.data.Ledger?>(null) }
    var delete by remember { mutableStateOf<com.qingjizhang.app.data.Ledger?>(null) }

    if (showAdd) {
        InputDialog(
            title = "新建账本",
            initial = "",
            label = "账本名称",
            onConfirm = { if (it.isNotBlank()) vm.addLedger(it) },
            onDismiss = { showAdd = false }
        )
    }
    rename?.let { l ->
        InputDialog(
            title = "重命名账本",
            initial = l.name,
            label = "账本名称",
            onConfirm = { if (it.isNotBlank()) vm.renameLedger(l, it) },
            onDismiss = { rename = null }
        )
    }
    delete?.let { l ->
        ConfirmDialog(
            title = "删除账本「${l.name}」？",
            text = "账本会移入回收站（保留 30 天，可随时还原），它下面的账单、账户、" +
                "分类与周期规则都暂时保留；在回收站里彻底删除时才会一起清空。其他账本不受影响。",
            confirmText = "删除",
            danger = true,
            onConfirm = { vm.deleteLedger(l) },
            onDismiss = { delete = null }
        )
    }

    // v2.65.0：顶栏钉住 + 模糊（与设置里其它二级页同一套）
    GlassPageScaffold(
        title = "账本管理",
        onBack = onBack,
        actions = { IconAction(Icons.Rounded.Add, { showAdd = true }) }
    ) { chromeTop ->
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Column(Modifier.padding(horizontal = 14.dp).padding(top = chromeTop)) {
            // M12：这一条「修复说明」已移到「帮助与反馈 → 更新记录」里，账本管理页不再显示
            TipBanner(
                text = "不同账本的账单、账户、分类与周期规则完全隔离，适合把日常开销和家庭账分开记。",
                icon = Icons.Rounded.Info
            )
            Spacer(Modifier.height(14.dp))
            CardBox {
                Column {
                    ledgers.forEach { l ->
                        val isCurrent = l.id == current
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { vm.switchLedger(l.id) }
                                .padding(horizontal = 15.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconBadge(
                                if (isCurrent) Icons.Rounded.CheckCircle else Icons.Rounded.MenuBook,
                                if (isCurrent) Primary else Sub,
                                size = 32.dp, iconSize = 16.dp
                            )
                            Spacer(Modifier.width(11.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    l.name,
                                    fontSize = TypeScale.body,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isCurrent) Primary else Ink
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    "预设 ${Seed.presetTopLevelCount} 个一级分类 · " +
                                        "${Seed.presetSubCount} 个二级分类 · ${Seed.presetAccountCount} 个账户",
                                    fontSize = TypeScale.caption,
                                    color = Sub
                                )
                            }
                            IconAction(Icons.Rounded.Edit, { rename = l }, tint = Sub, size = 18.dp)
                            IconAction(Icons.Rounded.Delete, { delete = l }, tint = Expense, size = 18.dp)
                        }
                        if (l != ledgers.last()) RowDivider()
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            CardBox {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { showAdd = true }
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Add, null, tint = Primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("新建账本", fontSize = TypeScale.body, color = Primary, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(30.dp))
        }
    }
    }
}

/**
 * P1 IA 重组：设置项的数据模型。
 * 把每一行声明成「分组 + 标题 + 关键词 + 渲染块」，顶部搜索框才能按关键词过滤；
 * keywords 里放同义词（如"导出"≈"excel"），用户想怎么搜都能搜到。
 */
private data class SettingItem(
    val group: String,
    val label: String,
    val keywords: String,
    /**
     * 组内子标题（v2.27.0）。
     *
     * 一个二级页里的项超过七八条就该分段了 —— 「外观」页原来 9 项挤在一张卡片里，
     * 主题、玻璃、图表样式混着放，用户根本看不出哪些是一类。
     * `sub` 相同的连续项装进同一张卡片，前面加一行小标题；null 表示沿用上一块。
     */
    val sub: String? = null,
    val render: @Composable () -> Unit
)

/**
 * 设置首页的入口（key 用于路由：settings/{key}）。
 *
 * v2.66.0：**重排**。以前的分组是「记账偏好 / 账本与分类 / 数据 / 外观 / 关于 / 高级功能」，
 * 但实际内容按组的定义乱塞：退款口径（统计口径）和记账建议挤在一起，
 * 预算中心与攒钱计划（两个**页面入口**）混在开关里，周期记账 / 记账模板（不是分类）塞进「账本与分类」，
 * 分类选择样式（记一笔的键盘）又跑到「外观」。用户的话是「找一个功能要找半天」。
 *
 * 现在的规则：**一组 = 一件事**
 * - 记账偏好：只放「记一笔时会变的行为」（口径 / 输入手感 / 键盘反馈）
 * - 预算与攒钱：预算相关的全部入口与提醒 + 攒钱计划（都是钱的上限与目标）
 * - 账本与分类：结构性东西（账本 / 分类 / 标签 / 周期 / 模板）
 * - 外观：看得见的样子（主题 / 玻璃 / 动效 / 标题与界面细节）
 * - 数据：备份、导入导出、清理
 * - 功能开关：用不到的整块功能在这里关（原「高级功能」，名字改成它真正在做的事）
 * - 关于
 *
 * [subs] 同时管**两件事**：段标题文案 + 段在页面里的先后。
 * 设置项在源文件里的书写顺序是按历史堆积的，和用户想看的顺序没关系 ——
 * 以前靠「源文件里挨着写」来保证相邻，结果改一个项的顺序就要搬 30 行代码。
 */
private data class SettingsSection(
    val key: String,
    val title: String,
    val summary: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val tint: Color,
    /** 组内分段顺序。为空表示这组不分段（一张卡片到底） */
    val subs: List<String> = emptyList()
)

private val SETTINGS_SECTIONS = listOf(
    SettingsSection(
        "prefs", "记账偏好", "退款口径、记账建议、输入手感",
        Icons.Rounded.EditNote, Teal,
        subs = listOf("统计口径", "输入手感", "键盘反馈")
    ),
    SettingsSection(
        "budget", "预算与攒钱", "预算中心、预警提醒、攒钱目标",
        Icons.Rounded.Savings, Orange
    ),
    SettingsSection(
        "books", "账本与分类", "账本、分类、标签、周期记账、模板",
        Icons.Rounded.LibraryBooks, Purple,
        subs = listOf("账本", "分类与标签", "周期与模板")
    ),
    SettingsSection(
        "look", "外观", "主题色、液态玻璃、动效、标题样式",
        Icons.Rounded.Palette, Sky,
        subs = listOf("主题", "液态玻璃", "动效", "界面细节")
    ),
    SettingsSection(
        "data", "数据", "备份恢复、导入导出、回收站",
        Icons.Rounded.Restore, BrandBlue,
        subs = listOf("备份", "导入导出", "清理")
    ),
    SettingsSection(
        "adv", "功能开关", "用不到的整块功能，在这里关掉",
        Icons.Rounded.ToggleOn, NeutralGray
    ),
    SettingsSection(
        "about", "关于", "帮助、隐私、版本",
        Icons.Rounded.Info, NeutralGray
    )
)

/** 高级功能开关行（带一句说明，告诉用户关掉会少什么） */
@Composable
private fun AdvSwitchRow(
    label: String,
    desc: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = TypeScale.body, color = Ink, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(3.dp))
            Text(desc, fontSize = TypeScale.caption, color = Sub)
        }
        Spacer(Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
