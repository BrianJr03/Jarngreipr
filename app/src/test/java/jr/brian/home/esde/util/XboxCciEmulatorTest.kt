package jr.brian.home.esde.util

import android.app.Application
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import io.mockk.every
import io.mockk.mockk
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** X1 BOX and hakuX read Xbox `.cci`, which must not pull them into the 3DS list (#549). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class XboxCciEmulatorTest {

    private val azahar = "org.azahar_emu.azahar"
    private val x1box = "com.izzy2lost.x1box"
    private val hakuX = "com.rfandango.haku_x"
    private val xboxEmulators = setOf(x1box, hakuX)
    private val noSystemsFile = File("/nonexistent/es_systems.xml")

    @Test
    fun `n3ds cci offers Azahar and no Xbox emulators`() {
        val context = contextWithInstalled(azahar, x1box, hakuX)
        val candidates = EmulatorRegistry.candidatesForExtension(context, "cci", "n3ds")
            .map { it.packageName }
        assertEquals(listOf(azahar), candidates)

        val options = compatibleEmulators(context, "n3ds", "cci").map { it.packageName }
        assertEquals(azahar, options.first())
        assertTrue(options.none { it in xboxEmulators })
    }

    @Test
    fun `n3ds cci with only Xbox emulators installed offers nothing`() {
        val context = contextWithInstalled(x1box, hakuX)
        assertTrue(EmulatorRegistry.candidatesForExtension(context, "cci", "n3ds").isEmpty())
    }

    @Test
    fun `xbox system still offers X1 BOX and hakuX for cci and iso`() {
        val context = contextWithInstalled(azahar, x1box, hakuX)
        for (extension in listOf("cci", "iso", "xiso")) {
            val candidates = EmulatorRegistry.candidatesForExtension(context, extension, "xbox")
                .map { it.packageName }
            assertEquals(".$extension", xboxEmulators, candidates.take(2).toSet())
        }
        val options = compatibleEmulators(context, "xbox", "cci").map { it.packageName }
        assertEquals(xboxEmulators, options.take(2).toSet())
    }

    @Test
    fun `xbox system commands still resolve X1 BOX and hakuX`() {
        val options = EsdeCommandLauncher.getCompatibleEmulatorsFromSystem(
            contextWithInstalled(x1box, hakuX), "xbox", noSystemsFile,
        )
        assertEquals(listOf(x1box, hakuX), options.map { it.packageName })
    }

    @Test
    fun `no system name keeps every extension match`() {
        val context = contextWithInstalled(azahar, x1box, hakuX)
        val candidates = EmulatorRegistry.candidatesForExtension(context, "cci")
            .map { it.packageName }
        assertTrue(candidates.containsAll(xboxEmulators + azahar))
    }

    @Test
    fun `Xbox emulators are not offered for other systems sharing iso`() {
        val context = contextWithInstalled(x1box, hakuX)
        for (system in listOf("xbox360", "ps2", "gc", "psp")) {
            assertTrue(
                system,
                EmulatorRegistry.candidatesForExtension(context, "iso", system).isEmpty(),
            )
        }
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
        every { context.filesDir } returns File(System.getProperty("java.io.tmpdir"), "xbox-cci-test")
        return context
    }
}
