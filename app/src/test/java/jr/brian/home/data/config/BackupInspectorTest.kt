package jr.brian.home.data.config

import jr.brian.core.model.Experience
import jr.brian.jarnfe.backup.JarnBackupArea
import jr.brian.jarnfe.backup.JarnBackupChange
import jr.brian.jarnfe.backup.JarnBackupProblem
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class BackupInspectorTest {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val current = JarngreiprConfig.CONFIG_VERSION

    private fun parse(text: String) = parseBackup(text, current) { json.decodeFromString(it) }

    private fun assertRejected(problem: JarnBackupProblem, text: String) {
        assertEquals(BackupParse.Rejected(problem), parse(text))
    }

    private fun valid(config: JarngreiprConfig = JarngreiprConfig()) = json.encodeToString(config)

    @Test
    fun `a real export is accepted`() {
        assertTrue(parse(valid()) is BackupParse.Ready)
    }

    @Test
    fun `an empty object is not a backup, so it can never reset settings`() {
        assertRejected(JarnBackupProblem.NotABackup, "{}")
        assertRejected(JarnBackupProblem.NotABackup, """{"unrelated":true}""")
    }

    @Test
    fun `junk and non objects are not backups`() {
        assertRejected(JarnBackupProblem.NotABackup, "not json")
        assertRejected(JarnBackupProblem.NotABackup, "[1,2,3]")
        assertRejected(JarnBackupProblem.NotABackup, "")
    }

    @Test
    fun `a version that is missing, text, or below one is rejected`() {
        assertRejected(JarnBackupProblem.NotABackup, """{"version":"44","ui":{}}""")
        assertRejected(JarnBackupProblem.NotABackup, """{"version":0,"ui":{}}""")
        assertRejected(JarnBackupProblem.NotABackup, """{"version":null,"ui":{}}""")
    }

    @Test
    fun `a newer schema is rejected before its contents are read`() {
        assertRejected(JarnBackupProblem.TooNew, """{"version":${current + 1}}""")
    }

    @Test
    fun `a missing section is damaged rather than reset to defaults`() {
        assertRejected(JarnBackupProblem.Damaged, """{"version":1,"ui":{},"app":{},"page":{},"feature":{}}""")
    }

    @Test
    fun `a section of the wrong shape is damaged`() {
        assertRejected(
            JarnBackupProblem.Damaged,
            """{"version":1,"ui":{"gridSettings":"x"},"app":{},"page":{},"feature":{},"system":{}}""",
        )
    }

    @Test
    fun `an oversized file is not read`() {
        assertNull(readBackupText(ByteArrayInputStream(ByteArray(11)), limit = 10))
        assertEquals("{}", readBackupText(ByteArrayInputStream("﻿{}".toByteArray()), limit = 10))
    }

    @Test
    fun `identical backups show no changes`() {
        val config = JarngreiprConfig(feature = FeatureConfig(jarnPinnedApps = listOf("a")))
        val preview = buildBackupPreview(config, config)
        assertEquals(0, preview.changeCount)
    }

    @Test
    fun `preview showings never show as a settings change`() {
        val now = JarngreiprConfig(feature = FeatureConfig(jarnPreview = JarnPreviewConfig(0, null, false)))
        val backup = JarngreiprConfig(feature = FeatureConfig(jarnPreview = JarnPreviewConfig(2, "3.1.0", true)))
        assertEquals(0, buildBackupPreview(backup, now).changeCount)
    }

    @Test
    fun `a different app names choice shows as a look change`() {
        val now = JarngreiprConfig(
            feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(appNamesVisible = true)),
        )
        val backup = JarngreiprConfig(
            feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(appNamesVisible = false)),
        )
        val look = buildBackupPreview(backup, now).items.first { it.area == JarnBackupArea.Look }
        assertEquals(JarnBackupChange.Replaces, look.change)
    }

    @Test
    fun `a backup without app names shows the current choice as staying`() {
        val now = JarngreiprConfig(
            feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(hintsVisible = true, appNamesVisible = false)),
        )
        val backup = JarngreiprConfig(
            feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(hintsVisible = true)),
        )
        val look = buildBackupPreview(backup, now).items.first { it.area == JarnBackupArea.Look }
        assertEquals(JarnBackupChange.Same, look.change)
    }

    @Test
    fun `a different undo countdown choice shows as a look change`() {
        val now = JarngreiprConfig(
            feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(undoCountdownVisible = true)),
        )
        val backup = JarngreiprConfig(
            feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(undoCountdownVisible = false)),
        )
        val look = buildBackupPreview(backup, now).items.first { it.area == JarnBackupArea.Look }
        assertEquals(JarnBackupChange.Replaces, look.change)
    }

    @Test
    fun `a backup without undo countdown shows the current choice as staying`() {
        val now = JarngreiprConfig(
            feature = FeatureConfig(
                jarnDisplay = JarnDisplayConfig(hintsVisible = true, undoCountdownVisible = false),
            ),
        )
        val backup = JarngreiprConfig(
            feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(hintsVisible = true)),
        )
        val look = buildBackupPreview(backup, now).items.first { it.area == JarnBackupArea.Look }
        assertEquals(JarnBackupChange.Same, look.change)
    }

    @Test
    fun `fields an older backup lacks are shown as staying`() {
        val now = JarngreiprConfig(
            feature = FeatureConfig(
                jarnPinnedApps = listOf("a"),
                jarnLook = "ember",
                experience = Experience.JarnFE.name,
                libraryFolders = listOf(LibraryFolderConfig("tree")),
            ),
        )
        val old = JarngreiprConfig(version = 30)
        val items = buildBackupPreview(old, now).items.associateBy { it.area }
        assertEquals(JarnBackupChange.NotIncluded, items.getValue(JarnBackupArea.PinnedApps).change)
        assertEquals(JarnBackupChange.NotIncluded, items.getValue(JarnBackupArea.Look).change)
        assertEquals(JarnBackupChange.NotIncluded, items.getValue(JarnBackupArea.GameFolders).change)
        assertFalse(buildBackupPreview(old, now).leavesJarnFe)
    }

    @Test
    fun `a different Now shortcut choice shows as a look change, and a missing one as staying`() {
        val now = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(randomVisible = true)))
        val off = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(randomVisible = false)))
        val older = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = JarnDisplayConfig()))
        val look = { backup: JarngreiprConfig -> buildBackupPreview(backup, now).items.first { it.area == JarnBackupArea.Look } }
        assertEquals(JarnBackupChange.Replaces, look(off).change)
        assertEquals(JarnBackupChange.Same, look(older).change)
    }

    @Test
    fun `a hidden Now page part shows as a look change, and a missing one as staying`() {
        val now = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(gameCountVisible = true)))
        val off = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(gameCountVisible = false)))
        val older = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = JarnDisplayConfig()))
        val look = { backup: JarngreiprConfig -> buildBackupPreview(backup, now).items.first { it.area == JarnBackupArea.Look } }
        assertEquals(JarnBackupChange.Replaces, look(off).change)
        assertEquals(JarnBackupChange.Same, look(older).change)
    }

    @Test
    fun `a hidden game row shows as a look change, and a missing one as staying`() {
        val now = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(gameRowVisible = true)))
        val off = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(gameRowVisible = false)))
        val older = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = JarnDisplayConfig()))
        val look = { backup: JarngreiprConfig -> buildBackupPreview(backup, now).items.first { it.area == JarnBackupArea.Look } }
        assertEquals(JarnBackupChange.Replaces, look(off).change)
        assertEquals(JarnBackupChange.Same, look(older).change)
    }

    @Test
    fun `a hidden system background shows as a look change, and a missing one as staying`() {
        val now = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(systemBackgroundVisible = true)))
        val off = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(systemBackgroundVisible = false)))
        val older = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = JarnDisplayConfig()))
        val look = { backup: JarngreiprConfig -> buildBackupPreview(backup, now).items.first { it.area == JarnBackupArea.Look } }
        assertEquals(JarnBackupChange.Replaces, look(off).change)
        assertEquals(JarnBackupChange.Same, look(older).change)
    }

    @Test
    fun `a backup that changes matching shows the look as replaced`() {
        val now = JarngreiprConfig(feature = FeatureConfig(jarnMatchCommandPanel = false))
        val backup = JarngreiprConfig(feature = FeatureConfig(jarnMatchCommandPanel = true))
        val items = buildBackupPreview(backup, now).items.associateBy { it.area }
        assertEquals(JarnBackupChange.Replaces, items.getValue(JarnBackupArea.Look).change)
        assertEquals(JarnBackupChange.Same, items.getValue(JarnBackupArea.OtherSettings).change)
    }

    @Test
    fun `a backup that changes matching fonts shows the look as replaced`() {
        val now = JarngreiprConfig(feature = FeatureConfig(jarnMatchCommandPanelFonts = false))
        val backup = JarngreiprConfig(feature = FeatureConfig(jarnMatchCommandPanelFonts = true))
        val items = buildBackupPreview(backup, now).items.associateBy { it.area }
        assertEquals(JarnBackupChange.Replaces, items.getValue(JarnBackupArea.Look).change)
        assertEquals(JarnBackupChange.Same, items.getValue(JarnBackupArea.OtherSettings).change)
    }

    @Test
    fun `only a backup that answers the fonts prompt here shows the look as replaced`() {
        val unanswered = JarngreiprConfig(feature = FeatureConfig(jarnFontsPromptShown = false))
        val answered = JarngreiprConfig(feature = FeatureConfig(jarnFontsPromptShown = true))
        val look = { backup: JarngreiprConfig, now: JarngreiprConfig ->
            buildBackupPreview(backup, now).items.first { it.area == JarnBackupArea.Look }.change
        }
        assertEquals(JarnBackupChange.Replaces, look(answered, unanswered))
        assertEquals(JarnBackupChange.Same, look(unanswered, answered))
        assertEquals(JarnBackupChange.Same, look(answered, answered))
    }

    @Test
    fun `a backup without matching fonts keeps the current choice`() {
        val now = JarngreiprConfig(feature = FeatureConfig(jarnLook = "ember", jarnMatchCommandPanelFonts = true))
        val backup = JarngreiprConfig(feature = FeatureConfig(jarnLook = "ember"))
        val look = buildBackupPreview(backup, now).items.first { it.area == JarnBackupArea.Look }
        assertEquals(JarnBackupChange.Same, look.change)
    }

    @Test
    fun `a backup without matching keeps the current choice`() {
        val now = JarngreiprConfig(
            feature = FeatureConfig(jarnLook = "ember", jarnMatchCommandPanel = true),
        )
        val backup = JarngreiprConfig(feature = FeatureConfig(jarnLook = "ember"))
        val look = buildBackupPreview(backup, now).items.first { it.area == JarnBackupArea.Look }
        assertEquals(JarnBackupChange.Same, look.change)
    }

    @Test
    fun `counts and added game folders are reported`() {
        val now = JarngreiprConfig(
            feature = FeatureConfig(
                dock = DockConfig(apps = listOf("a")),
                libraryFolders = listOf(LibraryFolderConfig("kept")),
            ),
        )
        val backup = JarngreiprConfig(
            feature = FeatureConfig(
                dock = DockConfig(apps = listOf("a", "b")),
                libraryFolders = listOf(LibraryFolderConfig("kept"), LibraryFolderConfig("new")),
            ),
        )
        val items = buildBackupPreview(backup, now).items.associateBy { it.area }
        val dock = items.getValue(JarnBackupArea.Dock)
        assertEquals(JarnBackupChange.Replaces, dock.change)
        assertEquals(1, dock.currentCount)
        assertEquals(2, dock.backupCount)
        assertEquals(JarnBackupChange.Adds(1), items.getValue(JarnBackupArea.GameFolders).change)
    }

    @Test
    fun `a game folder given a system in the backup shows as replaced`() {
        fun preview(backupFolder: LibraryFolderConfig) = buildBackupPreview(
            JarngreiprConfig(feature = FeatureConfig(libraryFolders = listOf(backupFolder))),
            JarngreiprConfig(feature = FeatureConfig(libraryFolders = listOf(LibraryFolderConfig("kept")))),
        ).items.first { it.area == JarnBackupArea.GameFolders }.change

        assertEquals(JarnBackupChange.Replaces, preview(LibraryFolderConfig("kept", systemId = "switch", exclusive = true)))
        assertEquals(JarnBackupChange.Same, preview(LibraryFolderConfig("kept")))
    }

    @Test
    fun `a backup that returns to Classic is flagged`() {
        val now = JarngreiprConfig(feature = FeatureConfig(experience = Experience.JarnFE.name))
        val backup = JarngreiprConfig(feature = FeatureConfig(experience = Experience.Classic.name))
        assertTrue(buildBackupPreview(backup, now).leavesJarnFe)
    }

    @Test
    fun `a different bottom screen wallpaper shows the wallpaper as replaced`() {
        val now = JarngreiprConfig(feature = FeatureConfig(jarnWallpaperScreens = JarnWallpaperScreensConfig(true, null)))
        val backup = JarngreiprConfig(
            feature = FeatureConfig(jarnWallpaperScreens = JarnWallpaperScreensConfig(false, "file:///b.gif")),
        )
        val items = buildBackupPreview(backup, now).items.associateBy { it.area }
        assertEquals(JarnBackupChange.Replaces, items.getValue(JarnBackupArea.Wallpaper).change)
        assertEquals(JarnBackupChange.Same, items.getValue(JarnBackupArea.OtherSettings).change)
        assertEquals(1, buildBackupPreview(backup, now).imageReferenceCount)
    }

    @Test
    fun `a backup without per screen wallpapers keeps the current choice`() {
        val now = JarngreiprConfig(
            feature = FeatureConfig(jarnWallpaperScreens = JarnWallpaperScreensConfig(false, "file:///b.gif")),
        )
        val items = buildBackupPreview(JarngreiprConfig(), now).items.associateBy { it.area }
        assertEquals(JarnBackupChange.Same, items.getValue(JarnBackupArea.Wallpaper).change)
    }

    @Test
    fun `image references are counted once`() {
        val backup = JarngreiprConfig(
            ui = UiConfig(wallpaper = WallpaperConfig(activeUri = "a", savedImageUri = "a")),
        )
        assertEquals(1, buildBackupPreview(backup, JarngreiprConfig()).imageReferenceCount)
    }

    @Test
    fun `credentials never appear in the preview or the parsed result`() {
        val secret = "hunter2-secret"
        val scraper = ScraperConfig(
            screenScraperDevId = secret,
            screenScraperDevPassword = secret,
            screenScraperUserId = secret,
            screenScraperUserPassword = secret,
            steamGridDbApiKey = secret,
        )
        val backup = JarngreiprConfig(feature = FeatureConfig(romSearch = RomSearchConfig(scraper = scraper)))
        val preview = buildBackupPreview(backup, JarngreiprConfig())
        assertFalse(preview.toString().contains(secret))
        assertFalse(parse(valid(backup)).toString().contains(secret))
        val item = preview.items.first { it.area == JarnBackupArea.Scraper }
        assertEquals("credentials alone are not a visible change", JarnBackupChange.Same, item.change)
    }

    private fun withChoices(emulators: Map<String, String>?) = JarngreiprConfig(
        feature = FeatureConfig(romSearch = RomSearchConfig(gameEmulatorMap = emulators, systemEmulatorMap = emulators)),
    )

    @Test
    fun `a backup without emulator choices keeps the current ones`() {
        val now = withChoices(mapOf("snes/a.sfc" to "com.retroarch"))
        val items = buildBackupPreview(withChoices(null), now).items.associateBy { it.area }
        assertEquals(JarnBackupChange.Same, items.getValue(JarnBackupArea.OtherSettings).change)
    }

    @Test
    fun `a backup with different emulator choices shows other settings as replaced`() {
        val now = withChoices(mapOf("snes/a.sfc" to "com.retroarch"))
        val backup = withChoices(mapOf("snes/a.sfc" to "com.snes9x"))
        val items = buildBackupPreview(backup, now).items.associateBy { it.area }
        assertEquals(JarnBackupChange.Replaces, items.getValue(JarnBackupArea.OtherSettings).change)
    }

    private fun withHiddenGames(games: List<String>?) = JarngreiprConfig(system = SystemConfig(hiddenGames = games))

    @Test
    fun `a backup without hidden games leaves them alone`() {
        val now = withHiddenGames(listOf("gba/a.gba"))
        val items = buildBackupPreview(withHiddenGames(null), now).items.associateBy { it.area }
        assertEquals(JarnBackupChange.NotIncluded, items.getValue(JarnBackupArea.HiddenGames).change)
        assertEquals(JarnBackupChange.Same, items.getValue(JarnBackupArea.OtherSettings).change)
    }

    @Test
    fun `a backup with other hidden games replaces them`() {
        val now = withHiddenGames(listOf("gba/a.gba"))
        val item = buildBackupPreview(withHiddenGames(listOf("gba/a.gba", "snes/b.sfc")), now)
            .items.first { it.area == JarnBackupArea.HiddenGames }
        assertEquals(JarnBackupChange.Replaces, item.change)
        assertEquals(2, item.backupCount)
        assertEquals(1, item.currentCount)
    }

    @Test
    fun `hidden games in another order are the same`() {
        val item = buildBackupPreview(withHiddenGames(listOf("b", "a")), withHiddenGames(listOf("a", "b")))
            .items.first { it.area == JarnBackupArea.HiddenGames }
        assertEquals(JarnBackupChange.Same, item.change)
    }

    private fun withSorts(sorts: Map<String, String>?) = JarngreiprConfig(feature = FeatureConfig(jarnSystemSorts = sorts))

    @Test
    fun `a backup without game sorts keeps the current ones`() {
        val items = buildBackupPreview(withSorts(null), withSorts(mapOf("snes" to "LastPlayed"))).items
        assertEquals(JarnBackupChange.Same, items.first { it.area == JarnBackupArea.OtherSettings }.change)
    }

    @Test
    fun `a backup with other game sorts shows other settings as replaced`() {
        val backup = withSorts(mapOf("snes" to "Name"))
        val items = buildBackupPreview(backup, withSorts(mapOf("snes" to "LastPlayed"))).items
        assertEquals(JarnBackupChange.Replaces, items.first { it.area == JarnBackupArea.OtherSettings }.change)
    }
}
