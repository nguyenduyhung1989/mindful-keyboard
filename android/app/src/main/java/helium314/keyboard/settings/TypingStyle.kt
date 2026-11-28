// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import helium314.keyboard.event.VietnameseConfig

/** The choices of the try-typing screen, as the value stored in `vietnamese_input_type`. */
object TypingStyle {
    fun isVni(inputType: Int) = inputType == VietnameseConfig.INPUT_VNI

    /** Telex, with or without "w = ư". */
    fun isTelex(inputType: Int) = !isVni(inputType)

    /** A lone w gives ư in Telex and in Simple Telex 2; only Simple Telex 1 keeps it as w. */
    fun wMakesU(inputType: Int) = isTelex(inputType) && inputType != VietnameseConfig.INPUT_SIMPLE_TELEX_1

    /** The stored value after choosing Telex: keeps the current "w = ư" choice. */
    fun withTelex(inputType: Int): Int = if (isTelex(inputType)) inputType else VietnameseConfig.INPUT_TELEX

    fun withVni(): Int = VietnameseConfig.INPUT_VNI

    /** The stored value after turning "w = ư" on or off (only Telex has it); an unchanged choice keeps its stored value. */
    fun withWMakesU(inputType: Int, on: Boolean): Int = when {
        !isTelex(inputType) -> inputType
        on == wMakesU(inputType) -> inputType
        on -> VietnameseConfig.INPUT_TELEX
        else -> VietnameseConfig.INPUT_SIMPLE_TELEX_1
    }
}
