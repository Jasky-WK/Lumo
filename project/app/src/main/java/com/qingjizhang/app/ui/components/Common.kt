package com.qingjizhang.app.ui.components

import android.os.Build
import android.view.ViewParent
import android.view.WindowManager
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.BasicTextField
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.ui.theme.Radius
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.withStyle
import com.qingjizhang.app.ui.theme.CardWhite
import com.qingjizhang.app.ui.theme.ContShapes
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import com.qingjizhang.app.ui.theme.LocalAppColors
import com.qingjizhang.app.ui.theme.LocalGlassCard
import com.qingjizhang.app.ui.theme.GlassLevel
import com.qingjizhang.app.ui.theme.GlassShapes
import com.qingjizhang.app.ui.theme.liquidGlass
import com.qingjizhang.app.ui.theme.LocalChromeCollapsed
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import com.qingjizhang.app.ui.theme.Bg
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import com.qingjizhang.app.ui.theme.Chevron
import com.qingjizhang.app.ui.theme.Expense
import com.qingjizhang.app.ui.theme.FieldBg
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.Line
import com.qingjizhang.app.ui.theme.Muted
import com.qingjizhang.app.ui.theme.Primary
import com.qingjizhang.app.ui.theme.PrimaryBg
import com.qingjizhang.app.ui.theme.PrimaryDeep
import com.qingjizhang.app.ui.theme.Sub
import com.qingjizhang.app.ui.theme.Sub2
import com.qingjizhang.app.ui.theme.Track
import com.qingjizhang.app.util.KeySound
import com.qingjizhang.app.util.Money
import java.util.Locale

/**
 * 轻量振动反馈（N37）。
 *
 * 只在用户可以感知的关键操作上触发一次「轻点」级别的反馈（记账键盘按键、切换分类 / 账户等），
 * 不做高频振动。走 Compose 的 [LocalHapticFeedback]（即 View.performHapticFeedback），
 * 由系统按窗口的触感设置决定实际强度，**不需要 VIBRATE 权限**，开关关闭时直接不触发。
 *
 * 用法：`val tap = rememberKeyHaptics(vibrateOn)`，在按键 / 选择回调里调 `tap()`。
 */
@Composable
fun rememberKeyHaptics(enabled: Boolean): () -> Unit {
    val haptic = LocalHapticFeedback.current
    return remember(enabled, haptic) {
        {
            if (enabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }
}

/**
 * 关键操作的轻振回调（N37）。
 * 记一笔页面用 `CompositionLocalProvider(LocalKeyHaptic provides tap)` 提供，
 * 分类胶囊 / 账户选择行 / 记账键盘按键这类组件直接取用，不必一层层往下传参数。
 * 默认是空实现（其它页面不受影响）。
 */
val LocalKeyHaptic = staticCompositionLocalOf<() -> Unit> { {} }

/**
 * 按键音回调（N39）。
 *
 * 用法：`val ding = rememberKeySound(soundOn)`，在按键 / 选择回调里调 `ding(KeySound.Scene.XXX)`。
 * 四段音效随包内置在 `res/raw`（记一笔 / 选择分类 / 输入金额 / 保存账单），
 * 播放走闹钟音频流，手机静音 / 勿扰时也照常响（见 [KeySound]）。
 * 组合时就一次性预加载四段，避开第一次按键的加载延迟；开关关闭时不播放。
 */
@Composable
fun rememberKeySound(enabled: Boolean): (KeySound.Scene) -> Unit {
    val context = LocalContext.current
    LaunchedEffect(enabled, context) {
        if (enabled) KeySound.prepare(context.applicationContext)
    }
    return remember(enabled, context) {
        { scene -> if (enabled) KeySound.play(context.applicationContext, scene) }
    }
}

/**
 * 按键音回调（N39），与 [LocalKeyHaptic] 相互独立、可分别开关。
 * 记一笔页面用 `CompositionLocalProvider(LocalKeySound provides ding)` 提供，
 * 按下时按场景传入 [KeySound.Scene]。
 */
val LocalKeySound = staticCompositionLocalOf<(KeySound.Scene) -> Unit> { {} }

/** 白底圆角卡片，全站统一（v2.17.0：G2 连续圆角） */
@Composable
fun CardBox(
    modifier: Modifier = Modifier,
    radius: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = ContShapes.card(radius)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 6.dp,
                shape = shape,
                ambientColor = Color(0x14182648),
                spotColor = Color(0x1A182648)
            ),
        shape = shape,
        color = CardWhite,
        content = { Column(content = content) }
    )
}

/** 金额：¥ 与小数位更小，整数位突出 */
@Composable
fun AmountText(
    cents: Long,
    modifier: Modifier = Modifier,
    color: Color = Ink,
    fontSize: TextUnit = 16.sp,
    fontWeight: FontWeight = FontWeight.Bold,
    forceSign: Boolean = false
) {
    val abs = Math.abs(cents)
    val parts = Money.text(abs).split(".")
    val sign = when {
        forceSign && cents > 0 -> "+"
        cents < 0 -> "-"
        else -> ""
    }
    val text = buildAnnotatedString {
        if (sign.isNotEmpty()) append(sign)
        withStyle(SpanStyle(fontSize = fontSize * 0.68f, fontWeight = FontWeight.SemiBold)) {
            append("¥")
        }
        withStyle(SpanStyle(fontSize = fontSize, fontWeight = fontWeight)) {
            append(parts[0])
        }
        if (parts.size > 1) {
            withStyle(SpanStyle(fontSize = fontSize * 0.7f, fontWeight = FontWeight.SemiBold)) {
                append("." + parts[1])
            }
        }
    }
    Text(text = text, color = color, modifier = modifier, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** 圆形/圆角图标徽标 */
@Composable
fun IconBadge(
    icon: ImageVector,
    color: Color,
    size: Dp = 36.dp,
    iconSize: Dp = 19.dp,
    radius: Dp = 12.dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(radius))
            .background(color.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(iconSize))
    }
}

