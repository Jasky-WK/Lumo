package com.qingjizhang.app.ui.components

import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.imePadding
import kotlinx.coroutines.delay
import com.qingjizhang.app.ui.theme.Sub
import com.qingjizhang.app.ui.theme.FieldBg
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.ui.theme.Radius
import android.graphics.Rect
import android.view.ViewTreeObserver
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.qingjizhang.app.ui.theme.CardWhite
import com.qingjizhang.app.ui.theme.Chevron
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.Muted
import com.qingjizhang.app.ui.theme.Primary
import com.qingjizhang.app.ui.theme.Sub2
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * 文本输入公共组件（M5）：所有需要唤起系统输入法的输入都走这里，禁止再各自手写键盘逻辑。
 *
 * 设计要点（F12 / F13 / F14 都靠它统一）：
 * - **独立窗口**：和宿主面板（如记一笔面板）不共用 Window，系统输入法只挂在它上面，
 *   宿主的自绘键盘不参与、也不会被顶起；
 * - **自己算输入法高度**：三路取较大值垫在面板下方，保证输入框与光标始终在键盘上方可见
 *   （对话框窗口在部分机型拿不到 ime inset，所以不能只靠 `imePadding()`）；
 * - 窗口显式设为「不随输入法缩放」，避免「窗口缩放 + 自己垫高」重复位移；
 * - 关闭一律走 onCancel / onConfirm，清焦点 + 收输入法 + 通知宿主，不留残留；
 * - [onActiveChange] 是唯一的「文本输入中」状态源：宿主用它决定自绘键盘的显隐（F13）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextInputSheet(
    title: String,
    initial: String,
    onCancel: () -> Unit,
    onConfirm: (String) -> Unit,
    placeholder: String = "",
    /** 单行（金额 / 名称类）还是多行（备注类） */
    singleLine: Boolean = false,
    /** 只允许数字（金额类输入），会给系统数字键盘 */
    numberOnly: Boolean = false,
    /** 联想候选提供者（备注记忆 N22）：按当前输入实时问一次；为空表示不需要联想 */
    candidateProvider: ((String) -> List<String>)? = null,
    /** 右上角齿轮（可选）：留空则不显示 */
    onOpenSettings: (() -> Unit)? = null,
    /** 宿主窗口能读到的输入法高度，作为兜底通道（记一笔面板会传进来） */
    hostImeHeight: Dp = 0.dp,
    /** 「文本输入中」状态变化：宿主据此隐藏自绘键盘（F13） */
    onActiveChange: (Boolean) -> Unit = {},
    /**
     * v2.43.0：标题下方的自定义区（可选）。给「优惠」的「按优惠额 / 按原价」切换用 ——
     * 切换要把输入框里的值一起换算，所以把 draft 和 setDraft 交给调用方。
     */
    header: (@Composable (draft: String, setDraft: (String) -> Unit) -> Unit)? = null
) {
    // 草稿提在这里：面板内的输入与「点遮罩收起」共用同一份，收起时统一回填
    var draft by remember { mutableStateOf(initial) }

    // 打开期间对外宣告「文本输入中」：宿主的自绘键盘据此隐藏并保持
    DisposableEffect(Unit) {
        onActiveChange(true)
        onDispose { onActiveChange(false) }
    }

    // v2.15.12：彻底换回**系统 Dialog**，不再用底部面板。
    //
    // 走过的弯路：
    // - v2.7.0 之前是自绘独立窗口，键盘 inset 自己算，面板会先出现在错误高度再跳；
    // - v2.7.0 换成 ModalBottomSheet + WindowInsets.ime，不跳了但"要等键盘才弹出"；
    // - v2.15.11 改成 WindowInsets(0) + imePadding，不等键盘了但**闪屏**。
    //
    // 结论：这类「填一个短文本」的输入，底部面板的形态根本不划算。
    // 系统 Dialog 是独立窗口，键盘由系统统一处理（adjustResize），
    // 既不会等键盘、也不会闪，还和「填卡号」那个弹窗长得一样，视觉统一。
    val candidates = remember(draft) { candidateProvider?.invoke(draft).orEmpty() }
    Dialog(
        // 点外面 = 保存并关闭（与原来「点遮罩即保存」的习惯一致）
        onDismissRequest = { onConfirm(draft) },
        // 关掉平台默认宽度约束，下面自己控制左右边距
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        // v2.22.0：底部输入面板也是独立 Window，同样用窗口级背景模糊补玻璃感
        DialogWindowBlur(radius = 22.dp)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .wrapContentHeight(),
            shape = ContShapes.of(Radius.pill),
            color = CardWhite
        ) {
            TextInputPanel(
                title = title,
                draft = draft,
                onDraftChange = { draft = it },
                placeholder = placeholder,
                singleLine = singleLine,
                numberOnly = numberOnly,
                candidates = candidates,
                onPickCandidate = { draft = it },
                onOpenSettings = onOpenSettings,
                onCancel = onCancel,
                onConfirm = { onConfirm(draft) },
                header = header,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * 输入法高度（F12）：三路取较大值 ——
 * 1) 宿主窗口（记一笔面板）读到的 ime 高度，由调用方传入；
 * 2) 本窗口的 `WindowInsetsCompat.Type.ime()`；
 * 3) `getWindowVisibleDisplayFrame` 的可视区差（系统未分发 inset 时反推键盘高度，小于视高 15% 视为系统栏误差）。
 * 键盘收起时全部归零，窗口位置随之复原。
 */
