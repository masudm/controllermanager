package com.padpilot.favourites

import android.content.Context
import com.padpilot.controllers.ControllerCatalog
import com.padpilot.controllers.ControllerProfile
import com.padpilot.controllers.Variant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A controller, optionally narrowed to one model variant, that the user wants listed first. */
data class Favourite(val profile: ControllerProfile, val variant: Variant?) {
    val key: String get() = listOfNotNull(profile.id, variant?.id).joinToString(KEY_SEPARATOR)

    companion object {
        private const val KEY_SEPARATOR = "/"

        /** Null when the saved controller or variant no longer exists in the catalog. */
        fun fromKey(key: String): Favourite? {
            val parts = key.split(KEY_SEPARATOR, limit = 2)
            val profile = ControllerCatalog.get(parts[0]) ?: return null
            val variantId = parts.getOrNull(1) ?: return Favourite(profile, null)
            val variant = profile.variants.firstOrNull { it.id == variantId } ?: return null
            return Favourite(profile, variant)
        }
    }
}

/** Favourites kept on this device, in catalog order. */
class FavouritesRepository(context: Context) {
    private val prefs = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val _favourites = MutableStateFlow(load())
    val favourites: StateFlow<List<Favourite>> = _favourites.asStateFlow()

    fun isFavourite(favourite: Favourite) = favourite in _favourites.value

    fun toggle(favourite: Favourite) {
        val current = _favourites.value
        val updated = if (favourite in current) current - favourite else current + favourite
        prefs.edit().putStringSet(FAVOURITES_KEY, updated.map { it.key }.toSet()).apply()
        _favourites.value = inCatalogOrder(updated)
    }

    private fun load(): List<Favourite> =
        inCatalogOrder(prefs.getStringSet(FAVOURITES_KEY, emptySet()).orEmpty().mapNotNull(Favourite::fromKey))

    private fun inCatalogOrder(favourites: List<Favourite>): List<Favourite> =
        favourites.sortedWith(compareBy({ ControllerCatalog.all.indexOf(it.profile) }, { it.profile.variants.indexOf(it.variant) }))

    private companion object {
        const val PREFERENCES_NAME = "favourites"
        const val FAVOURITES_KEY = "controllers"
    }
}
