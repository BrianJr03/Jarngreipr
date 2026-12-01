package jr.brian.home.esde.util

import android.content.Context
import android.content.pm.PackageManager
import io.mockk.every
import io.mockk.mockk
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Peanuts Native is Banana Native's Switch build. Both open `.nup`, so each
 * must stay on its own system.
 */
class PeanutsNativeEmulatorTest {

    @Test
    fun `Peanuts Native uses its Launch alias and game path extra`() {
        val spec = EmulatorRegistry.resolve(PEANUTS)!!
        assertEquals(PEANUTS, spec.packageName)
        assertEquals("Peanuts Native", spec.displayName)
        assertEquals("$PEANUTS.Launch", spec.activityName)
        assertEquals(RomLaunchContract.PathExtra("game"), spec.launchContract)
        assertEquals(listOf("nup", "titleid"), spec.extensions)
    }

    @Test
    fun `Peanuts Native is not mistaken for the Banana Native test build`() {
        assertEquals(PEANUTS, EmulatorRegistry.resolve(PEANUTS)!!.packageName)
        assertEquals(BANANA_TEST, EmulatorRegistry.resolve(BANANA_TEST)!!.packageName)
    }

    @Test
    fun `nup files go to Peanuts on switch and Banana on switch2`() {
        val context = contextWithInstalled(PEANUTS, BANANA)
        assertEquals(
            listOf(PEANUTS),
            EmulatorRegistry.candidatesForExtension(context, "nup", "switch").map { it.packageName },
        )
        assertEquals(
            listOf(BANANA),
            EmulatorRegistry.candidatesForExtension(context, "nup", "switch2").map { it.packageName },
        )
    }

    @Test
    fun `switch system offers Peanuts Native path, URI and title ID commands`() {
        val options = EsdeCommandLauncher.getCompatibleEmulatorsFromSystem(
            contextWithInstalled(PEANUTS), "switch", File("/nonexistent/es_systems.xml"),
        )
        assertEquals(
            listOf("Peanuts Native", "Peanuts Native (URI)", "Peanuts Native (Title ID)"),
            options.map { it.displayName },
        )
        assertEquals(listOf(null, null, "titleid"), options.map { it.requiredExtension })
    }

    @Test
    fun `switch picker keeps other Switch emulators and drops Banana Native`() {
        val options = compatibleEmulators(
            contextWithInstalled(PEANUTS, BANANA, EDEN), "switch", "nup",
        )
        assertEquals(setOf(PEANUTS), options.map { it.packageName }.toSet())
        val nsp = compatibleEmulators(contextWithInstalled(PEANUTS, EDEN), "switch", "nsp")
        assertEquals(listOf(PEANUTS, EDEN), nsp.map { it.packageName }.distinct())
    }

    @Test
    fun `titleid files route to the Peanuts title_id command`() {
        assertEquals(
            "%EMULATOR_PEANUTS-NATIVE% %EXTRA_title_id%=%INJECT%=%ROM%",
            EsdeCommandLauncher.builtinIdCommand("switch", PEANUTS, "titleid"),
        )
        assertNull(EsdeCommandLauncher.builtinIdCommand("switch", PEANUTS, "nup"))
    }

    private fun contextWithInstalled(vararg packages: String): Context {
        val installed = packages.toSet()
        val pm = mockk<PackageManager>()
        every { pm.getPackageInfo(any<String>(), any<Int>()) } answers {
            val pkg = firstArg<String>()
            if (pkg in installed) mockk(relaxed = true)
            else throw PackageManager.NameNotFoundException(pkg)
        }
        val context = mockk<Context>(relaxed = true)
        every { context.packageManager } returns pm
        every { context.filesDir } returns File("/nonexistent/files")
        return context
    }

    private companion object {
        const val PEANUTS = "dev.nxnative.android.peanuts"
        const val BANANA = "dev.bananative.android"
        const val BANANA_TEST = "dev.nxnative.android"
        const val EDEN = "dev.eden.eden_emulator"
    }
}
