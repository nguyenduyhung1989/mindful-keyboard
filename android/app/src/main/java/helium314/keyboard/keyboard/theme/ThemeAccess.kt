// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.theme

/** Whether a theme is free or (once the paywall is switched on) paid. Every theme declares one. */
enum class ThemeTier { FREE, PREMIUM }

/**
 * The one switch for paid themes. While [PAYWALL_ENABLED] is false every theme can be applied; flipping it to true makes
 * [ThemeTier.PREMIUM] themes need to be owned. There is no billing yet, so "owned" is a parameter.
 */
object ThemeAccess {
    const val PAYWALL_ENABLED = false

    /** Whether [choice] may be applied. [paywallEnabled] is a parameter only so the rule can be tested with the switch on. */
    fun canApply(choice: ThemeChoice, owned: Boolean, paywallEnabled: Boolean = PAYWALL_ENABLED): Boolean =
        !paywallEnabled || choice.tier == ThemeTier.FREE || owned
}
