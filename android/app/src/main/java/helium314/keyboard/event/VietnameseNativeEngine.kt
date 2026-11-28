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
    /** "Gõ tắt": replace a typed shortcut by its phrase at the word boundary. */
    val useMacro: Boolean = false,
    /** "Gõ nhanh phụ âm đầu": f=ph, j=gi, w=qu at the start of a word, applied at the word boundary. */
    val quickStartConsonant: Boolean = false,
    /** "Gõ nhanh phụ âm cuối": h=nh, k=ch, g=ng at the end of a word, applied at the word boundary. */
    val quickEndConsonant: Boolean = false,
    /** the text shortcut table; only used when [useMacro] is set */
    val macros: List<VietnameseMacro> = emptyList(),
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

        private var lastMacrosJson: String? = null
        private var lastMacros: List<VietnameseMacro> = emptyList()

        @JvmStatic
        fun update(
            inputType: Int, modernOrthography: Boolean, quickTelex: Boolean, autoRestore: Boolean,
            useMacro: Boolean, quickStartConsonant: Boolean, quickEndConsonant: Boolean, macrosJson: String?,
        ) {
            if (macrosJson != lastMacrosJson) {
                lastMacros = VietnameseMacros.decode(macrosJson)
                lastMacrosJson = macrosJson
            }
            current = VietnameseConfig(
                inputType, modernOrthography, quickTelex, autoRestore,
                useMacro, quickStartConsonant, quickEndConsonant, lastMacros,
            )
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
        /** the typed shortcut ([backspaces] code points) is replaced by its phrase */
        const val REPLACE_MACRO = 4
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

    /**
     * Whether the native engine could be loaded. When it cannot (e.g. JVM unit tests, a missing ABI),
     * the Vietnamese combiner is not used and the keyboard keeps working without Vietnamese conversion
     * instead of crashing.
     */
    @JvmStatic
    val isAvailable: Boolean = try {
        System.loadLibrary("jni_openkey")
        true
    } catch (e: UnsatisfiedLinkError) {
        helium314.keyboard.latin.utils.Log.e("VietnameseNativeEngine", "cannot load jni_openkey, Vietnamese conversion disabled", e)
        false
    }

    @JvmStatic
    private external fun nativeConfigure(
        inputType: Int, modernOrthography: Int, quickTelex: Int, autoRestore: Int,
        useMacro: Int, quickStartConsonant: Int, quickEndConsonant: Int,
        shortcuts: Array<ByteArray>, phrases: Array<ByteArray>,
    )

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
        val macros = if (config.useMacro) config.macros else emptyList()
        nativeConfigure(
            config.inputType, config.modernOrthography.toInt(), config.quickTelex.toInt(), config.autoRestore.toInt(),
            config.useMacro.toInt(), config.quickStartConsonant.toInt(), config.quickEndConsonant.toInt(),
            Array(macros.size) { macros[it].shortcut.toByteArray(Charsets.UTF_8) },
            Array(macros.size) { macros[it].phrase.toByteArray(Charsets.UTF_8) },
        )
        appliedConfig = config
    }

    private fun Boolean.toInt() = if (this) 1 else 0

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
