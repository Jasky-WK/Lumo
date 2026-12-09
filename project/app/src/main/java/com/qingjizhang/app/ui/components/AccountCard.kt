package com.qingjizhang.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.qingjizhang.app.data.Account
import com.qingjizhang.app.data.CardImageStore
import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.Repository
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.ui.accountBadge
import com.qingjizhang.app.ui.accountIcon
import com.qingjizhang.app.ui.theme.ContShapes
import com.qingjizhang.app.ui.theme.Deck
import com.qingjizhang.app.ui.theme.LocalAppMotion
import com.qingjizhang.app.ui.theme.Radius
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.ui.txnTitle
import com.qingjizhang.app.util.DateFmt

/**
 * 账户卡的三种可见面（v2.90.0）。
 *
 * 卡本身**始终是 [Deck.CardH] 高**，从来没有「变高」这回事 ——
 * 收起时只是被上面那张盖住、只露一个 [Deck.Step] 的头。
 * 所以「抽出」不重排内容，只是把层序提上来、把同组其它卡压扁。
 */
enum class AccountCardMode {
    /** 被压在抽出卡下面的色带：只留颜色，一个字都不画 */
    Strip,

    /** 收起态：只露 [Deck.Step] 的卡头 */
    Head,

    /** 被抽出的那一张：完整卡面 + 余额 + 状态 + 底部最近一笔 */
    Full
}

/**
 * 这个形态实际需要画多高。
 *
 * ⚠️ 只有 [AccountCardMode.Full] 需要整卡高（[Deck.CardH]）。收起态永远只露 [Deck.Step]、
 * 色带永远只露 [Deck.Pile]，之前三种形态都按整卡高铺满再让上层压住 ——
 * 19 个账户就是 19 次全卡绘制，其中 92% 的像素永远看不见（卡面页卡顿的主因之一）。
 */
private fun AccountCardMode.drawnHeight() = when (this) {
    AccountCardMode.Strip -> Deck.Pile
    AccountCardMode.Head -> Deck.Step
    AccountCardMode.Full -> Deck.CardH
}

/** 展开卡左下角的状态胶囊：正常 / 要提醒 */
private enum class CardHealth { OK, WARN }

/**
 * 卡堆里的一张卡（v2.90.0 建，**v2.99.0 按存根 12-09 录屏重画**）。
 *
 * ## v2.99.0 改了什么（全部来自实测，不是目测）
 * | 项 | 之前 | 现在 |
 * |---|---|---|
 * | 材质 | 厘米那套箔光（彩虹光谱 + 斜向拉丝 + 纹理图案） | 存根四层：135° 渐变 + 左下→右上斜向高光带 + 细竖向拉丝 + 顶光（[drawWalletCardLayers]） |
 * | 徽标 | 38dp 白圆 + 深色文字 | 44dp 白圆**内嵌一圈主色圆** + 白字（存根是白圆里嵌品牌图形） |
 * | 卡头右侧 | 余额 | 「类型 · 尾号」13sp 白 75%（存根收起态不露余额，余额在展开态） |
 * | 展开卡 | 余额 + 标签 + 共 N 笔 | 余额 + **状态胶囊** + 右侧「下一笔 xx」+ **右边缘三根竖线握把** |
 * | 底条 | 黑色 10→20% | 白色 10→16% + 顶边 1dp 白（存根那条是**浅**的） |
 * | 投影 | 无 | 顶边 8dp 黑 16%→0（上一张压下来的投影）+ 1dp 白 35% 接光 |
 *
 * ## 自定义卡面图优先
 * 用户设过卡面图（[Account.cardImagePath]）就先铺图 —— 和 [AccountCardFace] 一样，
 * 15% 黑遮罩保证白字在任何底图上都看得清。
 * ⚠️ 这一步不能省：否则设过图的账户在卡堆里「变回程序卡面」，看着像设置丢了。
 */