/** 品牌文字徽标（支付宝「支」/ 微信「微」） */
@Composable
fun TextBadge(text: String, color: Color, size: Dp = 36.dp, radius: Dp = 12.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(radius))
            .background(color.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = color,
            fontSize = (size.value * 0.34f).sp,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * 区块标题（卡片上方的分组名）。
 *
 * v2.48.0：**它本来是 14sp，和正文一样大** —— 用户反馈「很多应该是标题的页面文字不够突出」，
 * 这是最普遍的一处：一页里有五六个「本期洞察 / 分类占比 / 逐月流水」，全都和正文同字号，
 * 只能靠 Bold 勉强区分，扫一眼过去整页是平的。
 * 现在改用 [TypeScale.section]（15sp）+ 收一点字距，并把上下间距从 18/8 收到 16/7，
 * 字号变大但占位没变，密度不受影响。
 */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: String? = null) {
    // v2.61.0：四套小标题（设置 → 外观 → 小标题）。真正的排版在 SubtitleTitle 里，
    // 这里只负责「整宽 + 外边距 + 右侧说明文字」这套区块标题的公共外壳。
    val trailingSlot: (@Composable () -> Unit)? = trailing?.let { s ->
        { Text(s, fontSize = TypeScale.caption, color = Sub) }
    }
    SubtitleTitle(
        text = text,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 16.dp, bottom = 7.dp),
        trailing = trailingSlot
    )
}

