package jr.brian.core.ui.focus

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.theme.JARN_PULSE_RING_EXTRA
import jr.brian.core.ui.theme.JarnFocusMaxReach
import jr.brian.core.ui.theme.JarnPulseExtra
import jr.brian.core.ui.theme.JarnSwitchPulse
import jr.brian.core.ui.theme.LocalJarnColors
import jr.brian.core.ui.theme.LocalJarnFocusFloatAllowed
import jr.brian.core.ui.theme.LocalJarnMotion
import jr.brian.core.ui.theme.LocalJarnScreenActivation
import jr.brian.core.ui.theme.LocalJarnSwitchPulse
import jr.brian.core.ui.theme.LocalJarnTouchMode
import jr.brian.core.ui.theme.jarnPulseAdmitsFocus
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

internal val JarnFocusRingWidth = 3.dp
internal val JarnFocusGapWidth = 2.dp
private const val JarnFocusLandingSpread = 1.4f

/** Never above 1, so a focused or pressed item stays inside its own bounds. */
internal fun jarnPressScale(pressScale: Float, pressProgress: Float): Float =
    (1f + (pressScale - 1f) * pressProgress).coerceAtMost(1f)

/**
 * [ScaleBorder] and [FloatBorder] act like [Scale] and [Float] and add a thin border outside the
 * item, past a small gap, so focus never relies on a color change. [Border] keeps that border
 * without moving the item, and hides it while [LocalJarnTouchMode] says touch is driving the
 * screen. [Glide] items leave their ring to an enclosing [jarnFocusGlideHost], which slides one
 * ring between them.
 */
enum class JarnFocusStyle { Ring, Scale, Float, ScaleBorder, FloatBorder, Border, Glide }

private val JarnFocusStyle.holdsSize: Boolean
    get() = this == JarnFocusStyle.Ring || this == JarnFocusStyle.Glide || this == JarnFocusStyle.Border

private val JarnFocusStyle.floats: Boolean
    get() = this == JarnFocusStyle.Float || this == JarnFocusStyle.FloatBorder

private val JarnFocusStyle.bordered: Boolean
    get() = this == JarnFocusStyle.ScaleBorder || this == JarnFocusStyle.FloatBorder || this == JarnFocusStyle.Border

/** Only [JarnFocusStyle.Border] gives way to touch; the other styles look the same either way. */
internal fun jarnFocusBorderShown(style: JarnFocusStyle, touchMode: Boolean): Boolean =
    style.bordered && !(touchMode && style == JarnFocusStyle.Border)

private const val JarnFocusScale = 1.08f

/** Under the 20dp focus edge, so a scaled item always clears the edges bring-into-view leaves. */
internal val JarnFocusMaxGrowth = 10.dp

/** Classic's float, with a smaller lift so a tile stays within 15dp of its slot while scrolling. */
internal val JarnFocusLift = 6.dp
internal val JarnFocusFloatAmplitude = 3.dp
internal val JarnFocusFloatMaxGrowth = 6.dp
private const val JarnFocusFloatPeriodMs = 1800
private const val JarnFocusFloatSettleMs = 180

internal val JarnFocusBorderWidth = 2.5.dp
internal val JarnFocusBorderGap = 1.5.dp

/**
 * How far a focused bordered item's border can reach past each side of its bounds, in dp.
 * [innerGap] is the clear space between the item's own scaled edge and the inside of the border.
 */
data class JarnFocusReach(val sides: Float, val top: Float, val bottom: Float, val innerGap: Float)

/** The same corners, pushed out by [amount], so the border stays concentric with the art. */
private fun RoundRect.grownBy(amount: Float): RoundRect = RoundRect(
    left = left - amount,
    top = top - amount,
    right = right + amount,
    bottom = bottom + amount,
    topLeftCornerRadius = topLeftCornerRadius.grownBy(amount),
    topRightCornerRadius = topRightCornerRadius.grownBy(amount),
    bottomRightCornerRadius = bottomRightCornerRadius.grownBy(amount),
    bottomLeftCornerRadius = bottomLeftCornerRadius.grownBy(amount),
)

private fun CornerRadius.grownBy(amount: Float): CornerRadius =
    if (x <= 0f && y <= 0f) this else CornerRadius(x + amount, y + amount)

/**
 * The worst case for an item [widthDp] by [heightDp] in [style]: full growth, the float at its
 * highest and lowest, and the border scaled with the item. Spacing at least this wide keeps the
 * border clear of neighbors and of the screen edge.
 */
