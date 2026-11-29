package jr.brian.core.ui.focus

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import jr.brian.core.ui.theme.JarnGlideOmega
import jr.brian.core.ui.theme.JarnMotion
import jr.brian.core.ui.theme.LocalJarnColors
import jr.brian.core.ui.theme.LocalJarnMotion
import jr.brian.core.ui.theme.LocalJarnScreenActivation
import jr.brian.core.ui.theme.LocalJarnSwitchPulse
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** A move further than this many item sizes, such as a wrap or a letter jump, lands at once. */
private const val JARN_GLIDE_REACH = 2f
private const val JARN_GLIDE_SETTLED_PX = 0.5f
private const val JARN_GLIDE_SETTLED_PX_PER_SECOND = 5f
private const val NANOS_PER_SECOND = 1_000_000_000f
private const val MILLIS_PER_SECOND = 1000f

/** One edge of a gliding ring: how far it sits from where it is heading, and how fast it closes in. */
internal data class JarnGlideAxis(val offset: Float, val velocity: Float) {
    val isSettled: Boolean
        get() = abs(offset) < JARN_GLIDE_SETTLED_PX && abs(velocity) < JARN_GLIDE_SETTLED_PX_PER_SECOND
}

/**
 * [axis] after [seconds] of a critically damped spring at [omega] pulling its offset to zero. It
 * keeps its velocity when the offset jumps, so a ring retargeted every repeat moves steadily.
 */
internal fun jarnGlideStep(axis: JarnGlideAxis, seconds: Float, omega: Float): JarnGlideAxis {
    val decay = exp(-omega * seconds)
    val pull = axis.velocity + omega * axis.offset
    return JarnGlideAxis(
        offset = (axis.offset + pull * seconds) * decay,
        velocity = (axis.velocity - omega * seconds * pull) * decay,
    )
}

/** True when focus moving from [from] to [to] is a step to a near item, rather than a jump. */
internal fun jarnGlideReaches(from: Rect, to: Rect): Boolean {
    val across = abs(from.center.x - to.center.x) <= JARN_GLIDE_REACH * max(from.width, to.width)
    val down = abs(from.center.y - to.center.y) <= JARN_GLIDE_REACH * max(from.height, to.height)
    return across && down
}

/** Fades the ring at the pace of a focus change, at once under reduced motion. */
internal fun jarnGlidePresence(current: Float, showing: Boolean, seconds: Float, motion: JarnMotion): Float {
    val token = if (showing) motion.focusIn else motion.focusOut
    val target = if (showing) 1f else 0f
    if (token.durationMillis <= 0) return target
    val step = seconds * MILLIS_PER_SECOND / token.durationMillis
    return if (showing) minOf(current + step, target) else maxOf(current - step, target)
}

/**
 * One focus ring shared by a group of items, which slides from item to item instead of fading
 * out on one and in on the next. The ring moves with the same spring as scrolling, so while a
 * direction is held it stays level and the list flows under it. Steps further than two items,
 * and every step under reduced motion, land at once.
 */
@Stable
class JarnFocusGlide internal constructor(internal val shape: Shape) {
    internal var host: LayoutCoordinates? = null
    internal var target by mutableStateOf(Rect.Zero)
        private set
    internal var drift by mutableStateOf(Rect.Zero)
        private set
    internal var presence by mutableFloatStateOf(0f)
        private set
    internal var showing by mutableStateOf(false)
        private set

    private var owner: Any? = null
    private var awaitingBounds = false
    private var axes = Array(4) { JarnGlideAxis(0f, 0f) }

    internal val isMoving: Boolean
        get() = drift != Rect.Zero || presence != if (showing) 1f else 0f

    internal fun focus(item: Any, bounds: Rect?, motion: JarnMotion) {
        owner = item
        awaitingBounds = bounds == null
        if (bounds != null) land(bounds, motion)
    }

    internal fun owns(item: Any): Boolean = item === owner

    internal fun place(item: Any, bounds: Rect, motion: JarnMotion) {
        if (item !== owner) return
        if (awaitingBounds) {
            awaitingBounds = false
            land(bounds, motion)
        } else {
            target = bounds
        }
    }

    internal fun blur(item: Any) {
        if (item !== owner) return
        owner = null
        awaitingBounds = false
        showing = false
    }

    private fun land(bounds: Rect, motion: JarnMotion) {
        val glides = presence > 0f && !motion.reduced && jarnGlideReaches(target, bounds)
        val from = target.offsetBy(drift)
        axes = if (glides) {
            val gaps = floatArrayOf(
                from.left - bounds.left,
                from.top - bounds.top,
                from.right - bounds.right,
                from.bottom - bounds.bottom,
            )
            Array(4) { JarnGlideAxis(gaps[it], axes[it].velocity) }
        } else {
            Array(4) { JarnGlideAxis(0f, 0f) }
        }
        target = bounds
        drift = axes.toRect()
        showing = true
    }

