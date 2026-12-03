package jr.brian.frontend.library.boxcolor

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

private const val OPAQUE = 0xFF shl 24
private const val FIELD_GAMES = "games"
private const val FIELD_SYSTEMS = "systems"
private const val FIELD_ASSIGNED = "assigned"
private const val FIELD_COLOR = "color"
private const val FIELD_DARK_TEXT = "darkText"
private const val FIELD_LED = "led"
private const val FIELD_AUTO_TEXT = "autoText"

/**
 * A box the player coloured: its body [argb], always opaque, and black text when [darkText], white
 * otherwise. An [led] box has no colour of its own: it follows Command Panel's accent as it
 * changes, so its [argb] means nothing. Its text is worked out from that colour while [autoText],
 * until the player flips it.
 */
data class JarnBoxColor(
    val argb: Int,
    val darkText: Boolean = false,
    val led: Boolean = false,
    val autoText: Boolean = false,
) {
    val opaque: JarnBoxColor get() = if (led) copy(argb = OPAQUE) else copy(argb = argb or OPAQUE, autoText = false)

    /** The box with the player's own text colour, which stops an LED box working its text out. */
    fun withText(dark: Boolean): JarnBoxColor = copy(darkText = dark, autoText = false)

    companion object {
        /** An LED box as picked: Command Panel's accent, with its text worked out from it. */
        val Led = JarnBoxColor(OPAQUE, led = true, autoText = true)
    }
}

/**
 * Box colours by game id and by system id as the player chose them, and [assigned]: the colour
 * each system was given once, at random, the first time it was seen. Assignments are never
 * re-rolled and stay when the player's own choice is cleared.
 */
data class JarnBoxColors(
    val games: Map<String, JarnBoxColor> = emptyMap(),
    val systems: Map<String, JarnBoxColor> = emptyMap(),
    val assigned: Map<String, JarnBoxColor> = emptyMap(),
) {
    /** A game's own colour, else its system's own, else its system's assigned one. */
    fun forGame(gameId: String, systemId: String): JarnBoxColor? = games[gameId] ?: forSystem(systemId)

    /** A system's own colour, else its assigned one. */
    fun forSystem(systemId: String): JarnBoxColor? = systems[systemId] ?: assigned[systemId]

    fun withGame(gameId: String, color: JarnBoxColor?): JarnBoxColors = copy(games = games.with(gameId, color))

    fun withSystem(systemId: String, color: JarnBoxColor?): JarnBoxColors = copy(systems = systems.with(systemId, color))

    /** Whether any game or system was given an LED box, so Command Panel needs reading. */
    val usesLed: Boolean get() = games.values.any { it.led } || systems.values.any { it.led }

    /**
     * [systemIds] that have no assignment yet each get one from [palette]: the least-used colour,
     * picked at random among ties, so no colour repeats until every one is used. A saved assignment
     * whose colour has left [palette] (a retired preset) is re-rolled the same way, which happens
     * once, since its new colour is in it.
     */
    fun withAssignments(systemIds: Collection<String>, palette: List<JarnBoxColor>, random: Random = Random.Default): JarnBoxColors {
        if (palette.isEmpty()) return this
        val kept = assigned.filterValues { it.inPalette(palette) }
        val missing = (systemIds.filter { it !in kept } + (assigned.keys - kept.keys)).filter(String::isNotBlank).distinct()
        if (missing.isEmpty()) return this
        val uses = palette.filterNot { it.led }.map { it.opaque }.distinct().associateWithTo(LinkedHashMap()) { color ->
            kept.values.count { it.argb == color.argb }
        }
        val next = kept.toMutableMap()
        missing.forEach { id ->
            val fewest = uses.values.min()
            val pick = uses.filterValues { it == fewest }.keys.toList().random(random)
            next[id] = pick
            uses[pick] = fewest + 1
        }
        return copy(assigned = next)
    }

    /** Whether [systemIds] all have an assignment from [palette], leaving [withAssignments] nothing to do. */
    fun isAssigned(systemIds: Collection<String>, palette: List<JarnBoxColor>): Boolean =
        assigned.values.all { it.inPalette(palette) } && systemIds.all { it.isBlank() || it in assigned }

    /** Blank ids dropped and every colour made opaque. */
    fun cleaned(): JarnBoxColors = JarnBoxColors(games.cleaned(), systems.cleaned(), assigned.cleaned())
}

