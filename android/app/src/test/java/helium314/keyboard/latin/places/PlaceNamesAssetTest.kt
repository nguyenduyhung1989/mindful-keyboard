// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.places

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Checks the bundled list itself (built by tools/places/build_places.py). */
class PlaceNamesAssetTest {
    private val file = File("src/main/assets/places/places_vi.tsv")
    private val lines get() = file.readLines(Charsets.UTF_8)
    private val index get() = PlaceIndex.parse(lines)

    @Test fun `file is small and well formed`() {
        assertTrue(file.length() in 1..3_000_000, "size ${file.length()}")
        assertTrue(lines.size > 10_000)
        assertTrue(lines.all { it.count { c -> c == '\t' } == 1 && it.substringAfter('\t').toIntOrNull() != null })
        assertTrue(lines.none { it.contains('\r') })
    }

    @Test fun `examples from the brief`() {
        assertEquals("Highlands Coffee", index.search("High", 1).single())
        assertEquals("Phúc Long", index.search("Phuc", 1).single())
        assertEquals("Phúc Long", index.search("Phúc", 1).single())
        assertEquals("Circle K", index.search("Circ", 1).single())
        assertEquals("Highlands Coffee", index.search("Highl", 1).single())
        assertTrue("Bách Hóa Xanh" in index.search("Bach", 3))
    }
}
