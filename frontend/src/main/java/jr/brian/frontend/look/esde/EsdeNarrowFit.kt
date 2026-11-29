package jr.brian.frontend.look.esde

import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemeRect

private const val MIN_SIDE = 0.01f

/**
 * Narrow layers made to sit right: a part the narrow block leaves where the wide layout had it,
 * while its frame (a cabinet, a TV) moved or changed size, moves and scales with that frame so it
 * stays in the frame's hole. A video no frame holds is kept on the screen.
 */
internal fun List<ThemeLayer>.fittedToNarrow(wide: List<ThemeLayer>): List<ThemeLayer> {
    val wideById = wide.associateBy { it.id }
    val wideFrames = wide.overlayFrameIds().mapNotNull { wideById[it] }
    val narrowFrames = overlayFrameIds()
    val narrowById = associateBy { it.id }
    return map { layer ->
        val followed = if (wideById[layer.id] == layer) layer.followingFrame(wideFrames, narrowById) else null
        when {
            followed != null -> followed
            layer is ThemeLayer.Video && narrowFrames.none { id -> narrowById[id]?.let(layer::isFramedBy) == true } ->
                layer.copy(rect = layer.rect.clippedToScreen())
            else -> layer
        }
    }
}

/** This layer moved with the first wide frame holding it whose narrow rect differs, or null. */
private fun ThemeLayer.followingFrame(wideFrames: List<ThemeLayer>, narrowById: Map<String, ThemeLayer>): ThemeLayer? {
    if (isBackdrop()) return null
    val (from, to) = wideFrames.filter { isFramedBy(it) }.firstNotNullOfOrNull { frame ->
        narrowById[frame.id]?.rect?.takeIf { it != frame.rect }?.let { frame.rect to it }
    } ?: return null
    val scaleX = to.width / from.width
    val scaleY = to.height / from.height
    val width = rect.width * scaleX
    val height = rect.height * scaleY
    val left = to.left() + (rect.left() - from.left()) * scaleX
    val top = to.top() + (rect.top() - from.top()) * scaleY
    return withRect(rect.copy(x = left + rect.originX * width, y = top + rect.originY * height, width = width, height = height))
}

/** The part of this rect on the screen, keeping its origin. */
internal fun ThemeRect.clippedToScreen(): ThemeRect {
    val left = left().coerceIn(0f, 1f)
    val top = top().coerceIn(0f, 1f)
    val width = ((left() + width).coerceIn(0f, 1f) - left).coerceAtLeast(MIN_SIDE)
    val height = ((top() + height).coerceIn(0f, 1f) - top).coerceAtLeast(MIN_SIDE)
    if (left == left() && top == top() && width == this.width && height == this.height) return this
    return copy(x = left + originX * width, y = top + originY * height, width = width, height = height)
}
