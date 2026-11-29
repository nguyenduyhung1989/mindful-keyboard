// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.sync

/** The learned words of this phone, as the keyboard keeps them. */
interface LearnedWordsStore {
    /** All learned words by language tag, or null when the keyboard has not loaded them yet. */
    fun readAll(): Map<String, LearnedDictionary>?
    fun clearAll()
    fun clear(languageTag: String)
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
     */
    fun sync(readLocalResetEpoch: () -> Long): SyncOutcome {
        val epoch = readLocalResetEpoch()
        val localDictionaries = local.readAll()
            ?: throw SyncException(SyncFailure.LOCAL_NOT_READY, "The keyboard has not loaded its words")
        val remoteData = remote.read()?.let { LearnedWordsCodec.decode(it) }
        val plan = SyncPlanner.plan(LearnedData(epoch, localDictionaries.filterValues { !it.isEmpty }), remoteData)
        if (readLocalResetEpoch() != epoch) throw changed()
        val localChanged = applyToLocal(localDictionaries, plan)
        if (readLocalResetEpoch() != epoch) throw changed()
        if (plan.upload) remote.write(LearnedWordsCodec.encode(plan.target))
        return SyncOutcome(plan.target.resetEpochMillis, plan.upload, localChanged)
    }

    /** Deletes the copy in Google Drive. This phone keeps its words. */
    fun deleteRemote() = remote.delete()

    private fun applyToLocal(current: Map<String, LearnedDictionary>, plan: SyncPlan): Boolean {
        val empty = LearnedDictionary()
        if (plan.wipeLocalFirst) {
            val hadWords = current.values.any { !it.isEmpty }
            local.clearAll()
            for ((tag, wanted) in plan.target.dictionaries) local.apply(tag, LearnedWordsWritePlan.plan(empty, wanted))
            return hadWords || plan.target.dictionaries.isNotEmpty()
        }
        var changed = false
        for ((tag, wanted) in plan.target.dictionaries) {
            val have = current[tag] ?: empty
            if (have == wanted) continue
            changed = true
            val ops = LearnedWordsWritePlan.plan(have, wanted)
            if (LearnedWordsWritePlan.simulate(have, ops) == wanted) {
                local.apply(tag, ops)
            } else {
                // the counters of the native dictionary only go up and the shorter runs go up together with the longer ones:
                // when writing the difference would overshoot, writing everything again gives the exact state
                local.clear(tag)
                local.apply(tag, LearnedWordsWritePlan.plan(empty, wanted))
            }
        }
        return changed
    }

    private fun changed() = SyncException(SyncFailure.CHANGED_DURING_SYNC, "The learned words were deleted during the sync")
}
