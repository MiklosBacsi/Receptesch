package hu.receptesch.taxonomy

import java.text.Normalizer

object SlugUtils {
    private val nonAlnum = Regex("[^a-z0-9]+")

    fun toSlug(input: String): String {
        val normalized = Normalizer.normalize(input.trim().lowercase(), Normalizer.Form.NFD)
        val withoutAccents = normalized.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return withoutAccents
            .replace(nonAlnum, "-")
            .trim('-')
            .ifBlank { "item" }
    }
}
