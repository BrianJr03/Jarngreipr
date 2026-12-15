package jr.brian.frontend.look

import jr.brian.core.ui.motion.JarnPageTransition
import jr.brian.core.ui.theme.JarnSwitchCue

/** Which physical screen keeps the controller after a touch. [FollowNoTap] leaves it where X put it. */
enum class JarnTapControl(val id: String) {
    FollowTap("follow"),
    FollowNoTap("follow_no_tap"),
    AlwaysTop("top"),
    AlwaysBottom("bottom"),
    ;

    companion object {
        fun fromId(id: String?): JarnTapControl? = entries.firstOrNull { it.id == id }
    }
}

/** How long the bottom screen's Now Playing waits before it dims. [seconds] is null for never. */
enum class JarnPlayingDim(val id: String, val seconds: Int?) {
    TenSeconds("10s", 10),
    ThirtySeconds("30s", 30),
    OneMinute("1m", 60),
    FiveMinutes("5m", 300),
    Never("never", null),
    ;

    companion object {
        fun fromId(id: String?): JarnPlayingDim? = entries.firstOrNull { it.id == id }
    }
}

/** How a game's video preview meets its frame. [Fit] shows the whole video over blurred art. */
enum class JarnVideoFit(val id: String) {
    Fit("fit"),
    Crop("crop"),
    ;

    companion object {
        fun fromId(id: String?): JarnVideoFit? = entries.firstOrNull { it.id == id }
    }
}

/** Which tab switches move focus from a tab strip into the new tab's content. */
enum class JarnTabFocus(val id: String) {
    Shoulders("shoulders"),
    Dpad("dpad"),
    Both("both"),
    Neither("neither"),
    ;

    companion object {
        fun fromId(id: String?): JarnTabFocus? = entries.firstOrNull { it.id == id }
    }
}

/** The light from the focused cover. [Full] fills the screen and adapts the header text to it. */
enum class JarnCoverGlow(val id: String) {
    Off("off"),
    Full("full"),
    ;

    companion object {
        fun fromId(id: String?): JarnCoverGlow? = entries.firstOrNull { it.id == id }
    }
}

/** How the Library shows the last played game. [Off] hides it; layouts keep their header band. */
enum class JarnContinuePlaying(val id: String) {
    Large("large"),
    Compact("compact"),
    Off("off"),
    ;

    companion object {
        fun fromId(id: String?): JarnContinuePlaying? = entries.firstOrNull { it.id == id }
    }
}

/** What Spotlight shows behind a game on the top screen. [Video] plays its preview, always muted. */
enum class JarnSpotlightPreview(val id: String) {
    Video("video"),
    Art("art"),
    ;

    companion object {
        fun fromId(id: String?): JarnSpotlightPreview? = entries.firstOrNull { it.id == id }
    }
}