/** 设置/表单里的一行 */
@Composable
fun SettingRow(
    label: String,
    value: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = Primary,
    onClick: (() -> Unit)? = null,
    danger: Boolean = false,
    disabled: Boolean = false,
    showArrow: Boolean = !danger
) {
    val labelColor = when {
        danger -> com.qingjizhang.app.ui.theme.Expense
        disabled -> Muted
        else -> Ink
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // v2.30.0：整行按压反馈（只压暗、不缩放 —— 设置行缩一下会像「往里抽」）
            .then(
                if (onClick != null) Modifier.pressable(
                    onClick = onClick,
                    enabled = !disabled,
                    shape = RectangleShape,
                    scale = false
                ) else Modifier
            )
            .padding(horizontal = 15.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            IconBadge(icon, if (disabled) Muted else iconTint, size = 30.dp, iconSize = 16.dp, radius = 10.dp)
            Spacer(Modifier.width(11.dp))
        }
        Text(label, fontSize = TypeScale.body, color = labelColor)
        Spacer(Modifier.weight(1f))
        if (value != null) {
            Text(
                value,
                fontSize = TypeScale.sub,
                color = if (disabled) Muted else Sub,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(2.dp))
        }
        if (showArrow) {
            Icon(
                Icons.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = Chevron,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun RowDivider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(Line))
}

/**
 * 顶栏：左侧 [leading] + 标题 + 右侧动作。
 *
 * v2.46.0 之前删了抽屉，标题直接贴着屏幕左边缘，左上角「空得像缺了一块」。
 * v2.47.0 换了个思路解决：**把标题做得像标题**。
 *
 * 之前的 16sp 其实是「列表项标题」的字号 —— 放在页面最上方，它读起来像一行说明文字，
 * 而不是这一页的名字。现在用 21sp + 收紧字距，左边距也从 6dp 放到 14dp，
 * 让标题成为视觉起点；左上角那点空白就变成「留白」，不再是「缺了一块」。
 *
 * [leading] 留给以后要放按钮的页面（首页已经不用了，齿轮回到右上角胶囊里）。
 */
@Composable
fun TopBar(
    title: String,
    caret: Boolean = false,
    /** 长按标题：主页面用来回到顶部 */
    onTitleLongPress: (() -> Unit)? = null,
    /** 点标题（含标题右侧的 ∨）：首页用来弹出账本切换 */
    onTitleClick: (() -> Unit)? = null,
    /** 左侧按钮位（v2.45.0：首页放设置齿轮）。为空时留白 */
    leading: (@Composable () -> Unit)? = null,
    /**
     * 标题右侧的插槽（v2.49.0：总览把「‹ 2026-11 ›」放在这里）。
     *
     * 为什么不做成第二个标题：范围切换是**随时会用**的动作，而它以前长在滚动区里，
     * 往下看排行 / 账户的时候就滑没了 —— 想换个月得先滑回去。顶栏是唯一不随内容滚动的行，
     * 放在标题旁边既能随时点，又不用再多占一条 38dp 的横条。
     */
    titleTrailing: (@Composable RowScope.() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    // 用 rememberUpdatedState 拿最新的回调：让 pointerInput 的 key 保持稳定，
    // 页面重组不会打断正在进行的点击 / 长按手势
    val titleClick = rememberUpdatedState(onTitleClick)
    val titleLongPress = rememberUpdatedState(onTitleLongPress)

    // v2.11.5：顶栏不再用「矩形玻璃」（一条直角白条，比页面亮一截、瞬间出现，很突兀）。
    // 改成与页面背景同色的纵向渐变：顶部压住内容、底部自然消失，
    // 既没有边界也没有色差，滚上来的内容像被轻轻擦掉。
    //
    // v2.55.0：浓度从 0.99/0.93/0.55 降到 0.72/0.58/0.22。
    // 首页 / 账户 / 总览改成「内容从顶栏下面穿过」之后，99% 的雾会把整条顶栏压成纯底色，
    // 而旁边那颗玻璃胶囊采的是**没被雾遮住**的内容 —— 一个清楚一个死白，玻璃立刻穿帮。
    // 留 28% 让内容隐约透上来，胶囊里的模糊内容才和周围是同一件事。
    val collapsed by LocalChromeCollapsed.current
    val glassAlpha by animateFloatAsState(
        targetValue = if (collapsed) 1f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "topGlassAlpha"
    )
    val barHeight by animateDpAsState(
        targetValue = if (collapsed) 40.dp else 44.dp,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
        label = "topBarHeight"
    )
    val veil = Bg

    // v2.67.0 · 顶栏和状态栏必须是**同一块材料**。
    //
    // 以前页面从状态栏下沿起笔（Scaffold 的 systemBars 内边距），顶栏的雾从那一行才开始：
    // 上面 32dp 是纯底色、下面 84% 雾，交界处就有一条能看见的横线（用户反馈了三版）。
    // 现在 Scaffold 顶部不再吃内边距，这层雾**从屏幕第一行**铺下来，状态栏也在雾里 ——
    // 不存在交界，也就不存在接缝。标题行自己往下让出状态栏高度。
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    // v2.58.0：顶栏从「一条 Row」改成「Box + 两层」。
    //
    // 起因：以前顶栏只有一层同色渐变雾（drawBehind 白雾），内容是**被刷白**而不是被模糊 ——
    // 字形轮廓全在，滚到标题旁边就和标题糊在一起。用户的原话是「和底下的内容混在一起很混乱」。
    //
    // 两层从下往上：
    //   ① 同色渐变雾（压住模糊、保证文字对比）
    //   ② 文字
    //
    // ⚠️ v2.59.0：**模糊层搬到了页面的 chrome 层**（`Box(matchParentSize().topBarBlur())`），
    // 不再由顶栏自己画。原因有两个：
    // 1. 总览页的 chrome 是「顶栏 + 页签条」，模糊只盖 56dp 的话，页签条后面那 48dp 内容还是清晰的；
    // 2. 模糊必须在下沿渐隐（[TopChromeFade]），渐隐带要跨到 chrome 之外，
    //    顶栏自己没有这段厚度，画出去就会被页签条盖住。
    //
    // 雾的浓度从 v2.55 的 0.72/0.58/0.22 提到 0.84/0.76/0.58：
    // 模糊把内容打散之后，单靠 72% 压不住，会透出一层「花底」，读起来比不糊还累。
    // 底部不再降到 0（原来第 4 个 stop 是透明）—— 这里如果雾是 0，
    // 就会出现一条「模糊突然变清晰」的接缝。
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(statusTop + barHeight + 12.dp)
    ) {
        // ① 同色渐变雾；栏外再铺一段渐隐（长度 = 模糊的渐隐带），让内容是被「渐渐吃掉」而不是被一刀切
        //
        // v2.60.0：`drawBehind` 换成 `drawWithCache`。两条渐变只跟尺寸和主题色有关，
        // 以前却是每帧新建两个 Brush（滚动时每帧都在建）。浓度动画改走 `drawRect(alpha=)`，
        // 于是玻璃浓度的变化不进缓存、在 draw 阶段直接生效。
        Box(
            Modifier
                .matchParentSize()
                .drawWithCache {
                    // 主雾从屏幕最顶一直实到标题栏底：状态栏那一段和标题栏是连续的同一渐变，
                    // 只在最后 12dp 里收尾。stop 必须按高度算，不能写死 0/0.45/1。
                    val mainEnd = ((statusTop + barHeight).toPx() / size.height).coerceIn(0.05f, 1f)
                    val mainBrush = Brush.verticalGradient(
                        0f to veil.copy(alpha = 0.86f),
                        mainEnd * 0.55f to veil.copy(alpha = 0.80f),
                        mainEnd to veil.copy(alpha = 0.58f),
                        1f to veil.copy(alpha = 0.58f)
                    )
                    val tailBrush = Brush.verticalGradient(
                        // v2.66.0：0.78 处就归零，最后一段保持纯透明。
                        // 以前最后一个 stop 落在带子的最后一行，而内容层正好从那行开始画，
                        // 归零行残留的 1~2% 雾和下一行的 0 之间就是那条 1px 暗线
                        0f to veil.copy(alpha = 0.58f),
                        0.45f to veil.copy(alpha = 0.20f),
                        BarGlassTailEnd to Color.Transparent,
                        1f to Color.Transparent
                    )
                    val tailHeight = TopChromeFade.toPx()
                    onDrawBehind {
                        if (glassAlpha > 0.01f) {
                            drawRect(brush = mainBrush, alpha = glassAlpha)
                            drawRect(
                                brush = tailBrush,
                                topLeft = Offset(0f, size.height),
                                size = Size(size.width, tailHeight),
                                alpha = glassAlpha
                            )
                        }
                    }
                }
        )

        // ② 内容行
        Row(
            modifier = Modifier
                .fillMaxSize()
                // 状态栏高度让给系统图标，标题从它下面开始 —— 但雾没有让，所以看不出一条边
                .padding(top = statusTop)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leading != null) {
                leading()
            } else {
                // 14dp：标题要「坐在」这段留白上，而不是贴着屏幕边缘被裁掉
                Spacer(Modifier.width(14.dp))
            }
            Row(
                modifier = Modifier
                    .then(if (onTitleClick != null) Modifier.padding(horizontal = 6.dp) else Modifier)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { titleClick.value?.invoke() },
                            onLongPress = { titleLongPress.value?.invoke() }
                        )
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 四种字体样式都在 [PageTitle] 里；这里不再写死 21sp/Bold
                PageTitle(title)
                if (caret) {
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = Ink,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (titleTrailing != null) {
                Spacer(Modifier.width(8.dp))
                titleTrailing()
            }
            Spacer(Modifier.weight(1f))
            actions()
            Spacer(Modifier.width(4.dp))
        }
    }
}

/** 顶栏：返回 + 标题 */
@Composable
fun BackTopBar(
    title: String,
    onBack: () -> Unit,
    /**
     * v2.49.0：把返回栏钉在滚动区之外时置 true。
     *
     * 之前账户详情页把这一行当成 LazyColumn 的第一个 item —— 手指一滑标题就没了，
     * 滑到「7 月 / 8 月」那一段时完全看不出自己在哪个账户里（用户反馈 bug 3）。
     * 钉住之后它必须自带一层与页底同色的渐隐，否则下面的账单会从栏上穿过去。
     */
    scrim: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {}
) {
    // Bg 是 @Composable getter，不能在 drawBehind 的 lambda 里读，先取出来
    val veilColor = Bg
    // v2.67.0：页面从屏幕顶起笔（见 AppRoot 的 contentWindowInsets），返回栏自己让出状态栏高度。
    // 渐隐（scrim）连状态栏一起铺，所以二级页顶部也没有色块边界。
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (scrim) {
                    Modifier.drawBehind {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    veilColor,
                                    veilColor,
                                    veilColor.copy(alpha = 0.72f),
                                    Color.Transparent
                                )
                            )
                        )
                    }
                } else Modifier
            )
            .padding(top = statusTop)
            .padding(horizontal = 6.dp, vertical = 6.dp)
            .heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconAction(Icons.Rounded.ArrowBack, onBack)
        // v2.48.0：二级页标题从 16sp 提到 19sp。返回栏里那个标题同样是「页面名」，
        // 16sp 和列表项一样大，进详情页第一眼反而找不到自己点开了什么。
        // 19sp 略小于主页面的 21sp（有返回箭头并排，尺寸要收一点才不挤）。
        Text(
            title,
            fontSize = 19.sp,
            letterSpacing = (-0.2).sp,
            fontWeight = FontWeight.Bold,
            color = Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.weight(1f))
        actions()
        Spacer(Modifier.width(4.dp))
    }
}

