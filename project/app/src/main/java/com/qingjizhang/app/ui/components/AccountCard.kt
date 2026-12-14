package com.qingjizhang.app.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.qingjizhang.app.data.Account
import com.qingjizhang.app.data.CardImageStore
import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.ui.theme.ContShapes
import com.qingjizhang.app.ui.theme.Radius
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.ui.txnTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AccountCard(
    account: Account,
    balanceCents: Long,
    cardHeight: Dp,
    showImage: Boolean = true,
    isSelected: Boolean,
    lastTxn: Txn?,
    totalCount: Int,
    catById: Map<Long, Category>,
    onSelect: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    nextLine: String? = null
) {
    val paint = remember(account) { cardPaintOf(account) }
    val shape = ContShapes.of(Radius.card)
    val context = LocalContext.current
    val density = LocalDensity.current
    val requestedWidth = with(density) { (LocalConfiguration.current.screenWidthDp - 32).dp.roundToPx() }
    val image by produceState<Bitmap?>(null, account.id, account.cardImagePath, requestedWidth, showImage) {
        value = if (!showImage) {
            null
        } else {
            withContext(Dispatchers.IO) {
                CardImageStore.load(context, account.cardImagePath, requestedWidth)
            }
        }
    }
    val ink = if (image != null || paint.start.luminance() < .62f) Color.White else Color(0xFF182230)
    val secondary = ink.copy(alpha = .76f)
    val status = when {
        account.creditLimitCents > 0 && balanceCents < -account.creditLimitCents -> "超出额度"
        balanceCents < 0 -> "余额不足"
        else -> "余额正常"
    }

    Box(
        modifier
            .fillMaxWidth()
            .height(cardHeight)
            .clip(shape)
            .background(Brush.linearGradient(listOf(paint.start, paint.end)))
            .drawWithCache {
                val sheen = Brush.linearGradient(
                    listOf(Color.Transparent, Color.White.copy(alpha = .14f), Color.Transparent),
                    start = Offset(size.width * .18f, 0f),
                    end = Offset(size.width * .76f, size.height)
                )
                val light = Brush.radialGradient(
                    listOf(Color.White.copy(alpha = .24f), Color.Transparent),
                    center = Offset(size.width * .12f, -size.height * .15f),
                    radius = size.width * .8f
                )
                onDrawBehind {
                    drawRect(sheen)
                    drawRect(light)
                }
            }
            .border(1.dp, Color.White.copy(alpha = .22f), shape)
            .semantics {
                selected = isSelected
            }
            .clickable(role = Role.Button, onClickLabel = if (isSelected) "收回卡片" else "抽出卡片", onClick = onSelect)
    ) {
        image?.let { bitmap ->
            Image(bitmap.asImageBitmap(), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = .15f)))
        }
        Column(Modifier.matchParentSize()) {
            Row(
                Modifier.fillMaxWidth().height(72.dp).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    account.name,
                    fontSize = TypeScale.title,
                    fontWeight = FontWeight.SemiBold,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.widthIn(max = 132.dp), horizontalAlignment = Alignment.End) {
                    Text(account.type, fontSize = TypeScale.caption, color = secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val number = account.cardNumber.trim()
                    if (number.isNotEmpty()) {
                        Text("•••• " + number.takeLast(4), fontSize = TypeScale.caption, color = secondary, maxLines = 1)
                    }
                }
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.Bottom
            ) {
                Text("账户余额", fontSize = TypeScale.caption, color = secondary)
                AmountText(balanceCents, fontSize = TypeScale.display, fontWeight = FontWeight.Bold, color = ink)
            }
            Row(
                Modifier.fillMaxWidth().height(40.dp)
                    .background(ink.copy(alpha = .06f))
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(status, fontSize = TypeScale.caption, color = secondary)
                Spacer(Modifier.width(8.dp))
                Text(
                    nextLine ?: lastTxn?.let { "最近 · " + txnTitle(it, catById) } ?: "共 $totalCount 笔",
                    fontSize = TypeScale.caption,
                    color = secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "明细 ›",
                    fontSize = TypeScale.caption,
                    color = ink,
                    modifier = Modifier.clip(ContShapes.of(Radius.sm))
                        .clickable(onClickLabel = "查看账户明细", onClick = onOpen)
                        .padding(start = 8.dp, top = 10.dp, bottom = 10.dp)
                )
            }
        }
    }
}
