package jr.brian.jarnfe.library

/** Where the app's own system logos are bundled, the ones a player's or theme's logo replaces. */
internal const val BUNDLED_SYSTEM_LOGOS_PREFIX = "file:///android_asset/system_logos/"

private const val STACKS_BAND_MARKS_DIR = "file:///android_asset/stacks_band_logos"

/**
 * A compact mark cut from a system's bundled logo for the Stacks band, where the full wordmark
 * renders too small. [upright] marks stay upright instead of running up the spine (the N64 cube
 * would read as a Z on its side).
 */
internal data class StacksBandMark(val path: String, val upright: Boolean = false)

private val StacksBandMarks: Map<String, StacksBandMark> = buildMap {
    put("nds", StacksBandMark("$STACKS_BAND_MARKS_DIR/nds.svg"))
    StacksBandMark("$STACKS_BAND_MARKS_DIR/n3ds.svg").let { put("3ds", it); put("n3ds", it) }
    put("n64", StacksBandMark("$STACKS_BAND_MARKS_DIR/n64.svg", upright = true))
}

/**
 * The mark [systemId]'s Stacks band shows in place of [logoPath]: its compact mark when it has one
 * and [logoPath] is missing or the app's bundled logo. A player's or theme's own logo always stays.
 */
internal fun stacksBandMark(systemId: String, logoPath: String?): StacksBandMark? {
    val trimmed = StacksBandMarks[systemId.lowercase()]
    return when {
        trimmed != null && (logoPath.isNullOrBlank() || logoPath.startsWith(BUNDLED_SYSTEM_LOGOS_PREFIX)) -> trimmed
        logoPath.isNullOrBlank() -> null
        else -> StacksBandMark(logoPath)
    }
}

/** [systemId]'s band in its real case, with the mark from [stacksBandMark]. */
internal fun stacksCaseBand(systemId: String, logoPath: String?, forGame: Boolean = true): StacksCaseBand {
    val mark = stacksBandMark(systemId, logoPath)
    return StacksCaseBand(
        case = jarnSystemCase(systemId),
        logoPath = mark?.path,
        forGame = forGame,
        size = jarnCaseItemSize(jarnCaseSize(systemId)),
        logoUpright = mark?.upright == true,
    )
}