/**
 * 图标点击按钮（顶栏 / 卡片右上角那一类）。
 *
 * v2.9.1 无障碍：这类按钮**只有图标没有文字**，TalkBack 读屏时如果不给
 * contentDescription，用户只会听到「按钮」，完全不知道点下去会发生什么。
 * 所以 [contentDescription] 由调用方必填（带默认值兜底，避免漏传导致回归）。
 */
/**
 * 常见图标的无障碍标签（v2.9.1）。
 *
 * 用图标做 Map 键：Material Icons 的 ImageVector 是单例对象，同一图标取得的是同一个实例，
 * 因此按引用相等可以直接命中。未收录的图标返回通用标签「操作」，
 * 保证 TalkBack 永远不会读到空标签——具体文案优先级由调用方传入的 contentDescription 决定。
 */
private val ICON_LABELS: Map<ImageVector, String> = buildMap {
    put(Icons.Rounded.Search, "搜索")
    put(Icons.Rounded.Add, "添加")
    put(Icons.Rounded.MenuBook, "应收应付")
    put(Icons.Rounded.Settings, "设置")
    put(Icons.Rounded.History, "历史")
    put(Icons.Rounded.Category, "账户类型")
    put(Icons.Rounded.FilterList, "筛选")
    put(Icons.Rounded.Insights, "报表")
    put(Icons.Rounded.CalendarMonth, "日历")
    put(Icons.Rounded.ChevronLeft, "上一页")
    put(Icons.Rounded.ChevronRight, "下一页")
    put(Icons.Rounded.Edit, "编辑")
    put(Icons.Rounded.Delete, "删除")
    put(Icons.Rounded.Close, "关闭")
    put(Icons.Rounded.Check, "完成")
    put(Icons.Rounded.Refresh, "刷新")
    put(Icons.Rounded.Share, "分享")
    put(Icons.Rounded.Download, "下载")
    put(Icons.Rounded.Upload, "导入")
    put(Icons.Rounded.Visibility, "显示隐藏账户")
    put(Icons.Rounded.VisibilityOff, "隐藏账户")
    put(Icons.Rounded.HelpOutline, "帮助")
    put(Icons.Rounded.Info, "说明")
    put(Icons.Rounded.NotificationsActive, "提醒")
    put(Icons.Rounded.MoreVert, "更多")
    put(Icons.Rounded.ArrowBack, "返回")
    // v2.43.0：把「用作按钮但没登记」的几个补上 —— 没登记时 iconLabelOf 会退回「操作」，
    // TalkBack 读出来是一排「操作、操作、操作」，等于没写
    put(Icons.Rounded.DeleteOutline, "删除")
    put(Icons.Rounded.FileDownload, "下载模板")
    put(Icons.Rounded.Menu, "菜单")
    put(Icons.Rounded.NotificationsNone, "通知")
    put(Icons.Rounded.Palette, "改颜色")
    put(Icons.Rounded.Sort, "排序")
    put(Icons.Rounded.ContentCopy, "复制")
    put(Icons.Rounded.RestoreFromTrash, "恢复")
    put(Icons.Rounded.DeleteForever, "彻底删除")
    put(Icons.Rounded.DriveFileMove, "移动")
    put(Icons.Rounded.SwapVert, "调换转出转入")
}