fun jarnFocusBorderReach(
    widthDp: Float,
    heightDp: Float,
    style: JarnFocusStyle = JarnFocusStyle.FloatBorder,
): JarnFocusReach {
    val floats = style.floats
    val maxGrowth = if (floats) JarnFocusFloatMaxGrowth.value else JarnFocusMaxGrowth.value
    val maxSide = maxOf(widthDp, heightDp)
    val scale = if (maxSide > 0f && !style.holdsSize) minOf(JarnFocusScale, 1f + 2f * maxGrowth / maxSide) else 1f
    val growth = (scale - 1f) * maxSide / 2f
    val border = (JarnFocusBorderGap.value + JarnFocusBorderWidth.value) * scale
    val highest = if (floats) JarnFocusLift.value + JarnFocusFloatAmplitude.value else 0f
    val lowest = if (floats) JarnFocusLift.value - JarnFocusFloatAmplitude.value else 0f
    return JarnFocusReach(
        sides = growth + border,
        top = growth + highest + border,
        bottom = growth - lowest + border,
        innerGap = JarnFocusBorderGap.value * scale,
    )
}

/** Large items grow by less, so no side ever moves past [maxGrowthPx]. */
internal fun jarnFocusScale(
    style: JarnFocusStyle,
    focusProgress: Float,
    activation: Float,
    maxSidePx: Int,
    maxGrowthPx: Float,
): Float {
    if (style.holdsSize || maxSidePx <= 0) return 1f
    val target = minOf(JarnFocusScale, 1f + 2f * maxGrowthPx / maxSidePx)
    return 1f + (target - 1f) * focusProgress * activation
}

internal fun jarnFocusFloatOffset(
    style: JarnFocusStyle,
    floatPhase: Float,
    focusProgress: Float,
    activation: Float,
    liftPx: Float,
    amplitudePx: Float,
): Float {
    if (!style.floats) return 0f
    return (-liftPx + amplitudePx * floatPhase) * focusProgress * activation
}

/** Extra scale for a switch pulse, limited so the tile stays within [reachLimitPx] of its slot. */
internal fun jarnPulseScale(
    style: JarnFocusStyle,
    overshoot: Float,
    focusProgress: Float,
    baseScale: Float,
    maxSidePx: Int,
    translationPx: Float,
    extraPx: Float,
    reachLimitPx: Float,
): Float {
    if (style.holdsSize || maxSidePx <= 0) return 0f
    val reach = (baseScale - 1f) * maxSidePx / 2f + abs(translationPx)
    val extra = minOf(extraPx * overshoot * focusProgress, reachLimitPx - reach).coerceAtLeast(0f)
    return 2f * extra / maxSidePx
}

fun Modifier.jarnFocus(
    shape: Shape,
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
    style: JarnFocusStyle = JarnFocusStyle.Ring,
): Modifier = this then JarnFocusElement(shape, interactionSource, enabled, style)

private data class JarnFocusElement(
    val shape: Shape,
    val interactionSource: InteractionSource,
    val enabled: Boolean,
    val style: JarnFocusStyle,
) : ModifierNodeElement<JarnFocusNode>() {
    override fun create() = JarnFocusNode(shape, interactionSource, enabled, style)

    override fun update(node: JarnFocusNode) = node.update(shape, interactionSource, enabled, style)

    override fun InspectorInfo.inspectableProperties() {
        name = "jarnFocus"
        properties["shape"] = shape
        properties["enabled"] = enabled
    }
}