/** Jarn FE display choices. The defaults match how Jarn FE looked before they existed. */
data class JarnDisplayPrefs(
    val systemTileScale: Float = DEFAULT_TILE_SCALE,
    val gameTileScale: Float = DEFAULT_TILE_SCALE,
    val hintsVisible: Boolean = true,
    val buttonHaptics: Boolean = true,
    val tapControl: JarnTapControl = JarnTapControl.FollowTap,
    val appNamesVisible: Boolean = true,
    val undoCountdownVisible: Boolean = true,
    val switchCue: JarnSwitchCue = JarnSwitchCue.Pulse,
    val systemView: JarnBrowseView = JarnBrowseView.Grid,
    val gameView: JarnBrowseView = JarnBrowseView.Grid,
    val pageTransition: JarnPageTransition = JarnPageTransition.JarnSlide,
    val systemNamesVisible: Boolean = true,
    val randomVisible: Boolean = true,
    val lastPlayedVisible: Boolean = true,
    val systemLogoVisible: Boolean = true,
    val gameCountVisible: Boolean = true,
    val lastPlayedTextVisible: Boolean = true,
    val gameRowVisible: Boolean = true,
    val systemBackgroundVisible: Boolean = true,
    val playingScreenVisible: Boolean = true,
    val playingDim: JarnPlayingDim = JarnPlayingDim.ThirtySeconds,
    val playingScreenOff: Boolean = false,
    val videoPreviews: Boolean = false,
    val videoPreviewSound: Boolean = false,
    val videoFit: JarnVideoFit = JarnVideoFit.Fit,
    val pauseOnBatterySaver: Boolean = true,
    val tabFocus: JarnTabFocus = JarnTabFocus.Both,
    /** Library tab ids in the player's order. Empty keeps the built-in order. */
    val librarySectionOrder: List<String> = emptyList(),
    /** Bottom screen tab ids in the player's order. Empty keeps the built-in order. */
    val deckTabOrder: List<String> = emptyList(),
    /** L3 and R3 mute jingles and music instead of swapping the screens. */
    val stickMute: Boolean = false,
    val coverGlow: JarnCoverGlow = JarnCoverGlow.Off,
    val continuePlaying: JarnContinuePlaying = JarnContinuePlaying.Large,
    /** Layout ids whose system cards draw no focus border. Empty keeps the border everywhere. */
    val systemFocusBorderOff: Set<String> = emptySet(),
    /** Layout ids whose game covers and rows draw no focus border. Empty keeps the border everywhere. */
    val gameFocusBorderOff: Set<String> = emptySet(),
    /** The top screen previews the bottom screen's focused app or game while the bottom one has input. */
    val spotlightVisible: Boolean = true,
    val spotlightPreview: JarnSpotlightPreview = JarnSpotlightPreview.Video,
    /** Spotlight shows only the art or video, with no details or dim. Holding Select switches it. */
    val spotlightArtView: Boolean = false,
    /** Layouts may move gently while idle (a cover's bob, a drifting glow, a panning backdrop). */
    val idleMotion: Boolean = true,
    /** Now on the bottom screen shows the active layout's own companion, when that layout has one. */
    val layoutCompanion: Boolean = false,
    /** The player's own collections show as tiles after the systems on the Library's Systems tab. */
    val collectionsInSystems: Boolean = false,
) {
    fun systemFocusBorder(layoutId: String): Boolean = layoutId !in systemFocusBorderOff

    fun gameFocusBorder(layoutId: String): Boolean = layoutId !in gameFocusBorderOff

    fun withSystemFocusBorder(layoutId: String, on: Boolean): JarnDisplayPrefs =
        copy(systemFocusBorderOff = systemFocusBorderOff.toggled(layoutId, on))

    fun withGameFocusBorder(layoutId: String, on: Boolean): JarnDisplayPrefs =
        copy(gameFocusBorderOff = gameFocusBorderOff.toggled(layoutId, on))

    /** Forgets a deleted layout, so a new one that reuses its id starts with both borders on. */
    fun withoutLayout(layoutId: String): JarnDisplayPrefs =
        copy(systemFocusBorderOff = systemFocusBorderOff - layoutId, gameFocusBorderOff = gameFocusBorderOff - layoutId)

    fun coerced(): JarnDisplayPrefs = copy(
        systemTileScale = coercedScale(systemTileScale),
        gameTileScale = coercedScale(gameTileScale),
    )

    private fun Set<String>.toggled(layoutId: String, on: Boolean): Set<String> = if (on) this - layoutId else this + layoutId

    companion object {
        const val DEFAULT_TILE_SCALE = 1f
        const val MIN_TILE_SCALE = 0.75f
        const val MAX_TILE_SCALE = 1.5f
        const val TILE_SCALE_STEPS = 15

        /** A hand-edited backup can hold NaN, which coerceIn would keep. */
        private fun coercedScale(scale: Float): Float =
            if (scale.isNaN()) DEFAULT_TILE_SCALE else scale.coerceIn(MIN_TILE_SCALE, MAX_TILE_SCALE)
    }
}
