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

private const val OPAQUE = 0xFF shl 24
private const val FIELD_GAMES = "games"
private const val FIELD_SYSTEMS = "systems"
private const val FIELD_COLOR = "color"
private const val FIELD_DARK_TEXT = "darkText"

/** A box the player coloured: its body [argb], always opaque, and black text when [darkText], white otherwise. */
data class JarnBoxColor(val argb: Int, val darkText: Boolean = false) {
    val opaque: JarnBoxColor get() = copy(argb = argb or OPAQUE)
}

/** The player's box colours, by game id and by system id. */
data class JarnBoxColors(
    val games: Map<String, JarnBoxColor> = emptyMap(),
    val systems: Map<String, JarnBoxColor> = emptyMap(),
) {
    /** A game's own colour wins over its system's. Null keeps the automatic colour. */
    fun forGame(gameId: String, systemId: String): JarnBoxColor? = games[gameId] ?: systems[systemId]

    fun forSystem(systemId: String): JarnBoxColor? = systems[systemId]

    fun withGame(gameId: String, color: JarnBoxColor?): JarnBoxColors = copy(games = games.with(gameId, color))

    fun withSystem(systemId: String, color: JarnBoxColor?): JarnBoxColors = copy(systems = systems.with(systemId, color))

    /** Blank ids dropped and every colour made opaque. */
    fun cleaned(): JarnBoxColors = JarnBoxColors(games.cleaned(), systems.cleaned())
}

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

    fun restore(colors: JarnBoxColors) = change { colors.cleaned() }

    private fun change(transform: (JarnBoxColors) -> JarnBoxColors) {
        _state.update(transform)
        val value = _state.value
        prefs.edit {
            if (value.games.isEmpty() && value.systems.isEmpty()) remove(KEY_COLORS) else putString(KEY_COLORS, encodeBoxColors(value))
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
    .toString()

/** Damaged storage reads as no colours, and a damaged entry is skipped. */
internal fun decodeBoxColors(raw: String?): JarnBoxColors {
    if (raw.isNullOrBlank()) return JarnBoxColors()
    val root = runCatching { JSONObject(raw) }.getOrNull() ?: return JarnBoxColors()
    return JarnBoxColors(root.colorMap(FIELD_GAMES), root.colorMap(FIELD_SYSTEMS)).cleaned()
}

private fun Map<String, JarnBoxColor>.toJson() = JSONObject().also { json ->
    forEach { (id, color) -> json.put(id, JSONObject().put(FIELD_COLOR, color.argb).put(FIELD_DARK_TEXT, color.darkText)) }
}

private fun JSONObject.colorMap(field: String): Map<String, JarnBoxColor> {
    val entries = optJSONObject(field) ?: return emptyMap()
    return entries.keys().asSequence().mapNotNull { id ->
        val entry = entries.optJSONObject(id)?.takeIf { it.has(FIELD_COLOR) } ?: return@mapNotNull null
        id to JarnBoxColor(entry.optInt(FIELD_COLOR), entry.optBoolean(FIELD_DARK_TEXT))
    }.toMap()
}
