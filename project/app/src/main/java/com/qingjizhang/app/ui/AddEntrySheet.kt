package com.qingjizhang.app.ui

import com.qingjizhang.app.ui.components.AppChip
import com.qingjizhang.app.ui.components.ChipSize
import com.qingjizhang.app.ui.components.ChipTone
import com.qingjizhang.app.ui.components.AppDialog
import com.qingjizhang.app.ui.components.GlassSegBar
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.data.*
import com.qingjizhang.app.data.Direction
import com.qingjizhang.app.ui.components.IconBadge
import com.qingjizhang.app.ui.components.LocalGlassOverlay
import com.qingjizhang.app.ui.components.LocalKeyHaptic
import com.qingjizhang.app.ui.components.LocalKeySound
import com.qingjizhang.app.ui.components.SwitchRow
import com.qingjizhang.app.ui.components.consumeSheetDrag
import com.qingjizhang.app.ui.components.pressable
import com.qingjizhang.app.ui.components.RowDivider
import com.qingjizhang.app.ui.components.TextBadge
import com.qingjizhang.app.ui.components.TextInputSheet
import com.qingjizhang.app.ui.components.rememberKeyHaptics
import com.qingjizhang.app.ui.components.rememberKeySound
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.KeySound
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.addCategoryAwait
import com.qingjizhang.app.vm.bumpTemplateUse
import com.qingjizhang.app.vm.ensureLoanAccount
import com.qingjizhang.app.vm.rememberAccountFor
import com.qingjizhang.app.vm.lastEntryAccountId
import com.qingjizhang.app.vm.lastEntryCategoryId
import com.qingjizhang.app.vm.saveArAp
import com.qingjizhang.app.vm.saveCurrentAsTemplate
import com.qingjizhang.app.vm.saveTxn
import com.qingjizhang.app.vm.saveTxnAwait
import com.qingjizhang.app.vm.saveTxnAndContinue
import com.qingjizhang.app.vm.saveTemplate
import com.qingjizhang.app.vm.setNoteMemoryEnabled
import com.qingjizhang.app.vm.suggestionFor
import com.qingjizhang.app.vm.switchLedger
import com.qingjizhang.app.vm.tagIdsOfTxn
import com.qingjizhang.app.vm.toast
import com.qingjizhang.app.vm.updateArAp
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import com.qingjizhang.app.ui.theme.ContShapes

data class AddSheetRequest(
    val editing: Txn? = null,
    val initialType: TxnType = TxnType.EXPENSE,
    /** 预选分类（N34：桌面「模板记账」小组件点某个模板直接带进来）；0 = 不指定 */
    val initialCategoryId: Long = 0L,
    /**
     * 预置为应收款 / 应付款（N46 / 修正 2）：从应收应付列表点「＋」进来时带上，
     * 页面与记一笔完全一致，只是保存时写进应收应付表而不是账单表。
     */
    val initialArAp: ArApDirection? = null,
    /** v2.8.0 一句话记账：预填金额（分）/ 备注 / 分类 / 账户 / 日期，0 = 不预填 */
    val initAmountCents: Long = 0L,
    val initNote: String = "",
    val initCategoryId: Long = 0L,
    val initAccountId: Long = 0L,
    val initDateMillis: Long = 0L,
    /** F53：编辑一条已有的应收 / 应付记录（复用记一笔界面，保存走更新而不是新增） */
    val editingArAp: ArAp? = null,
    /**
     * v2.42.0：桌面「模板记账」小组件点某个模板带进来的模板 id（0 = 没有）。
     *
     * 与 [initialCategoryId] 的区别：那个只是预选分类，这个会把整条模板填进面板
     * （金额 / 分类 / 账户 / 备注 / 商家 / 标签）。两个都给时模板优先 ——
     * 模板本身就是「完整的这一笔」，分类只是它的一部分。
     */
    val initialTemplateId: Long = 0L,
    /**
     * v2.50.0：**编辑一条已有模板**（模板管理页点一行进来）。
     *
     * 之前模板只能在管理页改名字和金额，分类 / 账户 / 商家 / 标签 / 口径全改不了 ——
     * 模板等于只能删了重建。复用整个记账面板来编辑它，是因为「模板就是一笔账」：
     * 分类树、账户余额、标签多选、口径开关在这里本来就齐了，另写一套编辑表单只会更差。
     *
     * 非空时：面板不做账单校验（金额可以为 0 = 不预填），保存写回 `bill_template`，
     * 不写 txn、不动余额、不进回收站，「再记」与「存为模板」两处入口一并收起。
     */
    val editingTemplate: BillTemplate? = null
)

/** M5：记一笔里需要文本输入窗口的三个字段，统一走同一个公共组件 */
private enum class TextFieldKind { NOTE, COUNTERPARTY, MERCHANT, REFUND, FEE, DISCOUNT, TRANSFER_IN }

private val TABS = listOf(TxnType.EXPENSE, TxnType.INCOME, TxnType.TRANSFER, TxnType.LEND_BORROW)

/** N40：手续费 / 优惠输入窗口里的常用金额候选（点一下直接填入，也可以手输任意值） */
private val QUICK_FEE = listOf("0.5", "1", "2", "5", "10", "20")
private val QUICK_DISCOUNT = listOf("1", "2", "5", "10", "20", "50")

