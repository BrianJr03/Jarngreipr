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

/** ARMSX3 ships as `com.armsx3` with ARMSX2's `com.armsx2.Main` as its game entry. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class Armsx3EmulatorTest {

    private val romPath = "/storage/emulated/0/ROMs/ps3/Pain.iso"
    private val romUri: Uri = Uri.parse(
        "content://com.android.externalstorage.documents/tree/" +
            "primary%3AROMs/document/primary%3AROMs%2Fps3%2FPain.iso"
    )

    @Test
    fun `ARMSX3 resolves to com_armsx2_Main`() {
        val spec = EmulatorRegistry.resolve("com.armsx3")!!
        assertEquals("com.armsx3", spec.packageName)
        assertEquals("ARMSX3", spec.displayName)
        assertEquals("com.armsx2.Main", spec.activityName)
        assertTrue(spec.launchContract is RomLaunchContract.ContentUriView)
    }

    @Test
    fun `ARMSX3 is not mistaken for ARMSX2 Refresh`() {
        assertEquals("com.armsx2", EmulatorRegistry.resolve("com.armsx2")!!.packageName)
        assertEquals("com.armsx3", EmulatorRegistry.resolve("com.armsx3")!!.packageName)
    }

    @Test
    fun `installed ARMSX3 is offered for PS3 disc images`() {
        val context = contextWithInstalled("com.armsx3")
        for (extension in listOf("iso", "chd")) {
            assertTrue(
                "ARMSX3 should be offered for .$extension",
                EmulatorRegistry.candidatesForExtension(context, extension)
                    .any { it.packageName == "com.armsx3" },
            )
        }
    }

    @Test
    fun `launch intent views the game on com_armsx2_Main`() {
        val intent = EsdeCommandLauncher.buildRomIntentFromPackage(
            packageName = "com.armsx3",
            romAbsPath = romPath,
            contentUri = romUri,
            context = contextWithInstalled("com.armsx3"),
        )
        assertEquals("com.armsx3", intent.component?.packageName)
        assertEquals("com.armsx2.Main", intent.component?.className)
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(romUri, intent.data)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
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