/** 图标的默认无障碍标签（未收录时返回通用文案，绝不返回空） */
fun iconLabelOf(icon: ImageVector): String = ICON_LABELS[icon] ?: "操作"

@Composable
fun IconAction(
    icon: ImageVector,
    onClick: () -> Unit,
    tint: Color = Ink,
    size: Dp = 22.dp,
    contentDescription: String = iconLabelOf(icon),
    /** v2.44.0：给调用方一个挂 onGloballyPositioned 的口子（锚点菜单要拿图标矩形） */
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(38.dp)
            .clip(CircleShape)
            // 只加 onClickLabel，不要 clearAndSetSemantics：
            // 后者会清掉子节点（Icon）的 contentDescription，TalkBack 下按钮就只剩动作没有名字。
            // clickable 默认合并子节点语义，Icon 的标签正好成为按钮名。
            .clickable(onClickLabel = contentDescription) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(size))
    }
}

/** 分段切换（支出/收入/互转 这类主切换） */
@Composable
fun SegTabs(
    items: List<String>,
    selectedIndex: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit
) {
    // v2.22.0：轨道从实心 CardWhite 换成玻璃材质。
    //
    // v2.22.1 修正：**不采真折射**，走材质路径。
    // v2.22.0 曾让它采 NavHost 那块 layer 做真透镜，结果页面内控件采样到包含自己的图层，
    // RenderThread 崩（切页闪退、无 Java 堆栈）。而且就算不崩，分段控件背后就是页面背景色，
    // 采回来还是那片颜色 —— 多一次全屏采样换零观感，本来就是负收益。
    // 现在保留的是「受光渐变 + 边光 + 内阴影」的材质感，静态零成本。
    Row(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlass(
                level = GlassLevel.Regular,
                shape = ContShapes.card(Radius.lg),
                // 嵌入式控件不要 28dp 的悬浮落影，否则分段块像浮在页面上
                showShadow = false,
                refractionHeightOverride = Radius.lg
            )
            .padding(4.dp)
    ) {
            items.forEachIndexed { i, label ->
                val on = i == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        // v2.30.0：分段块也接统一按压反馈（缩放 + 压暗，关波纹）
                        .pressable(
                            onClick = { onSelect(i) },
                            shape = RoundedCornerShape(Radius.md),
                            background = if (on) PrimaryBg else Color.Unspecified,
                            scale = true,
                            ripple = false,
                            tintAmount = 0.05f
                        )
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        fontSize = TypeScale.body,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                        color = if (on) Primary else Sub
                    )
                }
            }
    }
}

/** 次级分段（大类/小类/标签/账户） */
@Composable
fun SegSmall(
    items: List<String>,
    selectedIndex: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.md))
            .background(FieldBg)
            .padding(3.dp)
    ) {
        // v2.40.0：范围段从 4 项变 5 项（加了「按周」）。等宽 Row 下每项只有 ~66dp，
        // 「最近 7 天」用 sub(12.5sp) 会挤到换行，所以 5 项起自动降一档字号并禁止换行。
        val dense = items.size >= 5
        items.forEachIndexed { i, label ->
            val on = i == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .pressable(
                        onClick = { onSelect(i) },
                        shape = RoundedCornerShape(Radius.sm),
                        background = if (on) CardWhite else Color.Unspecified,
                        scale = true,
                        ripple = false,
                        tintAmount = 0.05f
                    )
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    fontSize = if (dense) TypeScale.caption else TypeScale.sub,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                    color = if (on) Primary else Sub2,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

/**
 * 自绘开关。
 *
 * v2.9.1 无障碍：自绘 Box 没有内置语义，读屏用户既不知道它是开关、也不知道当前开还是关。
 * 这里补上 Role.Switch + 选中状态，并支持无障碍点击手势（TalkBack 双击即可切换）。
 */
@Composable
fun ToggleSwitch(
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null
) {
    // v2.22.0：轨道加一层「受光」渐变。
    //
    // 开关长在白色卡片**内部**，做真折射采样回来的还是白色（多一次全屏采样却看不出差别），
    // 所以这里走材质路线而不是玻璃：顶部提亮 + 底部压暗 + 圆钮落影，
    // 用光影表达「这是个立体的东西」，每帧成本基本为零。
    Box(
        modifier = modifier
            .size(width = 44.dp, height = 25.dp)
            .clip(CircleShape)
            .background(if (checked) Primary else Track)
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to Color.White.copy(alpha = 0.22f),
                        0.55f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.06f)
                    )
                )
            )
            .semantics {
                role = Role.Switch
                stateDescription = if (checked) "已开启" else "已关闭"
                if (contentDescription != null) this.contentDescription = contentDescription
            }
            .clickable(onClickLabel = if (checked) "关闭" else "开启") { onChange(!checked) },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .padding(start = if (checked) 22.dp else 3.dp)
                .size(19.dp)
                // 圆钮落影：让它「坐在」轨道上而不是贴在上面
                .shadow(1.5.dp, CircleShape, clip = false)
                .clip(CircleShape)
                .background(CardWhite)
        )
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, hint: String? = null, action: (@Composable () -> Unit)? = null) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = Chevron, modifier = Modifier.size(46.dp))
        Spacer(Modifier.height(12.dp))
        Text(title, fontSize = TypeScale.body, color = Sub2, textAlign = TextAlign.Center)
        if (hint != null) {
            Spacer(Modifier.height(6.dp))
            Text(hint, fontSize = TypeScale.sub, color = Sub, textAlign = TextAlign.Center)
        }
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            action()
        }
    }
}

