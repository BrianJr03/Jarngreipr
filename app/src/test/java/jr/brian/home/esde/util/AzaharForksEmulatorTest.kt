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

/** Azahar RF and AzaharPlus are Azahar forks that keep its EmulationActivity. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AzaharForksEmulatorTest {

    private val official = "org.azahar_emu.azahar"
    private val rf = "io.github.rfandango.azahar"
    private val plus = "io.github.azaharplus.android"
    private val emulationActivity = "org.citra.citra_emu.activities.EmulationActivity"

    @Test
    fun `both forks resolve to their own row with EmulationActivity`() {
        for ((pkg, name) in listOf(rf to "Azahar RF", plus to "AzaharPlus")) {
            val spec = EmulatorRegistry.resolve(pkg)!!
            assertEquals(pkg, spec.packageName)
            assertEquals(name, spec.displayName)
            assertEquals(emulationActivity, spec.activityName)
        }
    }

    @Test
    fun `installed forks are offered for 3DS files after official Azahar`() {
        val context = contextWithInstalled(official, rf, plus)
        for (extension in listOf("3ds", "cia", "cxi", "app", "cci")) {
            val packages = EmulatorRegistry.candidatesForExtension(context, extension)
                .map { it.packageName }
            assertTrue(".$extension should offer both forks", rf in packages && plus in packages)
            assertTrue(packages.indexOf(official) < packages.indexOf(rf))
            assertTrue(packages.indexOf(official) < packages.indexOf(plus))
        }
    }

    @Test
    fun `AZAHAR rule keeps official builds first, then the RF fork`() {
        assertEquals(
            listOf(official, "io.github.lime3ds.android", rf),
            EsdeBuiltinCommands.RULES.getValue("AZAHAR").map { it.substringBefore("/") },
        )
    }

    @Test
    fun `AZAHARPLUS rule finds the AzaharPlus package first`() {
        assertEquals(
            "$plus/$emulationActivity",
            EsdeBuiltinCommands.RULES.getValue("AZAHARPLUS").first(),
        )
    }

    @Test
    fun `ES-DE n3ds commands resolve to each fork when it is the only one installed`() {
        val systems = n3dsSystemsFile()
        val azahar = EsdeCommandLauncher.getCompatibleEmulatorsFromSystem(
            contextWithInstalled(rf), "n3ds", systems,
        )
        assertEquals(listOf(rf), azahar.map { it.packageName })

        val azaharPlus = EsdeCommandLauncher.getCompatibleEmulatorsFromSystem(
            contextWithInstalled(plus), "n3ds", systems,
        )
        assertEquals(listOf(plus), azaharPlus.map { it.packageName })
    }

    @Test
    fun `official Azahar still wins the Azahar command when the RF fork is also installed`() {
        val options = EsdeCommandLauncher.getCompatibleEmulatorsFromSystem(
            contextWithInstalled(official, rf), "n3ds", n3dsSystemsFile(),
        )
        assertEquals(official, options.single { it.displayName == "Azahar (Standalone)" }.packageName)
    }

    private fun n3dsSystemsFile(): File = File.createTempFile("es_systems", ".xml").apply {
        deleteOnExit()
        writeText(
            """
            <systemList>
                <system>
                    <name>n3ds</name>
                    <command label="Azahar (Standalone)">%EMULATOR_AZAHAR% %DATA%=%ROMSAF%</command>
                    <command label="AzaharPlus (Standalone)">%EMULATOR_AZAHARPLUS% %DATA%=%ROMSAF%</command>
                </system>
            </systemList>
            """.trimIndent()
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
