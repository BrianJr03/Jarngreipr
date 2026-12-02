package jr.brian.home.data.config

import jr.brian.frontend.library.collections.BackedUpCollection
import jr.brian.frontend.library.collections.BackedUpCollectionMember
import jr.brian.frontend.library.favorites.BackedUpFavorite
import kotlinx.serialization.Serializable

/**
 * A game by system and ROM path, so it matches after a rescan under a different ROM folder. A
 * collection's installed app uses the same shape, with system `@app` and its package name as the path.
 */
@Serializable
data class JarnGameKeyConfig(
    val systemId: String = "",
    val relativePath: String = "",
)

@Serializable
data class JarnCollectionConfig(
    val name: String = "",
    val position: Int = 0,
    val members: List<JarnGameKeyConfig> = emptyList(),
    val imagePath: String? = null,
)

internal fun BackedUpCollection.toConfig() = JarnCollectionConfig(
    name = name,
    position = position,
    members = members.map { JarnGameKeyConfig(it.systemId, it.relativePath) },
    imagePath = imagePath,
)

internal fun JarnCollectionConfig.toBackedUpCollection() = BackedUpCollection(
    name = name,
    position = position,
    members = members.map { BackedUpCollectionMember(it.systemId, it.relativePath) },
    imagePath = imagePath,
)

internal fun BackedUpFavorite.toConfig() = JarnGameKeyConfig(systemId, relativePath)

internal fun JarnGameKeyConfig.toBackedUpFavorite() = BackedUpFavorite(systemId, relativePath)
