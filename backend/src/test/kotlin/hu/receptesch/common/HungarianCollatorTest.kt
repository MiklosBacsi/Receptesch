package hu.receptesch.common

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class HungarianCollatorTest {

    @Test
    fun `sorts tags according to Hungarian alphabet including accented vowels and digraphs`() {
        val unsorted = listOf(
            "Vegetáriánus",
            "Ázsiai",
            "Gyors",
            "Gluténmentes",
            "Alkoholos",
            "Csípős",
            "Egészséges",
            "Húsos",
            "Laktózmentes",
            "Olcsó",
            "Örömteli",
            "Édes",
            "Cukormentes",
            "Szószos",
            "Sós",
        )

        val sorted = unsorted.sortedWith(HungarianCollator.comparator())

        assertEquals(
            listOf(
                "Alkoholos",
                "Ázsiai",
                "Cukormentes",
                "Csípős",
                "Édes",
                "Egészséges",
                "Gluténmentes",
                "Gyors",
                "Húsos",
                "Laktózmentes",
                "Olcsó",
                "Örömteli",
                "Sós",
                "Szószos",
                "Vegetáriánus",
            ),
            sorted,
        )
    }

    @Test
    fun `treats a and á as equal at primary level and sorts a before á on tie`() {
        val words = listOf("kár", "kar", "Álom", "Alap", "Zserbó", "Zöldség")
        val sorted = words.sortedWith(HungarianCollator.comparator())

        assertEquals(listOf("Alap", "Álom", "kar", "kár", "Zöldség", "Zserbó"), sorted)
    }
}
