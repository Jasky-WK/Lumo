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
    /** 被压在抽出卡下面的色带：只留渐变，一个字都不画（画了会从 8dp 里冒出半截字/白圆顶） */
    Strip,

    /** 收起态：只画 46dp 的卡头 */
    Head,

    /** 被抽出的那一张：完整卡面 + 余额 + 底部最近一笔 */
    Full
}

/**
 * 这个形态实际需要画多高。
 *
 * ⚠️ 只有 [AccountCardMode.Full] 需要整卡高（[Deck.CardH]）。收起态永远只露 46dp、色带永远只露 8dp，
 * 之前三种形态都按整卡高铺满再让上层压住 —— 19 个账户就是 19 次全卡渐变，
 * 其中 92% 的像素永远看不见（卡面页卡顿的主因之一）。
 */
private fun AccountCardMode.drawnHeight() = when (this) {
    AccountCardMode.Strip -> Deck.Pile
    AccountCardMode.Head -> Deck.Step
    AccountCardMode.Full -> Deck.CardH
}

/**
 * 账户叠卡里的一张卡（v2.90.0）。
 *
 * ## 卡面不新画，接 [CardFace] 的引擎
 * 底色走 `cardPaintOf`（自定义色优先）、纹理走 `cardTextureOf`，
 * 材质由 [drawCardFaceLayers] 一次画完 —— 和账户详情页顶部那张卡面是同一套。
 * 区别只有两点：
 * ① 这里不做详情页那套按宽度算比例（卡堆的卡是固定 [Deck.CardH]，比例同样是 1.752）；
 * ② [AccountCardMode.Head] 不画光谱和拉丝（`foil = false`）。一屏八九张卡各跑一次全卡光谱，
 *    会叠成一条条彩虹绸带，账户自己的主色反而被盖掉，而且那是 8 次全卡 gradient。
 *
 * ## 自定义卡面图优先
 * 用户设过卡面图（[Account.cardImagePath]）就先铺图 —— 和 [AccountCardFace] 一样，
 * 15% 黑遮罩保证白字在任何底图上都看得清，再叠一层纹理。
 * ⚠️ 这一步不能省：否则设过图的账户在列表里「变回程序卡面」，看着像设置丢了。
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
    /** 卡面状态标签：已隐藏 / 不计净资产 / N 只持仓。由调用方算，别在卡里判业务 */
    tags: List<String>,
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
     * 看到的就是「卡与卡之间有条 8dp 的缝」。一叠只在最上沿和最下沿圆，中间接缝走直角，
     * 才是一条连续的卡摞。详情页那种单独一张的卡两个都传 true（默认）。
     */
    cornerTop: Boolean = true,
    cornerBottom: Boolean = true
) {
    // 卡面取色/纹理是纯函数，但每次重组都会重新解析色板；卡面页一屏近 20 张，remember 一次
    val paint = remember(account) { cardPaintOf(account) }
    val texture = remember(account) { cardTextureOf(account) }
    val shape = remember(cornerTop, cornerBottom) {
        ContShapes.ofStacked(Deck.Corner, cornerTop, cornerBottom)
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
    // ⚠️ 色带态不读图：它只露 8dp 且一律走纯色条，读进来只是白解一次 bitmap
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
    val onFaceSub = onFace.copy(alpha = 0.66f)

    Box(
        modifier
            .fillMaxWidth()
            .height(mode.drawnHeight())
            // 按压缩放 / 视差都走绘制层：不参与测量，也不会把卡堆的几何带偏
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
                // v2.94 卡堆视差：跟手俯仰（存根是卡片随手指倾斜 ±14°，高光点跟着滑动）
                rotationY = tiltYaw
                rotationX = tiltPitch
                cameraDistance = 18f * density
            }
            // 色带圆角必须比卡小得多：26dp 圆角配 8dp 露出，每条只会露出一个弧顶，
            // 一叠色带看起来是「彩色波浪」而不是卡
            .clip(if (mode == AccountCardMode.Strip) ContShapes.of(Deck.PileCorner) else shape)    ) {
        if (mode == AccountCardMode.Strip) {
            // 12dp 色带：画整卡渐变毫无意义（下面两百来 dp 永远被盖住），
            // 拉一条主色横带即可 —— 这是卡面页 19 张卡里最省的那 19 次全卡绘制
            // v2.96.0：不再用 start→end 全跨度（色差 32% 黑，一条 12dp 的条上左绿右黑，
            // 一叠下来像 20 块彩色塑料片）。只走 45% 的过渡，读起来是「一片带明暗的色」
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
                        drawLine(
                            color = Color.White.copy(alpha = 0.14f),
                            start = Offset(0f, 0.5f),
                            end = Offset(size.width, 0.5f),
                            strokeWidth = 1f
                        )
                    }
            )
            return@Box
        }

        val img = cardImage
        // ⚠️ 卡面按**整卡 180dp** 的坐标系绘制，再让 46dp 的卡头把下面裁掉。
        // 若改成按 46dp 高绘制，渐变会被压缩到 46dp 内、纹理密度也不对 —— 卡头颜色会和原来不一样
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
            Canvas(face) {
                drawCardFaceLayers(
                    paint = paint,
                    texture = texture,
                    yawDeg = tiltYaw,
                    pitchDeg = tiltPitch,
                    // CardFace 的设计坐标宽 380（DESIGN_W 是那边的 private 常量）
                    scale = size.width / 380f,
                    foil = mode == AccountCardMode.Full
                )
            }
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

        // 顶部 1px 接光 + 底部一道暗：卡与卡的接缝靠这两条才读得出「一张压一张」
        Box(
            face.drawWithContent {
                    drawContent()
                    drawLine(
                        color = Color.White.copy(alpha = 0.30f),
                        start = Offset(0f, 0.5f),
                        end = Offset(size.width, 0.5f),
                        strokeWidth = 1f
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.72f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.16f)
                        )
                    )
                }
        )

        Column(Modifier.matchParentSize()) {
            CardHead(
                account = account,
                balanceCents = balanceCents,
                // 展开态下面有 28sp 的大字余额，卡头再挂一遍就重了
                showAmount = mode != AccountCardMode.Full,
                onFace = onFace,
                onFaceSub = onFaceSub
            )
            if (mode == AccountCardMode.Full) {
                CardBody(
                    balanceCents = balanceCents,
                    tags = tags,
                    totalCount = totalCount,
                    onFace = onFace,
                    onFaceSub = onFaceSub,
                    modifier = Modifier.weight(1f)
                )
                CardFoot(
                    lastTxn = lastTxn,
                    catById = catById,
                    totalCount = totalCount,
                    onOpen = onOpen
                )
            }
        }
    }
}

