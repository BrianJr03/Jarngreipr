package jr.brian.frontend.library.media

import java.text.Normalizer

/**
 * A forgiving lookup key for art whose file name doesn't match the ROM's
 * exactly, e.g. after a converter renames `Super Smash Bros Ultimate.nsp` to
 * `Super Smash Bros. Ultimate.nup`. Only consulted after an exact match fails.
 *
 * Drops accents, `[...]` and `(...)` tags, punctuation and spacing, reads `+`
 * as "plus" and `&` as "and", and moves a No-Intro style trailing article
 * (`Legend of Zelda, The - ...`) to the front. Null when nothing is left.
 */
internal fun looseArtKey(name: String): String? {
    val plain = Normalizer.normalize(name, Normalizer.Form.NFD)
        .replace(COMBINING_MARKS, "")
        .lowercase()
        .replace(TAGS, " ")
        .replace(TRAILING_ARTICLE, "$2 $1$3")
        .replace("+", " plus ")
        .replace("&", " and ")
        .replace(NOT_ALPHANUMERIC, "")
    return plain.ifEmpty { null }
}

private val COMBINING_MARKS = Regex("\\p{Mn}+")
private val TAGS = Regex("\\[[^\\]]*]|\\([^)]*\\)")
private val TRAILING_ARTICLE = Regex("^(.+?),\\s*(the|a|an)\\b(\\s*-.*|\\s*)$")
private val NOT_ALPHANUMERIC = Regex("[^a-z0-9]")
