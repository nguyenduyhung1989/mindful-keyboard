// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.places

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlaceNamesTest {
    // best first, like the bundled file
    private val index = PlaceIndex.of(
        "Highlands Coffee", "Circle K", "Phúc Long", "Highway 4", "ABC Bakery", "Aboli Tea", "Phở 24", "Đức Bakery", "Vincom",
    )

    @AfterTest fun reset() = PlaceNames.setIndexForTesting(null)

    private fun suggest(typed: String, max: Int = 5): List<String> {
        PlaceNames.setIndexForTesting(index)
        return PlaceNames.suggest(typed, max)
    }

    @Test fun `first word starts with the typed word`() {
        assertEquals(listOf("Highlands Coffee", "Highway 4"), suggest("High"))
    }

    @Test fun `name without spaces starts with the typed word`() {
        assertEquals(listOf("Highlands Coffee"), suggest("Highl"))
        assertEquals(listOf("Highlands Coffee"), suggest("Highlandsc"))
        assertEquals(listOf("Circle K"), suggest("Circlek"))
        assertEquals(listOf("Circle K"), suggest("Circ"))
    }

    @Test fun `case and diacritics are ignored`() {
        assertEquals(listOf("Phúc Long"), suggest("Phuc"))
        assertEquals(listOf("Phúc Long"), suggest("Phúc"))
        assertEquals(listOf("PHÚC LONG"), suggest("PHUC")) // typed in capitals
        assertEquals(listOf("Đức Bakery"), suggest("Duc"))
        assertEquals(listOf("Đức Bakery"), suggest("Đứ"))
    }

    @Test fun `typing in capitals shows the name in vietnamese capitals`() {
        assertEquals(listOf("PHÚC LONG"), suggest("PHU"))
        assertEquals(listOf("ĐỨC BAKERY"), suggest("ĐỨ"))
        assertEquals(listOf("HIGHLANDS COFFEE", "HIGHWAY 4"), suggest("HI"))
        assertEquals(listOf("Phúc Long", "Phở 24"), suggest("Ph")) // only the first letter is a capital
    }

    @Test fun `names come in the order of the list and at most max`() {
        assertEquals(listOf("ABC Bakery", "Aboli Tea"), suggest("Ab"))
        assertEquals(listOf("ABC Bakery"), suggest("Ab", 1))
        assertEquals(emptyList(), suggest("Ab", 0))
    }

    @Test fun `the best names win with many matches`() {
        val names = (1..50).map { "Shop $it" }
        PlaceNames.setIndexForTesting(PlaceIndex.of(*names.toTypedArray()))
        assertEquals(listOf("Shop 1", "Shop 2"), PlaceNames.suggest("Sh", 2))
    }

    @Test fun `only a capital start with two letters asks for names`() {
        assertTrue(PlaceNames.wantsNames("Ab"))
        assertTrue(PlaceNames.wantsNames("AB"))
        assertTrue(PlaceNames.wantsNames("Đà"))
        assertFalse(PlaceNames.wantsNames("ab"))
        assertFalse(PlaceNames.wantsNames("A"))
        assertFalse(PlaceNames.wantsNames(""))
        assertFalse(PlaceNames.wantsNames("aB"))
        assertFalse(PlaceNames.wantsNames("A1"))
        assertFalse(PlaceNames.wantsNames("Ab-c"))
        assertEquals(emptyList(), suggest("high"))
        assertEquals(emptyList(), suggest("H"))
    }

    @Test fun `the typed word is not offered back and unknown words give nothing`() {
        assertEquals(emptyList(), suggest("Vincom"))
        assertEquals(emptyList(), suggest("Zzz"))
    }

    @Test fun `nothing while the list is not loaded`() {
        PlaceNames.setIndexForTesting(null)
        assertEquals(emptyList(), PlaceNames.suggest("High", 2))
    }

    @Test fun `parse reads the tab separated file`() {
        val parsed = PlaceIndex.parse(listOf("Highlands Coffee\t120", "", "Circle K\t90", "\t3"))
        assertEquals(2, parsed.size)
        assertEquals(listOf("Circle K"), parsed.search("Circ", 3))
    }

    @Test fun `strip gets one name with 3 slots and two with 5`() {
        assertEquals(1, PlaceNames.maxNames(3))
        assertEquals(2, PlaceNames.maxNames(5))
    }

    @Test fun `field gate follows the setting and the field type`() {
        assertTrue(PlaceNames.fieldAllows(true, true, true))
        assertFalse(PlaceNames.fieldAllows(false, true, true)) // setting off
        assertFalse(PlaceNames.fieldAllows(true, false, true)) // email, URL, password, number
        assertFalse(PlaceNames.fieldAllows(true, true, false)) // no suggestions
    }
}
