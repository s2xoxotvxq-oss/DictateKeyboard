/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.app.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.colorResource
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.LocalNavController
import dev.patrickgold.florisboard.app.Routes
import org.florisboard.lib.compose.stringRes

/** The four destinations of the shared bottom bar (customization #8, design ver.1; dictionary added in #19). */
enum class DictateTab { HOME, HISTORY, DICTIONARY, SETTINGS }

/**
 * Shared bottom navigation for the home / history / dictionary / settings-root screens
 * (customization #8; the dictionary tab was added in #19, in the same order as the owner's
 * reference layout: home, history, dictionary, settings — drawn with this app's own design).
 * Fixed design colours (cream bar, deep-blue selection) instead of theme colours, like the
 * recording panel before it. Tab switches pop back to the home route so the back stack never
 * piles up one tab on top of another.
 */
@Composable
fun DictateBottomBar(current: DictateTab) {
    val navController = LocalNavController.current
    val surface = colorResource(R.color.dictate_home_surface)
    val primary = colorResource(R.color.dictate_home_primary)
    val accent = colorResource(R.color.dictate_home_accent)
    val text = colorResource(R.color.dictate_home_text)
    val itemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = primary,
        selectedTextColor = primary,
        indicatorColor = accent,
        unselectedIconColor = text.copy(alpha = 0.6f),
        unselectedTextColor = text.copy(alpha = 0.6f),
    )

    fun go(route: Any) {
        navController.navigate(route) {
            popUpTo(Routes.Settings.Home) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    NavigationBar(containerColor = surface, contentColor = text) {
        NavigationBarItem(
            selected = current == DictateTab.HOME,
            onClick = { if (current != DictateTab.HOME) go(Routes.Settings.Home) },
            icon = { Icon(Icons.Filled.Home, contentDescription = null) },
            label = { Text(stringRes(R.string.dictate__home_tab_home)) },
            colors = itemColors,
        )
        NavigationBarItem(
            selected = current == DictateTab.HISTORY,
            onClick = { if (current != DictateTab.HISTORY) go(Routes.Settings.DictateHistory) },
            icon = { Icon(Icons.Filled.History, contentDescription = null) },
            label = { Text(stringRes(R.string.dictate__history_title)) },
            colors = itemColors,
        )
        NavigationBarItem(
            selected = current == DictateTab.DICTIONARY,
            onClick = { if (current != DictateTab.DICTIONARY) go(Routes.Settings.DictateDictionary) },
            icon = { Icon(Icons.Filled.MenuBook, contentDescription = null) },
            label = { Text(stringRes(R.string.dictate__settings_dictionary_title)) },
            colors = itemColors,
        )
        NavigationBarItem(
            selected = current == DictateTab.SETTINGS,
            onClick = { if (current != DictateTab.SETTINGS) go(Routes.Settings.SettingsRoot) },
            icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
            label = { Text(stringRes(R.string.settings__title)) },
            colors = itemColors,
        )
    }
}
