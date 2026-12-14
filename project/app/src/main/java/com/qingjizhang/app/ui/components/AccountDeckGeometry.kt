package com.qingjizhang.app.ui.components

internal data class DeckCardPose(
    val top: Float,
    val horizontal: Float = 0f,
    val inset: Float = 0f,
    val maskTop: Float = 0f,
    val maskBottom: Float,
    val maskInset: Float = 0f,
    val maskRadius: Float = 0f,
    val visibleHeight: Float
)

internal data class DeckFrame(
    val cards: Map<Long, DeckCardPose>,
    val height: Float,
    val stageHeight: Float,
    val cardHeight: Float,
    val selectedId: Long?
)

internal object DeckGeometry {
    fun cardHeight(width: Float): Float = (width.coerceAtLeast(0f) * .59f).coerceAtMost(206f)

    fun step(width: Float): Float = (width * .21f).coerceIn(55f, 74f)

    fun frame(ids: List<Long>, selectedId: Long?, width: Float, corner: Float = 24f): DeckFrame {
        val selected = selectedId?.takeIf { it in ids }
        val cardHeight = cardHeight(width)
        val step = step(width)
        if (ids.isEmpty()) return DeckFrame(emptyMap(), 0f, 0f, cardHeight, null)
        val rest = ids.filter { it != selected }
        val fanHeight = (ids.size - 1) * step + cardHeight
        val stackTop = cardHeight + 25f
        val compactHeight = if (ids.size > 1) stackTop + (ids.size - 2) * 12f + 58f else cardHeight
        val stageHeight = maxOf(fanHeight, compactHeight)
        val height = when {
            selected == null -> fanHeight
            rest.isEmpty() -> cardHeight
            else -> stackTop + (rest.size - 1) * 12f + 58f
        }
        val restOrder = rest.withIndex().associate { it.value to it.index }
        val cards = ids.mapIndexed { index, id ->
            val isOpen = selected == id
            val restIndex = restOrder[id] ?: 0
            val isHead = restIndex == rest.lastIndex
            val top = when {
                selected == null -> index * step
                isOpen -> 0f
                else -> stackTop + restIndex * 12f
            }
            id to DeckCardPose(
                top = top,
                inset = if (selected != null && !isOpen) 7f + (rest.lastIndex - restIndex) * 3f else 0f,
                maskTop = if (selected != null && !isOpen) stackTop else 0f,
                maskBottom = if (selected != null && !isOpen) height else stageHeight,
                maskInset = if (selected != null && !isOpen) 7f else 0f,
                maskRadius = if (selected != null && !isOpen) corner else 0f,
                visibleHeight = when {
                    isOpen -> cardHeight
                    selected == null -> if (index == ids.lastIndex) cardHeight else step
                    isHead -> 58f
                    else -> 12f
                }
            )
        }.toMap()
        return DeckFrame(cards, height, stageHeight, cardHeight, selected)
    }

    fun pose(from: DeckCardPose, to: DeckCardPose, progress: Float, extracting: Boolean): DeckCardPose {
        val fraction = progress.coerceIn(0f, 1f)
        if (fraction == 0f) return from
        if (fraction == 1f) return to
        fun mix(start: Float, end: Float, amount: Float = fraction) = start + (end - start) * amount
        val pathFraction = if (fraction < .7f) fraction / .7f else (fraction - .7f) / .3f
        return DeckCardPose(
            top = if (!extracting) mix(from.top, to.top)
                else if (fraction < .7f) mix(from.top, -8f, pathFraction)
                else mix(-8f, to.top, pathFraction),
            horizontal = if (!extracting) mix(from.horizontal, to.horizontal)
                else if (fraction < .7f) mix(from.horizontal, 8f, pathFraction)
                else mix(8f, to.horizontal, pathFraction),
            inset = mix(from.inset, to.inset),
            maskTop = mix(from.maskTop, to.maskTop, if (extracting) (fraction / .7f).coerceAtMost(1f) else fraction),
            maskBottom = mix(from.maskBottom, to.maskBottom, if (extracting) (fraction / .7f).coerceAtMost(1f) else fraction),
            maskInset = mix(from.maskInset, to.maskInset, if (extracting) (fraction / .7f).coerceAtMost(1f) else fraction),
            maskRadius = mix(from.maskRadius, to.maskRadius, if (extracting) (fraction / .7f).coerceAtMost(1f) else fraction),
            visibleHeight = mix(from.visibleHeight, to.visibleHeight)
        )
    }

    fun interpolate(from: DeckFrame, to: DeckFrame, progress: Float, extractingId: Long?): DeckFrame {
        val fraction = progress.coerceIn(0f, 1f)
        if (fraction == 1f) return to
        val cards = to.cards.mapValues { (id, target) ->
            pose(from.cards[id] ?: target, target, fraction, id == extractingId)
        }
        return to.copy(cards = cards, height = from.height + (to.height - from.height) * fraction)
    }
}
