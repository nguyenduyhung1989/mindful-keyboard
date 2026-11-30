// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import helium314.keyboard.latin.R

/** One tab of the bottom bar: the route it opens and how it looks. */
class SettingsTab(val route: String, @StringRes val label: Int, @DrawableRes val icon: Int)

/** The three top screens of the app; only they show the bottom bar. Every other route is a sub-screen and hides it. */
object SettingsTabs {
    val tabs = listOf(
        SettingsTab(SettingsDestination.MyThemes, R.string.tab_themes, R.drawable.ic_mk_nav_themes),
        SettingsTab(SettingsDestination.Mindfulness, R.string.tab_mindfulness, R.drawable.ic_mk_nav_mindful),
        SettingsTab(SettingsDestination.Settings, R.string.tab_settings, R.drawable.ic_mk_nav_settings),
    )

    /** The routes of the tabs, first tab first. */
    val routes: List<String> get() = tabs.map { it.route }

    fun isTab(route: String?): Boolean = route != null && route in routes

    /** The bar is shown on a top screen, and hidden on every sub-screen (also while the on-screen keyboard is open). */
    fun showsBottomBar(route: String?, imeVisible: Boolean = false): Boolean = isTab(route) && !imeVisible
}

/** Reads the back stack by itself, so only the bar recomposes when the screen changes. */
@Composable
fun SettingsBottomBar(navController: NavController, onSelect: (String) -> Unit) {
    val route = navController.currentBackStackEntryAsState().value?.destination?.route
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    if (!SettingsTabs.showsBottomBar(route, imeVisible)) return
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        SettingsTabs.tabs.forEach { tab ->
            NavigationBarItem(
                selected = route == tab.route,
                onClick = { onSelect(tab.route) },
                icon = { Icon(painterResource(tab.icon), null) },
                label = { Text(stringResource(tab.label), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
        }
    }
}