/**
 * 卡内空态（v2.65.0）：**嵌在卡片或面板里**的轻量空态。
 *
 * 与 [EmptyState] 的分工：
 * - [EmptyState] 占整页，46dp 大图标 + 居中留白 48dp，用于「这个列表整个是空的」；
 * - [InlineEmpty] 挤在一张卡 / 一个面板里，34dp 徽标 + 26dp 留白，用于「这一段还没内容」。
 *
 * 以前这两类都是各页面手写的：有的是一行灰字（回收站、标签选择），有的是「标题 + 说明」
 * 左对齐（模板、账户排序），字号和颜色各不相同。这一版统一成同一个组件，
 * 页面只负责说清楚「空的是什么、怎么加」。
 */
@Composable
fun InlineEmpty(
    icon: ImageVector,
    title: String,
    hint: String? = null,
    tint: Color = Chevron,
    action: (@Composable () -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        IconBadge(icon, tint, size = 34.dp, iconSize = 17.dp, radius = 11.dp)
        Spacer(Modifier.height(10.dp))
        Text(
            title,
            fontSize = TypeScale.body,
            fontWeight = FontWeight.SemiBold,
            color = Ink,
            textAlign = TextAlign.Center
        )
        if (hint != null) {
            Spacer(Modifier.height(5.dp))
            Text(hint, fontSize = TypeScale.caption, color = Sub, lineHeight = 17.sp, textAlign = TextAlign.Center)
        }
        if (action != null) {
            Spacer(Modifier.height(14.dp))
            action()
        }
    }
}

/** 提示条（说明 / 待生成提醒） */
@Composable
fun TipBanner(
    text: String,
    icon: ImageVector,
    bg: Color = PrimaryBg,
    fg: Color = PrimaryDeep,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Radius.lg),
        color = bg,
        border = if (bg == PrimaryBg) null else BorderStroke(1.dp, bg.copy(alpha = 0.9f))
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(9.dp))
            Text(text, fontSize = TypeScale.sub, color = fg, lineHeight = 18.sp, modifier = Modifier.weight(1f))
            if (action != null) action()
        }
    }
}

fun pct(a: Long, b: Long): String =
    if (b <= 0L) "0.0%" else String.format(Locale.CHINA, "%.1f%%", a * 100.0 / b)

/** 二次确认弹窗（删除账单 / 恢复备份 / 清空数据都用它） */
@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmText: String = "确认",
    danger: Boolean = false,
    /** 与 [AppDialog] 同义：调用方住在 `ModalBottomSheet` 里时传 true（v2.37.1） */
    inSheet: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AppDialog(
        inSheet = inSheet,
        onDismissRequest = onDismiss,
        // v2.22.0：和 [InputDialog] 一起改回玻璃（现在有窗口级背景模糊兜底，见 [DialogWindowBlur]）
        title = { Text(title, fontSize = TypeScale.title, fontWeight = FontWeight.Bold) },
        text = { Text(text, fontSize = TypeScale.body, color = Sub2, lineHeight = 20.sp) },
        confirmButton = {
            TextButton(onClick = { onConfirm(); onDismiss() }) {
                Text(confirmText, color = if (danger) Expense else Primary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = Sub) }
        }
    )
}

/**
 * N35 删除账户弹窗：先告诉用户该账户下有多少笔账单，再让用户明确选择账单怎么处理。
 * - 「保留账单」（推荐）：只删账户，账单全部保留，仍参与流水 / 报表 / 统计；
 * - 「删除账单」：账户与账单一起进回收站（保留 30 天，可还原）。
 */
@Composable
fun DeleteAccountDialog(
    accountName: String,
    txnCount: Int,
    onKeepTxns: () -> Unit,
    onDeleteTxns: () -> Unit,
    onDismiss: () -> Unit
) {
    AppDialog(
        onDismissRequest = onDismiss,
        // v2.11.5 曾把浮层改回实心（「玻璃叠在半透明上，背后文字全透上来读不清」）。
        // v2.22.0 重新开启玻璃：现在有窗口级背景模糊（[DialogWindowBlur]），背后内容
        // 已经被糊掉了，不存在「透上来」的问题。
        shape = GlassShapes.Dialog,
        title = { Text("删除账户「$accountName」？", fontSize = TypeScale.title, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    "该账户下有 $txnCount 笔账单，请选择账单怎么处理：",
                    fontSize = TypeScale.body,
                    color = Ink,
                    lineHeight = 20.sp
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "· 保留账单（推荐）：只删除账户，账单全部保留，仍出现在流水、报表与统计里，" +
                        "账户名处显示「已删除账户」，收支合计不受影响。账户进回收站保留 30 天。",
                    fontSize = TypeScale.sub,
                    color = Sub2,
                    lineHeight = 19.sp
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "· 删除账单：账户与它名下的 $txnCount 笔账单一起进回收站，保留 30 天，期间可随时还原。",
                    fontSize = TypeScale.sub,
                    color = Expense,
                    lineHeight = 19.sp
                )
            }
        },
        confirmButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDeleteTxns) {
                    Text("删除账单", color = Expense, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = onKeepTxns) {
                    Text("保留账单", color = Primary, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = Sub) }
        }
    )
}

