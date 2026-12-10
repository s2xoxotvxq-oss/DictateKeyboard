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

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.app.LocalNavController
import dev.patrickgold.florisboard.app.Routes
import dev.patrickgold.florisboard.app.settings.dictate.providerDisplayName
import dev.patrickgold.florisboard.dictate.DictateLanguages
import dev.patrickgold.florisboard.lib.compose.FlorisScreen
import dev.patrickgold.jetpref.datastore.model.collectAsState as collectPrefAsState
import kotlinx.coroutines.launch
import org.florisboard.lib.compose.stringRes

/**
 * Settings top screen (customization #10, design ver.1): what the "Settings" tab shows since #10.
 * Only what is used day to day is on the surface — the large rows (provider / language,
 * each with the current value as its summary; a third, dictionary, row left in #22 because
 * the dictionary has its own bottom-bar tab since #19), the floating-button group (visibility
 * switch, the fixed Pon-chan icon, the "keep a copy" result-card switch, and — since #18 — the
 * pause-other-audio switch, which looks at the same pref as the recording settings; #22 added
 * the real-time transcription and keep-screen-awake switches to this group, moved up from the
 * recording settings) — and one
 * "Other" row at the bottom that leads to the full settings list ([SettingsAllScreen]), which
 * kept everything the old top had (its IME warning cards were removed in #18).
 *
 * Colours are the fixed design palette via the dictate_home_* resources, like the home screen.
 */
