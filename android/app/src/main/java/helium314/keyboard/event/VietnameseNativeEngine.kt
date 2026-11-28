// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.event

/** User-facing settings of the Vietnamese engine. [inputType] values match OpenKey's `vKeyInputType`. */
data class VietnameseConfig(
    val inputType: Int = INPUT_TELEX,
    /** false: old tone placement (hòa), true: new tone placement (hoà). */
    val modernOrthography: Boolean = false,
    /** cc=ch, gg=gi, kk=kh, nn=ng, qq=qu, pp=ph, tt=th, uu=ươ. */
    val quickTelex: Boolean = false,
    /** restore words that are not valid Vietnamese (e.g. "facebook") at the word boundary. */
    val autoRestore: Boolean = true,
) {
    companion object {
        const val INPUT_TELEX = 0
        const val INPUT_VNI = 1
        const val INPUT_SIMPLE_TELEX_1 = 2
        const val INPUT_SIMPLE_TELEX_2 = 3

        /** The configuration the engine gets at the start of each word. Updated by SettingsValues. */
        @Volatile
        var current = VietnameseConfig()
            private set

        @JvmStatic
        fun update(inputType: Int, modernOrthography: Boolean, quickTelex: Boolean, autoRestore: Boolean) {
            current = VietnameseConfig(inputType, modernOrthography, quickTelex, autoRestore)
        }

        /** For tests: use [config] until the next [update]. */
        fun override(config: VietnameseConfig) {
            current = config
        }
    }
}

/** What the engine asks the shell to do for one key; mirrors OpenKey's `vKeyHookState`. */
class VietnameseKeyResult(
    val code: Int,
    /** number of code points to remove from the end of the current engine word */
    val backspaces: Int,
    /** code points to add after removing [backspaces], in display order */
    val chars: IntArray,
) {
    companion object {
        /** the engine does not treat this character as a key */
        const val UNKNOWN = -1
        const val DO_NOTHING = 0
        const val WILL_PROCESS = 1
        const val RESTORE = 3
        const val RESTORE_AND_START_NEW_SESSION = 5

        val unknown = VietnameseKeyResult(UNKNOWN, 0, IntArray(0))
    }
}

/** A Vietnamese typing engine; implemented by OpenKey through JNI, faked in JVM tests. */
interface VietnameseKeyEngine {
    /** (Re)apply [config] and start a new word. */
    fun configure(config: VietnameseConfig)

    /** Feed one typed character, or [DELETE] for backspace. */
    fun key(ch: Int): VietnameseKeyResult

    /** End the current word without any output. */
    fun breakWord()

    companion object {
        const val DELETE = -1
    }
}

/** The OpenKey C++ engine (libjni_openkey), shared with the Windows build. */
object VietnameseNativeEngine : VietnameseKeyEngine {
    private var appliedConfig: VietnameseConfig? = null

    init {
        System.loadLibrary("jni_openkey")
    }

    @JvmStatic
    private external fun nativeConfigure(inputType: Int, modernOrthography: Int, quickTelex: Int, autoRestore: Int)

    @JvmStatic
    private external fun nativeBreak()

    @JvmStatic
    private external fun nativeKey(ch: Int): IntArray

    @Synchronized
    override fun configure(config: VietnameseConfig) {
        if (config == appliedConfig) {
            nativeBreak()
            return
        }
        nativeConfigure(config.inputType, if (config.modernOrthography) 1 else 0, if (config.quickTelex) 1 else 0, if (config.autoRestore) 1 else 0)
        appliedConfig = config
    }

    @Synchronized
    override fun key(ch: Int): VietnameseKeyResult {
        val result = nativeKey(ch)
        if (result.isEmpty() || result[0] == VietnameseKeyResult.UNKNOWN) return VietnameseKeyResult.unknown
        return VietnameseKeyResult(result[0], result[1], result.copyOfRange(3, 3 + result[2]))
    }

    @Synchronized
    override fun breakWord() {
        nativeBreak()
    }
}