/**
 * 给弹窗所在 Window 加「背景模糊」（v2.22.0，API 31+）。
 *
 * 弹窗是独立 Window，`LayerBackdrop` 采不到宿主画面，所以做不了真折射——这是硬限制。
 * 系统提供的 `Window.setBackgroundBlurRadius` 能把窗口背后的内容糊掉，
 * 配合半透明底色就是标准的 vibrancy 材质，这是独立 Window 唯一能拿到的「玻璃」。
 *
 * @param radius 模糊半径。太小（<10dp）背后内容仍可辨认，看着脏；太大（>40dp）像纯色块。
 * @param dim 遮罩浓度。系统默认 0.32 太黑，会把背后吃干净，糊了也看不出，所以压到 0.22。
 */
@Composable
internal fun DialogWindowBlur(radius: Dp = 26.dp, dim: Float = 0.22f) {
    val view = LocalView.current
    val px = with(LocalDensity.current) { radius.roundToPx() }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT < 31) return@LaunchedEffect
        // Dialog 的 ComposeView 外面可能还包着一两层，逐级往上找
        var p: ViewParent? = view.parent
        while (p != null && p !is DialogWindowProvider) p = p.parent
        val window = (p as? DialogWindowProvider)?.window ?: return@LaunchedEffect
        window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        window.setBackgroundBlurRadius(px)
        window.attributes = window.attributes.apply { dimAmount = dim }
    }
}

/** 输入弹窗（改余额、改名称、设预算） */
@Composable
fun InputDialog(
    title: String,
    initial: String,
    label: String = "",
    numberOnly: Boolean = false,
    /** 在底部面板里调用时传 true（面板是独立 Window，浮层画不到它上面） */
    inSheet: Boolean = false,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var value by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(initial) }
    AppDialog(
        keyboard = true,
        inSheet = inSheet,
        onDismissRequest = onDismiss,
        // v2.11.5 曾把浮层改回实心（「玻璃叠在半透明上，背后文字全透上来读不清」）。
        // v2.22.0 重新开启玻璃：现在有窗口级背景模糊（[DialogWindowBlur]），背后内容
        // 已经被糊掉了，不存在「透上来」的问题。
        shape = GlassShapes.Dialog,
        title = { Text(title, fontSize = TypeScale.title, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                // v2.15.9：说明文字放输入框上方（原来是浮动 label，观感像后台表单）
                if (label.isNotBlank()) {
                    Text(label, fontSize = TypeScale.sub, color = Sub, lineHeight = 18.sp)
                    Spacer(Modifier.height(10.dp))
                }
                // 填充式输入框：浅灰底 + 圆角、没有边框线——比 OutlinedTextField 干净
                BasicTextField(
                    value = value,
                    onValueChange = { value = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        fontSize = if (numberOnly) 19.sp else TypeScale.body,
                        fontWeight = if (numberOnly) FontWeight.SemiBold else FontWeight.Normal,
                        color = Ink,
                        textAlign = if (numberOnly) TextAlign.End else TextAlign.Start
                    ),
                    cursorBrush = SolidColor(Primary),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = if (numberOnly) KeyboardType.Decimal else KeyboardType.Text
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(Radius.md))
                        .background(FieldBg)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value); onDismiss() }) {
                Text("确定", color = Primary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = Sub) }
        }
    )
}

/**
 * 统一弹窗（v2.15.8）。
 *
 * 为什么要这个：项目里原来直接用了 34 处 Material 的 `AlertDialog`——它自带大圆角、
 * 固定内边距和默认按钮色，和自定义面板（记一笔、文本输入）完全是两种观感，
 * 页面看起来就"脏"。这里定死一套：20dp 圆角 + 卡片色 + 22dp 内边距 + 按钮右对齐。
 *
 * 参数刻意和 AlertDialog 保持一致，方便整项目替换。
 */