@Composable
fun AccountCard(
    account: Account,
    balanceCents: Long,
    mode: AccountCardMode,
    /** 最近一笔（`vm.txns` 已按时间倒序，取第一笔即可，别按账户查库） */
    lastTxn: Txn?,
    totalCount: Int,
    catById: Map<Long, Category>,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    /** 进页面扫光的错峰序号（× 70ms）；-1 = 不扫（例如不在首屏的卡） */
    gleamIndex: Int = -1,
    /** 手指压在卡上：走 [AppMotion.pressScale]，纯绘制层缩放 */
    pressed: Boolean = false,
    /** 卡堆视差：手指拖动的横向偏角（度），只给展开那张用 */
    tiltYaw: Float = 0f,
    /** 卡堆视差：纵向偏角（度） */
    tiltPitch: Float = 0f,
    /**
     * v2.96.0：**这一张在叠里要不要圆上面 / 下面**。
     *
     * 两张四角全圆的卡上下紧贴时，相对的四个圆角会各挖掉一块，露出页面底色 ——
     * 看到的就是「卡与卡之间有条缝」。一叠只在最上沿和最下沿圆，中间接缝走直角。
     * v2.99.0：色带也吃这一条（[Deck.PileCorner]），所以整摞色带四角是圆的。
     */
    cornerTop: Boolean = true,
    cornerBottom: Boolean = true,
    /** 展开态右侧那行小字（「下一笔 xx」）；空则退回「共 N 笔」 */
    nextLine: String? = null
) {
    // 卡面取色是纯函数，但每次重组都会重新解析；卡面页一屏近 20 张，remember 一次
    val paint = remember(account) { cardPaintOf(account) }
    val shape = remember(mode, cornerTop, cornerBottom) {
        if (mode == AccountCardMode.Strip) {
            ContShapes.ofStacked(Deck.PileCorner, cornerTop, cornerBottom)
        } else {
            ContShapes.ofStacked(Deck.Corner, cornerTop, cornerBottom)
        }
    }
    val motion = LocalAppMotion.current

    // 进页面扫一次光（存根 `_GleamSweepPainter`：扫完就停，不循环）。
    // 每张卡错开 70ms，一叠卡是一道道掠过去，不是集体闪一下
    val gleam = remember { Animatable(0f) }
    LaunchedEffect(account.id, gleamIndex, mode) {
        if (gleamIndex < 0 || mode == AccountCardMode.Strip || !motion.enabled) return@LaunchedEffect
        kotlinx.coroutines.delay(gleamIndex * 70L)
        gleam.snapTo(0f)
        gleam.animateTo(1f, tween(durationMillis = 900, easing = LinearEasing))
    }

    // 按压：0.97 / 120ms，回弹走 motion.press()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && mode != AccountCardMode.Strip) motion.pressScale else 1f,
        animationSpec = motion.press(),
        label = "cardPress"
    )

    // 有卡面图就用图；没有才画程序卡面
    // ⚠️ 色带态不读图：它只露 12dp 且一律走纯色条，读进来只是白解一次 bitmap
    val ctx = LocalContext.current
    val needImage = mode != AccountCardMode.Strip && account.cardImagePath.isNotBlank()
    val cardImage by produceState<android.graphics.Bitmap?>(null, account.cardImagePath, account.id, needImage) {
        value = if (!needImage) null
        else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            CardImageStore.load(ctx, account.cardImagePath)
        }
    }

    // 浅色卡面（铂金 / 自定义浅色）上白字会糊，按渐变起点的亮度换墨色
    val onFace = if (cardImage != null || paint.start.luminance() < 0.62f) Color.White
    else Color(0xFF101828)
    val onFaceSub = onFace.copy(alpha = 0.75f)

    Box(
        modifier
            .fillMaxWidth()
            .height(mode.drawnHeight())
            // 按压缩放 / 视差都走绘制层：不参与测量，也不会把卡堆的几何带偏
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
                // 卡堆视差：跟手俯仰，高光点跟着滑动
                rotationY = tiltYaw
                rotationX = tiltPitch
                cameraDistance = 18f * density
            }
            .clip(shape)
    ) {
        if (mode == AccountCardMode.Strip) {
            // 12dp 色带：画整卡材质毫无意义（下面两百来 dp 永远被盖住），
            // 拉一条主色横带即可 —— 这是卡面页 19 张卡里最省的那 19 次全卡绘制。
            // 只走 45% 的过渡，读起来是「一片带明暗的色」而不是一条左绿右黑的塑料片。
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            listOf(paint.start, lerp(paint.start, paint.end, 0.45f))
                        )
                    )
            )
            Box(
                Modifier
                    .matchParentSize()
                    .drawWithContent {
                        drawContent()
                        // 顶边接光 + 底边一道暗：靠这两条才读得出「一条压一条」
                        drawLine(
                            color = Color.White.copy(alpha = 0.18f),
                            start = Offset(0f, 0.5f),
                            end = Offset(size.width, 0.5f),
                            strokeWidth = 1f
                        )
                        drawLine(
                            color = Color.Black.copy(alpha = 0.10f),
                            start = Offset(0f, size.height - 0.5f),
                            end = Offset(size.width, size.height - 0.5f),
                            strokeWidth = 1f
                        )
                    }
            )
            return@Box
        }

        val img = cardImage
        // ⚠️ 卡面按**整卡高**的坐标系绘制，再让 76dp 的卡头把下面裁掉。
        // 若改成按 76dp 高绘制，渐变会被压缩到 76dp 内、斜向高光带也会变形 —— 卡头颜色会和展开态不一样
        val face = Modifier
            .fillMaxWidth()
            .height(Deck.CardH)
            .align(Alignment.TopStart)
        if (img != null) {
            Image(
                bitmap = img.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = face
            )
            Box(face.background(Color.Black.copy(alpha = 0.15f)))
        } else {
            Canvas(face) { drawWalletCardLayers(paint) }
        }

        // 进页面扫一次光：一条 42% 宽的白斜带从左侧掠到右侧。
        // 在这里读 gleam.value 属于**绘制阶段**读取，只触发重绘、不触发重组
        Canvas(face) {
            val p = gleam.value
            if (p <= 0f || p >= 1f) return@Canvas
            val bandW = size.width * 0.42f
            val x = -bandW + (size.width + bandW * 2f) * p
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    start = Offset(x, 0f),
                    end = Offset(x + bandW, size.height * 0.42f)
                )
            )
        }

        // 顶边两道：上一张压下来的投影（8dp 黑 16%→0）+ 自己顶边的 1dp 白 35% 接光。
        // 存根的卡堆靠这两条读出「一张压一张」，我们之前只有后者，所以叠起来像一条被子被切开。
        Box(
            face.drawWithContent {
                drawContent()
                val shadowH = 8.dp.toPx()
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.16f), Color.Transparent),
                        startY = 0f,
                        endY = shadowH
                    )
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.35f),
                    start = Offset(0f, 0.5f),
                    end = Offset(size.width, 0.5f),
                    strokeWidth = 1f
                )
                // 底边 1dp 白 12%：最后一张露出来的下沿靠它收口
                drawLine(
                    color = Color.White.copy(alpha = 0.12f),
                    start = Offset(0f, size.height - 0.5f),
                    end = Offset(size.width, size.height - 0.5f),
                    strokeWidth = 1f
                )
            }
        )

        Column(Modifier.matchParentSize()) {
            CardHead(
                account = account,
                accent = paint.start,
                onFace = onFace,
                onFaceSub = onFaceSub
            )
            if (mode == AccountCardMode.Full) {
                CardBody(
                    balanceCents = balanceCents,
                    account = account,
                    totalCount = totalCount,
                    nextLine = nextLine,
                    onFace = onFace,
                    onFaceSub = onFaceSub,
                    modifier = Modifier.weight(1f)
                )
                CardFoot(
                    lastTxn = lastTxn,
                    catById = catById,
                    onOpen = onOpen
                )
            }
        }

        // 右边缘三根竖线握把（存根展开卡右侧那一处）：暗示这张卡可以拖动
        if (mode == AccountCardMode.Full) {
            Row(
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                repeat(3) {
                    Box(
                        Modifier
                            .width(2.dp)
                            .height(12.dp)
                            .clip(ContShapes.pill())
                            .background(onFace.copy(alpha = 0.55f))
                    )
                }
            }
        }
    }
}

