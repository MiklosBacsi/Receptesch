package hu.receptesch.common

import java.text.Collator
import java.util.Locale

/**
 * Provides thread-safe Hungarian (hu-HU) alphabetical comparison.
 *
 * Uses SECONDARY strength so comparison is case-insensitive while respecting
 * Hungarian accented vowels (a/á, e/é, o/ó < ö/ő, u/ú < ü/ű) and digraphs
 * (cs, dz, dzs, gy, ly, ny, sz, ty, zs).
 */
object HungarianCollator {
    private val baseCollator: Collator = Collator.getInstance(Locale.forLanguageTag("hu-HU")).apply {
        strength = Collator.SECONDARY
        decomposition = Collator.CANONICAL_DECOMPOSITION
    }

    fun comparator(): Comparator<String> {
        val local = baseCollator.clone() as Collator
        return Comparator { a, b -> local.compare(a, b) }
    }

    fun <T> compareBy(selector: (T) -> String): Comparator<T> {
        val cmp = comparator()
        return Comparator { a, b -> cmp.compare(selector(a), selector(b)) }
    }
}
