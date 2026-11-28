// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.latin

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import helium314.keyboard.latin.utils.KeySounds

/**
 * Plays one of our own key sounds through a [SoundPool]: the sample is loaded once when it is chosen, and [play] only
 * starts the stream, so it never blocks typing. Nothing is loaded while the system sound is chosen.
 */
class KeySoundPlayer(context: Context) {
    private val appContext = context.applicationContext
    private var pool: SoundPool? = null
    private var currentId = KeySounds.SYSTEM
    private var sampleId = 0

    @Volatile private var ready = false
    @Volatile private var playWhenReady = false
    @Volatile private var pendingRate = 1f
    @Volatile private var pendingVolume = KeySounds.DEFAULT_VOLUME

    /** Makes [id] the sound to play. Does nothing when it already is; the system sound frees the samples. */
    @Synchronized
    fun select(id: String) {
        val resolved = KeySounds.resolve(id)
        if (resolved == currentId) return
        currentId = resolved
        ready = false
        val old = pool
        if (old != null && sampleId != 0) old.unload(sampleId)
        sampleId = 0
        val resId = KeySounds.byId(resolved)?.resId ?: 0
        if (resId == 0) {
            old?.release()
            pool = null
            return
        }
        val soundPool = old ?: createPool().also { pool = it }
        sampleId = soundPool.load(appContext, resId, 1)
    }

    private fun createPool() = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()
        .also { soundPool ->
            soundPool.setOnLoadCompleteListener { _, id, status ->
                if (status == 0 && id == sampleId) {
                    ready = true
                    if (playWhenReady) {
                        playWhenReady = false
                        play(pendingRate, pendingVolume)
                    }
                }
            }
        }

    /** Plays the chosen sound; false if the system sound is chosen or the sample is not loaded yet (then nothing is played). */
    fun play(rate: Float, volume: Float): Boolean {
        val soundPool = pool
        if (!ready || soundPool == null) return false
        soundPool.play(sampleId, volume, volume, 1, 0, rate)
        return true
    }

    /** Like [play], but if the sample is still loading it is played as soon as it is there (for the preview). */
    fun playWhenLoaded(rate: Float, volume: Float) {
        pendingRate = rate
        pendingVolume = volume
        if (!play(rate, volume)) playWhenReady = pool != null
    }

    @Synchronized
    fun release() {
        pool?.release()
        pool = null
        ready = false
        sampleId = 0
        currentId = KeySounds.SYSTEM
    }

    companion object {
        private var previewPlayer: KeySoundPlayer? = null

        /** Plays [id] once at [volumeSetting] (the volume setting; negative is the system default) for the settings screens. */
        @JvmStatic
        @Synchronized
        fun preview(context: Context, id: String, volumeSetting: Float) {
            val resolved = KeySounds.resolve(id)
            if (resolved == KeySounds.SYSTEM) {
                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                audioManager.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, volumeSetting)
                return
            }
            val player = previewPlayer ?: KeySoundPlayer(context).also { previewPlayer = it }
            player.select(resolved)
            player.playWhenLoaded(KeySounds.RATE_NORMAL, KeySounds.volumeFor(volumeSetting))
        }
    }
}