private fun JarnBoxColor.inPalette(palette: List<JarnBoxColor>): Boolean =
    !led && palette.any { !it.led && (it.argb or OPAQUE) == (argb or OPAQUE) }

private fun Map<String, JarnBoxColor>.with(id: String, color: JarnBoxColor?): Map<String, JarnBoxColor> =
    if (color == null) this - id else this + (id to color.opaque)

private fun Map<String, JarnBoxColor>.cleaned(): Map<String, JarnBoxColor> =
    filterKeys(String::isNotBlank).mapValues { it.value.opaque }

/** Persisted Jarn FE box colours for the Stacks layout. Classic never reads these. */
@Singleton
class JarnBoxColorStore @Inject constructor(
    @param:ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(decodeBoxColors(prefs.getString(KEY_COLORS, null)))
    val state: StateFlow<JarnBoxColors> = _state.asStateFlow()

    fun setForGame(gameId: String, color: JarnBoxColor?) = change { it.withGame(gameId, color) }

    fun setForSystem(systemId: String, color: JarnBoxColor?) = change { it.withSystem(systemId, color) }

    /** Gives each of [systemIds] without one an assigned colour from [palette] (see [JarnBoxColors.withAssignments]). */
    fun assign(systemIds: Collection<String>, palette: List<JarnBoxColor>, random: Random = Random.Default) {
        if (_state.value.isAssigned(systemIds, palette)) return
        change { it.withAssignments(systemIds, palette, random) }
    }

    fun restore(colors: JarnBoxColors) = change { colors.cleaned() }

    private fun change(transform: (JarnBoxColors) -> JarnBoxColors) {
        _state.update(transform)
        val value = _state.value
        prefs.edit {
            val empty = value.games.isEmpty() && value.systems.isEmpty() && value.assigned.isEmpty()
            if (empty) remove(KEY_COLORS) else putString(KEY_COLORS, encodeBoxColors(value))
        }
    }

    private companion object {
        const val PREFS_NAME = "jarnfe_box_color_prefs"
        const val KEY_COLORS = "colors"
    }
}

internal fun encodeBoxColors(colors: JarnBoxColors): String = JSONObject()
    .put(FIELD_GAMES, colors.games.toJson())
    .put(FIELD_SYSTEMS, colors.systems.toJson())
    .put(FIELD_ASSIGNED, colors.assigned.toJson())
    .toString()

/** Damaged storage reads as no colours, and a damaged entry is skipped. */
internal fun decodeBoxColors(raw: String?): JarnBoxColors {
    if (raw.isNullOrBlank()) return JarnBoxColors()
    val root = runCatching { JSONObject(raw) }.getOrNull() ?: return JarnBoxColors()
    return JarnBoxColors(root.colorMap(FIELD_GAMES), root.colorMap(FIELD_SYSTEMS), root.colorMap(FIELD_ASSIGNED)).cleaned()
}

private fun Map<String, JarnBoxColor>.toJson() = JSONObject().also { json ->
    forEach { (id, color) ->
        val entry = JSONObject().put(FIELD_COLOR, color.argb).put(FIELD_DARK_TEXT, color.darkText)
        if (color.led) entry.put(FIELD_LED, true).put(FIELD_AUTO_TEXT, color.autoText)
        json.put(id, entry)
    }
}

private fun JSONObject.colorMap(field: String): Map<String, JarnBoxColor> {
    val entries = optJSONObject(field) ?: return emptyMap()
    return entries.keys().asSequence().mapNotNull { id ->
        val entry = entries.optJSONObject(id)?.takeIf { it.has(FIELD_COLOR) } ?: return@mapNotNull null
        val led = entry.optBoolean(FIELD_LED)
        id to JarnBoxColor(entry.optInt(FIELD_COLOR), entry.optBoolean(FIELD_DARK_TEXT), led, led && entry.optBoolean(FIELD_AUTO_TEXT))
    }.toMap()
}
