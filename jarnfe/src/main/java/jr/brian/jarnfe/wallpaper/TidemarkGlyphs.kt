package jr.brian.jarnfe.wallpaper

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path

private const val CROSS_REACH = 0.8f
private const val TRIANGLE_SIDE_X = 0.866f
private const val TRIANGLE_TOP_Y = -0.9f
private const val TRIANGLE_BASE_Y = 0.6f
private const val SQUARE_REACH = 0.78f
private const val CIRCLE_RADIUS = 0.9f

private const val LETTER_TOP = -0.85f
private const val LETTER_BOTTOM = 0.85f
private const val LETTER_MIDDLE = 0f
private const val A_FOOT_X = 0.7f
private const val A_BAR_X = 0.45f
private const val A_BAR_Y = 0.25f
private const val B_STEM_X = -0.55f
private const val B_UPPER_END_X = 0.05f
private const val B_LOWER_END_X = 0.1f
private const val B_BOWL_RADIUS = 0.425f
private const val X_REACH = 0.65f
private const val Y_ARM_X = 0.7f
private const val HALF_TURN_DEGREES = 180f
private const val UP_DEGREES = 270f

/** Unit marks centered on the origin, built once and scaled to each cell's size when drawn. */
private val TidemarkPaths: Array<Path> = Array(TidemarkScene.KIND_COUNT) { kind ->
    Path().apply {
        when (kind) {
            TidemarkScene.KIND_CROSS -> addCross(CROSS_REACH, CROSS_REACH)
            TidemarkScene.KIND_TRIANGLE -> {
                moveTo(0f, TRIANGLE_TOP_Y)
                lineTo(TRIANGLE_SIDE_X, TRIANGLE_BASE_Y)
                lineTo(-TRIANGLE_SIDE_X, TRIANGLE_BASE_Y)
                close()
            }
            TidemarkScene.KIND_SQUARE ->
                addRect(-SQUARE_REACH, -SQUARE_REACH, SQUARE_REACH, SQUARE_REACH, Path.Direction.CW)
            TidemarkScene.KIND_CIRCLE -> addCircle(0f, 0f, CIRCLE_RADIUS, Path.Direction.CW)
            TidemarkScene.KIND_A -> addLetterA()
            TidemarkScene.KIND_B -> addLetterB()
            TidemarkScene.KIND_X -> addCross(X_REACH, LETTER_BOTTOM)
            else -> addLetterY()
        }
    }
}

private fun Path.addCross(reachX: Float, reachY: Float) {
    moveTo(-reachX, -reachY)
    lineTo(reachX, reachY)
    moveTo(-reachX, reachY)
    lineTo(reachX, -reachY)
}

private fun Path.addLetterA() {
    moveTo(-A_FOOT_X, LETTER_BOTTOM)
    lineTo(0f, LETTER_TOP)
    lineTo(A_FOOT_X, LETTER_BOTTOM)
    moveTo(-A_BAR_X, A_BAR_Y)
    lineTo(A_BAR_X, A_BAR_Y)
}

private fun Path.addLetterB() {
    moveTo(B_STEM_X, LETTER_BOTTOM)
    lineTo(B_STEM_X, LETTER_TOP)
    lineTo(B_UPPER_END_X, LETTER_TOP)
    addBowl(B_UPPER_END_X, LETTER_TOP)
    lineTo(B_STEM_X, LETTER_MIDDLE)
    moveTo(B_UPPER_END_X, LETTER_MIDDLE)
    lineTo(B_LOWER_END_X, LETTER_MIDDLE)
    addBowl(B_LOWER_END_X, LETTER_MIDDLE)
    lineTo(B_STEM_X, LETTER_BOTTOM)
}

/** A half circle bulging right, from its top at ([x], [top]) down to the point below it. */
private fun Path.addBowl(x: Float, top: Float) {
    arcTo(
        x - B_BOWL_RADIUS,
        top,
        x + B_BOWL_RADIUS,
        top + 2 * B_BOWL_RADIUS,
        UP_DEGREES,
        HALF_TURN_DEGREES,
        false,
    )
}

private fun Path.addLetterY() {
    moveTo(-Y_ARM_X, LETTER_TOP)
    lineTo(0f, LETTER_MIDDLE)
    lineTo(Y_ARM_X, LETTER_TOP)
    moveTo(0f, LETTER_MIDDLE)
    lineTo(0f, LETTER_BOTTOM)
}

internal fun tidemarkOutlinePaint() = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeCap = Paint.Cap.ROUND
    strokeJoin = Paint.Join.ROUND
}

internal fun drawTidemarkGlyph(
    canvas: Canvas,
    kind: Int,
    x: Float,
    y: Float,
    half: Float,
    stroke: Float,
    paint: Paint,
) {
    paint.strokeWidth = stroke / half
    val checkpoint = canvas.save()
    canvas.translate(x, y)
    canvas.scale(half, half)
    canvas.drawPath(TidemarkPaths[kind], paint)
    canvas.restoreToCount(checkpoint)
}