@Composable
fun AppDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    /** 指定容器底色。不传时按深浅模式给半透明玻璃色（v2.22.0 起弹窗默认玻璃化） */
    containerColor: Color = Color.Unspecified,
    shape: Shape = ContShapes.card(Radius.pill),
    /**
     * 内容里**有输入框**就传 true（v2.27.0）。
     *
     * 玻璃浮层画在主 Window 里，输入法一弹就会把浮层顶走/盖住；系统 Dialog 是独立 Window，
     * 有自己的 `adjustResize`，键盘怎么弹都稳。所以这条路由必须留一条给带键盘的弹窗。
     */
    keyboard: Boolean = false,
    /**
     * 强制走系统 Dialog（独立窗口，天然在面板之上），代价是没有真折射。
     *
     * v2.35.0 加这个参数是为了修 `ModalBottomSheet` 里弹窗被盖住；**v2.37.0 起已经
     * 自动判定宿主窗口**（[inMainWindow]），独立窗口里的弹窗不用再手写这一条。
     * 保留它是给「明确知道自己要被嵌进别的窗口」的调用方做显式兜底。
     */
    inSheet: Boolean = false
) {
    val c = LocalAppColors.current

    // ---------------- 路径 1：真玻璃浮层（v2.27.0） ----------------
    //
    // 以前所有弹窗都是系统 Dialog：**独立 Window 采不到宿主画面**，只能靠
    // `Window.setBackgroundBlurRadius` 补一层窗口模糊 + 半透明白，看着像 vibrancy，
    // 但玻璃边缘不会把背景吸进去 —— 折射是没有的。
    //
    // 现在如果能拿到 GlassOverlay 通道（AppRoot 里 provide），就改画成主 Window 内的浮层。
    // 那个浮层画在 NavHost 那块 layer **外面**（和底栏、FAB 同层），所以能安全地做真折射。
    // 页面里直接画就会「自己采自己」→ RenderThread native 崩（v2.22.0 的切页教训）。
    //
    // 三种情况仍然留在系统 Dialog：
    // - `keyboard = true`：有输入框
    // - 用户关掉了「液态玻璃」：他要普通界面，这时候没必要换宿主
    // - 调用方传了自定义底色（不是卡片白）：说明它要一块特殊颜色的实心面板
    //
    // v2.28.0：再加一条 —— 用户单独关掉了「卡片玻璃」。玻璃都没有了，
    // 还费劲把弹窗搬进主 Window 的浮层上画，只会多一份采样开销。
    // （`LocalGlassCard` 下发的已经是「总开关 && 卡片开关」的合成值，不用再判一次总开关。）
    //
    // v2.37.0：**第四条，也是最重要的一条** —— 自己是不是还在主窗口里。
    // `ModalBottomSheet` / `Dialog` / `Popup` 是独立 Window，浮层画在主 Window 上，
    // 层级永远低于那个窗口 → 弹了但被整个盖住（用户以为「点了没反应」）。
    val overlay = LocalGlassOverlay.current
    val glassCard = LocalGlassCard.current
    // v2.37.0：**宿主窗口自动判定**（这是硬条件，比 inSheet 可靠）。
    // 在 ModalBottomSheet / Dialog / Popup 里时 rootView 不是主窗口那个，浮层画在主 Window
    // 上会被那个窗口整个盖住 —— 表现就是「弹了但看不见、点不到」。
    val sameWindow = inMainWindow()
    val useOverlay = overlay != null &&
        sameWindow &&
        glassCard &&
        !keyboard &&
        !inSheet &&
        (containerColor == Color.Unspecified || containerColor == CardWhite)

    if (useOverlay && overlay != null) {
        val ov = overlay
        // key 只生成一次：同一个弹窗在重组之间保持同一份组合状态（内容里的 remember 才不会重置）
        val key = remember { "appdlg-" + System.nanoTime() }
        val dismiss = rememberUpdatedState(onDismissRequest)

        // 首次挂载注册
        LaunchedEffect(key) {
            ov.show(key, onDismiss = { dismiss.value() }) {
                AppDialogBody(icon, title, text, dismissButton, confirmButton)
            }
        }
        // 之后每次重组把最新内容推上去。**这一步不能省**：title / text 这些是参数，
        // 父级重组会传进新的 lambda，不推的话浮层上会一直显示第一次那份内容。
        // （`update` 内部校验 key，被别的弹窗接管时不会回抢，避免两个弹窗互相覆盖抖动。）
        SideEffect {
            ov.update(key) {
                AppDialogBody(icon, title, text, dismissButton, confirmButton)
            }
        }
        DisposableEffect(key) {
            onDispose {
                // 只收掉自己那份：被新弹窗接管后不该顺手把它关掉
                if (ov.isShowingKey(key)) ov.dismiss()
            }
        }
        return
    }

    // ---------------- 路径 2：系统 Dialog ----------------
    // 弹窗玻璃化（v2.22.0）：API 31+ 的「窗口背景模糊」把窗口背后的内容糊掉，
    // 再叠一层半透明白，就是标准的 vibrancy 材质。遮罩压到 0.22 —— 遮罩太黑会把
    // 背后的东西全吃掉，糊了也看不出来，玻璃感就没了。
    //
    // v2.28.0：卡片玻璃关掉时这里就是**实心卡片**，窗口模糊也不再挂（没有半透明可糊）。
    val cardGlass = glassCard
    val glassBg = when {
        containerColor != Color.Unspecified -> containerColor
        !cardGlass -> c.card
        c.isDark -> Color(0xFF1B222B).copy(alpha = 0.84f)
        else -> Color.White.copy(alpha = 0.80f)
    }
    val glassEdge = when {
        !cardGlass -> c.line
        c.isDark -> Color.White.copy(alpha = 0.14f)
        else -> Color.White.copy(alpha = 0.75f)
    }

    Dialog(onDismissRequest = onDismissRequest) {
        if (cardGlass) DialogWindowBlur()
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = glassBg,
            border = BorderStroke(1.dp, glassEdge)
        ) {
            Column(
                Modifier
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 20.dp)
            ) {
                AppDialogBody(icon, title, text, dismissButton, confirmButton)
            }
        }
    }
}

/**
 * 弹窗正文（两条渲染路径共用，v2.27.0）。
 *
 * 浮层那条路的外层 `Column` 由 `GlassOverlay` 提供（自带 22/20 内边距 + 520dp 限高滚动），
 * Dialog 那条路由 [AppDialog] 自己包一层同样的容器。正文只管内容，不碰容器样式。
 */
@Composable
private fun AppDialogBody(
    icon: (@Composable () -> Unit)?,
    title: (@Composable () -> Unit)?,
    text: (@Composable () -> Unit)?,
    dismissButton: (@Composable () -> Unit)?,
    confirmButton: @Composable () -> Unit
) {
    icon?.let {
        it()
        Spacer(Modifier.height(10.dp))
    }
    title?.let {
        it()
        Spacer(Modifier.height(12.dp))
    }
    text?.let {
        it()
        Spacer(Modifier.height(18.dp))
    }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        dismissButton?.let {
            it()
            Spacer(Modifier.width(6.dp))
        }
        confirmButton()
    }
}