@Composable
fun SettingsRootScreen() = FlorisScreen {
    title = stringRes(R.string.settings__title)
    navigationIconVisible = false
    previewFieldVisible = false
    iconSpaceReserved = false

    // The character's small round face beside the title, the same form as the other tab
    // screens' headings (#20).
    titleContent = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(DictateHomeCharacterDrawable),
                contentDescription = null,
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape),
                contentScale = ContentScale.Crop,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringRes(R.string.settings__title),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    val navController = LocalNavController.current
    val prefs by FlorisPreferenceStore

    bottomBar { DictateBottomBar(DictateTab.SETTINGS) }

    content {
        val surface = colorResource(R.color.dictate_home_surface)
        val primary = colorResource(R.color.dictate_home_primary)
        val accent = colorResource(R.color.dictate_home_accent)
        val textColor = colorResource(R.color.dictate_home_text)
        val scope = rememberCoroutineScope()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(surface)
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // --- The two large rows: provider / language (dictionary left in #22) ---
            // Summaries mirror the Dictate hub screen's rows, so both places tell the same story.
            val transcriptionProviderId by prefs.dictate.transcriptionProviderId.collectPrefAsState()
            val accounts by prefs.dictate.providerAccounts.collectPrefAsState()
            val providerName = remember(transcriptionProviderId, accounts) {
                providerDisplayName(transcriptionProviderId, accounts)
            }
            val selectionRaw by prefs.dictate.inputLanguages.collectPrefAsState()
            val detectLabel = stringRes(R.string.dictate__language_detect)
            val languagesSummary = remember(selectionRaw, detectLabel) {
                DictateLanguages.parseSelection(selectionRaw).joinToString(", ") {
                    if (it.code == DictateLanguages.DETECT) detectLabel else it.displayName()
                }
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color.White, contentColor = textColor),
            ) {
                Column {
                    SettingsTopRow(
                        icon = Icons.Default.Cloud,
                        title = stringRes(R.string.dictate__settings_provider_title),
                        summary = providerName,
                        primary = primary,
                        textColor = textColor,
                        onClick = { navController.navigate(Routes.Settings.DictateProviders) },
                    )
                    HorizontalDivider(color = accent.copy(alpha = 0.4f))
                    SettingsTopRow(
                        icon = Icons.Default.Translate,
                        title = stringRes(R.string.dictate__settings_language_title),
                        summary = languagesSummary,
                        primary = primary,
                        textColor = textColor,
                        onClick = { navController.navigate(Routes.Settings.DictateLanguages) },
                    )
                    // No dictionary row here any more (#22): the dictionary has its own
                    // bottom-bar tab since #19, so this row only duplicated it. The tab and
                    // the dictionary screen are untouched.
                }
            }

            // --- Floating button group ---
            Text(
                text = stringRes(R.string.dictate__floating_button_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = primary,
            )
            val floatingEnabled by prefs.dictate.floatingButtonEnabled.collectPrefAsState()
            val keepCopy by prefs.dictate.floatingButtonResultCard.collectPrefAsState()
            val pauseOtherAudio by prefs.dictate.audioFocus.collectPrefAsState()
            val realtimeEnabled by prefs.dictate.realtimeTranscription.collectPrefAsState()
            val keepScreenAwake by prefs.dictate.keepScreenAwake.collectPrefAsState()
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color.White, contentColor = textColor),
            ) {
                Column {
                    SettingsTopSwitchRow(
                        icon = Icons.Default.Visibility,
                        title = stringRes(R.string.dictate__settings_floating_show_title),
                        summary = null,
                        checked = floatingEnabled,
                        primary = primary,
                        textColor = textColor,
                        surface = surface,
                        onCheckedChange = { value ->
                            scope.launch { prefs.dictate.floatingButtonEnabled.set(value) }
                        },
                    )
                    HorizontalDivider(color = accent.copy(alpha = 0.4f))
                    // The icon is Pon-chan and fixed (design ver.1): shown, not changeable — no
                    // click action, the row only says what the button currently looks like.
                    // Shown round since #20, the one form the character's face takes in the
                    // settings screens (the headings' small round icon is the same crop).
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Image(
                            painter = painterResource(DictateHomeCharacterDrawable),
                            contentDescription = null,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape),
                            contentScale = ContentScale.Crop,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringRes(R.string.dictate__settings_icon_title),
                                style = MaterialTheme.typography.bodyLarge,
                                color = textColor,
                            )
                            Text(
                                text = stringRes(R.string.dictate__settings_icon_summary),
                                style = MaterialTheme.typography.bodyMedium,
                                color = textColor.copy(alpha = 0.7f),
                            )
                        }
                    }
                    HorizontalDivider(color = accent.copy(alpha = 0.4f))
                    SettingsTopSwitchRow(
                        icon = Icons.Default.ContentCopy,
                        title = stringRes(R.string.dictate__settings_keep_copy_title),
                        summary = stringRes(R.string.dictate__settings_keep_copy_summary),
                        checked = keepCopy,
                        primary = primary,
                        textColor = textColor,
                        surface = surface,
                        onCheckedChange = { value ->
                            scope.launch { prefs.dictate.floatingButtonResultCard.set(value) }
                        },
                    )
                    HorizontalDivider(color = accent.copy(alpha = 0.4f))
                    // The same pref as the recording settings' switch (#18): the bubble is where
                    // dictation starts now, so whether music keeps playing while it records is
                    // decided here too. Both switches read and write audioFocus, so they always
                    // agree.
                    SettingsTopSwitchRow(
                        icon = Icons.Default.VolumeOff,
                        title = stringRes(R.string.dictate__audio_focus_title),
                        summary = stringRes(R.string.dictate__audio_focus_summary),
                        checked = pauseOtherAudio,
                        primary = primary,
                        textColor = textColor,
                        surface = surface,
                        onCheckedChange = { value ->
                            scope.launch { prefs.dictate.audioFocus.set(value) }
                        },
                    )
                    HorizontalDivider(color = accent.copy(alpha = 0.4f))
                    // Moved up from the recording settings in #22: the two recording switches
                    // the owner actually flips belong on the surface with the rest of the
                    // bubble's group, not one screen deep. Same prefs as before — only the
                    // switches moved. This one is the plain on/off of the recording screen's
                    // three-state row: the show-while-speaking choice (realtimeHidePreview)
                    // keeps whatever value it already has.
                    SettingsTopSwitchRow(
                        icon = Icons.Default.GraphicEq,
                        title = stringRes(R.string.dictate__realtime_title),
                        summary = stringRes(R.string.dictate__realtime_summary),
                        checked = realtimeEnabled,
                        primary = primary,
                        textColor = textColor,
                        surface = surface,
                        onCheckedChange = { value ->
                            scope.launch { prefs.dictate.realtimeTranscription.set(value) }
                        },
                    )
                    HorizontalDivider(color = accent.copy(alpha = 0.4f))
                    // Moved up from the recording settings in #22, like the switch above.
                    SettingsTopSwitchRow(
                        icon = Icons.Default.BrightnessHigh,
                        title = stringRes(R.string.dictate__keep_screen_awake_title),
                        summary = stringRes(R.string.dictate__keep_screen_awake_summary),
                        checked = keepScreenAwake,
                        primary = primary,
                        textColor = textColor,
                        surface = surface,
                        onCheckedChange = { value ->
                            scope.launch { prefs.dictate.keepScreenAwake.set(value) }
                        },
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // --- Everything else, behind one row ---
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color.White, contentColor = textColor),
            ) {
                SettingsTopRow(
                    icon = Icons.Outlined.Build,
                    title = stringRes(R.string.settings__other__title),
                    summary = null,
                    primary = primary,
                    textColor = textColor,
                    onClick = { navController.navigate(Routes.Settings.SettingsAll) },
                )
            }
        }
    }
}

/** One large navigation row of the settings top: icon, title, current-value summary, chevron. */
@Composable
private fun SettingsTopRow(
    icon: ImageVector,
    title: String,
    summary: String?,
    primary: Color,
    textColor: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, contentDescription = null, tint = primary, modifier = Modifier.size(24.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = textColor,
            )
            if (summary != null) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = textColor.copy(alpha = 0.7f),
                )
            }
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = textColor.copy(alpha = 0.5f),
        )
    }
}

/** One switch row of the settings top's floating-button group, in the design palette. */
@Composable
private fun SettingsTopSwitchRow(
    icon: ImageVector,
    title: String,
    summary: String?,
    checked: Boolean,
    primary: Color,
    textColor: Color,
    surface: Color,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, contentDescription = null, tint = primary, modifier = Modifier.size(24.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = textColor,
            )
            if (summary != null) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = textColor.copy(alpha = 0.7f),
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = primary,
                checkedBorderColor = primary,
                uncheckedThumbColor = textColor.copy(alpha = 0.6f),
                uncheckedTrackColor = surface,
                uncheckedBorderColor = textColor.copy(alpha = 0.4f),
            ),
        )
    }
}
