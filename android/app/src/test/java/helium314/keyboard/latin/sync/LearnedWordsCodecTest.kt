// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.sync

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class LearnedWordsCodecTest {
    private val sample = LearnedData(
        resetEpochMillis = 1_700_000_000_000,
        dictionaries = mapOf(
            "vi" to dict(
                words = mapOf("xin" to word(5, 1_000), "chào" to word(3, 2_000), "ơn" to word(1, 3_000)),
                ngrams = mapOf(
                    ngram("chào", "xin") to word(3, 2_000),
                    ngram("bạn", "chào", "xin") to word(2, 2_500),
                    ngram("xin", BEGINNING_OF_SENTENCE) to word(4, 1_000),
                ),
            ),
            "en-US" to dict(words = mapOf("hello" to word(7, 9_000))),
        ),
    )

    private fun gunzip(bytes: ByteArray) = GZIPInputStream(ByteArrayInputStream(bytes)).readBytes().toString(Charsets.UTF_8)

    private fun gzip(text: String): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(text.toByteArray(Charsets.UTF_8)) }
        return out.toByteArray()
    }

    @Test fun roundTripKeepsEverything() {
        assertEquals(sample, LearnedWordsCodec.decode(LearnedWordsCodec.encode(sample)))
    }

    @Test fun emptyDataRoundTrips() {
        val empty = LearnedData(0, emptyMap())
        assertEquals(empty, LearnedWordsCodec.decode(LearnedWordsCodec.encode(empty)))
    }

    @Test fun sameDataGivesSameBytes() {
        val reversed = LearnedData(sample.resetEpochMillis, sample.dictionaries.entries.reversed().associate { it.key to it.value })
        assertTrue(LearnedWordsCodec.encode(sample).contentEquals(LearnedWordsCodec.encode(reversed)))
    }

    @Test fun fileLooksLikeTheDocumentedFormat() {
        val json = gunzip(LearnedWordsCodec.encode(LearnedData(42, mapOf("vi" to dict(
            words = mapOf("xin" to word(5, 1_000)),
            ngrams = mapOf(ngram("chào", "xin") to word(3, 2_000)),
        )))))
        assertEquals(
            """{"version":1,"resetEpoch":42,"dictionaries":{"vi":{"words":[["xin",5,1000]],"ngrams":[[["xin"],"chào",3,2000]]}}}""",
            json,
        )
    }

    @Test fun fileIsCompressed() {
        val bytes = LearnedWordsCodec.encode(sample)
        assertEquals(0x1f, bytes[0].toInt() and 0xff)
        assertEquals(0x8b, bytes[1].toInt() and 0xff)
    }

    @Test fun newerVersionIsRefused() {
        val e = assertFailsWith<SyncException> {
            LearnedWordsCodec.decode(gzip("""{"version":2,"resetEpoch":0,"dictionaries":{}}"""))
        }
        assertEquals(SyncFailure.BAD_REMOTE_DATA, e.failure)
    }

    @Test fun garbageIsRefused() {
        for (bytes in listOf(byteArrayOf(1, 2, 3), gzip("not json"), gzip("[1,2]"), gzip("""{"version":1}"""))) {
            val e = assertFailsWith<SyncException> { LearnedWordsCodec.decode(bytes) }
            assertEquals(SyncFailure.BAD_REMOTE_DATA, e.failure)
        }
    }

    @Test fun brokenEntryIsRefusedInsteadOfDropped() {
        val e = assertFailsWith<SyncException> {
            LearnedWordsCodec.decode(gzip("""{"version":1,"resetEpoch":0,"dictionaries":{"vi":{"words":[["xin","many",1]],"ngrams":[]}}}"""))
        }
        assertEquals(SyncFailure.BAD_REMOTE_DATA, e.failure)
    }
}
