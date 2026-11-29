// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SyncEngineTest {
    private val remote = FakeRemoteStore()

    private class Phone(val store: FakeLocalStore, var resetEpoch: Long = 0) {
        fun sync(remote: RemoteStore): SyncOutcome {
            val outcome = SyncEngine(store, remote).sync { resetEpoch }
            resetEpoch = outcome.resetEpochMillis
            return outcome
        }

        /** What the settings button "Xoá từ đã học" does. */
        fun deleteLearnedWords(now: Long) {
            store.clearAll()
            resetEpoch = now
        }

        fun words(tag: String = "vi") = store.dictionaries[tag]?.words?.mapValues { it.value.count } ?: emptyMap()
    }

    private fun phone(vararg words: Pair<String, Stamp>) =
        Phone(FakeLocalStore(mapOf("vi" to dict(words = words.toMap()))))

    @Test fun twoPhonesEndWithTheSameWords() {
        val a = phone("xin" to word(5, 100), "chào" to word(2, 200))
        val b = phone("xin" to word(3, 300), "bạn" to word(4, 400))
        a.sync(remote)
        b.sync(remote)
        a.sync(remote)
        val expected = mapOf("xin" to 5, "chào" to 2, "bạn" to 4)
        assertEquals(expected, a.words())
        assertEquals(expected, b.words())
        assertEquals(expected, remote.data()?.dictionaries?.get("vi")?.words?.mapValues { it.value.count })
    }

    @Test fun syncingAgainAndAgainNeverInflatesCountsOrWritesAgain() {
        val a = phone("xin" to word(5, 100))
        val b = phone("xin" to word(3, 300), "bạn" to word(4, 400))
        a.sync(remote); b.sync(remote); a.sync(remote)
        val writesBefore = remote.writes
        val bytesBefore = remote.bytes?.copyOf()
        repeat(4) { a.sync(remote); b.sync(remote) }
        assertEquals(writesBefore, remote.writes)
        assertTrue(bytesBefore.contentEquals(remote.bytes))
        assertEquals(5, a.words()["xin"])
        assertEquals(5, b.words()["xin"])
    }

    @Test fun deleteOnOnePhoneReachesTheOtherAndWordsDoNotComeBack() {
        val a = phone("xin" to word(5, 100), "chào" to word(2, 200))
        val b = phone("xin" to word(5, 100), "chào" to word(2, 200))
        a.sync(remote); b.sync(remote)
        a.deleteLearnedWords(now = 10_000)
        a.sync(remote)
        assertEquals(emptyMap(), remote.data()?.dictionaries?.get("vi")?.words ?: emptyMap<String, Stamp>())
        assertEquals(10_000, remote.data()?.resetEpochMillis)
        val outcome = b.sync(remote)
        assertTrue(outcome.localChanged)
        assertEquals(emptyMap(), b.words())
        assertEquals(10_000, b.resetEpoch)
        a.sync(remote); b.sync(remote)
        assertEquals(emptyMap(), a.words())
        assertEquals(emptyMap(), b.words())
    }

    @Test fun deleteOnOnePhoneKeepsWhatTheOtherPhoneTypedAfterwards() {
        val a = phone("cũ" to word(5, 100))
        val b = phone("cũ" to word(5, 100))
        a.sync(remote); b.sync(remote)
        a.deleteLearnedWords(now = 10_000)
        a.sync(remote)
        b.store.dictionaries["vi"] = dict(words = mapOf("cũ" to word(5, 100), "mới" to word(1, 20_000)))
        b.sync(remote)
        assertEquals(mapOf("mới" to 1), b.words())
        a.sync(remote)
        assertEquals(mapOf("mới" to 1), a.words())
    }

    @Test fun phoneThatDeletedReplacesTheFileEvenIfItWasNeverUploaded() {
        val b = phone("cũ" to word(5, 100))
        b.sync(remote)
        val a = phone() // sync turned on later, after deleting here
        a.deleteLearnedWords(now = 10_000)
        a.sync(remote)
        assertEquals(10_000, remote.data()?.resetEpochMillis)
        assertTrue(remote.data()?.dictionaries.isNullOrEmpty())
        b.sync(remote)
        assertEquals(emptyMap(), b.words())
    }

    @Test fun nothingIsDoneToThisPhoneWhenNothingChanged() {
        val a = phone("xin" to word(5, 100))
        a.sync(remote)
        val outcome = a.sync(remote)
        assertFalse(outcome.localChanged)
        assertFalse(outcome.uploaded)
        assertEquals(0, a.store.writes.size)
    }

    @Test fun newWordsOfTheOtherPhoneAreWrittenWithoutClearingThisPhone() {
        val a = phone("xin" to word(5, 100))
        val b = phone("bạn" to word(4, 400))
        a.sync(remote); b.sync(remote); a.sync(remote)
        assertEquals(0, a.store.clearedAll)
        assertEquals(mapOf("xin" to 5, "bạn" to 4), a.words())
    }

    @Test fun anotherPhonesDeleteClearsEverythingHereBeforeWriting() {
        val a = phone("cũ" to word(5, 100))
        val b = phone("khác" to word(5, 20_000))
        b.resetEpoch = 10_000
        b.sync(remote)
        a.sync(remote)
        assertEquals(1, a.store.clearedAll)
        assertEquals(mapOf("khác" to 5), a.words())
    }

    @Test fun otherLanguagesAreKeptSeparately() {
        val a = Phone(FakeLocalStore(mapOf("vi" to dict(words = mapOf("xin" to word(1, 1))), "en-US" to dict(words = mapOf("hello" to word(2, 2))))))
        val b = Phone(FakeLocalStore())
        a.sync(remote); b.sync(remote)
        assertEquals(mapOf("xin" to 1), b.words("vi"))
        assertEquals(mapOf("hello" to 2), b.words("en-US"))
    }

    @Test fun keyboardNotReadyIsReportedAndNothingIsUploaded() {
        val store = FakeLocalStore(ready = false)
        val e = assertFailsWith<SyncException> { SyncEngine(store, remote).sync { 0 } }
        assertEquals(SyncFailure.LOCAL_NOT_READY, e.failure)
        assertEquals(0, remote.writes)
    }

    @Test fun fileFromANewerVersionIsNeverOverwritten() {
        val out = java.io.ByteArrayOutputStream()
        java.util.zip.GZIPOutputStream(out).use { it.write("""{"version":2,"resetEpoch":0,"dictionaries":{}}""".toByteArray()) }
        remote.bytes = out.toByteArray()
        val a = phone("xin" to word(5, 100))
        val before = remote.bytes?.copyOf()
        val e = assertFailsWith<SyncException> { a.sync(remote) }
        assertEquals(SyncFailure.BAD_REMOTE_DATA, e.failure)
        assertTrue(before.contentEquals(remote.bytes))
    }

    @Test fun failuresOfTheNetworkPassThroughAndLeaveThisPhoneAlone() {
        val a = phone("xin" to word(5, 100))
        remote.readFailure = SyncException(SyncFailure.NO_NETWORK, "offline")
        val e = assertFailsWith<SyncException> { a.sync(remote) }
        assertEquals(SyncFailure.NO_NETWORK, e.failure)
        assertEquals(mapOf("xin" to 5), a.words())
        assertEquals(0, a.store.writes.size)
    }

    @Test fun failedUploadIsRepeatedNextTimeWithoutHarm() {
        val b = phone("bạn" to word(4, 400))
        b.sync(remote)
        val a = phone("xin" to word(5, 100))
        remote.writeFailure = SyncException(SyncFailure.SERVER, "boom")
        assertFailsWith<SyncException> { a.sync(remote) }
        remote.writeFailure = null
        a.sync(remote)
        assertEquals(mapOf("xin" to 5, "bạn" to 4), remote.data()?.dictionaries?.get("vi")?.words?.mapValues { it.value.count })
        assertEquals(mapOf("xin" to 5, "bạn" to 4), a.words())
    }

    @Test fun deleteInTheMiddleOfASyncStopsItAndUploadsNothing() {
        val b = phone("bạn" to word(4, 400))
        b.sync(remote)
        val a = phone("xin" to word(5, 100))
        a.store.onFirstWrite = { a.resetEpoch = 99_999 }
        val writesBefore = remote.writes
        val e = assertFailsWith<SyncException> { SyncEngine(a.store, remote).sync { a.resetEpoch } }
        assertEquals(SyncFailure.CHANGED_DURING_SYNC, e.failure)
        assertEquals(writesBefore, remote.writes)
    }

    @Test fun deletingTheCopyInGoogleDriveAsksTheRemoteStore() {
        SyncEngine(FakeLocalStore(), remote).deleteRemote()
        assertEquals(1, remote.deleted)
        assertNull(remote.bytes)
    }

    // ---- a sync must never lose a learned word and never send an incomplete picture of this phone ----

    private val everything = mapOf("vi" to dict(
        words = mapOf("xin" to word(5, 100), "chao" to word(2, 200), "ban" to word(3, 300)),
        ngrams = mapOf(ngram("chao", "xin") to word(2, 200), ngram("ban", "chao") to word(3, 300)),
    ))

    private fun withoutChao(all: Map<String, LearnedDictionary>) = all.mapValues { (_, d) ->
        d.copy(words = d.words - "chao", ngrams = d.ngrams.filterKeys { it.word != "chao" && "chao" !in it.prevWords })
    }

    private fun assertNothingLost(before: Map<String, LearnedDictionary>, after: Map<String, LearnedDictionary>) {
        for ((tag, d) in before) {
            for ((k, v) in d.words) assertTrue((after[tag]?.words?.get(k)?.count ?: -1) >= v.count, "lost word $k")
            for ((k, v) in d.ngrams) assertTrue((after[tag]?.ngrams?.get(k)?.count ?: -1) >= v.count, "lost pair $k")
        }
    }

    @Test fun incompleteReadOfThisPhoneUploadsNothingWhenDriveHasOtherWords() {
        val other = phone("bạn" to word(4, 400))
        other.sync(remote)
        val before = remote.bytes?.copyOf()
        val store = FakeLocalStore(everything)
        store.partialFirstRead = ::withoutChao
        val e = assertFailsWith<SyncException> { SyncEngine(store, remote).sync { 0 } }
        assertEquals(SyncFailure.LOCAL_WORDS_CHANGED, e.failure)
        assertTrue(before.contentEquals(remote.bytes), "the file in Google Drive must stay as it was")
        assertNothingLost(everything, store.dictionaries)
    }

    @Test fun incompleteReadOfThisPhoneUploadsNothingWhenThereIsNoFileYet() {
        val store = FakeLocalStore(everything)
        store.partialFirstRead = ::withoutChao
        val e = assertFailsWith<SyncException> { SyncEngine(store, remote).sync { 0 } }
        assertEquals(SyncFailure.LOCAL_WORDS_CHANGED, e.failure)
        assertEquals(0, remote.writes)
        assertNothingLost(everything, store.dictionaries)
    }

    @Test fun incompleteReadBeforeAnotherPhonesDeleteNeverClearsThisPhone() {
        val other = phone("khác" to word(5, 20_000))
        other.resetEpoch = 10_000
        other.sync(remote)
        val store = FakeLocalStore(mapOf("vi" to dict(words = mapOf("mới" to word(2, 30_000), "nữa" to word(1, 31_000)))))
        store.partialFirstRead = { all -> all.mapValues { it.value.copy(words = it.value.words - "nữa") } }
        val e = assertFailsWith<SyncException> { SyncEngine(store, remote).sync { 0 } }
        assertEquals(SyncFailure.LOCAL_WORDS_CHANGED, e.failure)
        assertEquals(0, store.clearedAll)
        assertTrue("nữa" in store.dictionaries.getValue("vi").words)
    }

    @Test fun anEntryThatIsMissingAfterWritingStopsTheSyncBeforeTheUpload() {
        val other = phone("bạn" to word(4, 400))
        other.sync(remote)
        val before = remote.bytes?.copyOf()
        val store = FakeLocalStore(everything)
        store.loseWordsOnWrite = setOf("chao")
        val e = assertFailsWith<SyncException> { SyncEngine(store, remote).sync { 0 } }
        assertEquals(SyncFailure.LOCAL_WORDS_CHANGED, e.failure)
        assertTrue(before.contentEquals(remote.bytes))
    }

    @Test fun aWordNeverNeedsClearingEvenWhenWritingOvershootsTheCount() {
        // "w" typed 5 times alone here; the other phone typed "p w" 5 times: adding the pair also raises "w"
        val a = Phone(FakeLocalStore(mapOf("vi" to dict(words = mapOf("w" to word(5, 100), "p" to word(1, 1))))))
        val b = Phone(FakeLocalStore(mapOf("vi" to dict(
            words = mapOf("w" to word(5, 200), "p" to word(5, 200)),
            ngrams = mapOf(ngram("w", "p") to word(5, 200)),
        ))))
        val before = a.store.dictionaries.toMap()
        a.sync(remote); b.sync(remote); a.sync(remote)
        assertEquals(0, a.store.clearedAll)
        assertEquals(0, b.store.clearedAll)
        assertNothingLost(before, a.store.dictionaries)
        // counts may end a little higher, but they settle: nothing changes any more after a few rounds
        repeat(4) { b.sync(remote); a.sync(remote) }
        val settledA = a.store.dictionaries.toMap()
        val settledB = b.store.dictionaries.toMap()
        val bytes = remote.bytes?.copyOf()
        repeat(2) { b.sync(remote); a.sync(remote) }
        assertEquals(settledA, a.store.dictionaries)
        assertEquals(settledB, b.store.dictionaries)
        assertTrue(bytes.contentEquals(remote.bytes))
    }
}
