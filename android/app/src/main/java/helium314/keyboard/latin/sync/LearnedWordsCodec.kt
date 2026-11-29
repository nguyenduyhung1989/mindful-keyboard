// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.sync

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.long
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * The file in the hidden app folder of the user's Google Drive: gzip of
 * `{"version":1,"resetEpoch":<millis>,"dictionaries":{"<language tag>":{"words":[[word,count,lastUsedMillis],...],
 * "ngrams":[[[previous words...],word,count,lastUsedMillis],...]}}}`.
 * The previous words are the nearest one first; "" stands for the start of a sentence.
 */
object LearnedWordsCodec {
    const val VERSION = 1
    const val FILE_NAME = "mindfulkey-learned-words.json.gz"

    /** A file this large cannot be ours; it protects the phone from a broken or hostile file. */
    private const val MAX_JSON_BYTES = 64L * 1024 * 1024

    private val keyOrder = compareBy<NgramKey>({ it.prevWords.size }, { it.prevWords.joinToString("|") }, { it.word })

    fun encode(data: LearnedData): ByteArray {
        val dictionaries = data.dictionaries.toSortedMap().mapValues { (_, d) -> encodeDictionary(d) }
        val root = JsonObject(linkedMapOf(
            "version" to JsonPrimitive(VERSION),
            "resetEpoch" to JsonPrimitive(data.resetEpochMillis),
            "dictionaries" to JsonObject(dictionaries),
        ))
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(root.toString().toByteArray(Charsets.UTF_8)) }
        return out.toByteArray()
    }

    private fun encodeDictionary(d: LearnedDictionary): JsonObject {
        val words = d.words.entries.sortedBy { it.key }.map { (word, stamp) ->
            JsonArray(listOf(JsonPrimitive(word), JsonPrimitive(stamp.count), JsonPrimitive(stamp.lastUsedMillis)))
        }
        val ngrams = d.ngrams.entries.sortedWith { a, b -> keyOrder.compare(a.key, b.key) }.map { (key, stamp) ->
            JsonArray(listOf(
                JsonArray(key.prevWords.map { JsonPrimitive(it) }),
                JsonPrimitive(key.word),
                JsonPrimitive(stamp.count),
                JsonPrimitive(stamp.lastUsedMillis),
            ))
        }
        return JsonObject(linkedMapOf("words" to JsonArray(words), "ngrams" to JsonArray(ngrams)))
    }

    /** @throws SyncException with [SyncFailure.BAD_REMOTE_DATA] when the bytes are not a file of version [VERSION]. */
    fun decode(bytes: ByteArray): LearnedData {
        val text = try {
            GZIPInputStream(ByteArrayInputStream(bytes)).use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    if (out.size() > MAX_JSON_BYTES) throw bad("too large")
                }
                out.toString(Charsets.UTF_8.name())
            }
        } catch (e: IOException) {
            throw bad("not a gzip file", e)
        }
        try {
            val root = Json.parseToJsonElement(text) as? JsonObject ?: throw bad("not an object")
            val version = root.primitive("version").int
            if (version != VERSION) throw bad("version $version is not understood")
            val epoch = root.primitive("resetEpoch").long
            val dictionaries = (root["dictionaries"] as? JsonObject ?: throw bad("no dictionaries"))
                .mapValues { (_, value) -> decodeDictionary(value as? JsonObject ?: throw bad("dictionary is not an object")) }
            return LearnedData(epoch, dictionaries)
        } catch (e: SyncException) {
            throw e
        } catch (e: Exception) { // SerializationException, IllegalArgumentException, NumberFormatException, ClassCast...
            throw bad("broken content", e)
        }
    }

    private fun decodeDictionary(o: JsonObject): LearnedDictionary {
        val words = HashMap<String, Stamp>()
        for (entry in o.array("words")) {
            val a = entry as? JsonArray ?: throw bad("word entry is not a list")
            if (a.size != 3) throw bad("word entry has ${a.size} parts")
            words[a.string(0)] = Stamp(a.primitive(1).int, a.primitive(2).long)
        }
        val ngrams = HashMap<NgramKey, Stamp>()
        for (entry in o.array("ngrams")) {
            val a = entry as? JsonArray ?: throw bad("pair entry is not a list")
            if (a.size != 4) throw bad("pair entry has ${a.size} parts")
            val prev = (a[0] as? JsonArray ?: throw bad("previous words are not a list")).indices.map { (a[0] as JsonArray).string(it) }
            ngrams[NgramKey(prev, a.string(1))] = Stamp(a.primitive(2).int, a.primitive(3).long)
        }
        return LearnedDictionary(words, ngrams)
    }

    private fun JsonObject.primitive(key: String): JsonPrimitive = this[key] as? JsonPrimitive ?: throw bad("$key is missing")

    private fun JsonObject.array(key: String): JsonArray = this[key] as? JsonArray ?: throw bad("$key is missing")

    private fun JsonArray.primitive(i: Int): JsonPrimitive = this[i] as? JsonPrimitive ?: throw bad("entry part $i is not a value")

    private fun JsonArray.string(i: Int): String {
        val p = primitive(i)
        if (!p.isString) throw bad("entry part $i is not text")
        return p.content
    }

    private fun bad(reason: String, cause: Throwable? = null) =
        SyncException(SyncFailure.BAD_REMOTE_DATA, "The file in Google Drive cannot be read: $reason", cause)
}