/** 46dp 的卡头：徽标 + 名称/类型 + 右侧余额 */
@Composable
private fun CardHead(
    account: Account,
    balanceCents: Long,
    showAmount: Boolean,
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
        Box(
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.96f)),
            contentAlignment = Alignment.Center
        ) {
            if (badge != null) {
                Text(
                    badge,
                    fontSize = TypeScale.body,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1F2A3C)
                )
            } else {
                Icon(
                    accountIcon(account.type),
                    contentDescription = null,
                    tint = Color(0xFF1F2A3C),
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                account.name,
                fontSize = TypeScale.body,
                fontWeight = FontWeight.Bold,
                color = onFace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val tail = account.cardNumber.trim()
            val sub = if (tail.length >= 4) account.type + " · " + tail.takeLast(4) else account.type
            Text(
                sub,
                fontSize = TypeScale.caption,
                fontWeight = FontWeight.SemiBold,
                color = onFaceSub,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        if (showAmount) {
            AmountText(
                balanceCents,
                fontSize = TypeScale.title,
                fontWeight = FontWeight.Bold,
                color = if (balanceCents < 0) Color(0xFFFFD9DB) else onFace
            )
        }
    }
}

/** 展开态的余额区 */
@Composable
private fun CardBody(
    balanceCents: Long,
    tags: List<String>,
    totalCount: Int,
    onFace: Color,
    onFaceSub: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 6.dp),
        // v2.96.0：余额块在「卡头 76」和「底部条 40」之间**垂直居中**。
        // 之前贴着卡头，下面空出一大片，卡看着像「上半张有字、下半张没人管」
        verticalArrangement = Arrangement.Center
    ) {
        Text("余额", fontSize = TypeScale.caption, color = onFaceSub)
        AmountText(
            balanceCents,
            fontSize = TypeScale.hero,
            fontWeight = FontWeight.Bold,
            color = if (balanceCents < 0) Color(0xFFFFD9DB) else onFace
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 卡面上不放胶囊：白底胶囊压在渐变上像贴了块膏药，而且这些标签不可点，
            // 做成胶囊会给出「可以按」的假暗示。用一行小字反而更像卡上的印字。
            if (tags.isNotEmpty()) {
                Text(
                    tags.joinToString(" · "),
                    fontSize = TypeScale.caption,
                    color = onFaceSub,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
            Spacer(Modifier.weight(1f))
            if (totalCount > 0) {
                Text("共 $totalCount 笔", fontSize = TypeScale.caption, color = onFaceSub)
            }
        }
    }
}

/** 底部 40dp 的深色条：最近一笔 + 明细入口 */
@Composable
private fun CardFoot(
    lastTxn: Txn?,
    catById: Map<Long, Category>,
    totalCount: Int,
    onOpen: () -> Unit
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.10f),
                    1f to Color.Black.copy(alpha = 0.20f)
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

/** 数字格式化用不到 [Money.short] 的地方保持单一出口 */