/**
 * 记一笔面板（N14 重布局）：
 * 从上到下 = 类型 Tab →「分类 + 金额」一行 → 可展开的紧凑分类胶囊 → 付款账户一行 →
 * 备注一行 → 属性胶囊行（日期 / 时间 / 退款 / 口径）→ 固定在底部的记账键盘。
 * 上部内容区 weight(1f) + 滚动，键盘固定高度贴底，所以「选分类 → 输金额 → 保存」不需要下滑。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class, ExperimentalLayoutApi::class)
@Composable
fun AddEntrySheet(
    vm: com.qingjizhang.app.vm.AppViewModel,
    request: AddSheetRequest,
    onDismiss: () -> Unit
) {
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val ledgerId by vm.currentLedgerId.collectAsStateWithLifecycle()
    // 账户选择器按类型分组，分组顺序跟账户页同一份类型列表（N12 / N19）
    val accountTypes by vm.accountTypes.collectAsStateWithLifecycle()
    // 账户选择器要显示真实余额：复用账户页同一个实时聚合结果（初始余额 + 流水净影响），
    // 记账后余额会自动跟着变化，不另算一套口径
    val balances by vm.balances.collectAsStateWithLifecycle()
    val balanceOf = remember(balances) { balances.associate { it.account.id to it.balanceCents } }
    // 备注记忆（N22）：候选来自当前账本的历史备注，开关默认开启
    val noteMemoryOn by vm.noteMemoryEnabled.collectAsStateWithLifecycle()
    val noteHistory by vm.noteHistory.collectAsStateWithLifecycle()
    // 商家记忆（v2.37.0）：候选来自当前账本里用过的商家，同一家店不用每次重打店名
    val merchantHistory by vm.merchantHistory.collectAsStateWithLifecycle()
    // 互转类型胶囊（N26）：与账户类型同构，按账本独立
    val transferKinds by vm.transferKinds.collectAsStateWithLifecycle()
    // v2.15.25：分类选择样式（0 胶囊 / 1 圆形网格）。默认圆形网格，设置里可切回胶囊
    val catPickStyle by vm.catPickStyle.collectAsStateWithLifecycle()
    // N37：振动反馈（设置里可关）。只在记账键盘按键、切换分类/账户这类关键操作上轻振一下
    val vibrateOn by vm.vibrateFeedback.collectAsStateWithLifecycle()
    val tap = rememberKeyHaptics(vibrateOn)
    // N39：按键音（设置里可关，与振动相互独立）。走媒体流，手机静音也照常响
    val soundOn by vm.keySound.collectAsStateWithLifecycle()
    val ding = rememberKeySound(soundOn)
    val scope = rememberCoroutineScope()
    // v2.29.0：滚动位置要能被「再记」控制（记完一笔把面板滚回顶部），
    // 所以必须提到修饰符外面存成变量，不能直接写 rememberScrollState()
    val scrollState = rememberScrollState()
    // v2.30.0：动效档位（按压 / 展开收起 / 箭头旋转都从这里取时长）
    val motion = LocalAppMotion.current

    // 编辑已有账单时是「改」，点「再记」保存完这一笔后切成连续新增，所以用可变状态
    var editing by remember { mutableStateOf(request.editing) }
    // F53：编辑已有的应收 / 应付记录（与编辑账单共用下面这套状态初始化）
    val editingArAp = request.editingArAp

    var type by remember {
        mutableStateOf(
            request.editing?.type
                ?: editingArAp?.let {
                    if (it.direction == ArApDirection.RECEIVABLE) TxnType.INCOME else TxnType.EXPENSE
                }
                ?: if (request.initialArAp == ArApDirection.RECEIVABLE) TxnType.INCOME
                else if (request.initialArAp == ArApDirection.PAYABLE) TxnType.EXPENSE
                else request.initialType
        )
    }
    val initAmountText = request.editing?.let { Money.text(it.amountCents) }
        ?: editingArAp?.let { Money.text(it.amountCents) }
        ?: ""
    var amountText by remember {
        mutableStateOf(
            if (request.initAmountCents > 0L) Money.text(request.initAmountCents) else initAmountText
        )
    }
    // F18：修改已有账单时，金额框会带出旧金额，用户想直接输新数字却得先手动删干净。
    // 这个标记表示「旧金额待整体替换」：进入编辑态且金额非空时置 true，
    // 首次点记账键盘的数字键（含小数点）就用新数字整体替换旧值并清标记，之后按数字正常追加。
    // 用户没点数字键（退格、切分类、切类型、按运算符、保存等）也会把标记清掉，旧金额原样保留。
    var amountReplacePending by remember { mutableStateOf(initAmountText.isNotBlank()) }
    var dateTime by remember {
        mutableStateOf(
            request.editing?.let { DateFmt.dateTimeOf(it.dateMillis) }
                ?: editingArAp?.let { DateFmt.dateTimeOf(it.dateMillis) }
                ?: LocalDateTime.now()
        )
    }
    var note by remember {
        mutableStateOf(request.editing?.note ?: editingArAp?.note ?: request.initNote)
    }
    var counterparty by remember {
        mutableStateOf(request.editing?.counterparty ?: editingArAp?.counterparty ?: "")
    }
    /**
     * 商家（v2.37.0，DB v23）：这笔钱花在哪家店。
     * 与 [counterparty]（借贷 / 应收应付的对方是谁）分开存：一个是地点、一个是人。
     * 只有收入 / 支出才记 —— 互转、借贷没有「店」这个概念。
     */
    var merchant by remember { mutableStateOf(request.editing?.merchant.orEmpty()) }
    var direction by remember { mutableStateOf(request.editing?.direction ?: Direction.LEND) }
    // v2.8.0：一句话记账预填的账户（没识别到就还是 0，由用户选）
    // v2.73.0：三种指定都没有时，带出上次记账用过的账户 —— 常记同类开销的人点开就只差金额。
    // 这里只是「兜底值」：一旦用户选了分类，下面的「分类 → 账户」记忆会按更精确的搭配覆盖它。
    var accountId by remember {
        val preset = request.editing?.accountId ?: editingArAp?.accountId ?: request.initAccountId
        mutableStateOf(
            when {
                preset != 0L -> preset
                request.editing != null || request.editingArAp != null -> 0L
                else -> vm.lastEntryAccountId()
            }
        )
    }
    var toAccountId by remember { mutableStateOf(request.editing?.transferToAccountId ?: 0L) }
    /**
     * v2.43.0 · §3.3：互转实际到账金额（选填）。空 = 到账 = 转出（老行为）。
     * 跨行转账常见「转 1000 到账 998」，差额是手续费 / 汇损，只影响转入账户余额，不进收支。
     */
    var toAmountText by remember {
        mutableStateOf(
            request.editing
                ?.takeIf { it.type == TxnType.TRANSFER && it.toAmountCents > 0L }
                ?.let { Money.text(it.toAmountCents) } ?: ""
        )
    }
    // 借贷的另一端：借贷账户（借出记应收，借入记负债）
    var loanAccountId by remember {
        mutableStateOf(
            request.editing?.takeIf { it.type == TxnType.LEND_BORROW }?.transferToAccountId ?: 0L
        )
    }
    var parentId by remember { mutableStateOf(0L) }
    var childId by remember { mutableStateOf(0L) }

    /**
     * v2.15.25：某个一级分类的「无」二级 id。
     *
     * 以前不选二级会把 categoryId 直接落在一级分类上，报表 / 下钻 / 按分类的预算
     * 都是按 id 精确匹配的，这种「半截账」在明细里既不像一级也不像二级。
     * 现在每个一级都挂一个叫「无」的二级，不细分就选它。
     */
    fun noChildOf(parent: Long): Long =
        categories.firstOrNull {
            it.parentId == parent && it.name == Repository.PLACEHOLDER_CHILD
        }?.id ?: 0L
    // v2.8.0：一句话记账预填的分类（initCategoryId 可能是父分类也可能是子分类）
    LaunchedEffect(request) {
        if (request.editing == null && request.editingArAp == null && request.initCategoryId > 0L) {
            val c = categories.firstOrNull { it.id == request.initCategoryId }
            if (c != null) {
                if (c.parentId == 0L) {
                    parentId = c.id
                    childId = noChildOf(c.id)
                } else {
                    parentId = c.parentId
                    childId = c.id
                }
            }
        }
    }
    // 统计口径：不计入收支（只改余额、不进统计）/ 不计入预算
    var excludeStats by remember { mutableStateOf(request.editing?.excludeFromStats ?: false) }
    var excludeBudget by remember { mutableStateOf(request.editing?.excludeFromBudget ?: false) }
    // 报销 / 退款（实计金额 = 原价 − 报销退款），只有支出 / 收入用得上
    var refundText by remember {
        mutableStateOf(
            request.editing?.takeIf { it.refundCents > 0L }?.let { Money.text(it.refundCents) } ?: ""
        )
    }
    /**
     * v2.71.0：**待报销**标记（只对支出有意义）。
     *
     * 用户的原话是「攒一批月底一起交上去」，所以这个动作必须在记账当场就能按下 ——
     * 事后再去报销中心翻找那笔账，等于让他把同一笔支出认两遍。
     * 它不参与任何口径，纯粹是「先放这儿」的记号；报销成功后由报销事务自动摘掉。
     */
    var reimburseMarked by remember { mutableStateOf(request.editing?.reimburseMarked ?: false) }
    // 手续费 / 优惠（N40）：实计金额 = 原价 − 报销退款 − 优惠 + 手续费，只有支出 / 收入用得上
    var feeText by remember {
        mutableStateOf(
            request.editing?.takeIf { it.feeCents > 0L }?.let { Money.text(it.feeCents) } ?: ""
        )
    }
    var discountText by remember {
        mutableStateOf(
            request.editing?.takeIf { it.discountCents > 0L }?.let { Money.text(it.discountCents) } ?: ""
        )
    }
    // v2.43.0：优惠输入的两种口径 —— false = 输优惠额（默认），true = 输原价。
    // 落库永远是 discountCents，这个开关只影响输入框怎么理解用户敲的数字。
    var discountByPrice by remember { mutableStateOf(false) }
    // v2.33.0：算式（空 = 不在算式态）。运算符常驻键盘之后不再有「计算器模式」开关，
    // 按任意运算符就把当前金额接进算式，按 = 或保存时求值写回金额。状态转移见 keypadPress。
    var amountExpr by remember { mutableStateOf("") }
    // 文本输入统一走公共组件（M5）：这里只记「当前开的是哪个字段」，草稿由组件自己持有
    var textField by remember { mutableStateOf<TextFieldKind?>(null) }
    // 唯一的「文本输入中」状态源：记账键盘的显隐只由它驱动（F13）
    var textInputActive by remember { mutableStateOf(false) }
    // 备注窗口右上角齿轮：备注相关设置（目前是「备注记忆」开关）
    var showNoteSettings by remember { mutableStateOf(false) }
    // 分类胶囊默认展开（记一笔的第一步通常就是选分类），点分类行可收起腾出空间
    var catsExpanded by remember { mutableStateOf(true) }
    // v2.57.0：分类区末尾那颗「＋」打开的新建对话框。
    // 记账时最需要「多一类开销」的时候恰恰在这里，让他退出去设置页再回来太重。
    var showAddCat by remember { mutableStateOf(false) }
    // v2.30.0：展开 / 收起不再硬跳。箭头转 180°、内容高度走弹簧
    val catsArrow by animateFloatAsState(
        targetValue = if (catsExpanded) 180f else 0f,
        animationSpec = motion.quick(220),
        label = "catsArrow"
    )
    // 互转子类型（N26）：互转 / 还款 / 理财买入 / 理财赎回，或用户自定义
    var transferKind by remember { mutableStateOf(request.editing?.transferKind ?: TransferKind.COMMON) }
    var showKindManager by remember { mutableStateOf(false) }
    // 标签（N38）：当前账单选中的标签 id（可多个），及标签选择界面开关
    var tagIds by remember { mutableStateOf<List<Long>>(emptyList()) }
    // v2.8.0：标签开关（关掉后不显示标签行）
    val advTags by vm.advTags.collectAsStateWithLifecycle()
    // v2.33.0：标签胶囊直接显示标签名（最多两个 + 「+N」），不再只写「标签 · 3」——
    // 只显示个数的话，用户得点开面板才知道这笔打了哪些标签
    val allTags by vm.tags.collectAsStateWithLifecycle()
    // F51：应收 / 应付胶囊三档——不选中 / 应收款 / 应付款。
    // 保存走备忘表（receivables），不写账单表 → 不进主页账单流、不计余额
    var arApMode by remember { mutableStateOf(editingArAp?.direction ?: request.initialArAp) }
    /**
     * 应收 / 应付只对应收入 / 支出（别人欠我 = 收入侧、我欠别人 = 支出侧），
     * 所以选了应收 / 应付款时隐藏互转 / 借贷两个 Tab，避免出现语义矛盾的组合。
     */
    val visibleTabs = when {
        // v2.50.0：编辑模板时只给支出 / 收入两个 Tab。模板本身就只有这两类（见 BillTemplate 注释），
        // 让用户能切到「互转」等于给了一个存不下去的选择
        request.editingTemplate != null -> listOf(TxnType.EXPENSE, TxnType.INCOME)
        arApMode != null -> listOf(TxnType.EXPENSE, TxnType.INCOME)
        else -> TABS
    }
    // F51：胶囊与收支方向始终保持一致——应收款 ↔ 收入、应付款 ↔ 支出。
    // 胶囊点选时会主动切收支 Tab，用户手动切收支 Tab 时也把胶囊跟过去，两个方向都不会互相打架。
    LaunchedEffect(type) {
        if (arApMode != null) {
            val want = if (type == TxnType.INCOME) ArApDirection.RECEIVABLE else ArApDirection.PAYABLE
            if (arApMode != want) arApMode = want
        }
    }
    var showTagPicker by remember { mutableStateOf(false) }
    // v2.42.0 · §8.6：记账模板——面板顶部横条，点一下把字段填好；
    // 末尾「＋存为模板」把当前这笔存下来。互转 / 借贷不出横条（见 BillTemplate 类注释）
    val templates by vm.templates.collectAsStateWithLifecycle()
    var showSaveTemplate by remember { mutableStateOf(false) }
    // v2.50.0：编辑模板时的名字。名字不进键盘区（它不是一个「金额」），
    // 由顶部那行提示点开改名 —— 那个位置就在用户眼前，而且顺手能看到「正在改哪一条」。
    var templateName by remember { mutableStateOf(request.editingTemplate?.name.orEmpty()) }
    var showRenameTemplate by remember { mutableStateOf(false) }
    // v2.42.0：面板内账本切换（多账本时才有意义）。切账本会重算分类 / 账户 / 余额，
    // 但用户已经敲的金额、备注、日期都保留 —— 典型场景就是「刚才记到生活账了，改记公司账」
    val ledgers by vm.ledgers.collectAsStateWithLifecycle()
    var showLedgerPicker by remember { mutableStateOf(false) }

    // v2.8.0：一句话记账预填的分类（initCategoryId 可能是父分类也可能是子分类）
    LaunchedEffect(request) {
        if (request.editing == null && request.editingArAp == null && request.initCategoryId > 0L) {
            val c = categories.firstOrNull { it.id == request.initCategoryId }
            if (c != null) {
                if (c.parentId == 0L) {
                    parentId = c.id
                    childId = noChildOf(c.id)
                } else {
                    parentId = c.parentId
                    childId = c.id
                }
            }
        }
    }

    // 日期 / 时间 / 口径三个小弹窗（退款改成走公共文本输入窗口了）
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showCaliber by remember { mutableStateOf(false) }

    // P0-1：记账建议——用户手动动过分类 / 已采用过建议，本笔就不再提示
    var catTouched by remember { mutableStateOf(false) }
    var suggestionUsed by remember { mutableStateOf(false) }


    val focusManager = LocalFocusManager.current
    val softwareKeyboard = LocalSoftwareKeyboardController.current

    /** 结束文字输入：清焦点 + 收起系统输入法（点日期 / 退款这类胶囊前先收干净） */
    fun exitTextInput() {
        focusManager.clearFocus()
        softwareKeyboard?.hide()
    }

    /**
     * 套用模板（v2.42.0 · §8.6）：把模板的字段填进面板，**不动日期**。
     *
     * 模板是「上一次怎么记」，套用永远是记在今天；要改日期就点日期胶囊。
     * 分类 / 账户 / 标签被删过的，[draftOf] 已经把它们清成 0，这里不会再带悬空 id 进去。
     * 金额为空时保留用户已经敲的数字 —— 用户通常「先按模板，再改金额」，
     * 模板里没存金额就把用户打的字清掉是帮倒忙。
     */
    fun applyTemplate(t: com.qingjizhang.app.data.BillTemplate, countUse: Boolean = true) {
        tap()
        val draft = t.draftOf(
            validCategoryIds = categories.mapTo(mutableSetOf()) { it.id },
            validAccountIds = accounts.mapTo(mutableSetOf()) { it.id },
            validTagIds = allTags.mapTo(mutableSetOf()) { it.id }
        )
        type = draft.type
        if (draft.amountCents > 0L) {
            amountText = Money.text(draft.amountCents)
            amountExpr = ""
            amountReplacePending = false
        }
        val cat = categories.firstOrNull { it.id == draft.categoryId }
        if (cat != null) {
            if (cat.parentId == 0L) {
                parentId = cat.id
                childId = noChildOf(cat.id)
            } else {
                parentId = cat.parentId
                childId = cat.id
            }
        }
        if (draft.accountId > 0L) accountId = draft.accountId
        if (draft.note.isNotBlank()) note = draft.note
        if (draft.merchant.isNotBlank()) merchant = draft.merchant
        if (draft.tagIds.isNotEmpty()) tagIds = draft.tagIds
        // v2.50.0：口径开关与退款 / 手续费 / 优惠一起回填。
        // 之前模板只带金额分类，用户套用「房租」之后还得再把「不计入预算」拨一遍 ——
        // 那一步正是模板本该替他做的事。
        excludeStats = draft.excludeFromStats
        excludeBudget = draft.excludeFromBudget
        refundText = if (draft.refundCents > 0L) Money.text(draft.refundCents) else ""
        feeText = if (draft.feeCents > 0L) Money.text(draft.feeCents) else ""
        discountText = if (draft.discountCents > 0L) Money.text(draft.discountCents) else ""
        // 模板已经把分类定好了，记账建议不用再跳出来改它
        catTouched = true
        suggestionUsed = true
        // 编辑模板走同一套回填，但**不 +1 使用次数** —— 改模板不是「用了一次模板」，
        // 否则管理页改两下，这条模板就在横条里莫名排到最前面
        if (countUse) vm.bumpTemplateUse(t.id)
    }

    /**
     * v2.50.0：编辑模板时把那条模板整条灌进面板。
     *
     * 与小组件那条 [appliedInitialTemplate] 同一个道理 —— `templates` 是异步流，
     * 第一帧可能还是空列表，所以用闸门 + 只在成功应用后置 true。
     * 取流里的**最新那条**（不是 request 里带的快照），这样刚在管理页改过名字 / 金额也能同步。
     */
    var appliedEditingTemplate by remember { mutableStateOf(false) }
    LaunchedEffect(request.editingTemplate?.id, templates) {
        val t = request.editingTemplate ?: return@LaunchedEffect
        if (appliedEditingTemplate) return@LaunchedEffect
        // v2.97.0：id = 0 是随手记页「＋」进来的**新建草稿**，没有可回填的东西
        if (t.id <= 0L) {
            appliedEditingTemplate = true
            return@LaunchedEffect
        }
        val fresh = templates.firstOrNull { it.id == t.id } ?: t
        appliedEditingTemplate = true
        applyTemplate(fresh, countUse = false)
    }

    /**
     * v2.42.0：小组件带模板 id 进来时，把模板填进面板。
     *
     * 用 [appliedInitialTemplate] 做闸门：`templates` 是异步流，第一帧大概率还是空列表，
     * 不加闸门就会在数据到齐之前反复尝试（尤其用户随后又手动改了字段，会被模板再盖回去一次）。
     * 闸门只在**真正应用成功之后**才置 true —— 否则模板还没加载出来就把机会用掉了。
     */
    var appliedInitialTemplate by remember { mutableStateOf(false) }
    LaunchedEffect(request.initialTemplateId, templates) {
        val id = request.initialTemplateId
        if (id <= 0L || appliedInitialTemplate) return@LaunchedEffect
        val t = templates.firstOrNull { it.id == id } ?: return@LaunchedEffect
        appliedInitialTemplate = true
        applyTemplate(t)
    }

    /**
     * 打开某个文本输入窗口前，先把这块面板自己的输入法状态收干净；
     * 真正的草稿、回填、IME 垫高都交给 [TextInputSheet]（M5 公共组件）。
     */
    fun openTextField(kind: TextFieldKind) {
        exitTextInput()
        textField = kind
    }

    /**
     * 备注记忆候选（N22）：按备注窗口里的实时输入匹配（只要包含关键词就算），
     * 去重后按「最近使用 → 使用次数」取前 5 条；输入为空或关掉备注记忆时不出现。
     */
    fun noteCandidatesOf(query: String): List<String> {
        if (!noteMemoryOn || query.isBlank()) return emptyList()
        return noteHistory.filter { it != query && it.contains(query, ignoreCase = true) }.take(5)
    }

    /**
     * 商家候选（v2.37.0）：与备注候选不同，**输入为空时也给**最近用过的几家店。
     *
     * 理由：备注是「想写什么写什么」，空输入时给候选没意义；商家是「就那么几家」，
     * 一打开就看到最近去过的三家，点一下就填好，比打字快得多。
     */
    fun merchantCandidatesOf(query: String): List<String> {
        val q = query.trim()
        return if (q.isEmpty()) {
            merchantHistory.take(5)
        } else {
            merchantHistory.filter { it != q && it.contains(q, ignoreCase = true) }.take(5)
        }
    }

    // 记一笔面板自己读到的输入法高度，交给文本输入窗口当兜底通道（F12）
    val hostImeHeight = with(LocalDensity.current) {
        WindowInsets.ime.getBottom(this).toDp()
    }

    LaunchedEffect(accounts) {
        if (accountId == 0L) accountId = accounts.firstOrNull()?.id ?: 0L
        if (toAccountId == 0L) {
            toAccountId = accounts.firstOrNull { it.id != accountId }?.id ?: accountId
        }
    }

    // 借贷必须有借贷账户：优先沿用编辑时的那一个，否则取账本里的借贷账户，都没有就自动建一个
    LaunchedEffect(accounts, type) {
        if (type != TxnType.LEND_BORROW) return@LaunchedEffect
        val loans = accounts.filter { it.type == AccountType.LEND }
        if (loanAccountId != 0L && loans.any { it.id == loanAccountId }) return@LaunchedEffect
        loanAccountId = loans.firstOrNull()?.id ?: vm.ensureLoanAccount()
    }

    // N34：模板记账小组件带进来的分类只应用一次
    var initialCatApplied by remember { mutableStateOf(false) }

    LaunchedEffect(categories, type) {
        if (type != TxnType.EXPENSE && type != TxnType.INCOME) return@LaunchedEffect
        val catType = if (type == TxnType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
        // 默认落到第一个「未隐藏」的分类上（N27）
        val level1 = categories.filter { it.type == catType && it.parentId == 0L && !it.hidden }
        // N34：桌面「模板记账」小组件指定了分类 -> 直接选中它（同时把收支 Tab 切到对应口径）。
        // 只应用一次：之后用户自己改分类 / 切收支 Tab 不再被拉回来
        val picked = categories.firstOrNull { it.id == request.initialCategoryId }
        if (!initialCatApplied && picked != null && !picked.hidden) {
            initialCatApplied = true
            if (picked.type == CategoryType.INCOME && type != TxnType.INCOME) {
                type = TxnType.INCOME
            } else if (picked.type == CategoryType.EXPENSE && type != TxnType.EXPENSE) {
                type = TxnType.EXPENSE
            }
            parentId = if (picked.parentId == 0L) picked.id else picked.parentId
            childId = if (picked.parentId == 0L) noChildOf(picked.id) else picked.id
            return@LaunchedEffect
        }
        val editCatId = request.editing?.categoryId ?: request.editingArAp?.categoryId ?: 0L
        val editCat = categories.firstOrNull { it.id == editCatId }
        if (editCat != null && editCat.type == catType) {
            parentId = if (editCat.parentId == 0L) editCat.id else editCat.parentId
            // 老数据可能把 categoryId 直接挂在一级上：编辑时归一到「无」，保存即补齐分类路径
            childId = if (editCat.parentId == 0L) noChildOf(editCat.id) else editCat.id
            return@LaunchedEffect
        }
        if (parentId == 0L || level1.none { it.id == parentId }) {
            val first = level1.firstOrNull()
            parentId = first?.id ?: 0L
            childId = noChildOf(parentId)
        } else if (childId == 0L) {
            // 补「无」是在启动时异步做的：分类先到、占位后到的那一瞬间会选不到，
            // 这里等分类更新后再修一次，避免存下一笔没有二级的账
            childId = noChildOf(parentId)
        }
    }

    // P0-1：切收支类型后重新允许给建议（上一个类型的手动选择 / 已采用过的建议都不该影响新类型）
    LaunchedEffect(type) {
        catTouched = false
        suggestionUsed = false
    }

    /**
     * v2.73.0 · 上次值记忆（分类）。
     *
     * 新增账单时带出「这个账本 + 这个收支类型」上次记过的分类，切 Tab 也会跟着换 ——
     * 常记「早饭 / 通勤 / 买菜」的人每天点进来都是一套新的分类树，这一步纯属重复劳动。
     * 三种情况不动它：编辑已有账单、被外部指定了分类（一句话记账 / 模板 / 小组件）、
     * 用户已经自己点过分类（[catTouched]）。
     */
    LaunchedEffect(categories, type, ledgerId) {
        if (categories.isEmpty()) return@LaunchedEffect
        if (editing != null || request.editingArAp != null || request.editingTemplate != null) return@LaunchedEffect
        if (request.initCategoryId > 0L) return@LaunchedEffect
        if (type != TxnType.EXPENSE && type != TxnType.INCOME) return@LaunchedEffect
        if (catTouched) return@LaunchedEffect
        when (val c = categories.firstOrNull { it.id == vm.lastEntryCategoryId(ledgerId, type) }) {
            // 记过的分类被删了 / 还没记过账：清空，免得停在上一个类型的分类上
            null -> {
                parentId = 0L
                childId = 0L
            }
            else -> if (c.parentId == 0L) {
                parentId = c.id
                childId = noChildOf(c.id)
            } else {
                parentId = c.parentId
                childId = c.id
            }
        }
    }

    // 账户自动带出（N4）：切到某个分类时，默认选这个分类上次用过的账户（编辑已有账单时不覆盖）
    LaunchedEffect(parentId, childId, type) {
        if (type != TxnType.EXPENSE && type != TxnType.INCOME) return@LaunchedEffect
        if (editing != null || request.editingArAp != null) return@LaunchedEffect
        val catId = if (childId != 0L) childId else parentId
        val remembered = vm.rememberAccountFor(catId)
        if (remembered != 0L && accounts.any { it.id == remembered }) accountId = remembered
    }

    // 编辑已有账单时回显它已选的标签（N38）
    LaunchedEffect(request.editing?.id) {
        val id = request.editing?.id ?: 0L
        if (id > 0L) tagIds = vm.tagIdsOfTxn(id)
    }

    val catType = if (type == TxnType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
    // 隐藏分类（N27）不出现在可选列表里；历史账单照旧（统计口径不变），随时可取消隐藏
    val level1 = categories.filter { it.type == catType && it.parentId == 0L && !it.hidden }
    val level2 = categories.filter { it.parentId == parentId && parentId != 0L && !it.hidden }
    /** 当前选中的分类（二级优先），分类行与图标都取它 */
    val selectedCat =
        if (childId != 0L) level2.firstOrNull { it.id == childId } else level1.firstOrNull { it.id == parentId }
    /**
     * 当前金额（分）。算式态下按算式实时求值——退款封顶、余额提示、记账建议
     * 都跟着用户按出来的中间结果走，不用等按 `=`。
     */
    val cents = if (amountExpr.isNotBlank()) {
        Money.parse(trimNumber(evalExpression(amountExpr))) ?: 0L
    } else {
        Money.parse(if (amountText.isBlank()) "0" else amountText) ?: 0L
    }
    /** 只有收入 / 支出才涉及收支与预算口径 */
    val isIncomeType = type == TxnType.EXPENSE || type == TxnType.INCOME
    /** 报销 / 退款金额（不超过原价） */
    val refundCents = if (isIncomeType) {
        (Money.parse(refundText.ifBlank { "0" }) ?: 0L).coerceIn(0L, cents)
    } else 0L
    /** 手续费（N40）：不封顶，实际支出要加上它 */
    val feeCents =
        if (isIncomeType) (Money.parse(feeText.ifBlank { "0" }) ?: 0L).coerceAtLeast(0L) else 0L
    /** 优惠（N40）：不超过原价，实际支出要减去它 */
    val discountCents = if (isIncomeType) {
        (Money.parse(discountText.ifBlank { "0" }) ?: 0L).coerceIn(0L, cents)
    } else 0L
    /** 实际金额（N40 口径，与 Repository.effectiveCents 一致）：金额 − 报销退款 − 优惠 + 手续费 */
    val actualCents = (cents - refundCents - discountCents + feeCents).coerceAtLeast(0L)

    /**
     * v2.43.0：互转实际到账金额。0 = 没填（= 到账同转出）。
     * 上限夹到转出金额：到账比转出还多不符合常识，真的多出来应该记成收入。
     */
    val transferToCents = if (type == TxnType.TRANSFER && toAmountText.isNotBlank()) {
        (Money.parse(toAmountText.ifBlank { "0" }) ?: 0L).coerceIn(0L, cents)
    } else 0L
    /** 互转两边不等的差额（只展示，不进收支统计） */
    val transferGapCents = if (transferToCents in 1L until cents) cents - transferToCents else 0L

    /**
     * P0-1：记账建议。只在「新建 + 收入/支出 + 用户没自己选过分类 + 没采用过建议」时算，
     * 输入变化（备注 / 金额）会重算；建议只提示、不自动改数据。
     */
    val suggestion = remember(type, note, cents, catTouched, suggestionUsed, editing, arApMode) {
        if (editing != null || request.editingArAp != null || catTouched || suggestionUsed) {
            null
        } else {
            vm.suggestionFor(type, note, cents)
        }
    }

    // 顶部「分类」一栏展示用：选了「无」时显示它的一级分类（否则标题会是一行「无」）
    val displayCat =
        if (selectedCat?.name == Repository.PLACEHOLDER_CHILD)
            level1.firstOrNull { it.id == parentId } ?: selectedCat
        else selectedCat

    val catLabel = when (type) {
        TxnType.EXPENSE, TxnType.INCOME -> displayCat?.name ?: "请选择分类"
        TxnType.TRANSFER -> "账户互转"
        TxnType.LEND_BORROW -> if (direction == Direction.LEND) "借出" else "借入"
    }
    val catIcon = when (type) {
        TxnType.TRANSFER -> Icons.Rounded.SwapHoriz
        TxnType.LEND_BORROW ->
            if (direction == Direction.LEND) Icons.Rounded.UploadFile else Icons.Rounded.Download
        else -> categoryIcon(displayCat) ?: Icons.Rounded.Label
    }
    val catColor = when (type) {
        TxnType.TRANSFER -> Primary
        TxnType.LEND_BORROW -> if (direction == Direction.LEND) Expense else Income
        else -> categoryColor(displayCat)
    }
    // 金额配色：支出红、收入绿，互转走中性色
    val amountColor = when (type) {
        TxnType.INCOME -> Income
        TxnType.EXPENSE -> Expense
        TxnType.LEND_BORROW -> if (direction == Direction.LEND) Expense else Income
        else -> Ink
    }

    val today = LocalDate.now()
    val pickedDate = dateTime.toLocalDate()
    // v2.34.0：胶囊要挤在一行里、且高频的几颗必须一进来就能看见，文案一律压到最短。
    // 星期几去掉（点开日期选择器就能看到，常驻在胶囊上只是白占 20dp 宽）
    val dateChipText = when {
        pickedDate == today -> "今天"
        pickedDate == today.minusDays(1) -> "昨天"
        pickedDate.year == today.year -> "${pickedDate.monthValue}月${pickedDate.dayOfMonth}日"
        else -> "${pickedDate.year}年${pickedDate.monthValue}月${pickedDate.dayOfMonth}日"
    }
    val timeChipText = DateFmt.time(DateFmt.toMillis(dateTime))
    /**
     * 口径胶囊文案：默认态只写「计入」（两个开关都开着时就是计入），
     * 排除态才写清楚排除了什么 —— 上一版默认态写「计入收支和预算」有 7 个字，
     * 一颗胶囊就把标签、应收应付挤到屏幕外，用户以为它们点不了。
     */
    val caliberLabel = when {
        excludeStats && excludeBudget -> "都不计"
        excludeStats -> "不计收支"
        excludeBudget -> "不计预算"
        else -> "计入"
    }
    /**
     * 标签胶囊文案（N38 / v2.33.0）：未选显示「标签」，已选直接显示名字。
     * 最多露两个名字，多出来的折成「+N」——胶囊要钉在键盘上方，横向只有一行。
     */
    val tagChipText = run {
        val names = tagIds.mapNotNull { id -> allTags.firstOrNull { it.id == id }?.name }
        when {
            names.isEmpty() -> "标签"
            names.size <= 2 -> names.joinToString("、")
            else -> names.take(2).joinToString("、") + " +" + (names.size - 2)
        }
    }

    /**
     * 商家胶囊文案（v2.37.0）：未填显示「商家」，填了直接显示店名。
     * 太长就截断 —— 胶囊行是横向滚动单行，一颗胶囊不能把标签挤出去。
     */
    val merchantChipText = merchant.trim().ifBlank { "商家" }.let {
        if (it.length > 8) it.take(8) + "…" else it
    }

    /** 要保存的金额：算式态先按算式求值（与按 `=` 同一套算法） */
    fun amountToSave(): Long =
        if (amountExpr.isNotBlank()) Money.parse(trimNumber(evalExpression(amountExpr))) ?: 0L
        else cents

    /** 校验规则（保存 / 再记共用）：金额大于 0，且账户齐备 */
    /**
     * v2.29.0：把「为什么存不了」说清楚（判定逻辑在 `data/EntryValidation.kt`，有单测）。
     *
     * 原来只有一个布尔 + 一句「请先填写金额并选择账户」，
     * 用户只差账户的时候会跑去反复检查金额，改半天才发现是账户没选。
     */
    fun validationError(amountCents: Long): String? =
        EntryValidation.error(
            type, amountCents, accountId, toAccountId, loanAccountId,
            // v2.86.1：退款 + 优惠不能超过金额（超了会被静默夹成 0 元账单）
            refundCents = if (isIncomeType) {
                (Money.parse(refundText.ifBlank { "0" }) ?: 0L).coerceAtLeast(0L)
            } else 0L,
            discountCents = if (isIncomeType) {
                (Money.parse(discountText.ifBlank { "0" }) ?: 0L).coerceAtLeast(0L)
            } else 0L
        )

    fun valid(amountCents: Long): Boolean = validationError(amountCents) == null

    /** 组装要落库的账单（保存 / 再记共用同一套字段规则） */
    fun buildTxn(amountCents: Long): Txn = Txn(
        id = editing?.id ?: 0L,
        ledgerId = ledgerId,
        accountId = accountId,
        transferToAccountId = when (type) {
            TxnType.TRANSFER -> toAccountId
            TxnType.LEND_BORROW -> loanAccountId
            else -> 0L
        },
        categoryId = if (isIncomeType) {
            if (childId != 0L) childId else parentId
        } else 0L,
        type = type,
        direction = if (type == TxnType.LEND_BORROW) direction else Direction.NONE,
        amountCents = amountCents,
        counterparty = if (type == TxnType.LEND_BORROW) counterparty else "",
        note = note,
        dateMillis = DateFmt.toMillis(dateTime),
        createdAt = editing?.createdAt ?: System.currentTimeMillis(),
        // 只有收入 / 支出才有收支与预算口径；互转、借贷本来就不计收支
        excludeFromStats = isIncomeType && excludeStats,
        excludeFromBudget = isIncomeType && excludeBudget,
        // v2.37.0：商家只对收入 / 支出有意义（互转、借贷没有「店」）
        merchant = if (isIncomeType) merchant.trim() else "",
        refundCents = if (isIncomeType) {
            (Money.parse(refundText.ifBlank { "0" }) ?: 0L).coerceIn(0L, amountCents)
        } else 0L,
        // N40：手续费 / 优惠，与「实际金额」同一套口径（金额 − 退款 − 优惠 + 手续费）
        feeCents = if (isIncomeType) {
            (Money.parse(feeText.ifBlank { "0" }) ?: 0L).coerceAtLeast(0L)
        } else 0L,
        discountCents = if (isIncomeType) {
            (Money.parse(discountText.ifBlank { "0" }) ?: 0L).coerceIn(0L, amountCents)
        } else 0L,
        // 互转子类型（N26）：只有互转才有；其它类型恒为「互转」，保证列非空且语义固定
        transferKind = if (type == TxnType.TRANSFER) transferKind else TransferKind.COMMON,
        // v2.43.0：到账金额只在两边不等时落库，相等 / 没填都存 0（与老账单同语义）
        toAmountCents = if (type == TxnType.TRANSFER) transferToCents else 0L,
        // v2.71.0：待报销标记（只有支出能打；互转 / 借贷 / 收入一律 false）
        reimburseMarked = type == TxnType.EXPENSE && reimburseMarked
    )

    /** 新建一条应收 / 应付备忘（编辑已有备忘走另一条更新分支） */
    val asArAp = arApMode != null && editing == null && editingArAp == null

    /**
     * F47 / F51 / F53：组装一条应收 / 应付备忘。
     * 方向与收支方向一致（应收款 ↔ 收入、应付款 ↔ 支出）；编辑时保留 id、已收金额与状态。
     * 只有金额是必填，账户可以先不选（收款 / 付款时在结算界面里再选收款账户）。
     */
    fun buildArAp(amountCents: Long): ArAp {
        val src = editingArAp
        return ArAp(
            id = src?.id ?: 0L,
            ledgerId = src?.ledgerId ?: 0L,
            direction = arApMode
                ?: if (type == TxnType.INCOME) ArApDirection.RECEIVABLE else ArApDirection.PAYABLE,
            status = src?.status ?: ArApStatus.PENDING,
            amountCents = amountCents,
            categoryId = if (childId != 0L) childId else parentId,
            accountId = accountId,
            // v2.29.0：应收 / 应付的「对方」用面板上的输入值。
            // 之前这里写死 src?.counterparty ?: ""，而对方输入行只存在于借贷分支，
            // 于是新建的应收应付永远没有对方 —— ArApDetailScreen 的「对方」一栏永远是空的。
            counterparty = counterparty,
            note = note,
            dateMillis = DateFmt.toMillis(dateTime),
            settledAt = src?.settledAt ?: 0L,
            settledTxnId = src?.settledTxnId ?: 0L,
            settledCents = src?.settledCents ?: 0L,
            createdAt = src?.createdAt ?: System.currentTimeMillis()
        )
    }

    var submitting by remember { mutableStateOf(false) }
    fun submit(write: suspend () -> Boolean) {
        if (submitting) return
        submitting = true
        scope.launch {
            var close = false
            try {
                close = write()
                if (close) onDismiss()
            } finally {
                if (!close) submitting = false
            }
        }
    }

    /** 保存并关闭面板 */
    fun doSave() {
        if (submitting) return
        val amount = amountToSave()
        // v2.50.0：编辑模板 —— 写回 `bill_template`，不写账单、不动余额、不进回收站。
        //
        // 这里**故意跳过 EntryValidation**：它要求金额 > 0，而模板的金额 0 是合法状态
        // （=「套用时让我自己输」，如话费、水费这种每月不固定的）。拿记账的校验来卡模板，
        // 用户会发现「明明只想改个分类却存不了」。
        request.editingTemplate?.let { tpl ->
            amountReplacePending = false
            // v2.97.0：id = 0 = 随手记页「＋」进来的新建草稿，走插入而不是更新；
            // 名字留空时按「备注 → 商家 → 收/支模板」兜底，别逼用户先起名才能存。
            val finalName = templateName.trim()
                .ifBlank { tpl.name }
                .ifBlank {
                    note.trim().ifBlank {
                        merchant.trim().ifBlank { if (type == TxnType.INCOME) "收入模板" else "支出模板" }
                    }
                }
            submitting = true
            vm.saveTemplate(
                tpl.copy(
                    // 名字：用户改过就用新的，没改过（或改成空白）保留原来的
                    name = finalName,
                    type = if (type == TxnType.INCOME) TxnType.INCOME else TxnType.EXPENSE,
                    amountCents = amount.coerceAtLeast(0L),
                    categoryId = if (childId != 0L) childId else parentId,
                    accountId = accountId,
                    note = note,
                    merchant = merchant.trim(),
                    tagIdsCsv = tagIds.joinToString(","),
                    excludeFromStats = excludeStats,
                    excludeFromBudget = excludeBudget,
                    refundCents = (Money.parse(refundText.ifBlank { "0" }) ?: 0L).coerceAtLeast(0L),
                    feeCents = (Money.parse(feeText.ifBlank { "0" }) ?: 0L).coerceAtLeast(0L),
                    discountCents = (Money.parse(discountText.ifBlank { "0" }) ?: 0L).coerceAtLeast(0L)
                ),
                isNew = tpl.id <= 0L
            )
            onDismiss()
            return
        }
        // F53：编辑已有应收 / 应付——校验金额后原样改回去（已收金额 / 状态都保留）
        if (editingArAp != null) {
            if (amount <= 0L) {
                vm.toast("请先填写金额")
                return
            }
            amountReplacePending = false
            submit { vm.updateArAp(buildArAp(amount)) }
            return
        }
        // F47：应收 / 应付只校验金额；等写库成功再关面板，失败留在面板上并给出提示，
        // 不会再出现「点保存没反应／记录不见了」的情况
        if (asArAp) {
            if (amount <= 0L) {
                vm.toast("请先填写金额")
                return
            }
            amountReplacePending = false
            submit { vm.saveArAp(buildArAp(amount)) }
            return
        }
        validationError(amount)?.let {
            vm.toast(it)
            return
        }
        // F18：保存即结束这次编辑，清掉「整体替换」标记
        amountReplacePending = false
        // v2.29.0：等写库结果再关面板。原来 saveTxn 是 fire-and-forget，
        // 面板先关、写库后失败，用户只看到一闪而过的提示，以为「按了没反应」。
        submit { vm.saveTxnAwait(buildTxn(amount), editing == null, tagIds) }
    }

    /**
     * 再记：先把这一笔真正存进库（同一套校验与写库逻辑），成功后再清空面板继续录下一笔。
     * 保存成功后金额被清空，重复点「再记」不会被判成有效金额，所以不会重复保存同一笔。
     */
    fun doSaveAndNext() {
        if (submitting) return
        val amount = amountToSave()
        // v2.50.0：模板没有「再记一条」（模板不是流水），直接按保存处理
        if (request.editingTemplate != null) {
            doSave()
            return
        }
        // F53：编辑已有应收 / 应付时没有「再记」，直接按保存处理
        if (editingArAp != null) {
            doSave()
            return
        }
        // F47 / N47：应收 / 应付同样支持连续记（只校验金额）；写库成功后再清空面板继续下一笔。
        // 「应收 / 应付」模式保持不变，避免下一笔被误存成正式账单。
        if (asArAp) {
            if (amount <= 0L) {
                vm.toast("请先填写金额")
                return
            }
            val item = buildArAp(amount)
            submit {
                if (!vm.saveArAp(item)) return@submit false
                editing = null
                amountText = ""
                amountReplacePending = false
                note = ""
                textField = null
                refundText = ""
                feeText = ""
                discountText = ""
                excludeStats = false
                excludeBudget = false
                tagIds = emptyList()
                amountExpr = ""
                dateTime = LocalDateTime.now()
                exitTextInput()
                // v2.29.0：再记后把面板滚回顶部 —— 用户刚才可能为了选分类滚到了底部，
                // 下一笔的金额 / 分类区在顶上却还停在原来的位置，看不到自己刚清空的金额
                scope.launch { if (motion.enabled) scrollState.animateScrollTo(0) else scrollState.scrollTo(0) }
                false
            }
            return
        }
        validationError(amount)?.let {
            vm.toast(it)
            return
        }
        submit {
            if (vm.saveTxnAndContinue(buildTxn(amount), editing == null, tagIds)) {
                // 只重置「这一笔的内容」；类型、分类、账户、时间上下文都留着，连续记账不用重选
                editing = null
                amountText = ""
                // F18：再记后是全新一笔，清掉「整体替换」标记
                amountReplacePending = false
                note = ""
                textField = null
                refundText = ""
                feeText = ""
                discountText = ""
                excludeStats = false
                excludeBudget = false
                // N38：标签属于「这一笔的内容」，再记时不带到下一笔
                tagIds = emptyList()
                // v2.37.0：商家同理 —— 下一笔多半是另一家店，留着容易记错
                merchant = ""
                // v2.71.0：待报销也一样 —— 上一笔要报不代表下一笔也要报
                reimburseMarked = false
                amountExpr = ""
                // 下一笔默认回到今天（时间用当前时刻），避免连续记账时日期停留在上一次
                dateTime = LocalDateTime.now()
                exitTextInput()
                // v2.29.0：同 arAp 分支，再记后滚回顶部
                scope.launch { if (motion.enabled) scrollState.animateScrollTo(0) else scrollState.scrollTo(0) }
            }
            false
        }
    }

    ModalBottomSheet(
        // v2.5.1：面板必须不透明——之前用半透明玻璃底，背后账单列表的文字全透上来，非常乱。
        // 玻璃质感只保留在底栏（真模糊）与浮层边缘高光上。
        containerColor = CardWhite,
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .size(width = 38.dp, height = 4.dp)
                    .clip(ContShapes.of(Radius.xs))
                    .background(Track)
            )
        }
    ) {
        // N37：记账键盘按键、切换分类 / 账户的轻振反馈统一从这里往下发；
        // 设置里关掉后 tap 就是空实现，等于全关
        //
        // ⚠️ v2.35.0 关键修复：面板内的弹窗必须**关掉玻璃浮层通道**（provide null）。
        //
        // 面板是 ModalBottomSheet = 独立 Window。AppDialog 如果走玻璃浮层路径，
        // 画的是主 Window 里那层 GlassOverlayHost —— 它比面板 Window 低一层，
        // 于是「弹了但看不见」，用户感觉点了没反应。日期 / 时间没这个毛病，
        // 因为它们本来就是系统 Dialog（独立 Window，天然在面板之上）。
        //
        // provide null 之后，面板里所有 AppDialog（口径 / 标签 / 备注设置…）都退回
        // 系统 Dialog 分支：独立 Window、层级正确、带输入法也算得准。
        // 代价是这些弹窗没有真折射玻璃（窗口隔离，采不到宿主画面），这是物理限制不是取舍。
        //
        // ⚠️ v2.37.0：主机制换成了**自动判定**（`AppDialog` 里比较 `rootView`，
        // 见 `inMainWindow()`）—— 只要弹窗自己发现不在主窗口，就自动落回系统 Dialog，
        // 不需要每个 sheet、每个弹窗手写开关。这里保留 provide null 只是双保险：
        // 万一某个 Compose 版本拿不到正确的 rootView，这一层还能顶住。
        CompositionLocalProvider(
            LocalKeyHaptic provides tap,
            LocalKeySound provides ding,
            LocalGlassOverlay provides null
        ) {
        // 这块面板自己不再处理输入法 inset（F13）：文本输入全部走独立窗口（M5），
        // 记账键盘不会因为系统键盘出现而被顶起或重建，也就没有随之而来的卡顿
        //
        // v2.35.0：高度回到写死的 fillMaxHeight(0.93f)。
        // v2.34.0 试过「按内容自适应」（heightIn(max) + weight(1f, fill = false)），
        // 真机上换来两个坏处：① 面板弹出明显变慢 —— 自适应要先量一遍内容再定高，
        // ModalBottomSheet 的入场动画得等这一趟；② 内容不满时高度在动画中途还会跳一次。
        // 「备注和键盘之间有空隙」这个观感问题先放着，用固定高度换回干脆的弹出。
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.93f)
        ) {
            // 1) 类型 Tab 固定在面板顶部
            //
            // v2.71.0：文字 + 3dp 下划线 → 底栏同款的玻璃分段条。
            // 原来选中只靠「字变粗变蓝 + 底下一条短线」，切换是**瞬间跳变**；
            // 现在是一颗珠子滑过去，和底栏切 Tab 是同一个手感。
            // 面板本身是白底，必须传 slot（FieldBg），否则玻璃的白膜和背景差不到几个色阶，
            // 整条会读成「什么都没有」。
            run {
                val tabIdx = visibleTabs.indexOf(type).coerceAtLeast(0)
                GlassSegBar(
                    items = visibleTabs.map { typeLabel(it) },
                    selected = tabIdx,
                    onSelect = { i ->
                        val t = visibleTabs.getOrNull(i) ?: return@GlassSegBar
                        // F18：切换收支类型即放弃「整体替换旧金额」的语义
                        amountReplacePending = false
                        tap()
                        type = t
                    },
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    height = 38.dp,
                    fontSize = TypeScale.body,
                    slot = FieldBg
                )
            }
            HorizontalDivider(color = Line)

            // 2) 顶部横条（v2.42.0）：账本切换 + 记账模板。
            //    固定在类型 Tab 下面而不是放进滚动区——模板的意义是「少点几下」，
            //    滚到下面才看见就白做了；账本切换同理，它要是藏在滚动区，
            //    用户会发现「记账记到别的账本去了」时才想起去找它。
            val myTemplates = remember(templates, type) {
                visibleTemplates(templates.filter { it.type == type })
            }
            // v2.50.0：编辑模板时不显示模板横条 —— 否则点一下别的模板就把正在编辑的字段整条盖掉，
            // 而这一下用户还完全看不出「我刚才改的东西没了」。换成一行说明，顺带回答
            // 用户最可能的疑问：改这个会不会动到已经记过的账。
            val editingTpl = request.editingTemplate
            val canUseTemplate = editingTpl == null &&
                (type == TxnType.EXPENSE || type == TxnType.INCOME)
            if (editingTpl != null) {
                // 这一行既是「你在编辑模板」的状态提示，也是改名的入口：点一下弹输入框。
                // 放在这里而不是塞进键盘区 —— 名字和金额是两件事，混进同一个输入态只会两边都复杂。
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            exitTextInput()
                            showRenameTemplate = true
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconBadge(
                        Icons.Rounded.Bookmark,
                        Primary,
                        size = 22.dp,
                        iconSize = 13.dp,
                        radius = 8.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        templateName.ifBlank { editingTpl.name }.ifBlank { "新随手记" },
                        fontSize = TypeScale.sub,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(5.dp))
                    Icon(
                        Icons.Rounded.Edit,
                        contentDescription = "重命名模板",
                        tint = Sub,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        // v2.97.0：新建（id = 0）与改已有模板说不同的话 —— 新建那条还没落库，
                        // 「不影响已记的账」对它没有意义，容易被读成「现在记了一笔」
                        if (editingTpl.id <= 0L) "新建随手记，不会记账" else "只改随手记，不影响已记的账",
                        fontSize = TypeScale.caption,
                        color = Sub
                    )
                }
                HorizontalDivider(color = Line)
            } else if (ledgers.size > 1 || canUseTemplate) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 只有一个账本时不显示：单账本的用户看到「账本 · 日常账」只会疑惑
                    if (ledgers.size > 1) {
                        val cur = ledgers.firstOrNull { it.id == ledgerId }?.name ?: "账本"
                        TemplateChip(name = cur, pinned = false, ledger = true) {
                            exitTextInput()
                            showLedgerPicker = true
                        }
                    }
                    if (canUseTemplate) {
                        myTemplates.forEach { t ->
                            // v2.98.0：模板胶囊带分类色徽标，和首页随手记小卡 / 管理页是同一套长相
                            TemplateChip(
                                name = t.name,
                                pinned = t.pinned,
                                leading = {
                                    QuickBadge(
                                        t,
                                        categories.firstOrNull { it.id == t.categoryId },
                                        size = 18.dp,
                                        iconSize = 11.dp,
                                        radius = 6.dp
                                    )
                                }
                            ) { applyTemplate(t) }
                        }
                        // 新建入口放在横条末尾：先看到「我有哪几个模板」，再决定要不要再加一个
                        TemplateChip(name = "存为随手记", pinned = false, add = true) {
                            exitTextInput()
                            showSaveTemplate = true
                        }
                    }
                }
                HorizontalDivider(color = Line)
            }

            // 3) 内容区：先按内容取高，超过上限才滚动（fill = false 见上面高度的注释）
            //
            // v2.82.0：`consumeSheetDrag()` 必须在 `verticalScroll` **前面**（= 外层）。
            // 不挂它的话，内层滚不动的那些位移会漏给 ModalBottomSheet，整块面板跟着手指
            // 往下走再弹回来 —— 用户反馈的「往上滑页面抽搐」就是它（见 SheetScroll.kt）。
            Column(
                Modifier
                    .weight(1f)
                    .consumeSheetDrag()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 16.dp)
            ) {
                // P0-1：记账建议——按「备注关键词 / 时段 / 金额档」从本账本历史里挑分类 + 账户，
                // 只提示不自动改（用户点一下才采用），手动动过分类后本笔不再提示
                // P0-1（v2.5.1 收紧）：建议做成一颗小胶囊——只占一行、宽度随内容，
                // 点整颗就采用（不再有「采用」按钮占地方）。它只是建议，不改用户已选的值。
                suggestion?.let { s ->
                    val catName = categories.firstOrNull { it.id == s.categoryId }?.name ?: return@let
                    val accName = accounts.firstOrNull { it.id == s.accountId }?.name.orEmpty()
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Row(
                            Modifier
                                .clip(ContShapes.pill())
                                .background(PrimaryBg)
                                .clickable {
                                    val cat = categories.firstOrNull { it.id == s.categoryId }
                                    if (cat != null) {
                                        if (cat.parentId == 0L) {
                                            parentId = cat.id
                                            childId = noChildOf(cat.id)
                                        } else {
                                            parentId = cat.parentId
                                            childId = cat.id
                                        }
                                    }
                                    if (accounts.any { it.id == s.accountId }) accountId = s.accountId
                                    suggestionUsed = true
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                null,
                                tint = Primary,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                catName + if (accName.isNotEmpty()) " · $accName" else "",
                                fontSize = TypeScale.caption,
                                fontWeight = FontWeight.SemiBold,
                                color = Primary,
                                maxLines = 1
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                s.reason,
                                fontSize = TypeScale.caption,
                                color = Sub,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // 分类 + 金额同一行：左侧分类（点它展开 / 收起分类胶囊），右侧大号金额
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(ContShapes.of(Radius.md))
                            .clickable(enabled = isIncomeType) { catsExpanded = !catsExpanded }
                            .padding(vertical = 3.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconBadge(catIcon, catColor, size = 32.dp, iconSize = 16.dp, radius = 11.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            catLabel,
                            fontSize = TypeScale.body,
                            fontWeight = FontWeight.SemiBold,
                            color = Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 130.dp)
                        )
                        if (isIncomeType) {
                            // v2.30.0：一枚箭头转 180°，不再在 Up/Down 两枚图标之间瞬切
                            Icon(
                                Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = Chevron,
                                modifier = Modifier.size(18.dp).rotate(catsArrow)
                            )
                        }
                    }
                    // 点金额区 = 切回金额输入：先收起系统输入法，记账键盘继续接管
                    // v2.34.0：这里必须是 weight(1f) 撑满剩余宽度 —— 上一版写成
                    // weight(1f, fill = false)，Column 只取内容宽，金额就贴到分类名右边去了
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(ContShapes.of(Radius.md))
                            .clickable { exitTextInput() }
                            .padding(vertical = 2.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text("¥", fontSize = TypeScale.title, color = amountColor, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.width(2.dp))
                            // v2.29.0：金额长了按长度降字号。hero(27sp) 下 7 位以上整数
                            // 会把这一行撑破（分类名被挤成省略号 / 金额自己溢出到屏幕外）。
                            // 分三档够用：≤9 字 27sp、≤12 字 22sp、再长 16sp + 省略号兜底。
                            // v2.33.0：算式态直接显示算式（12.5+3×2），比只显示一个数字有用得多
                            val amountShown = when {
                                amountExpr.isNotBlank() -> prettyExpr(amountExpr)
                                amountText.isBlank() -> "0.00"
                                else -> amountText
                            }
                            Text(
                                amountShown,
                                fontSize = when {
                                    amountShown.length <= 9 -> TypeScale.display
                                    amountShown.length <= 13 -> TypeScale.title
                                    else -> TypeScale.body
                                },
                                fontWeight = FontWeight.Bold,
                                color = amountColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        // 算式态下把「按到现在等于多少」摊在算术式下面 ——
                        // 只显示算式的话，按了保存也不知道存进去的是多少
                        if (amountExpr.isNotBlank()) {
                            Text(
                                "= ¥" + Money.text(cents),
                                fontSize = TypeScale.caption,
                                color = Sub,
                                maxLines = 1
                            )
                        }
                    }
                }
                HorizontalDivider(color = Line)

                when (type) {
                    TxnType.EXPENSE, TxnType.INCOME -> {
                        // v2.30.0：展开 / 收起不再硬跳（原来整个分类网格是一瞬间出现的）。
                        // animateContentSize 会跟着内容高度做弹簧插值，箭头那边同步转 180°。
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .animateContentSize(motion.expand())
                        ) {
                            if (catsExpanded) {
                                Spacer(Modifier.height(10.dp))
                                if (catPickStyle == 1) {
                                    // v2.15.25：圆形网格（默认）。图标 22dp，是胶囊里 13dp 的近 3 倍
                                    CategoryGrid(level1, parentId, onAdd = { showAddCat = true }) { id ->
                                        amountReplacePending = false
                                        // 换一级分类时，二级默认落到「无」（不细分）
                                        if (parentId != id) childId = noChildOf(id)
                                        parentId = id
                                        catTouched = true   // P0-1：用户自己选了分类，本笔不再提示建议
                                    }
                                    if (level2.isNotEmpty()) {
                                        Spacer(Modifier.height(10.dp))
                                        SubCategoryPanel(
                                            title = level1.firstOrNull { it.id == parentId }?.name ?: "二级分类",
                                            list = level2,
                                            selectedId = childId,
                                            onAdd = { showAddCat = true }
                                        ) { picked ->
                                            amountReplacePending = false
                                            childId = picked
                                            catTouched = true
                                        }
                                    }
                                } else {
                                    // 旧版胶囊：一级带小图标、二级只有名称，选中 = 品牌色实心
                                    CategoryChips(level1, parentId, showIcon = true, onAdd = { showAddCat = true }) { id ->
                                        // F18：切换分类也放弃「整体替换旧金额」的语义
                                        amountReplacePending = false
                                        parentId = id
                                        childId = noChildOf(id)
                                        catTouched = true   // P0-1：用户自己选了分类，本笔不再提示建议
                                    }
                                    if (level2.isNotEmpty()) {
                                        Spacer(Modifier.height(7.dp))
                                        CategoryChips(level2, childId, showIcon = false, onAdd = { showAddCat = true }) {
                                            amountReplacePending = false
                                            childId = it
                                            catTouched = true   // P0-1：同上
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        CompactGroup {
                            AccountPickRow(
                                label = if (type == TxnType.INCOME) "收款账户" else "付款账户",
                                accounts = accounts,
                                typeList = accountTypes,
                                selectedId = accountId,
                                balanceOf = balanceOf
                            ) { accountId = it.id }
                        }

                        // v2.9.1：支出超过该账户余额时提前提示（不阻止保存，允许透支后补）
                        val pickedAccount = accounts.firstOrNull { it.id == accountId }
                        val overHint = EntryChecks.balanceHint(
                            isExpense = type == TxnType.EXPENSE,
                            isCredit = pickedAccount?.isCreditCard == true,
                            balanceCents = balanceOf[accountId] ?: 0L,
                            amountCents = actualCents
                        )
                        if (overHint != null) {
                            Text(
                                overHint,
                                fontSize = TypeScale.caption,
                                color = WarnFg,
                                lineHeight = 16.sp,
                                modifier = Modifier.padding(start = 4.dp, top = 5.dp)
                            )
                        }

                        // v2.29.0：应收 / 应付的对方（谁欠我 / 我欠谁）是最核心的信息，
                        // 之前只有借贷分支有这一行，导致新建的应收应付填不了对方。
                        // 跟随 arApMode 动态出现：没选「应收 / 应付」胶囊时保持面板简洁。
                        if (arApMode != null) {
                            NoteRow(counterparty, "对方（选填），如：张三") {
                                openTextField(TextFieldKind.COUNTERPARTY)
                            }
                        }

                        NoteRow(note, "备注...") { openTextField(TextFieldKind.NOTE) }


                        if (refundCents > 0L || feeCents > 0L || discountCents > 0L) {
                            Text(
                                buildString {
                                    append("实际 ¥")
                                    append(Money.text(actualCents))
                                    append(" = 原价 ¥")
                                    append(Money.text(cents))
                                    if (refundCents > 0L) {
                                        append(" − 报销/退款 ¥")
                                        append(Money.text(refundCents))
                                    }
                                    if (discountCents > 0L) {
                                        append(" − 优惠 ¥")
                                        append(Money.text(discountCents))
                                    }
                                    if (feeCents > 0L) {
                                        append(" + 手续费 ¥")
                                        append(Money.text(feeCents))
                                    }
                                    append("；账户余额与收支统计都按实计算")
                                },
                                fontSize = TypeScale.caption,
                                color = Sub,
                                lineHeight = 15.sp,
                                modifier = Modifier.padding(start = 4.dp, top = 6.dp)
                            )
                        }
                    }

                    TxnType.TRANSFER -> {
                        Spacer(Modifier.height(10.dp))
                        // 互转类型胶囊（N26）：互转 / 还款 / 理财买入 / 理财赎回 + 自定义，
                        // 末位「管理」进入增删改（改名、删除都会带着历史账单一起迁移）
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            transferKinds.forEach { k ->
                                val on = k.name == transferKind
                                Surface(
                                    modifier = Modifier
                                        .clip(ContShapes.of(Radius.lg))
                                        .clickable { transferKind = k.name },
                                    shape = ContShapes.of(Radius.lg),
                                    color = if (on) Primary else FieldBg
                                ) {
                                    Text(
                                        k.name,
                                        fontSize = TypeScale.sub,
                                        color = if (on) MaterialTheme.colorScheme.onPrimary else Sub2,
                                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                            }
                            AttrChip("管理类型") { showKindManager = true }
                        }
                        Spacer(Modifier.height(10.dp))
                        // 互转不影响总资产：只换账户，不计收支；中间的按钮一键对调转出 / 转入
                        CompactGroup {
                            AccountPickRow("转出账户", accounts, accountTypes, accountId, balanceOf) {
                                accountId = it.id
                            }
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    Modifier
                                        .clip(CircleShape)
                                        .clickable {
                                            // 上下箭头：一键调换转出 / 转入（金额与其它字段都不动）
                                            val from = accountId
                                            accountId = toAccountId
                                            toAccountId = from
                                            // v2.43.0：到账金额是「转出 → 转入」方向上的语义，
                                            // 换了方向还留着旧数字会变成「反向也扣手续费」的假账，直接清掉
                                            toAmountText = ""
                                        }
                                        .padding(horizontal = 14.dp, vertical = 4.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Rounded.SwapVert,
                                            contentDescription = "调换转出转入",
                                            tint = Primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("调换", fontSize = TypeScale.caption, color = Primary, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                            // v2.9.1：转入账户里把「转出账户」置灰，从源头避免选成同一个账户
                            AccountPickRow(
                                label = "转入账户",
                                accounts = accounts,
                                typeList = accountTypes,
                                selectedId = toAccountId,
                                balanceOf = balanceOf,
                                disabledId = accountId
                            ) {
                                toAccountId = it.id
                            }
                        }
                        // v2.43.0：跨行转账两边不等额（转出 1000、到账 998）。
                        // 默认不填 = 到账同转出，老用户完全感觉不到多了一行。
                        NoteRow(
                            if (transferToCents > 0L) "到账 " + Money.withSymbol(transferToCents) else "",
                            "到账金额（选填，默认同转出）"
                        ) { openTextField(TextFieldKind.TRANSFER_IN) }
                        if (transferGapCents > 0L) {
                            Text(
                                "转出 ¥" + Money.text(cents) + " → 到账 ¥" +
                                    Money.text(transferToCents) + "，差额 ¥" +
                                    Money.text(transferGapCents) +
                                    "（手续费 / 汇损）只影响转入账户余额，不计入收支",
                                fontSize = TypeScale.caption,
                                color = Sub,
                                lineHeight = 15.sp,
                                modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                            )
                        }
                        NoteRow(note, "备注...") { openTextField(TextFieldKind.NOTE) }
                    }

                    TxnType.LEND_BORROW -> {
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth()) {
                            listOf(Direction.LEND to "借出", Direction.BORROW to "借入").forEach { (d, label) ->
                                val on = direction == d
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = if (d == Direction.LEND) 10.dp else 0.dp)
                                        .clickable { direction = d },
                                    shape = ContShapes.of(Radius.md),
                                    color = if (on) (if (d == Direction.LEND) Expense else Income) else FieldBg
                                ) {
                                    Text(
                                        label,
                                        modifier = Modifier.padding(vertical = 10.dp),
                                        textAlign = TextAlign.Center,
                                        fontSize = TypeScale.body,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (on) MaterialTheme.colorScheme.onPrimary else Sub2
                                    )
                                }
                            }
                        }
                        Text(
                            if (direction == Direction.LEND)
                                "借出：资金账户 -金额，借贷账户 +金额（记应收 · 别人欠我）；不计入收支"
                            else
                                "借入：资金账户 +金额，借贷账户 -金额（记负债 · 我欠别人）；不计入收支",
                            fontSize = TypeScale.caption,
                            color = Sub2,
                            lineHeight = 16.sp,
                            modifier = Modifier.padding(start = 4.dp, top = 8.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        CompactGroup {
                            AccountPickRow(
                                if (direction == Direction.LEND) "资金账户（扣款）" else "资金账户（到账）",
                                accounts.filter { it.type != AccountType.LEND },
                                accountTypes,
                                accountId,
                                balanceOf
                            ) { accountId = it.id }
                            AccountPickRow(
                                "借贷账户",
                                accounts.filter { it.type == AccountType.LEND },
                                accountTypes,
                                loanAccountId,
                                balanceOf
                            ) { loanAccountId = it.id }
                        }
                        NoteRow(counterparty, "对方（选填），如：张三") {
                            openTextField(TextFieldKind.COUNTERPARTY)
                        }
                        NoteRow(note, "备注...") { openTextField(TextFieldKind.NOTE) }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            // 3) 钉底区：属性胶囊 + 记账键盘。
            //    v2.33.0：胶囊从滚动区搬到这里 —— 输金额时日期 / 退款 / 标签永远可见可点，
            //    不用为了点一颗胶囊把分类网格滚上去。滚动区只留分类 + 账户 + 备注。
            //    显隐仍只由「文本输入中」这一个状态源驱动（F13）：文本输入窗口开着时整块不渲染。
            //    v2.34.0：**按使用频率从左往右排**。上一版把退款 / 手续费 / 优惠排在口径和标签
            //    前面，一屏只放得下四颗，标签和口径就被推到屏幕外 —— 用户以为它们坏了点不动。
            //    现在低频的三颗一律垫底，日常几颗（日期 / 时间 / 口径 / 标签 / 应收应付）一进来就在视野内。
            if (!textInputActive) {
                // 白底（同内容区）+ 键盘的浅灰底，两层之间自然有分界线，不用再画分隔线
                Surface(color = CardWhite) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AttrChip(dateChipText) { exitTextInput(); showDatePicker = true }
                        AttrChip(timeChipText) { exitTextInput(); showTimePicker = true }
                        if (isIncomeType) {
                            AttrChip(caliberLabel, highlighted = excludeStats || excludeBudget) {
                                exitTextInput(); showCaliber = true
                            }
                        }
                        // 标签（N38）：收支 / 互转 / 借贷都支持；v2.33.0 起直接显示标签名
                        if (advTags) AttrChip(tagChipText, highlighted = tagIds.isNotEmpty()) {
                            exitTextInput(); showTagPicker = true
                        }
                        // 商家（v2.37.0）：紧挨着标签 —— 都是「给这笔账打标记」的东西，
                        // 也是下一版「按商家排行」的数据来源。只有收入 / 支出才有店
                        if (isIncomeType) AttrChip(
                            merchantChipText,
                            highlighted = merchant.isNotBlank()
                        ) { openTextField(TextFieldKind.MERCHANT) }
                        // 待报销（v2.71.0）：紧跟在商家后面 —— 都是「给这笔账打个记号」，
                        // 记完账顺手按一下，月底在报销中心就排在最前面。
                        // 只有支出能打：报销中心只收支出，收入 / 互转 / 借贷打了也没有去处。
                        if (type == TxnType.EXPENSE) AttrChip(
                            text = if (reimburseMarked) "待报销" else "无报销",
                            highlighted = reimburseMarked
                        ) { reimburseMarked = !reimburseMarked }
                        if (isIncomeType) {
                            // F51：应收 / 应付三档循环——不选中 / 应收款 / 应付款。
                            // 选应收款 → 收支自动切收入；选应付款 → 自动切支出
                            AttrChip(
                                text = when (arApMode) {
                                    ArApDirection.RECEIVABLE -> "应收款"
                                    ArApDirection.PAYABLE -> "应付款"
                                    null -> "应收应付"
                                },
                                highlighted = arApMode != null
                            ) {
                                exitTextInput()
                                val next = when (arApMode) {
                                    null -> ArApDirection.RECEIVABLE
                                    ArApDirection.RECEIVABLE -> ArApDirection.PAYABLE
                                    ArApDirection.PAYABLE -> null
                                }
                                arApMode = next
                                if (next != null) {
                                    type = if (next == ArApDirection.RECEIVABLE) TxnType.INCOME
                                    else TxnType.EXPENSE
                                }
                            }
                            // 以下三颗是低频（报销 / 手续费 / 优惠），排在最后：
                            // 日常记账不碰它们，需要时往右滑一下
                            // v2.29.0：文案统一成「+名称 / 名称 ¥X」
                            AttrChip(
                                text = if (refundCents > 0L) "退款 ¥" + Money.text(refundCents) else "+退款",
                                highlighted = refundCents > 0L
                            ) { openTextField(TextFieldKind.REFUND) }
                            AttrChip(
                                text = if (feeCents > 0L) "手续费 ¥" + Money.text(feeCents) else "+手续费",
                                highlighted = feeCents > 0L
                            ) { openTextField(TextFieldKind.FEE) }
                            AttrChip(
                                text = if (discountCents > 0L) "优惠 ¥" + Money.text(discountCents) else "+优惠",
                                highlighted = discountCents > 0L
                            ) { openTextField(TextFieldKind.DISCOUNT) }
                        }
                    }
                }
                Keypad(
                    // v2.33.0：三份状态（金额 / 算式 / 待替换标记）由 keypadPress 一次算清，
                    // 这里只负责写回 —— 键盘逻辑全在纯函数里，有单测
                    onKey = { k ->
                        if (submitting) return@Keypad
                        val r = keypadPress(amountText, amountExpr, k, amountReplacePending)
                        amountText = r.amount
                        amountExpr = r.expr
                        amountReplacePending = r.replacePending
                    },
                    onSave = { doSave() },
                    onSaveAndNext = { doSaveAndNext() },
                    onBeforeKey = { exitTextInput() },
                    // 编辑模板时按键文案跟着变：这一下存的是模板，不是一笔账
                    saveLabel = when {
                        submitting -> "…"
                        request.editingTemplate != null -> "存模板"
                        else -> "保存"
                    },
                    nextLabel = if (request.editingTemplate != null) null else "再记"
                )
            }
        }
        // ⚠️ v2.36.0：这一层花括号（原本在这里）**必须留到 content 最末尾**。
        // v2.35.0 就是提前关在了这里，上面 provide 的 `LocalGlassOverlay provides null`
        // 只盖住了面板主体，下面那堆弹窗（口径 / 标签 / 备注设置）全落在 provider 外面，
        // 照旧走真折射浮层 → 画在主 Window 上、被面板窗口压住 → 用户看到「点了没反应」。
        // 现在 provider 一直包到 content 结束，面板内所有 AppDialog 一律退回系统 Dialog。

        // 文本输入统一走公共组件（M5）：备注 / 借贷对方 / 报销退款 都是同一个独立窗口，
        // 覆盖在记一笔面板之上，自带系统输入法并按键盘高度垫高输入区；
        // 组件在打开期间会把 textInputActive 置 true —— 记账键盘的显隐只由它驱动（F13）。
        when (textField) {
            TextFieldKind.NOTE -> TextInputSheet(
                title = "备注",
                initial = note,
                placeholder = "",
                singleLine = false,
                candidateProvider = { q -> noteCandidatesOf(q) },
                onOpenSettings = { showNoteSettings = true },
                hostImeHeight = hostImeHeight,
                onActiveChange = { textInputActive = it },
                onCancel = { textField = null },
                onConfirm = { note = it; textField = null }
            )

            TextFieldKind.COUNTERPARTY -> TextInputSheet(
                title = "对方名称",
                initial = counterparty,
                placeholder = "如：张三（选填）",
                singleLine = true,
                hostImeHeight = hostImeHeight,
                onActiveChange = { textInputActive = it },
                onCancel = { textField = null },
                onConfirm = { counterparty = it; textField = null }
            )

            // 商家（v2.37.0）：候选来自本账本用过的店名（最近为主），空输入也给，
            // 常去的那几家点一下就填好 —— 这是商家比备注更需要「候选」的地方
            TextFieldKind.MERCHANT -> TextInputSheet(
                title = "商家",
                initial = merchant,
                placeholder = "店名，如：全家便利店（选填）",
                singleLine = true,
                candidateProvider = { q -> merchantCandidatesOf(q) },
                hostImeHeight = hostImeHeight,
                onActiveChange = { textInputActive = it },
                onCancel = { textField = null },
                onConfirm = { merchant = it; textField = null }
            )

            TextFieldKind.REFUND -> TextInputSheet(
                title = "报销 / 退款",
                initial = refundText,
                placeholder = "金额（留空表示没有退款）",
                singleLine = true,
                numberOnly = true,
                hostImeHeight = hostImeHeight,
                onActiveChange = { textInputActive = it },
                onCancel = { textField = null },
                onConfirm = { refundText = it; textField = null }
            )

            // N40：手续费 / 优惠。复用公共输入窗口的「候选」区域做常用金额快捷选择，
            // 点候选即填入该金额，也可以直接手输任意数值。
            TextFieldKind.FEE -> TextInputSheet(
                title = "手续费",
                initial = feeText,
                placeholder = "金额（如转账手续费，计入实际支出）",
                singleLine = true,
                numberOnly = true,
                candidateProvider = { QUICK_FEE },
                hostImeHeight = hostImeHeight,
                onActiveChange = { textInputActive = it },
                onCancel = { textField = null },
                onConfirm = { feeText = it; textField = null }
            )

            // v2.43.0 · §3.3：优惠双模式 —— 「输优惠额」或「输原价」，切换时自动换算。
            // 枚举里存的是 discountCents（口径不变），所以对账、统计、导出都不用改。
            TextFieldKind.DISCOUNT -> TextInputSheet(
                title = "优惠",
                initial = if (discountByPrice) {
                    Money.text((cents - discountCents).coerceAtLeast(0L))
                } else discountText,
                placeholder = if (discountByPrice) {
                    "原价（优惠额 = 金额 − 原价，从实际支出里减去）"
                } else {
                    "金额（如满减 / 折扣，从实际支出里减去）"
                },
                singleLine = true,
                numberOnly = true,
                // 常用金额候选是「优惠额」，按原价输入时给出来反而会填错，所以只在优惠额模式下给
                candidateProvider = if (discountByPrice) null else ({ QUICK_DISCOUNT }),
                hostImeHeight = hostImeHeight,
                onActiveChange = { textInputActive = it },
                header = { draft, setDraft ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        listOf(false to "按优惠额", true to "按原价").forEach { (isPrice, label) ->
                            val on = isPrice == discountByPrice
                            Surface(
                                modifier = Modifier
                                    .clip(ContShapes.of(Radius.pill))
                                    .clickable {
                                        if (isPrice != discountByPrice) {
                                            // 两个口径互为补数（原价 + 优惠 = 金额），所以换算是同一个式子；
                                            // 用户不用自己拿计算器减一遍
                                            val cur = (Money.parse(draft.ifBlank { "0" }) ?: 0L)
                                                .coerceIn(0L, cents)
                                            discountByPrice = isPrice
                                            setDraft(Money.text((cents - cur).coerceAtLeast(0L)))
                                        }
                                    },
                                shape = ContShapes.of(Radius.pill),
                                color = if (on) Primary else FieldBg
                            ) {
                                Text(
                                    label,
                                    fontSize = TypeScale.sub,
                                    color = if (on) MaterialTheme.colorScheme.onPrimary else Sub2,
                                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                },
                onCancel = { textField = null },
                onConfirm = { input ->
                    if (discountByPrice) {
                        // 输的是原价：优惠额 = 金额 − 原价，夹在 0~金额之间（原价填超了按 0 优惠算）
                        val price = (Money.parse(input.ifBlank { "0" }) ?: 0L).coerceIn(0L, cents)
                        val d = (cents - price).coerceAtLeast(0L)
                        discountText = if (d > 0L) Money.text(d) else ""
                    } else {
                        discountText = input
                    }
                    textField = null
                }
            )

            // v2.43.0：互转实际到账金额。留空 = 与转出相同（默认行为），填了才落库
            TextFieldKind.TRANSFER_IN -> TextInputSheet(
                title = "到账金额",
                initial = toAmountText,
                placeholder = "实际到账金额（留空表示与转出相同）",
                singleLine = true,
                numberOnly = true,
                hostImeHeight = hostImeHeight,
                onActiveChange = { textInputActive = it },
                onCancel = { textField = null },
                onConfirm = { input ->
                    val v = Money.parse(input.ifBlank { "0" }) ?: 0L
                    // 到账 ≥ 转出 = 没有差额，按「没填」处理，避免存一个无意义的等额字段
                    toAmountText = if (v in 1L until cents) Money.text(v) else ""
                    textField = null
                }
            )

            null -> Unit
        }

        // 互转类型管理（N26）：新建 / 改名 / 删除，删除时历史账单必须先选迁移目标
        if (showKindManager) {
            TransferKindManagerSheet(vm = vm, onDismiss = { showKindManager = false })
        }

        // 标签选择 / 快捷新建（N38）：可多选，也可直接新建后自动选中
        if (showTagPicker) {
            TagPickerDialog(
                vm = vm,
                selectedIds = tagIds,
                onConfirm = {
                    tagIds = it
                    showTagPicker = false
                },
                onDismiss = { showTagPicker = false },
                inSheet = true
            )
        }

        // 备注窗口右上角齿轮（M4 预留入口）：备注相关设置，目前只有「备注记忆」开关
        if (showNoteSettings) {
            AppDialog(
                onDismissRequest = { showNoteSettings = false },
                // v2.11.5：回实心（路线 A）
                inSheet = true,
                containerColor = CardWhite,
                title = { Text("备注设置", fontSize = TypeScale.title, fontWeight = FontWeight.Bold) },
                text = {
                    SwitchRow(
                        title = "备注记忆",
                        subtitle = "记住这个账本里记过的备注，输入时自动联想（去重、最多 5 条）",
                        checked = noteMemoryOn,
                        onCheckedChange = { vm.setNoteMemoryEnabled(!noteMemoryOn) },
                        verticalPadding = 12.dp
                    )
                },
                confirmButton = {
                    TextButton(onClick = { showNoteSettings = false }) {
                        Text("完成", color = Primary, fontWeight = FontWeight.SemiBold)
                    }
                }
            )
        }

        // 日期 / 时间分开选（胶囊各管一段），先选日期再选时间也可以随时单独改
        if (showDatePicker) {
            DateOnlyPickerDialog(
                initial = pickedDate,
                onDismiss = { showDatePicker = false },
                onConfirm = { d ->
                    dateTime = d.atTime(dateTime.hour, dateTime.minute)
                    showDatePicker = false
                }
            )
        }
        if (showTimePicker) {
            TimeOnlyPickerDialog(
                initial = dateTime.toLocalTime(),
                onDismiss = { showTimePicker = false },
                onConfirm = { t ->
                    dateTime = dateTime.toLocalDate().atTime(t)
                    showTimePicker = false
                },
                inSheet = true
            )
        }
        if (showCaliber) {
            CaliberDialog(
                excludeStats = excludeStats,
                excludeBudget = excludeBudget,
                onToggleStats = { excludeStats = !excludeStats },
                onToggleBudget = { excludeBudget = !excludeBudget },
                inSheet = true,
                onDismiss = { showCaliber = false }
            )
        }
        // 面板内切账本（v2.42.0）：只切「当前账本」，不搬已经记好的账
        if (showLedgerPicker) {
            AppDialog(
                onDismissRequest = { showLedgerPicker = false },
                inSheet = true,
                containerColor = CardWhite,
                title = { Text("记进哪个账本", fontSize = TypeScale.title, fontWeight = FontWeight.Bold) },
                text = {
                    Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                        Text(
                            "各账本的账单、账户、分类完全隔离。切换后当前分类与账户需要重选，" +
                                "已经敲好的金额、备注、日期会保留。",
                            fontSize = TypeScale.caption,
                            color = Sub,
                            lineHeight = 17.sp
                        )
                        Spacer(Modifier.height(10.dp))
                        ledgers.forEach { l ->
                            val on = l.id == ledgerId
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(ContShapes.of(Radius.md))
                                    .background(if (on) PrimaryBg else Color.Transparent)
                                    .clickable {
                                        if (!on) {
                                            vm.switchLedger(l.id)
                                            // 分类 / 账户属于别的账本，必须清掉，否则保存时写到悬空 id
                                            parentId = 0L
                                            childId = 0L
                                            accountId = 0L
                                            toAccountId = 0L
                                            loanAccountId = 0L
                                            tagIds = emptyList()
                                        }
                                        showLedgerPicker = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    l.name,
                                    fontSize = TypeScale.body,
                                    color = if (on) Primary else Ink,
                                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier.weight(1f)
                                )
                                if (on) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        null,
                                        tint = Primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showLedgerPicker = false }) {
                        Text("取消", color = Sub)
                    }
                }
            )
        }

        // v2.50.0：编辑模板时改名字（点顶部那行提示进来）
        if (showRenameTemplate) {
            com.qingjizhang.app.ui.components.InputDialog(
                title = "模板名称",
                initial = templateName,
                label = "面板顶部横条上显示的字，如「房租」「通勤卡充值」。",
                inSheet = true,
                onConfirm = {
                    if (it.isNotBlank()) templateName = it.trim()
                    showRenameTemplate = false
                },
                onDismiss = { showRenameTemplate = false }
            )
        }
        // 存为模板（v2.42.0 · §8.6）：名字默认取备注，空的话给「支出模板」
        // v2.50.0：口径开关与退款 / 手续费 / 优惠一起存 —— 见 saveCurrentAsTemplate 的注释
        if (showSaveTemplate) {
            com.qingjizhang.app.ui.components.InputDialog(
                title = "存为随手记",
                initial = note.trim(),
                label = "起个名字（如「房租」「通勤卡充值」）。存好之后在首页「随手记」里点一下就记一笔。" +
                    "会记住金额、分类、账户、备注、商家、标签，以及「不计入收支 / 预算」与退款、手续费、优惠；" +
                    "日期不存，套用永远是今天。",
                inSheet = true,
                onConfirm = {
                    vm.saveCurrentAsTemplate(
                        name = it,
                        type = type,
                        // 用求值后的 `cents`（算式态下 amountText 只是一段算式）
                        amountCents = cents,
                        categoryId = if (childId > 0L) childId else parentId,
                        accountId = accountId,
                        note = note,
                        merchant = merchant,
                        tagIds = tagIds,
                        excludeFromStats = excludeStats,
                        excludeFromBudget = excludeBudget,
                        // 这里取**原始输入**而不是上面那几个夹取过的值：
                        // 它们被 `coerceIn(0, cents)` 夹过，金额还没填时会把退款清成 0
                        refundCents = Money.parse(refundText.ifBlank { "0" }) ?: 0L,
                        feeCents = Money.parse(feeText.ifBlank { "0" }) ?: 0L,
                        discountCents = Money.parse(discountText.ifBlank { "0" }) ?: 0L
                    )
                    showSaveTemplate = false
                },
                onDismiss = { showSaveTemplate = false }
            )
        }
        // 这里才是 CompositionLocalProvider 的收口（见上面 v2.36.0 的注释）
        }
    }
    // v2.57.0：分类区末尾的「＋」→ 新建分类。
    //
    // 放在 ModalBottomSheet **外面**：`keyboard = true` 让它走系统 Dialog（独立 Window），
    // 而面板本身也是一个独立 Window —— 画在面板内部的那层浮层会被面板自己的窗口裁掉。
    // 独立 Dialog 天然在面板之上，输入法也算得准。
    if (showAddCat) {
        QuickAddCategoryDialog(
            typeLabel = if (catType == CategoryType.INCOME) "收入" else "支出",
            currentTopName = level1.firstOrNull { it.id == parentId }?.name,
            onDismiss = { showAddCat = false }
        ) { newName, asTop, icon ->
            showAddCat = false
            scope.launch {
                // asTop = 建一级；否则挂到当前选中的一级分类下
                val target = if (asTop) 0L else parentId
                val newId = vm.addCategoryAwait(newName, catType, target, icon)
                if (newId != null) {
                    // 建完立刻选中，否则用户还得再点一次才知道生效了
                    if (target == 0L) {
                        parentId = newId
                        // 新一级会自动带一个「无」二级，但这里拿不到它的 id；
                        // 落 0 时保存逻辑会退回用 parentId（一级），不会丢分类
                        childId = 0L
                    } else {
                        childId = newId
                    }
                    catsExpanded = true
                    catTouched = true
                }
            }
        }
    }

}





/** 灰底分组容器（账户 / 时间这类整行可点的字段用它，和设置页视觉一致） */
@Composable
private fun CompactGroup(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = ContShapes.of(Radius.lg),
        color = FieldBgAlt
    ) {
        Column(Modifier.padding(horizontal = 12.dp), content = content)
    }
}

/**
 * v2.15.25：一级分类的圆形网格（4 列）。
 *
 * 换掉胶囊的起因：胶囊里的图标只有 13dp，用户反馈「根本看不出是什么」。
 * 这里圆 48dp、图标 22dp、名称在圆下方 11sp，图标放大了近 3 倍。
 * 未选中＝浅灰圆底 + 分类自己的颜色；选中＝品牌色实心圆 + 白图标（跟随主题色）。
 */
@Composable
internal fun CategoryGrid(
    list: List<Category>,
    selectedId: Long,
    columns: Int = 4,
    circle: Dp = 48.dp,
    iconSize: Dp = 22.dp,
    pressShape: androidx.compose.ui.graphics.Shape = ContShapes.of(Radius.md),
    /** 传了就多渲染一格「＋」，位置在最后一个分类之后（v2.57.0） */
    onAdd: (() -> Unit)? = null,
    onPick: (Long) -> Unit
) {
    val haptic = LocalKeyHaptic.current
    val sound = LocalKeySound.current
    // 把「＋」当成一个占位格子拼进同一张网格 —— 它要跟分类圆严格同尺寸、同一列宽，
    // 单独摆在网格外面会错位（尤其最后一行不满时）
    val total = list.size + if (onAdd != null) 1 else 0
    val cells: List<Category?> = List(total) { i -> list.getOrNull(i) }
    Column(Modifier.fillMaxWidth()) {
        cells.chunked(columns).forEachIndexed { rowIndex, row ->
            if (rowIndex > 0) Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth()) {
                row.forEach { c ->
                    if (c == null) {
                        CategoryAddTile(circle = circle, iconSize = iconSize, modifier = Modifier.weight(1f)) {
                            haptic()
                            onAdd?.invoke()
                        }
                    } else {
                        key(c.id) {
                            CategoryGridItem(
                                c = c,
                                on = c.id == selectedId,
                                circle = circle,
                                iconSize = iconSize,
                                pressShape = pressShape,
                                modifier = Modifier.weight(1f)
                            ) {
                                haptic()
                                sound(KeySound.Scene.CATEGORY)
                                onPick(c.id)
                            }
                        }
                    }
                }
                // 最后一行不满时补空位，保证每一列的圆上下对齐
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (list.isEmpty() && onAdd == null) {
            Text("还没有分类，请到「设置 → 分类管理」添加", fontSize = TypeScale.sub, color = Sub)
        }
    }
}

/**
 * 网格末尾的「＋」格子（v2.57.0）。
 *
 * 视觉上刻意跟分类格不一样：**虚线边框 + 空心圆**，一眼看出「这不是一个分类」。
 * 尺寸、基线、下方文字的字号全部沿用 [CategoryGridItem]，否则这一格会矮一截。
 */
@Composable
private fun CategoryAddTile(
    circle: Dp,
    iconSize: Dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(ContShapes.of(Radius.md))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(circle)
                .clip(CircleShape)
                .background(FieldBg)
                .border(1.dp, Line, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.Add,
                contentDescription = "新建分类",
                tint = Sub2,
                modifier = Modifier.size(iconSize * 0.72f)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "新建",
            fontSize = TypeScale.caption,
            color = Sub2,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** 圆形网格里的一个分类：圆 + 下方名称。点整块（含名称）都算选中，热区比圆大 */
@Composable
private fun CategoryGridItem(
    c: Category,
    on: Boolean,
    circle: Dp,
    iconSize: Dp,
    pressShape: androidx.compose.ui.graphics.Shape,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val motion = LocalAppMotion.current
    val circleColor by animateColorAsState(
        targetValue = if (on) Primary else FieldBg,
        animationSpec = motion.quick(160),
        label = "categorySelectionColor"
    )
    val iconTint by animateColorAsState(
        targetValue = if (on) MaterialTheme.colorScheme.onPrimary else categoryColor(c),
        animationSpec = motion.quick(160),
        label = "categorySelectionIcon"
    )
    val labelColor by animateColorAsState(
        targetValue = if (on) Primary else Sub2,
        animationSpec = motion.quick(160),
        label = "categorySelectionLabel"
    )
    val circleScale by animateFloatAsState(
        targetValue = if (on && motion.level >= AppMotionLevel.Standard) 1.045f else 1f,
        animationSpec = motion.quick(160),
        label = "categorySelectionScale"
    )
    Column(
        modifier = modifier
            .clip(pressShape)
            .semantics { selected = on }
            .pressable(
                onClick = onClick,
                shape = pressShape,
                role = Role.RadioButton,
                scale = motion.level >= AppMotionLevel.Standard,
                ripple = false
            )
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(circle)
                .graphicsLayer {
                    scaleX = circleScale
                    scaleY = circleScale
                }
                .background(circleColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                categoryIcon(c) ?: Icons.Rounded.Category,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(iconSize)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            c.name,
            fontSize = TypeScale.caption,
            color = labelColor,
            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 1.dp)
        )
    }
}

/**
 * v2.15.25：二级分类面板。
 *
 * 二级不是「可以不要」，而是**一定有一个**：每个一级分类都挂着名为「无」的二级，
 * 不想细分就选它（默认就选中它）。这样 categoryId 永远是二级，报表、下钻、
 * 按分类的预算都能按 id 精确匹配。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubCategoryPanel(
    title: String,
    list: List<Category>,
    selectedId: Long,
    /** 传了就在胶囊末尾多一颗「＋」（v2.57.0） */
    onAdd: (() -> Unit)? = null,
    onPick: (Long) -> Unit
) {
    val haptic = LocalKeyHaptic.current
    val sound = LocalKeySound.current
    Surface(
        Modifier.fillMaxWidth(),
        shape = ContShapes.of(Radius.lg),
        color = FieldBg
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 11.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title + " · 二级",
                    fontSize = TypeScale.caption,
                    color = Sub,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.weight(1f))
                Text("不细分就选「无」", fontSize = TypeScale.caption, color = Muted)
            }
            Spacer(Modifier.height(9.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                list.forEach { c ->
                    val on = c.id == selectedId
                    // 「无」用虚线感更弱的浅边区分一下：它是兜底项，不是真的细分
                    val isNone = c.name == Repository.PLACEHOLDER_CHILD
                    Surface(
                        modifier = Modifier
                            .clip(ContShapes.of(Radius.pill))
                            .semantics { selected = on }
                            .clickable(role = Role.RadioButton) {
                                haptic()
                                sound(KeySound.Scene.CATEGORY)
                                onPick(c.id)
                            },
                        shape = ContShapes.of(Radius.pill),
                        color = when {
                            on -> Primary
                            isNone -> CardWhite
                            else -> CardWhite
                        },
                        border = if (isNone && !on) BorderStroke(1.dp, Line) else null
                    ) {
                        Text(
                            c.name,
                            fontSize = TypeScale.caption,
                            color = if (on) MaterialTheme.colorScheme.onPrimary else Sub2,
                            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                        )
                    }
                }
                if (onAdd != null) {
                    // 与这里的二级胶囊同形（CardWhite 底 + 细边框），只是内容换成「＋ 新建」
                    Surface(
                        modifier = Modifier
                            .clip(ContShapes.of(Radius.pill))
                            .clickable { haptic(); onAdd() },
                        shape = ContShapes.of(Radius.pill),
                        color = CardWhite,
                        border = BorderStroke(1.dp, Line)
                    ) {
                        Row(
                            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.Add,
                                contentDescription = null,
                                tint = Primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text("新建", fontSize = TypeScale.caption, color = Sub2, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/**
 * 紧凑分类胶囊：一级带小图标、二级只显示名称，一行约 4 个；
 * 选中项用品牌色实心高亮，与工程既有配色一致。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryChips(
    list: List<Category>,
    selectedId: Long,
    showIcon: Boolean,
    /** 传了就多渲染一颗「＋ 新建」胶囊，尺寸与分类胶囊一致（v2.57.0） */
    onAdd: (() -> Unit)? = null,
    onPick: (Long) -> Unit
) {
    // N37：选分类时轻振一下（开关关闭时是空实现）
    val haptic = LocalKeyHaptic.current
    // N39：选分类时轻响一下
    val sound = LocalKeySound.current
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        list.forEach { c ->
            val on = c.id == selectedId
            Surface(
                modifier = Modifier
                    .clip(ContShapes.of(Radius.lg))
                    .semantics { selected = on }
                    .clickable(role = Role.RadioButton) {
                        haptic()
                        sound(KeySound.Scene.CATEGORY)
                        onPick(c.id)
                    },
                shape = ContShapes.of(Radius.lg),
                color = if (on) Primary else FieldBg
            ) {
                Row(
                    Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showIcon) {
                        Icon(
                            categoryIcon(c) ?: Icons.Rounded.Circle,
                            contentDescription = null,
                            tint = if (on) MaterialTheme.colorScheme.onPrimary else categoryColor(c),
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        c.name,
                        fontSize = TypeScale.caption,
                        color = if (on) MaterialTheme.colorScheme.onPrimary else Sub2,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }
        if (onAdd != null) {
            // 与分类胶囊同高同圆角：同样是 FieldBg 底 + caption 字号，
            // 只是文字换成「＋ 新建」。看起来就是「这一排的最后一颗」。
            Surface(
                modifier = Modifier
                    .clip(ContShapes.of(Radius.lg))
                    .clickable { haptic(); onAdd() },
                shape = ContShapes.of(Radius.lg),
                color = FieldBg
            ) {
                Row(
                    Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = null,
                        tint = Primary,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("新建", fontSize = TypeScale.caption, color = Sub2, maxLines = 1)
                }
            }
        }
        if (list.isEmpty() && onAdd == null) {
            Text("还没有分类，请到「设置 → 分类管理」添加", fontSize = TypeScale.sub, color = Sub)
        }
    }
}

/**
 * 账户一行：左侧名字、右侧当前账户（类型图标 + 名称）+ 箭头，整行可点弹出账户选择器。
 * 原来「账户」「时间」各占一行的纵向排布在这里压成了一行。
 */
@Composable
private fun AccountPickRow(
    label: String,
    accounts: List<Account>,
    typeList: List<AccountTypeEntity>,
    selectedId: Long,
    /** 账户 id -> 当前余额（分），与账户页同一份实时聚合结果 */
    balanceOf: Map<Long, Long>,
    /** v2.9.1：选择器里不可选的账户（互转时转出账户在「转入账户」里置灰） */
    disabledId: Long = 0L,
    onPick: (Account) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val current = accounts.firstOrNull { it.id == selectedId }
    val motion = LocalAppMotion.current
    val accountHighlight = remember { androidx.compose.animation.core.Animatable(0f) }
    val feedbackScope = rememberCoroutineScope()
    // N37：选账户时轻振一下
    val haptic = LocalKeyHaptic.current
    // N39：选账户时轻响一下
    val sound = LocalKeySound.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(Primary.copy(alpha = 0.10f * accountHighlight.value), ContShapes.of(Radius.md))
            .pressable(
                scale = false,
                ripple = false,
                role = Role.Button,
                onClick = {
                    haptic()
                    sound(KeySound.Scene.CATEGORY)
                    expanded = true
                }
            )
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = TypeScale.body, color = Sub2)
        Spacer(Modifier.width(8.dp))
        Row(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            current?.let {
                val badge = accountBadge(it.type)
                if (badge != null) {
                    TextBadge(badge, accountColor(it.type), size = 22.dp, radius = 7.dp)
                } else {
                    IconBadge(accountIcon(it.type), accountColor(it.type), size = 22.dp, iconSize = 13.dp, radius = 7.dp)
                }
                Spacer(Modifier.width(6.dp))
            }
            Text(
                current?.name ?: "请选择",
                fontSize = TypeScale.body,
                color = Ink,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(Icons.Rounded.KeyboardArrowRight, null, tint = Chevron, modifier = Modifier.size(18.dp))
    }
    AccountPickerDialog(
        show = expanded,
        accounts = accounts,
        typeList = typeList,
        selectedId = selectedId,
        balanceOf = balanceOf,
        onDismiss = { expanded = false },
        onPick = {
            if (it.id != selectedId && motion.enabled) {
                feedbackScope.launch {
                    accountHighlight.snapTo(1f)
                    accountHighlight.animateTo(0f, motion.quick(320))
                }
            }
            onPick(it)
            expanded = false
        },
        disabledId = disabledId
    )
}

/**
 * 文本字段行（M5）：只负责显示当前值，点整行弹出公共文本输入窗口。
 * 备注 / 借贷对方都用它，样式与交互完全一致，也不和金额抢同一个输入区。
 */
@Composable
private fun NoteRow(value: String, placeholder: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .clip(ContShapes.of(Radius.md))
            .background(FieldBg)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Edit, contentDescription = null, tint = Chevron, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(7.dp))
        Text(
            value.ifBlank { placeholder },
            fontSize = TypeScale.body,
            color = if (value.isBlank()) Muted else Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Icon(
            Icons.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = Chevron,
            modifier = Modifier.size(16.dp)
        )
    }
}

/** v2.87.0：统一到 [AppChip]。长标签名截断到 190dp，否则会把后面的胶囊推走 */
@Composable
private fun AttrChip(text: String, highlighted: Boolean = false, onClick: () -> Unit) = AppChip(
    text = text,
    selected = highlighted,
    fieldFeedback = true,
    tone = ChipTone.Field,
    size = ChipSize.Normal,
    shape = ContShapes.of(Radius.lg),
    maxTextWidth = 190.dp,
    onClick = onClick
)

/**
 * 模板横条上的一颗胶囊（v2.42.0 · §8.6）。
 *
 * 比属性胶囊更重一点（实心底 + 书签图标）：它是「一键填一整笔」，不是「改一个字段」，
 * 视觉上要能一眼看出和右边那排属性胶囊不是一类东西。
 * [add] = true 时画成虚线感（浅底 + 主色文字），表示「新建」而不是「套用」。
 */
@Composable
private fun TemplateChip(
    name: String,
    pinned: Boolean,
    add: Boolean = false,
    /** 第一颗是账本切换，换图标 + 换个底色，避免和模板混成同一类 */
    ledger: Boolean = false,
    /** v2.98.0：文字前面塞一颗分类色徽标（模板胶囊用）；非空时 [icon] 让位 */
    leading: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) = AppChip(
    text = name,
    // 模板不是「筛选器」：灰底但要墨色字，不然整条横栏看起来全是禁用态
    contentColor = if (add || ledger) Primary else Ink,
    tone = if (add || ledger) ChipTone.Accent else ChipTone.Field,
    size = ChipSize.Small,
    shape = ContShapes.pill(),
    leading = leading,
    icon = when {
        leading != null -> null
        add -> Icons.Rounded.Add
        ledger -> Icons.Rounded.MenuBook
        else -> Icons.Rounded.Bookmark
    },
    iconTint = if (add || ledger) Primary else Sub2,
    onClick = onClick,
    trailing = when {
        ledger -> {
            {
                Spacer(Modifier.width(2.dp))
                Icon(
                    Icons.Rounded.KeyboardArrowDown,
                    null,
                    tint = Primary,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
        pinned -> {
            {
                Spacer(Modifier.width(3.dp))
                Text("·", fontSize = TypeScale.caption, color = Muted2)
            }
        }
        else -> null
    }
)
