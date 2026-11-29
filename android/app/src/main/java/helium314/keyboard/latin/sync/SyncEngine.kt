// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.sync

/** The learned words of this phone, as the keyboard keeps them. */
interface LearnedWordsStore {
    /** All learned words by language tag, or null when the keyboard has not loaded them yet. */
    fun readAll(): Map<String, LearnedDictionary>?
    fun clearAll()
    fun apply(languageTag: String, ops: List<WriteOp>)
}

/** The one file in Google Drive. */
interface RemoteStore {
    /** The bytes of the file, or null when there is none. */
    fun read(): ByteArray?
    fun write(bytes: ByteArray)
    fun delete()
}

/**
 * What a sync does.
 * [target] is the state both sides end with, [wipeLocalFirst] says that another phone deleted the learned words (so this phone's
 * older words go before the rest is written), [upload] that the file in Google Drive has to be replaced.
 */
data class SyncPlan(val target: LearnedData, val wipeLocalFirst: Boolean, val upload: Boolean)

object SyncPlanner {
    /**
     * Decides what to do with the words of this phone ([local], with the time of the last delete done or learned about here)
     * and the words in Google Drive ([remote], null when there is no file).
     * - Same delete time: both sides are put together.
     * - Drive has a newer delete time: the words here from before it go; newer ones stay; Drive's words are taken.
     * - This phone has the newer delete time: Drive's words from before it go and the file is replaced.
     */
    fun plan(local: LearnedData, remote: LearnedData?): SyncPlan {
        var wipe = false
        val merged: LearnedData
        if (remote == null) {
            merged = local
        } else if (remote.resetEpochMillis > local.resetEpochMillis) {
            wipe = true
            val kept = LearnedWordsMerge.dropOlderThan(local, remote.resetEpochMillis).copy(resetEpochMillis = remote.resetEpochMillis)
            merged = LearnedWordsMerge.merge(kept, remote)
        } else if (remote.resetEpochMillis < local.resetEpochMillis) {
            val kept = LearnedWordsMerge.dropOlderThan(remote, local.resetEpochMillis).copy(resetEpochMillis = local.resetEpochMillis)
            merged = LearnedWordsMerge.merge(local, kept)
        } else {
            merged = LearnedWordsMerge.merge(local, remote)
        }
        val target = merged.copy(dictionaries = merged.dictionaries
            .mapValues { LearnedWordsWritePlan.normalize(it.value) }
            .filterValues { !it.isEmpty })
        val upload = if (remote == null) {
            target.dictionaries.isNotEmpty() || target.resetEpochMillis > 0
        } else {
            target != remote.copy(dictionaries = remote.dictionaries.filterValues { !it.isEmpty })
        }
        return SyncPlan(target, wipe, upload)
    }
}

/** [resetEpochMillis] is what this phone has to remember as the time of the last delete. */
data class SyncOutcome(val resetEpochMillis: Long, val uploaded: Boolean, val localChanged: Boolean)

class SyncEngine(private val local: LearnedWordsStore, private val remote: RemoteStore) {
    /**
     * Brings this phone and Google Drive to the same learned words. May take a while: call it on a background thread.
     * [readLocalResetEpoch] is read again while working: if the user deletes the learned words meanwhile, the sync stops
     * ([SyncFailure.CHANGED_DURING_SYNC]) so that the deleted words are never sent to Google Drive.
     *
     * A learned word is never lost by a sync. This phone is only ever written to by adding (counts can end a little higher, never
     * lower). The one removal is when another phone deleted all learned words; it only happens when a second read of this phone
     * equals the first. After writing, this phone is read once more: if any word it held before is missing or lower, or there are
     * entries the first read did not show (so the first read was incomplete), the sync stops and sends nothing
     * ([SyncFailure.LOCAL_WORDS_CHANGED]).
     */
    fun sync(readLocalResetEpoch: () -> Long): SyncOutcome {
        val epoch = readLocalResetEpoch()
        val snapshot = local.readAll()
            ?: throw SyncException(SyncFailure.LOCAL_NOT_READY, "The keyboard has not loaded its words")
        val remoteData = remote.read()?.let { LearnedWordsCodec.decode(it) }
        val plan = SyncPlanner.plan(LearnedData(epoch, snapshot.filterValues { !it.isEmpty }), remoteData)
        if (readLocalResetEpoch() != epoch) throw changed()
        val localChanged = applyToLocal(snapshot, plan)
        if (readLocalResetEpoch() != epoch) throw changed()
        verifyLocal(snapshot, plan)
        if (plan.upload) remote.write(LearnedWordsCodec.encode(plan.target))
        return SyncOutcome(plan.target.resetEpochMillis, plan.upload, localChanged)
    }

    /** Deletes the copy in Google Drive. This phone keeps its words. */
    fun deleteRemote() = remote.delete()

    private fun applyToLocal(snapshot: Map<String, LearnedDictionary>, plan: SyncPlan): Boolean {
        val empty = LearnedDictionary()
        if (plan.wipeLocalFirst) {
            // the only place where words are removed: make sure the picture of this phone is complete first
            if (local.readAll() != snapshot) throw localChanged("this phone changed before the delete of the other phone was applied")
            val hadWords = snapshot.values.any { !it.isEmpty }
            local.clearAll()
            for ((tag, wanted) in plan.target.dictionaries) local.apply(tag, LearnedWordsWritePlan.plan(empty, wanted))
            return hadWords || plan.target.dictionaries.isNotEmpty()
        }
        var changed = false
        for ((tag, wanted) in plan.target.dictionaries) {
            val have = snapshot[tag] ?: empty
            if (have == wanted) continue
            changed = true
            // only adds: when it overshoots a count, the count is a little too high, which is harmless
            local.apply(tag, LearnedWordsWritePlan.plan(have, wanted))
        }
        return changed
    }

    private fun verifyLocal(snapshot: Map<String, LearnedDictionary>, plan: SyncPlan) {
        val after = local.readAll() ?: throw localChanged("this phone could not be read after writing")
        // what must still be there: everything, except after another phone's delete the words from before it
        val kept = if (plan.wipeLocalFirst) {
            LearnedWordsMerge.dropOlderThan(LearnedData(0, snapshot), plan.target.resetEpochMillis).dictionaries
        } else snapshot
        for ((tag, before) in kept) {
            val now = after[tag] ?: LearnedDictionary()
            for ((word, stamp) in before.words) if ((now.words[word]?.count ?: -1) < stamp.count) throw localChanged("a word is missing after writing")
            for ((key, stamp) in before.ngrams) if ((now.ngrams[key]?.count ?: -1) < stamp.count) throw localChanged("a word pair is missing after writing")
        }
        // nothing may have appeared that neither the first read nor the plan knows about
        for ((tag, now) in after) {
            val known = snapshot[tag] ?: LearnedDictionary()
            val wanted = plan.target.dictionaries[tag] ?: LearnedDictionary()
            if (now.words.keys.any { it !in known.words && it !in wanted.words } ||
                now.ngrams.keys.any { it !in known.ngrams && it !in wanted.ngrams }
            ) throw localChanged("the first read of this phone was incomplete or it changed meanwhile")
        }
    }

    private fun changed() = SyncException(SyncFailure.CHANGED_DURING_SYNC, "The learned words were deleted during the sync")

    private fun localChanged(why: String) = SyncException(SyncFailure.LOCAL_WORDS_CHANGED, "Nothing was sent: $why")
}
