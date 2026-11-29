package jr.brian.home.esde.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** RPCS3 Android ships as `net.rpcs3`; older builds used `net.rpcs3.rpcs3`. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class Rpcs3EmulatorTest {

    private val romPath = "/storage/emulated/0/ROMs/ps3/Pain.iso"
    private val romUri: Uri = Uri.parse(
        "content://com.android.externalstorage.documents/tree/" +
            "primary%3AROMs/document/primary%3AROMs%2Fps3%2FPain.iso"
    )

    @Test
    fun `current RPCS3 package resolves to its exported MainActivity`() {
        val spec = EmulatorRegistry.resolve("net.rpcs3")!!
        assertEquals("net.rpcs3", spec.packageName)
        assertEquals("net.rpcs3.MainActivity", spec.activityName)
        assertTrue(spec.launchContract is RomLaunchContract.Undocumented)
    }

    @Test
    fun `older RPCS3 package keeps its own row`() {
        val spec = EmulatorRegistry.resolve("net.rpcs3.rpcs3")!!
        assertEquals("net.rpcs3.rpcs3", spec.packageName)
        assertEquals("net.rpcs3.rpcs3.MainActivity", spec.activityName)
    }

    @Test
    fun `installed RPCS3 is offered for every PS3 file type`() {
        val context = contextWithInstalled("net.rpcs3")
        for (extension in listOf("iso", "pkg", "bin", "ps3")) {
            assertTrue(
                "RPCS3 should be offered for .$extension",
                EmulatorRegistry.candidatesForExtension(context, extension)
                    .any { it.packageName == "net.rpcs3" },
            )
        }
    }

    @Test
    fun `installed RPCS3 is found for the ps3 system`() {
        val context = contextWithInstalled("net.rpcs3")
        val options = EsdeCommandLauncher.getCompatibleEmulators(context, "iso")
        assertTrue(options.any { it.packageName == "net.rpcs3" })
    }

    @Test
    fun `launch intent targets RPCS3 MainActivity with the game as data`() {
        val intent = EsdeCommandLauncher.buildRomIntentFromPackage(
            packageName = "net.rpcs3",
            romAbsPath = romPath,
            contentUri = romUri,
            context = contextWithInstalled("net.rpcs3"),
        )
        assertEquals("net.rpcs3", intent.component?.packageName)
        assertEquals("net.rpcs3.MainActivity", intent.component?.className)
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(romUri, intent.data)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    @Test
    fun `the built-in RPCS3 rule finds the current package first`() {
        assertEquals(
            "net.rpcs3/net.rpcs3.MainActivity",
            EsdeBuiltinCommands.RULES.getValue("RPCS3").first(),
        )
    }

    private fun contextWithInstalled(vararg installedPackages: String): Context {
        val real = RuntimeEnvironment.getApplication()
        val pm = mockk<PackageManager>(relaxed = true)
        val installed = installedPackages.toSet()
        every { pm.getPackageInfo(any<String>(), any<Int>()) } answers {
            val pkg = firstArg<String>()
            if (pkg in installed) PackageInfo().also { it.packageName = pkg }
            else throw PackageManager.NameNotFoundException(pkg)
        }
        val context = mockk<Context>(relaxed = true)
        every { context.packageManager } returns pm
        every { context.contentResolver } returns real.contentResolver
        return context
    }
}