private class JarnFocusNode(
    private var shape: Shape,
    private var interactionSource: InteractionSource,
    private var enabled: Boolean,
    style: JarnFocusStyle,
) : Modifier.Node(), LayoutModifierNode, DrawModifierNode, CompositionLocalConsumerModifierNode {

    private val focusProgress = Animatable(0f)
    private val pressProgress = Animatable(0f)
    private val floatPhase = Animatable(0f)
    private var floatJob: Job? = null
    private var isFocused by mutableStateOf(false)
    private var style by mutableStateOf(style)
    private var activePresses = 0
    private var interactionJob: Job? = null
    private var ignoredPulse = -1

    private var maxSidePx = 0
    private var cachedPath: Path? = null
    private var cachedSize = Size.Unspecified
    private var cachedDirection: LayoutDirection? = null
    private var cachedDensity = 0f

    private val layerBlock: GraphicsLayerScope.() -> Unit = {
        val activation = currentValueOf(LocalJarnScreenActivation).value
        val maxGrowth = if (style.floats) JarnFocusFloatMaxGrowth else JarnFocusMaxGrowth
        val growth = jarnFocusScale(style, focusProgress.value, activation, maxSidePx, maxGrowth.toPx())
        val lift = jarnFocusFloatOffset(
            style = style,
            floatPhase = floatPhase.value,
            focusProgress = focusProgress.value,
            activation = activation,
            liftPx = JarnFocusLift.toPx(),
            amplitudePx = JarnFocusFloatAmplitude.toPx(),
        )
        val scale = currentScale() * (growth + pulseGrowth(growth, lift))
        scaleX = scale
        scaleY = scale
        translationY = lift
    }

    /** Bordered items skip the pulse growth, so the border keeps the spacing [jarnFocusBorderReach] promises. */
    private fun GraphicsLayerScope.pulseGrowth(growth: Float, lift: Float): Float {
        if (focusProgress.value <= 0f || style.bordered) return 0f
        return jarnPulseScale(
            style = style,
            overshoot = currentValueOf(LocalJarnSwitchPulse).overshootFor(ignoredPulse),
            focusProgress = focusProgress.value,
            baseScale = growth,
            maxSidePx = maxSidePx,
            translationPx = lift,
            extraPx = JarnPulseExtra.toPx(),
            reachLimitPx = JarnFocusMaxReach.toPx(),
        )
    }

    override val shouldAutoInvalidate: Boolean = false

    fun update(shape: Shape, interactionSource: InteractionSource, enabled: Boolean, style: JarnFocusStyle) {
        this.style = style
        val shapeChanged = this.shape != shape
        this.shape = shape
        this.enabled = enabled
        if (shapeChanged) {
            cachedPath = null
            invalidateDraw()
        }
        if (this.interactionSource != interactionSource) {
            this.interactionSource = interactionSource
            if (isAttached) observeInteractions()
        }
        if (!enabled) settlePress()
    }

    override fun onAttach() {
        observeInteractions()
    }

    override fun onDetach() {
        interactionJob = null
        floatJob = null
        isFocused = false
        activePresses = 0
    }

    override fun onReset() {
        coroutineScope.launch {
            focusProgress.snapTo(0f)
            pressProgress.snapTo(0f)
            floatPhase.snapTo(0f)
        }
    }

    private fun observeInteractions() {
        interactionJob?.cancel()
        interactionJob = coroutineScope.launch {
            interactionSource.interactions.collect(::onInteraction)
        }
    }

    private fun onInteraction(interaction: Interaction) {
        when (interaction) {
            is FocusInteraction.Focus -> animateFocus(true)
            is FocusInteraction.Unfocus -> animateFocus(false)
            is PressInteraction.Press -> if (enabled) {
                activePresses++
                animatePress()
            }
            is PressInteraction.Release, is PressInteraction.Cancel -> if (activePresses > 0) {
                activePresses--
                animatePress()
            }
        }
    }

    private fun animateFocus(focused: Boolean) {
        val arrived = focused && !isFocused
        isFocused = focused
        if (arrived) JarnHaptics.onFocusArrived(currentValueOf(LocalView))
        if (focused) notePulseOnFocus()
        updateFloat(focused)
        val motion = currentValueOf(LocalJarnMotion)
        val token = if (focused) motion.focusIn else motion.focusOut
        coroutineScope.launch {
            focusProgress.animateTo(if (focused) 1f else 0f, token.spec())
        }
    }

    /** A pulse belongs to the item holding focus at the switch, never to one moved to later. */
    private fun notePulseOnFocus() {
        val pulse = currentValueOf(LocalJarnSwitchPulse)
        val admitted = jarnPulseAdmitsFocus(SystemClock.uptimeMillis() - pulse.startedAtMillis)
        ignoredPulse = if (admitted) -1 else pulse.generation
    }

    private fun updateFloat(focused: Boolean) {
        floatJob?.cancel()
        floatJob = null
        if (!focused || !style.floats) return
        floatJob = coroutineScope.launch {
            snapshotFlow {
                currentValueOf(LocalJarnFocusFloatAllowed).value &&
                    currentValueOf(LocalJarnScreenActivation).value > 0f
            }.distinctUntilChanged().collectLatest { allowed ->
                if (allowed) {
                    floatPhase.animateTo(-1f, tween(JarnFocusFloatPeriodMs / 2, easing = FastOutSlowInEasing))
                    floatPhase.animateTo(
                        targetValue = 1f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(JarnFocusFloatPeriodMs, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse,
                        ),
                    )
                } else {
                    floatPhase.animateTo(0f, tween(JarnFocusFloatSettleMs))
                }
            }
        }
    }

    private fun animatePress() {
        val token = currentValueOf(LocalJarnMotion).press
        val target = if (activePresses > 0) 1f else 0f
        coroutineScope.launch { pressProgress.animateTo(target, token.spec()) }
    }

    private fun settlePress() {
        if (activePresses == 0) return
        activePresses = 0
        animatePress()
    }

    private fun currentScale(): Float =
        jarnPressScale(currentValueOf(LocalJarnMotion).pressScale, pressProgress.value)

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        maxSidePx = maxOf(placeable.width, placeable.height)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0, zIndex = if (isFocused) 1f else 0f, layerBlock = layerBlock)
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        val progress = focusProgress.value
        if (style == JarnFocusStyle.Ring && (isFocused || progress > 0f)) drawIndicator(progress)
        if (isFocused || progress > 0f) {
            if (jarnFocusBorderShown(style, currentValueOf(LocalJarnTouchMode).value)) drawBorder(progress)
        }
    }

    /** Outside the item past a gap, so it never covers the art, and only on the active screen. */
    private fun DrawScope.drawBorder(progress: Float) {
        val alpha = progress * currentValueOf(LocalJarnScreenActivation).value
        if (alpha <= 0f) return
        val width = JarnFocusBorderWidth.toPx()
        val inset = JarnFocusBorderGap.toPx() + width / 2f
        val path = Path().apply {
            when (val outline = shape.createOutline(size, layoutDirection, this@drawBorder)) {
                is Outline.Rectangle -> addRect(outline.rect.inflate(inset))
                is Outline.Rounded -> addRoundRect(outline.roundRect.grownBy(inset))
                is Outline.Generic -> addRect(outline.bounds.inflate(inset))
            }
        }
        drawPath(path, currentValueOf(LocalJarnColors).focus, alpha, Stroke(width = width))
    }

    /** The ring exists only on the active screen, and settles as that screen takes control. */
    private fun DrawScope.drawIndicator(progress: Float) {
        val activation = currentValueOf(LocalJarnScreenActivation).value
        if (activation <= 0f) return
        val colors = currentValueOf(LocalJarnColors)
        val pulse = currentValueOf(LocalJarnSwitchPulse)
        val spread = jarnRingSpread(pulse, activation, ignoredPulse)
        val alpha = progress * jarnRingAlpha(pulse, activation, ignoredPulse)
        drawJarnRing(outlinePath(), currentScale(), colors.focus, colors.focusGap, alpha, spread)
    }

    private fun DrawScope.outlinePath(): Path {
        cachedPath?.let { path ->
            if (cachedSize == size && cachedDirection == layoutDirection && cachedDensity == density) return path
        }
        val path = Path().apply {
            when (val outline = shape.createOutline(size, layoutDirection, this@outlinePath)) {
                is Outline.Rectangle -> addRect(outline.rect)
                is Outline.Rounded -> addRoundRect(outline.roundRect)
                is Outline.Generic -> addPath(outline.path)
            }
        }
        cachedPath = path
        cachedSize = size
        cachedDirection = layoutDirection
        cachedDensity = density
        return path
    }
}

