package jr.brian.home.data.config

import jr.brian.core.ui.motion.JarnPageTransition
import jr.brian.core.ui.theme.JarnSwitchCue
import jr.brian.frontend.look.JarnBrowseView
import jr.brian.frontend.look.JarnContinuePlaying
import jr.brian.frontend.look.JarnCoverGlow
import jr.brian.frontend.look.JarnDisplayPrefs
import jr.brian.frontend.look.JarnPlayingDim
import jr.brian.frontend.look.JarnSpotlightPreview
import jr.brian.frontend.look.JarnTapControl
import jr.brian.frontend.look.JarnTabFocus
import jr.brian.frontend.look.JarnVideoFit

/** Jarn FE display choices to and from a backup. A null field keeps the current value. */
internal fun JarnDisplayPrefs.toConfig() = JarnDisplayConfig(
    systemTileScale = systemTileScale,
    gameTileScale = gameTileScale,
    hintsVisible = hintsVisible,
    buttonHaptics = buttonHaptics,
    tapControl = tapControl.id,
    appNamesVisible = appNamesVisible,
    undoCountdownVisible = undoCountdownVisible,
    switchCue = switchCue.id,
    systemView = systemView.id,
    gameView = gameView.id,
    pageTransition = pageTransition.id,
    systemNamesVisible = systemNamesVisible,
    randomVisible = randomVisible,
    lastPlayedVisible = lastPlayedVisible,
    systemLogoVisible = systemLogoVisible,
    gameCountVisible = gameCountVisible,
    lastPlayedTextVisible = lastPlayedTextVisible,
    gameRowVisible = gameRowVisible,
    systemBackgroundVisible = systemBackgroundVisible,
    playingScreenVisible = playingScreenVisible,
    playingDim = playingDim.id,
    playingScreenOff = playingScreenOff,
    videoPreviews = videoPreviews,
    videoPreviewSound = videoPreviewSound,
    videoFit = videoFit.id,
    pauseOnBatterySaver = pauseOnBatterySaver,
    tabFocus = tabFocus.id,
    librarySectionOrder = librarySectionOrder,
    deckTabOrder = deckTabOrder,
    stickMute = stickMute,
    coverGlow = coverGlow.id,
    continuePlaying = continuePlaying.id,
    systemFocusBorderOff = systemFocusBorderOff.sorted(),
    gameFocusBorderOff = gameFocusBorderOff.sorted(),
    spotlightVisible = spotlightVisible,
    spotlightPreview = spotlightPreview.id,
    spotlightArtView = spotlightArtView,
    idleMotion = idleMotion,
    layoutCompanion = layoutCompanion,
    collectionsInSystems = collectionsInSystems,
)

internal fun JarnDisplayConfig.applyTo(current: JarnDisplayPrefs) = current.copy(
    systemTileScale = systemTileScale ?: current.systemTileScale,
    gameTileScale = gameTileScale ?: current.gameTileScale,
    hintsVisible = hintsVisible ?: current.hintsVisible,
    buttonHaptics = buttonHaptics ?: current.buttonHaptics,
    tapControl = JarnTapControl.fromId(tapControl) ?: current.tapControl,
    appNamesVisible = appNamesVisible ?: current.appNamesVisible,
    undoCountdownVisible = undoCountdownVisible ?: current.undoCountdownVisible,
    switchCue = switchCue?.let(JarnSwitchCue::fromId) ?: current.switchCue,
    systemView = systemView?.let(JarnBrowseView::fromId) ?: current.systemView,
    gameView = gameView?.let(JarnBrowseView::fromId) ?: current.gameView,
    pageTransition = pageTransition?.let(JarnPageTransition::fromId) ?: current.pageTransition,
    systemNamesVisible = systemNamesVisible ?: current.systemNamesVisible,
    randomVisible = randomVisible ?: current.randomVisible,
    lastPlayedVisible = lastPlayedVisible ?: current.lastPlayedVisible,
    systemLogoVisible = systemLogoVisible ?: current.systemLogoVisible,
    gameCountVisible = gameCountVisible ?: current.gameCountVisible,
    lastPlayedTextVisible = lastPlayedTextVisible ?: current.lastPlayedTextVisible,
    gameRowVisible = gameRowVisible ?: current.gameRowVisible,
    systemBackgroundVisible = systemBackgroundVisible ?: current.systemBackgroundVisible,
    playingScreenVisible = playingScreenVisible ?: current.playingScreenVisible,
    playingDim = JarnPlayingDim.fromId(playingDim) ?: current.playingDim,
    playingScreenOff = playingScreenOff ?: current.playingScreenOff,
    videoPreviews = videoPreviews ?: current.videoPreviews,
    videoPreviewSound = videoPreviewSound ?: current.videoPreviewSound,
    videoFit = JarnVideoFit.fromId(videoFit) ?: current.videoFit,
    pauseOnBatterySaver = pauseOnBatterySaver ?: current.pauseOnBatterySaver,
    tabFocus = JarnTabFocus.fromId(tabFocus) ?: current.tabFocus,
    librarySectionOrder = librarySectionOrder ?: current.librarySectionOrder,
    deckTabOrder = deckTabOrder ?: current.deckTabOrder,
    stickMute = stickMute ?: current.stickMute,
    coverGlow = JarnCoverGlow.fromId(coverGlow) ?: current.coverGlow,
    continuePlaying = JarnContinuePlaying.fromId(continuePlaying) ?: current.continuePlaying,
    systemFocusBorderOff = systemFocusBorderOff?.toSet() ?: current.systemFocusBorderOff,
    gameFocusBorderOff = gameFocusBorderOff?.toSet() ?: current.gameFocusBorderOff,
    spotlightVisible = spotlightVisible ?: current.spotlightVisible,
    spotlightPreview = JarnSpotlightPreview.fromId(spotlightPreview) ?: current.spotlightPreview,
    spotlightArtView = spotlightArtView ?: current.spotlightArtView,
    idleMotion = idleMotion ?: current.idleMotion,
    layoutCompanion = layoutCompanion ?: current.layoutCompanion,
    collectionsInSystems = collectionsInSystems ?: current.collectionsInSystems,
)
