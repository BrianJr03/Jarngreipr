package jr.brian.jarnfe.themes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Why a typed theme name can't go into the script, or [Ok]. An empty name is fine: every theme. */
internal enum class OnlyNameCheck { Ok, BadCharacters, TooLong, NotAName }

/**
 * The optional "copy only this theme" name. The Thor runs the script one line at a time, so the
 * name can't sit in a variable: Jarn swaps the copy-every-theme loop line for a one-theme copy
 * line. The script runs as root, so the name is held to an allowlist before it's written.
 *
 * The Thor's runner closes its output early, so the copy runs detached (setsid) with its output
 * in [LOG]; an echo to the runner mid-copy would kill it. The name sits inside the single-quoted
 * `sh -c`, which is safe because the allowlist has no quote.
 */
internal object JarnThemeOnlyName {
    const val MAX_LENGTH = 64
    const val FROM = "/sdcard/Android/data/org.es_de.frontend/files/themes"
    const val TO = "/sdcard/ES-DE/themes"
    const val LOG = "/sdcard/ES-DE/jarn-copy-log.txt"
    private const val ALL_PREFIX = "setsid sh -c 'for theme in $FROM/*;"
    private const val ONE_PREFIX = "if [ -f $FROM/"
    private const val ONE_SUFFIX = "/capabilities.xml ]"
    private val Allowed = Regex("[A-Za-z0-9._-]+")

    fun check(name: String): OnlyNameCheck = when {
        name.isEmpty() -> OnlyNameCheck.Ok
        !Allowed.matches(name) -> OnlyNameCheck.BadCharacters
        name.length > MAX_LENGTH -> OnlyNameCheck.TooLong
        name == "." || name == ".." || name.startsWith("-") -> OnlyNameCheck.NotAName
        else -> OnlyNameCheck.Ok
    }

    /** The line that copies just [name]; only call it with a non-empty name [check] accepted. */
    fun oneThemeLine(name: String): String =
        "$ONE_PREFIX$name$ONE_SUFFIX; then setsid sh -c 'cp -R $FROM/$name $TO/ && echo \"Copied $name\"; " +
            "echo \"Done\"' > $LOG 2>&1 & " +
            "else echo \"No theme called $name in ES-DE's downloads. Nothing to copy.\"; fi"

    /** The copy line [fill] writes for [name]: the bundled loop when empty, else [oneThemeLine]. */
    fun copyLine(script: String, name: String): String? =
        lineNumber(script)?.let { JarnThemeCopyScript.lines(fill(script, name))[it - 1] }

    fun isCopyLine(code: String): Boolean = code.startsWith(ALL_PREFIX) || code.startsWith(ONE_PREFIX)

    /** The theme a one-theme copy line names, so it can be drawn in the accent colour. */
    fun nameIn(code: String): String? =
        if (code.startsWith(ONE_PREFIX)) code.removePrefix(ONE_PREFIX).substringBefore(ONE_SUFFIX) else null

    /** The 1-based number of the copy line, the one the name changes, or null when there is none. */
    fun lineNumber(script: String): Int? =
        JarnThemeCopyScript.lines(script).indexOfFirst(::isCopyLine).takeIf { it >= 0 }?.plus(1)

    /** The script with its copy line swapped for one that copies only [name]. Empty keeps every theme. */
    fun fill(script: String, name: String): String {
        require(check(name) == OnlyNameCheck.Ok) { "Rejected theme name" }
        val number = requireNotNull(lineNumber(script)) { "Script has no copy line" }
        if (name.isEmpty()) return script
        val lines = JarnThemeCopyScript.lines(script).toMutableList()
        lines[number - 1] = oneThemeLine(name)
        val trailing = if (script.endsWith("\n")) "\n" else ""
        return lines.joinToString("\n") + trailing
    }
}

internal enum class OnlyNameFinish { Kept, Set, Cleared, Rejected }

/**
 * The name the player settled on, plus the draft while the keyboard is open. The script only ever
 * shows a name that passed [JarnThemeOnlyName.check]; a bad draft keeps the last good one on show.
 */
internal class JarnOnlyNameEditor {
    var name by mutableStateOf("")
        private set
    var draft by mutableStateOf<String?>(null)
        private set
    var problem by mutableStateOf(OnlyNameCheck.Ok)
        private set
    private var lastGoodDraft by mutableStateOf("")

    /** Set as the keyboard closes; the row takes focus back once and clears it. */
    var focusRowOnReturn = false

    val editing: Boolean get() = draft != null
    val shownName: String get() = if (editing) lastGoodDraft else name

    fun open() {
        draft = name
        lastGoodDraft = name
        problem = OnlyNameCheck.Ok
    }

    fun type(text: String) {
        draft = text
        problem = JarnThemeOnlyName.check(text)
        if (problem == OnlyNameCheck.Ok) lastGoodDraft = text
    }

    fun finish(text: String): OnlyNameFinish {
        type(text)
        if (problem != OnlyNameCheck.Ok) return OnlyNameFinish.Rejected
        val before = name
        name = text
        close()
        return when {
            text == before -> OnlyNameFinish.Kept
            text.isEmpty() -> OnlyNameFinish.Cleared
            else -> OnlyNameFinish.Set
        }
    }

    fun cancel() = close()

    fun reset() {
        name = ""
        draft = null
        problem = OnlyNameCheck.Ok
        focusRowOnReturn = false
    }

    private fun close() {
        draft = null
        problem = OnlyNameCheck.Ok
        focusRowOnReturn = true
    }
}
