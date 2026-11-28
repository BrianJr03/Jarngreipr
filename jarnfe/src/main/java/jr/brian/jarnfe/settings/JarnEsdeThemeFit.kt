package jr.brian.jarnfe.settings

import androidx.annotation.DrawableRes
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.theme.JarnCautionColor
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.R
import jr.brian.jarnfe.themes.EsdeThemeFit

/** At least this share of a theme's parts came over: a green check. */
internal const val ESDE_FIT_GOOD_PERCENT = 85

/** At least this share, and below [ESDE_FIT_GOOD_PERCENT]: a yellow info. Below it: a red info. */
internal const val ESDE_FIT_PARTIAL_PERCENT = 60

private val FitIconSize = 18.dp

/**
 * How well a theme fits, each with its own icon, words and description, so the row never relies
 * on color alone: a check for [Good], and the same info icon for the other two, told apart by text.
 */
internal enum class EsdeFitLevel(
    @param:DrawableRes val icon: Int,
    @param:PluralsRes val text: Int,
    @param:StringRes val description: Int,
) {
    Good(R.drawable.ic_jarn_check, R.plurals.jarnfe_esde_fit_good, R.string.jarnfe_esde_fit_good_description),
    Partial(R.drawable.ic_jarn_info, R.plurals.jarnfe_esde_fit_partial, R.string.jarnfe_esde_fit_partial_description),
    Poor(R.drawable.ic_jarn_info, R.plurals.jarnfe_esde_fit_poor, R.string.jarnfe_esde_fit_poor_description),
}

/** The level for the share that came over, by exact share (84.9% is still yellow). Null with no parts to count. */
internal val EsdeThemeFit.level: EsdeFitLevel?
    get() = when {
        total <= 0 -> null
        cameOver * 100L >= ESDE_FIT_GOOD_PERCENT * total.toLong() -> EsdeFitLevel.Good
        cameOver * 100L >= ESDE_FIT_PARTIAL_PERCENT * total.toLong() -> EsdeFitLevel.Partial
        else -> EsdeFitLevel.Poor
    }

/** The row's supporting line, like "26 of 37 came over, some need a fix". */
@Composable
internal fun EsdeThemeFit.supportingText(): String? {
    val level = level ?: return null
    return pluralStringResource(level.text, cameOver, cameOver, total)
}

@Composable
internal fun EsdeThemeFitIcon(level: EsdeFitLevel, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(level.icon),
        contentDescription = stringResource(level.description),
        colorFilter = ColorFilter.tint(level.color()),
        modifier = modifier.size(FitIconSize),
    )
}

@Composable
private fun EsdeFitLevel.color(): Color = when (this) {
    EsdeFitLevel.Good -> JarnTheme.colors.success
    EsdeFitLevel.Partial -> JarnCautionColor
    EsdeFitLevel.Poor -> JarnTheme.colors.danger
}