@Composable
private fun rememberImeHeight(hostImeHeight: Dp): Dp {
    val view = LocalView.current
    val density = LocalDensity.current
    var insetPx by remember { mutableStateOf(0) }
    var framePx by remember { mutableStateOf(0) }
    val hostPx = with(density) { hostImeHeight.roundToPx() }

    DisposableEffect(view) {
        ViewCompat.setOnApplyWindowInsetsListener(view) { _, insets ->
            insetPx = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            insets
        }
        val layoutListener = ViewTreeObserver.OnGlobalLayoutListener {
            val visible = Rect()
            view.getWindowVisibleDisplayFrame(visible)
            val diff = view.height - visible.bottom
            framePx = if (view.height > 0 && diff > view.height * 0.15f) diff else 0
        }
        val observer = view.viewTreeObserver
        observer.addOnGlobalLayoutListener(layoutListener)
        onDispose {
            ViewCompat.setOnApplyWindowInsetsListener(view, null)
            if (observer.isAlive) observer.removeGlobalOnLayoutListener(layoutListener)
        }
    }
    return with(density) { maxOf(hostPx, insetPx, framePx).toDp() }
}

/**
 * 统一外观的输入面板（M4 样式）：顶栏 = 返回（不保存）+ 标题 + 齿轮；
 * 中间无边框输入区（单行 / 多行）；右下角圆形主色按钮 + 对勾（保存并收起）；下方可带联想候选。
 */
@Composable
private fun TextInputPanel(
    title: String,
    draft: String,
    onDraftChange: (String) -> Unit,
    placeholder: String,
    singleLine: Boolean,
    numberOnly: Boolean,
    candidates: List<String>,
    /** v2.15.10：首帧不画候选词，晚一点再出现 */
    showCandidates: Boolean = true,
    onPickCandidate: (String) -> Unit,
    onOpenSettings: (() -> Unit)?,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    /** v2.43.0：标题下方的自定义区（优惠的「按优惠额 / 按原价」切换用） */
    header: (@Composable (String, (String) -> Unit) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        // Dialog 是独立窗口，键盘由系统处理，这里可以立刻抢焦点
        focusRequester.requestFocus()
        // 等这一帧把焦点落定再叫输入法，个别机型直接 show 会被丢掉
        withFrameNanos { }
        keyboard?.show()
    }
    // 窗口被系统直接关掉（返回键 / 点遮罩）时，兜底收一次本窗口的输入法，避免残留
    DisposableEffect(Unit) { onDispose { keyboard?.hide() } }

    Surface(
        modifier = modifier.fillMaxWidth(),
        // v2.15.13：改成四角圆角。原来只圆上面两角（底部面板的形态），
        // 放进对话框后下面两个角是直角，很扎眼
        shape = ContShapes.of(Radius.pill),
        // v2.5.1：输入面板必须不透明（半透明会让背景文字透上来）
        color = CardWhite,
        shadowElevation = 12.dp
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 18.dp, bottom = 18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // v2.15.13：去掉标题前那个返回箭头——对话框里出现 ← 像"回上一页"，
                // 而它的作用其实是取消，语义打架。取消动作统一放右下按钮
                Text(title, fontSize = TypeScale.title, fontWeight = FontWeight.Bold, color = Ink)
                Spacer(Modifier.weight(1f))
                if (onOpenSettings != null) {
                    // v2.74.0：30 → 40dp 触摸区，齿轮图标仍是 20dp
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable(onClickLabel = "设置") { onOpenSettings() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Settings,
                            contentDescription = "设置",
                            tint = Sub2,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // v2.15.13：说明从「输入框占位符」改成「标题下方的说明」——
            // 占位符空间太小，长一点的说明会被截成「从实际支出里…」
            if (placeholder.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    placeholder,
                    fontSize = TypeScale.sub,
                    color = Sub,
                    lineHeight = 18.sp,
                    maxLines = 2
                )
            }

            Spacer(Modifier.height(12.dp))

            // v2.43.0：自定义区（如优惠的「按优惠额 / 按原价」）—— 放在输入框上方，
            // 切换时把输入框的值一起换算，用户不用自己心算
            header?.let { h -> h(draft) { d -> onDraftChange(d) } }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp, max = 132.dp)
                        // v2.15.13：输入区做填充式（浅灰底 + 圆角），
                        // 和「填卡号」的弹窗同一套，不再直接浮在白底上
                        .clip(ContShapes.of(Radius.md))
                        .background(FieldBg)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    BasicTextField(
                        value = draft,
                        onValueChange = onDraftChange,
                        singleLine = singleLine,
                        textStyle = TextStyle(fontSize = TypeScale.title, color = Ink, lineHeight = 24.sp),
                        cursorBrush = SolidColor(Primary),
                        keyboardOptions = if (numberOnly) {
                            KeyboardOptions(keyboardType = KeyboardType.Number)
                        } else KeyboardOptions.Default,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                    )
                }
            }

            // v2.15.13：候选从「竖排列表」改成「横向胶囊」——
            // 4 条竖排会把弹窗撑到很高，横排一屏能看全，也更精致
            if (candidates.isNotEmpty() && showCandidates) {
                Spacer(Modifier.height(14.dp))
                Text("最近用过", fontSize = TypeScale.caption, color = Sub)
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    candidates.forEach { c ->
                        Text(
                            c,
                            fontSize = TypeScale.sub,
                            color = Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(ContShapes.of(Radius.sm))
                                .background(FieldBg)
                                .clickable { onPickCandidate(c) }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // 底部按钮：取消 / 确定（和「填卡号」弹窗一致）
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "取消",
                    fontSize = TypeScale.body,
                    color = Sub,
                    modifier = Modifier
                        .clip(ContShapes.of(Radius.sm))
                        .clickable { onCancel() }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "确定",
                    fontSize = TypeScale.body,
                    fontWeight = FontWeight.Bold,
                    color = Primary,
                    modifier = Modifier
                        .clip(ContShapes.of(Radius.sm))
                        .clickable { onConfirm() }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}
