package jr.brian.jarnfe.themes

import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import jr.brian.core.model.PRIMARY_DISPLAY_ID

/**
 * The Thor's own settings app. Only its main list is exported, so Jarn can open that but not the
 * Run script screen itself; the player scrolls to it from there.
 */
internal object JarnThorSettings {
    const val PACKAGE = "com.odin.settings"
    const val ACTIVITY = "com.ro.settings.activity.MainSettingsActivity"

    val component = ComponentName(PACKAGE, ACTIVITY)

    fun intent(): Intent = Intent(Intent.ACTION_MAIN)
        .setComponent(component)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun isAvailable(packageManager: PackageManager): Boolean =
        runCatching { packageManager.resolveActivity(intent(), PackageManager.ResolveInfoFlags.of(0)) }
            .getOrNull() != null

    /** With Jarn's steps on the bottom screen, the settings go on the top one so both stay readable. */
    fun launchDisplayId(stepsOnDeck: Boolean): Int? = if (stepsOnDeck) PRIMARY_DISPLAY_ID else null

    fun launchOptions(stepsOnDeck: Boolean): Bundle? =
        launchDisplayId(stepsOnDeck)?.let { ActivityOptions.makeBasic().setLaunchDisplayId(it).toBundle() }

    /** Returns false when the settings could not be opened. */
    fun open(context: Context, stepsOnDeck: Boolean): Boolean =
        runCatching { context.startActivity(intent(), launchOptions(stepsOnDeck)) }.isSuccess
}
