// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.event

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One text shortcut ("gõ tắt"): typing [shortcut] and then a space or punctuation inserts [phrase]. */
@Serializable
data class VietnameseMacro(val shortcut: String, val phrase: String)

/**
 * The user's table of text shortcuts. It is stored as one JSON string in the app's own preferences,
 * and handed to the OpenKey engine whenever the typing configuration is (re)applied.
 */
object VietnameseMacros {
    private val json = Json { ignoreUnknownKeys = true }

    /** The engine stores the shortcut length in one byte; this is far more than anyone types. */
    const val MAX_SHORTCUT_LENGTH = 30

    /** The engine stores the phrase length in two bytes (UTF-8); stay well below that. */
    const val MAX_PHRASE_LENGTH = 1000

    fun encode(macros: List<VietnameseMacro>): String = json.encodeToString(macros)

    /** Reads the stored table; anything unreadable gives an empty table (the keyboard must keep working). */
    fun decode(stored: String?): List<VietnameseMacro> {
        if (stored.isNullOrBlank()) return emptyList()
        val list = try {
            json.decodeFromString<List<VietnameseMacro>>(stored)
        } catch (_: Exception) {
            return emptyList()
        }
        return list.filter { isValidShortcut(it.shortcut) && it.phrase.isNotEmpty() }
            .distinctBy { it.shortcut.lowercase() }
    }

    /**
     * A shortcut is typed on the Telex/VNI key map and must start inside a word, so it is limited to
     * the letters a-z (any case) followed by letters or digits. No spaces.
     */
    fun isValidShortcut(shortcut: String): Boolean {
        if (shortcut.isEmpty() || shortcut.length > MAX_SHORTCUT_LENGTH) return false
        if (shortcut[0] !in 'a'..'z' && shortcut[0] !in 'A'..'Z') return false
        return shortcut.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' }
    }

    fun isValidPhrase(phrase: String) = phrase.isNotBlank() && phrase.length <= MAX_PHRASE_LENGTH

    /** Whether [shortcut] is already used by another entry (the engine ignores case when picking the entry). */
    fun isTaken(macros: List<VietnameseMacro>, shortcut: String, except: VietnameseMacro? = null): Boolean =
        macros.any { it != except && it.shortcut.equals(shortcut, ignoreCase = true) }

    /** Adds [new], or replaces [old] by it when editing. The result is sorted by shortcut. */
    fun upsert(macros: List<VietnameseMacro>, old: VietnameseMacro?, new: VietnameseMacro): List<VietnameseMacro> =
        (macros.filter { it != old } + new).sortedBy { it.shortcut.lowercase() }

    fun remove(macros: List<VietnameseMacro>, macro: VietnameseMacro): List<VietnameseMacro> = macros.filter { it != macro }
}
