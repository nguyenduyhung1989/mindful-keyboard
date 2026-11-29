// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.places

import android.content.Context
import helium314.keyboard.latin.SentenceStarters
import helium314.keyboard.latin.VietnameseSuggestions
import helium314.keyboard.latin.utils.Log
import java.util.Locale

/**
 * Names of shops, brands and well-known places in Vietnam for the suggestion strip ("High" -> "Highlands Coffee").
 * The list is bundled in the app (assets/places/places_vi.tsv, built by tools/places/build_places.py from
 * OpenStreetMap and name-suggestion-index), nothing is sent anywhere. It is loaded on a background thread
 * the first time it is asked for, until then there are simply no names.
 *
 * Picked names are never learned into the user history: they are fixed text, not words the user typed.
 */
object PlaceNames {
    const val ASSET = "places/places_vi.tsv"

    /** Fewest letters a typed word needs before names are offered. */
    const val MIN_LETTERS = 2

    /** Most names put into the strip at once (the strip has 3 or 5 slots, a real word always keeps the center). */
    const val MAX_NAMES_WITH_3_SLOTS = 1
    const val MAX_NAMES_WITH_5_SLOTS = 2

    private const val TAG = "PlaceNames"
    val VIETNAMESE: Locale = Locale.forLanguageTag("vi")

    @Volatile private var index: PlaceIndex? = null
    @Volatile private var loading = false

    /**
     * Whether a field may get names: the setting is on and it is a normal text field that takes suggestions
     * (no password, email, URL or number field, nothing marked "no suggestions"), the same gate as the sentence starters.
     */
    @JvmStatic
    fun fieldAllows(settingOn: Boolean, isGeneralTextInput: Boolean, shouldShowSuggestions: Boolean) =
        SentenceStarters.fieldAllows(settingOn, isGeneralTextInput, shouldShowSuggestions)

    /** How many names the strip may get for [slots] suggestion slots. */
    @JvmStatic
    fun maxNames(slots: Int) = if (slots >= 5) MAX_NAMES_WITH_5_SLOTS else MAX_NAMES_WITH_3_SLOTS

    /** Whether a typed word asks for names: it starts with an upper case letter and has at least [MIN_LETTERS] letters, only letters. */
    @JvmStatic
    fun wantsNames(typedWord: String): Boolean {
        if (typedWord.length < MIN_LETTERS || !typedWord[0].isUpperCase()) return false
        return typedWord.all { it.isLetter() }
    }

    /** All capitals ("PHU" with caps lock) is answered with the name in capitals. */
    @JvmStatic
    fun isAllCaps(typedWord: String) = typedWord.length >= MIN_LETTERS && typedWord.all { it.isUpperCase() }

    /** The name as shown for [typedWord]: in Vietnamese aware capitals when the user types in capitals. */
    @JvmStatic
    fun display(name: String, typedWord: String) = if (isAllCaps(typedWord)) name.uppercase(VIETNAMESE) else name

    /** The names for [typedWord], best first; empty while the list is not loaded yet. */
    @JvmStatic
    fun suggest(typedWord: String, max: Int): List<String> {
        if (max <= 0 || !wantsNames(typedWord)) return emptyList()
        val found = index?.search(typedWord, max) ?: return emptyList()
        return found.map { display(it, typedWord) }
    }

    /** Starts loading the list on a background thread if that did not happen yet. Cheap to call often. */
    @JvmStatic
    fun requestLoad(context: Context) {
        if (index != null || loading) return
        synchronized(this) {
            if (index != null || loading) return
            loading = true
        }
        val assets = context.applicationContext.assets
        Thread({
            try {
                val lines = assets.open(ASSET).bufferedReader(Charsets.UTF_8).use { it.readLines() }
                index = PlaceIndex.parse(lines)
            } catch (e: Exception) {
                Log.e(TAG, "could not load the place names", e)
            } finally {
                loading = false
            }
        }, "PlaceNamesLoader").apply { priority = Thread.MIN_PRIORITY }.start()
    }

    /** For tests: use this list instead of the bundled one. */
    fun setIndexForTesting(newIndex: PlaceIndex?) {
        index = newIndex
    }
}

/**
 * The names, best first (the file is sorted by the number of locations, chains first). Looked up by the typed word
 * without case and without tone and shape marks: a name matches when the name without its spaces starts with the typed
 * word, which also covers "its first word starts with the typed word".
 */
class PlaceIndex private constructor(private val names: List<String>) {
    private val keys: Array<String>
    private val ranks: IntArray

    init {
        val order = names.indices.sortedBy { key(names[it]) }
        keys = Array(order.size) { key(names[order[it]]) }
        ranks = IntArray(order.size) { order[it] }
    }

    /** At most [max] names for the typed word, in rank order. The typed word itself is never offered back. */
    fun search(typedWord: String, max: Int): List<String> {
        val prefix = key(typedWord)
        if (prefix.isEmpty() || max <= 0) return emptyList()
        var low = 0
        var high = keys.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (keys[mid] < prefix) low = mid + 1 else high = mid
        }
        val best = ArrayList<Int>()
        var i = low
        var scanned = 0
        while (i < keys.size && keys[i].startsWith(prefix) && scanned < MAX_SCAN) {
            val rank = ranks[i]
            if (names[rank] != typedWord) {
                if (best.size < max) best.add(rank)
                else if (rank < best.max()) { best.remove(best.max()); best.add(rank) }
            }
            i++
            scanned++
        }
        best.sort()
        return best.map { names[it] }
    }

    val size get() = names.size

    companion object {
        private const val MAX_SCAN = 30000

        private fun key(text: String) = VietnameseSuggestions.fold(text).lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

        /** [lines] are "name<TAB>locations", best first; blank and malformed lines are skipped. */
        fun parse(lines: List<String>): PlaceIndex =
            PlaceIndex(lines.mapNotNull { line -> line.substringBefore('\t').trim().takeIf { it.isNotEmpty() } })

        fun of(vararg names: String) = PlaceIndex(names.toList())
    }
}
