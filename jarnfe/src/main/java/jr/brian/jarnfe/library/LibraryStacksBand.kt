package jr.brian.jarnfe.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.theme.JarnTheme

/** The case band's height, the same on every spine and screen. */
internal const val STACKS_CASE_BAND_DP = 40f

/** The logo's box before it turns to run up the spine, and the band's inner padding. */
private const val CASE_LOGO_LONG_DP = 34f
private const val CASE_LOGO_SHORT_DP = 16f
private const val CASE_PADDING_DP = 3f
private const val CASE_NAME_SP = 9f
private const val CASE_NAME_TRACKING_EM = 0.04f
private const val CASE_LINE_ALPHA = 0.3f

/**
 * A spine's top band in its system's case style: [case] colours, and the system's [logoPath] if it
 * has one, upright when [logoUpright] instead of running up the spine. [forGame] is false on a
 * system's own spine, which has no cover to colour its body.
 */
@Immutable
internal data class StacksCaseBand(
    val case: JarnSystemCase,
    val logoPath: String?,
    val forGame: Boolean = true,
    val size: StacksItemSize? = null,
    val logoUpright: Boolean = false,
)

private const val TRANSLUCENT_EDGE_ALPHA = 0.12f
private const val CLEAR_SHEEN_ALPHA = 0.1f
private const val CLEAR_SHEEN_DP = 3f
private const val CLEAR_OUTLINE_ALPHA = 0.4f
private const val CARDBOARD_EDGE_ALPHA = 0.18f
private const val TRAY_EDGE_DP = 2f
private val ClearOutline = Color(0xFFE8EEF2)

/**
 * How the case's material finishes the spine body: a bright left edge on translucent plastic, a
 * sheen strip and a pale outline on clear plastic, dark edges on a printed box, nothing on solid
 * plastic, and a jewel case's dark tray along the right.
 */
internal fun Modifier.stacksCaseFinish(case: JarnSystemCase): Modifier = drawWithContent {
    drawContent()
    val hair = 1.dp.toPx()
    when (case.body) {
        JarnCaseBody.Opaque -> Unit
        JarnCaseBody.Translucent -> drawRect(Color.White.copy(alpha = TRANSLUCENT_EDGE_ALPHA), size = Size(hair, size.height))
        JarnCaseBody.Clear -> {
            drawRect(Color.White.copy(alpha = CLEAR_SHEEN_ALPHA), size = Size(CLEAR_SHEEN_DP.dp.toPx(), size.height))
            drawRect(ClearOutline.copy(alpha = CLEAR_OUTLINE_ALPHA), style = Stroke(hair))
        }
        JarnCaseBody.Cardboard -> {
            val edge = Color.Black.copy(alpha = CARDBOARD_EDGE_ALPHA)
            drawRect(edge, size = Size(hair, size.height))
            drawRect(edge, topLeft = Offset(size.width - hair, 0f), size = Size(hair, size.height))
        }
    }
    case.trayEdge?.let { tray ->
        val width = TRAY_EDGE_DP.dp.toPx()
        drawRect(tray, topLeft = Offset(size.width - width, 0f), size = Size(width, size.height))
    }
}

/**
 * The band at the top of a spine that looks like the system's real case: its colour, then the
 * system's logo tinted to the band's text colour, fitted into a 16 by 34dp box running up the
 * spine (or upright, see [StacksCaseBand.logoUpright]) and never scaled up. With no logo, one that fails to load, or a system that prefers its
 * short name (a logo too thin to read), it shows the short name.
 * A thin line under it marks where the case's band ends.
 */
@Composable
internal fun StacksCaseBandStrip(band: StacksCaseBand, heightDp: Float = STACKS_CASE_BAND_DP * band.case.bandScale) {
    val line = JarnTheme.colors.bg.copy(alpha = CASE_LINE_ALPHA)
    var logoFailed by remember(band.logoPath) { mutableStateOf(false) }
    Box(
        Modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .background(band.case.band)
            .drawBehind { drawLine(line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
            .padding(CASE_PADDING_DP.dp),
        contentAlignment = Alignment.Center,
    ) {
        val logo = band.logoPath?.takeUnless { it.isBlank() || logoFailed || band.case.prefersShort }
        if (logo != null) {
            StacksCaseLogo(logo, band.case, band.logoUpright, onFailed = { logoFailed = true })
        } else {
            StacksCaseName(band.case)
        }
    }
}

@Composable
private fun StacksCaseLogo(path: String, case: JarnSystemCase, upright: Boolean, onFailed: () -> Unit) {
    val context = LocalContext.current
    val logoBox = if (upright) {
        Modifier.size(CASE_LOGO_SHORT_DP.dp, CASE_LOGO_LONG_DP.dp)
    } else {
        Modifier.size(CASE_LOGO_LONG_DP.dp, CASE_LOGO_SHORT_DP.dp)
    }
    Box(if (upright) logoBox else Modifier.sideways().then(logoBox)) {
        AsyncImage(
            model = remember(path) { stillImageBuilder(context, path).build() },
            contentDescription = null,
            modifier = logoBox,
            contentScale = ContentScale.Inside,
            colorFilter = ColorFilter.tint(case.text),
            onError = { onFailed() },
        )
    }
}

@Composable
private fun StacksCaseName(case: JarnSystemCase) {
    JarnText(
        text = case.short,
        style = JarnTheme.baseType.captionStrong.copy(
            fontSize = CASE_NAME_SP.sp,
            lineHeight = CASE_NAME_SP.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = CASE_NAME_TRACKING_EM.em,
        ),
        color = case.text,
        maxLines = 1,
        modifier = Modifier.sideways(),
    )
}