/** A switch pulse widens the ring, otherwise it spreads while its screen is still taking control. */
internal fun jarnRingSpread(pulse: JarnSwitchPulse, activation: Float, ignoredPulse: Int): Float =
    if (pulse.enabled) {
        1f + JARN_PULSE_RING_EXTRA * pulse.ringExtraFor(ignoredPulse)
    } else {
        1f + (1f - activation) * JarnFocusLandingSpread
    }

internal fun jarnRingAlpha(pulse: JarnSwitchPulse, activation: Float, ignoredPulse: Int): Float =
    activation * if (pulse.enabled) pulse.ringFadeFor(ignoredPulse) else 1f

/** Clipped to the item's shape, so the ring can't reach a neighbor or be cut off by one. */
internal fun DrawScope.drawJarnRing(path: Path, scale: Float, ring: Color, gap: Color, alpha: Float, spread: Float) {
    val ringStroke = 2f * JarnFocusRingWidth.toPx() * spread / scale
    val gapStroke = ringStroke + 2f * JarnFocusGapWidth.toPx() * spread / scale
    withTransform({
        scale(scale, scale, center)
        clipPath(path, ClipOp.Intersect)
    }) {
        drawPath(path, gap, alpha, Stroke(width = gapStroke, join = StrokeJoin.Round))
        drawPath(path, ring, alpha, Stroke(width = ringStroke, join = StrokeJoin.Round))
    }
}