    internal fun advance(seconds: Float, motion: JarnMotion) {
        axes = Array(4) { index ->
            val next = jarnGlideStep(axes[index], seconds, JarnGlideOmega)
            if (motion.reduced || next.isSettled) JarnGlideAxis(0f, 0f) else next
        }
        drift = axes.toRect()
        presence = jarnGlidePresence(presence, showing, seconds, motion)
    }

    private fun Array<JarnGlideAxis>.toRect() = Rect(this[0].offset, this[1].offset, this[2].offset, this[3].offset)
}

private fun Rect.offsetBy(edges: Rect) =
    Rect(left + edges.left, top + edges.top, right + edges.right, bottom + edges.bottom)

/** A glide whose ring takes [shape], the same one its items give [jarnInteractive]. */
@Composable
fun rememberJarnFocusGlide(shape: Shape): JarnFocusGlide = remember(shape) { JarnFocusGlide(shape) }

/** Draws [glide]'s ring over this container's content, clipped to its bounds. */
fun Modifier.jarnFocusGlideHost(glide: JarnFocusGlide): Modifier = this then GlideHostElement(glide)

/** Hands this item's ring to [glide]. The item uses [JarnFocusStyle.Glide], so it draws none of its own. */
fun Modifier.jarnFocusGlideItem(glide: JarnFocusGlide?): Modifier =
    if (glide == null) this else this then GlideItemElement(glide)

private data class GlideHostElement(val glide: JarnFocusGlide) : ModifierNodeElement<GlideHostNode>() {
    override fun create() = GlideHostNode(glide)

    override fun update(node: GlideHostNode) {
        node.glide = glide
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "jarnFocusGlideHost"
    }
}

private class GlideHostNode(var glide: JarnFocusGlide) :
    Modifier.Node(),
    DrawModifierNode,
    LayoutAwareModifierNode,
    CompositionLocalConsumerModifierNode {

    override fun onAttach() {
        coroutineScope.launch {
            while (isActive) {
                snapshotFlow { glide.isMoving }.first { it }
                var last = withFrameNanos { it }
                while (glide.isMoving) {
                    withFrameNanos { now ->
                        val scale = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
                        val seconds = (now - last) / NANOS_PER_SECOND / scale.coerceAtLeast(Float.MIN_VALUE)
                        glide.advance(seconds, currentValueOf(LocalJarnMotion))
                        last = now
                    }
                }
            }
        }
    }

    override fun onPlaced(coordinates: LayoutCoordinates) {
        glide.host = coordinates
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        val activation = currentValueOf(LocalJarnScreenActivation).value
        val presence = glide.presence
        if (presence <= 0f || activation <= 0f) return
        val colors = currentValueOf(LocalJarnColors)
        val pulse = currentValueOf(LocalJarnSwitchPulse)
        val ring = glide.target.offsetBy(glide.drift)
        val path = Path().apply {
            when (val outline = glide.shape.createOutline(ring.size, layoutDirection, this@draw)) {
                is Outline.Rectangle -> addRect(outline.rect)
                is Outline.Rounded -> addRoundRect(outline.roundRect)
                is Outline.Generic -> addPath(outline.path)
            }
        }
        clipRect {
            translate(ring.left, ring.top) {
                val alpha = presence * jarnRingAlpha(pulse, activation, ignoredPulse = -1)
                drawJarnRing(path, 1f, colors.focus, colors.focusGap, alpha, jarnRingSpread(pulse, activation, -1))
            }
        }
    }
}

private data class GlideItemElement(val glide: JarnFocusGlide) : ModifierNodeElement<GlideItemNode>() {
    override fun create() = GlideItemNode(glide)

    override fun update(node: GlideItemNode) {
        if (node.glide !== glide) node.glide.blur(node)
        node.glide = glide
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "jarnFocusGlideItem"
    }
}

private class GlideItemNode(var glide: JarnFocusGlide) :
    Modifier.Node(),
    FocusEventModifierNode,
    GlobalPositionAwareModifierNode,
    CompositionLocalConsumerModifierNode {

    private var coordinates: LayoutCoordinates? = null

    override fun onFocusEvent(focusState: FocusState) {
        if (focusState.isFocused) glide.focus(this, bounds(), currentValueOf(LocalJarnMotion)) else glide.blur(this)
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
        if (glide.owns(this)) bounds()?.let { glide.place(this, it, currentValueOf(LocalJarnMotion)) }
    }

    override fun onDetach() {
        coordinates = null
        glide.blur(this)
    }

    private fun bounds(): Rect? {
        val host = glide.host?.takeIf { it.isAttached } ?: return null
        val own = coordinates?.takeIf { it.isAttached } ?: return null
        return host.localBoundingBoxOf(own, clipBounds = false)
    }
}
