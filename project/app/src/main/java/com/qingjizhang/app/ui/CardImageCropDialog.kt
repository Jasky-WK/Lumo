package com.qingjizhang.app.ui

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.qingjizhang.app.ui.components.CARD_ASPECT
import com.qingjizhang.app.ui.theme.Primary
import com.qingjizhang.app.ui.theme.Radius
import com.qingjizhang.app.ui.theme.TypeScale
import kotlin.math.max
import kotlin.math.roundToInt
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * 卡面图裁剪（v2.15.16）。
 *
 * 框固定成卡面比例 1.752:1（与详情页 / 卡面页同一套，见 `CARD_ASPECT`），图片可拖动 + 双指缩放。
 * 关键：**显示和裁剪用同一套数学**（cover 基准缩放 + 居中 + 偏移），
 * 否则用户调好的位置和最终存下来的图会对不上。
 */
@Composable
fun CardImageCropDialog(
    source: Bitmap,
    onCancel: () -> Unit,
    onConfirm: (Bitmap) -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var frame by remember { mutableStateOf(IntSize.Zero) }
    val image = remember(source) { source.asImageBitmap() }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0xF2000000))
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(32.dp))
                Text(
                    "调整卡面",
                    fontSize = TypeScale.title,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "拖动移动，双指缩放",
                    fontSize = TypeScale.sub,
                    color = Color.White.copy(alpha = 0.6f)
                )

                Spacer(Modifier.height(26.dp))

                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(CARD_ASPECT)
                        .clip(ContShapes.of(Radius.pill))
                        .background(Color(0xFF15171A))
                        .onSizeChanged { frame = it }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val fw = size.width.toFloat()
                                val fh = size.height.toFloat()
                                if (fw <= 0f || fh <= 0f) return@detectTransformGestures
                                val next = (scale * zoom).coerceIn(1f, 5f)
                                val base = max(fw / source.width, fh / source.height)
                                val drawW = source.width * base * next
                                val drawH = source.height * base * next
                                val maxX = ((drawW - fw) / 2f).coerceAtLeast(0f)
                                val maxY = ((drawH - fh) / 2f).coerceAtLeast(0f)
                                scale = next
                                offset = Offset(
                                    (offset.x + pan.x).coerceIn(-maxX, maxX),
                                    (offset.y + pan.y).coerceIn(-maxY, maxY)
                                )
                            }
                        }
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        val fw = size.width
                        val fh = size.height
                        val base = max(fw / source.width, fh / source.height)
                        val drawW = source.width * base * scale
                        val drawH = source.height * base * scale
                        val left = (fw - drawW) / 2f + offset.x
                        val top = (fh - drawH) / 2f + offset.y
                        drawImage(
                            image = image,
                            dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                            dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1)),
                            filterQuality = FilterQuality.High
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))

                Text(
                    "框内的部分会成为卡面",
                    fontSize = TypeScale.caption,
                    color = Color.White.copy(alpha = 0.45f)
                )

                Spacer(Modifier.weight(1f))

                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 36.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "取消",
                        fontSize = TypeScale.body,
                        color = Color.White.copy(alpha = 0.75f),
                        modifier = Modifier
                            .clip(ContShapes.of(Radius.sm))
                            .clickable { onCancel() }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "完成",
                        fontSize = TypeScale.body,
                        fontWeight = FontWeight.Bold,
                        color = Primary,
                        modifier = Modifier
                            .clip(ContShapes.of(Radius.sm))
                            .clickable {
                                val fw = frame.width
                                val fh = frame.height
                                if (fw > 0 && fh > 0) {
                                    onConfirm(cropToBitmap(source, fw, fh, scale, offset))
                                } else {
                                    onCancel()
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

/**
 * 按显示时的同一套变换裁出 Bitmap。
 * 参数含义与上面 Canvas 完全一致，改一处必须同步另一处。
 */
private fun cropToBitmap(
    src: Bitmap,
    frameW: Int,
    frameH: Int,
    scale: Float,
    offset: Offset
): Bitmap {
    val out = Bitmap.createBitmap(frameW, frameH, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(out)
    val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    val base = max(frameW.toFloat() / src.width, frameH.toFloat() / src.height)
    val drawW = src.width * base * scale
    val drawH = src.height * base * scale
    val left = (frameW - drawW) / 2f + offset.x
    val top = (frameH - drawH) / 2f + offset.y
    canvas.drawBitmap(src, null, RectF(left, top, left + drawW, top + drawH), paint)
    return out
}