/**
 * 76dp 的卡头：徽标 + 名称 + 右侧「类型 · 尾号」。
 *
 * v2.99.0：右侧**不再放余额**（存根收起态只有「储蓄卡 · 3321」），余额在展开态才出现 ——
 * 卡堆这一页是「看卡」，余额一眼扫的活在账户页。
 */
@Composable
private fun CardHead(
    account: Account,
    accent: Color,
    onFace: Color,
    onFaceSub: Color
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(Deck.Step)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val badge = accountBadge(account.type, account.name)
        // 白圆里嵌一圈主色圆 + 白字：存根是「白圆内嵌品牌图形」，我们没有品牌 logo，
        // 用账户自己的主色做一个「印章」——比原来白圆上直接压深色字更像一枚徽标
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.96f)),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center
            ) {
                if (badge != null) {
                    Text(
                        badge,
                        fontSize = TypeScale.body,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                } else {
                    Icon(
                        accountIcon(account.type),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            account.name,
            fontSize = TypeScale.title,
            fontWeight = FontWeight.Bold,
            color = onFace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        val tail = account.cardNumber.trim()
        Text(
            text = if (tail.length >= 4) account.type + " · " + tail.takeLast(4) else account.type,
            fontSize = TypeScale.caption,
            color = onFaceSub,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 展开态的余额区：余额 + 状态胶囊 + 右侧「下一笔 xx」 */
@Composable
private fun CardBody(
    balanceCents: Long,
    account: Account,
    totalCount: Int,
    nextLine: String?,
    onFace: Color,
    onFaceSub: Color,
    modifier: Modifier = Modifier
) {
    // 状态：透支 / 超出信用额度都算「要提醒」
    val limit = account.creditLimitCents
    val overLimit = limit > 0L && -balanceCents > limit
    val health = if (balanceCents < 0L) CardHealth.WARN else CardHealth.OK
    val statusText = when {
        overLimit -> "超出额度"
        health == CardHealth.WARN -> "余额不足"
        else -> "余额正常"
    }

    Column(
        modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 6.dp),
        // 余额块在「卡头 76」和「底部条 40」之间**垂直居中**
        verticalArrangement = Arrangement.Center
    ) {
        Text("余额", fontSize = TypeScale.caption, color = onFaceSub)
        AmountText(
            balanceCents,
            fontSize = TypeScale.display,
            fontWeight = FontWeight.Bold,
            color = onFace
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 状态胶囊：存根是「⊙ 余额正常」/「⚠ 12月10日不足」。半透明白底 + 白字，
            // 不用实色 —— 实色压在渐变上像贴了块膏药
            Row(
                Modifier
                    .clip(ContShapes.pill())
                    .background(Color.White.copy(alpha = 0.18f))
                    .padding(start = 6.dp, end = 8.dp, top = 3.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (health == CardHealth.OK) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = onFace,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(statusText, fontSize = TypeScale.caption, color = onFace)
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = nextLine ?: if (totalCount > 0) "共 $totalCount 笔" else "",
                fontSize = TypeScale.caption,
                color = onFaceSub,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** 底部 40dp 的浅色条：最近一笔 + 明细入口 */
@Composable
private fun CardFoot(
    lastTxn: Txn?,
    catById: Map<Long, Category>,
    onOpen: () -> Unit
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .background(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.10f),
                    1f to Color.White.copy(alpha = 0.16f)
                )
            )
    ) {
        Row(
            Modifier
                .matchParentSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (lastTxn == null) {
                Text(
                    "这个账户还没有账单",
                    fontSize = TypeScale.caption,
                    color = Color.White.copy(alpha = 0.80f),
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            } else {
                Text(
                    "最近 · " + txnTitle(lastTxn, catById),
                    fontSize = TypeScale.caption,
                    color = Color.White.copy(alpha = 0.86f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    // 它吃掉剩余宽度：金额和日期长度不定，反过来让标题截断更稳
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                AmountText(
                    cents = Repository.effectiveCents(lastTxn),
                    fontSize = TypeScale.caption,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    forceSign = lastTxn.type == TxnType.INCOME
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    DateFmt.friendly(lastTxn.dateMillis),
                    fontSize = TypeScale.caption,
                    color = Color.White.copy(alpha = 0.62f),
                    maxLines = 1
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                "明细 ›",
                fontSize = TypeScale.caption,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier
                    .clip(ContShapes.of(Radius.sm))
                    .clickable(onClick = onOpen)
                    .padding(start = 8.dp, top = 4.dp, bottom = 4.dp, end = 2.dp)
            )
        }
    }
}
