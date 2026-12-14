package com.qingjizhang.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.constrainHeight
import com.qingjizhang.app.ui.theme.AppMotionLevel
import com.qingjizhang.app.ui.theme.LocalAppMotion
import com.qingjizhang.app.ui.theme.Radius
import kotlin.math.roundToInt

@Composable
fun AccountDeck(
    ids: List<Long>,
    selectedId: Long?,
    modifier: Modifier = Modifier,
    content: @Composable (Long, Dp, Modifier) -> Unit
) {
    val motion = LocalAppMotion.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val desired = remember(ids, selectedId, maxWidth) {
            DeckGeometry.frame(ids, selectedId, maxWidth.value, Radius.card.value)
        }
        var origin by remember { mutableStateOf(desired) }
        var destination by remember { mutableStateOf(desired) }
        var extractingId by remember { mutableStateOf<Long?>(null) }
        val progress = remember { Animatable(1f) }

        LaunchedEffect(desired, motion.level) {
            if (desired == destination && progress.value == 1f) return@LaunchedEffect
            var current = DeckGeometry.interpolate(origin, destination, progress.value, extractingId)
            val extracting = desired.selectedId?.takeIf { it != destination.selectedId }
            if (extracting != null && progress.value == 1f) {
                val pose = current.cards[extracting]
                if (pose != null) {
                    current = current.copy(cards = current.cards + (extracting to pose.copy(
                        maskTop = pose.top,
                        maskBottom = pose.top + pose.visibleHeight,
                        maskInset = 0f,
                        maskRadius = 0f
                    )))
                }
            }
            origin = current
            destination = desired
            extractingId = extracting
            progress.snapTo(0f)
            val timing = when (motion.level) {
                AppMotionLevel.Off -> snap<Float>()
                AppMotionLevel.Lite -> tween(durationMillis = 200)
                else -> tween(durationMillis = 760, easing = CubicBezierEasing(.24f, .65f, .2f, 1f))
            }
            progress.animateTo(1f, timing)
        }

        fun poseFor(id: Long): DeckCardPose {
            val target = destination.cards[id] ?: desired.cards.getValue(id)
            return DeckGeometry.pose(origin.cards[id] ?: target, target, progress.value, id == extractingId)
        }

        Layout(
            modifier = Modifier.fillMaxWidth().clipToBounds(),
            content = {
                ids.forEach { id ->
                    key(id) {
                        Box(Modifier.graphicsLayer {
                            val pose = poseFor(id)
                            clip = true
                            shape = DeckClipShape(pose.maskTop, pose.maskBottom, pose.maskInset, pose.maskRadius)
                        }) {
                            content(id, desired.cardHeight.dp, Modifier.graphicsLayer {
                                val pose = poseFor(id)
                                translationX = pose.horizontal * density
                                translationY = pose.top * density
                                clip = true
                                shape = DeckClipShape(0f, desired.cardHeight, pose.inset, Radius.card.value)
                            })
                        }
                    }
                }
            }
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            val stageHeight = desired.stageHeight.dp.roundToPx().coerceAtLeast(0)
            val placeables = measurables.map { it.measure(Constraints.fixed(width, stageHeight)) }
            val height = origin.height + (destination.height - origin.height) * progress.value
            layout(width, constraints.constrainHeight((height * density).roundToInt().coerceAtLeast(0))) {
                placeables.forEachIndexed { index, placeable ->
                    placeable.place(0, 0, zIndex = if (ids[index] == selectedId) ids.size.toFloat() else index.toFloat())
                }
            }
        }
    }
}

private data class DeckClipShape(
    val top: Float,
    val bottom: Float,
    val inset: Float,
    val radius: Float
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val side = (inset * density.density).coerceIn(0f, size.width / 2f)
        val upper = (top * density.density).coerceIn(0f, size.height)
        val lower = (bottom * density.density).coerceIn(upper, size.height)
        return Outline.Rounded(RoundRect(
            rect = Rect(side, upper, size.width - side, lower),
            cornerRadius = CornerRadius(radius * density.density)
        ))
    }
}
