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

import android.text.format.DateUtils
import androidx.annotation.DrawableRes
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState as collectFlowAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.app.LocalNavController
import dev.patrickgold.florisboard.app.PreferenceRecovery
import dev.patrickgold.florisboard.app.Routes
import dev.patrickgold.florisboard.dictate.data.history.DictateHistoryStore
import dev.patrickgold.florisboard.dictate.data.stats.DictateStats
import dev.patrickgold.florisboard.lib.compose.FlorisScreen
import dev.patrickgold.florisboard.lib.util.InputMethodUtils
import dev.patrickgold.jetpref.datastore.model.collectAsState
import dev.patrickgold.jetpref.material.ui.JetPrefAlertDialog
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.florisboard.lib.android.showLongToast
import org.florisboard.lib.compose.FlorisErrorCard
import org.florisboard.lib.compose.FlorisWarningCard
import org.florisboard.lib.compose.stringRes
import java.text.NumberFormat
import java.time.LocalDate
import java.time.ZoneId

/**
 * The home screen's Pon-chan artwork (customization #8). This is the single reference point for the
 * image: when a home-specific artwork is made later, only this drawable changes — the layout below
 * never names the file. For now it reuses the floating button's B artwork (smile, holding the white
 * cat plush), which matches the design's home illustration.
 */
@DrawableRes
val DictateHomeCharacterDrawable: Int = R.drawable.dictate_bubble_face

/**
 * Dictate home screen (customization #8, design ver.1): the app's start destination since the
 * settings list moved behind the "Settings" tab. Pon-chan with a greeting bubble, a "today" card
 * (characters / time spoken / day streak, fed by the per-day stores in [DictateStats]), the three
 * most recent transcriptions, and the shared bottom bar. No big microphone button — dictation
 * starts from the floating button over other apps. The IME / settings-recovery warning cards the
 * old start screen carried live on at the top, so no important guidance is lost.
 *
 * Colours are the fixed design palette (cream / deep blue / light blue) via the dictate_home_*
 * resources, independent of the app theme and of the recording panel's resources.
 */
@Composable
fun DictateHomeScreen() = FlorisScreen {
    title = stringRes(R.string.settings__home__title)
    navigationIconVisible = false
    previewFieldVisible = false
    iconSpaceReserved = false

    val navController = LocalNavController.current
    val context = LocalContext.current
    val prefs by FlorisPreferenceStore

    bottomBar { DictateBottomBar(DictateTab.HOME) }

    content {
        val surface = colorResource(R.color.dictate_home_surface)
        val primary = colorResource(R.color.dictate_home_primary)
        val accent = colorResource(R.color.dictate_home_accent)
        val textColor = colorResource(R.color.dictate_home_text)

        // One-time import of today's history totals into the per-day stores, so the card below is
        // right on the first open after the update (later dictations record directly). Runs once;
        // DictateStats.seedDailyTotalsFromHistory guards itself with the seeded flag as well.
        LaunchedEffect(Unit) {
            if (!prefs.dictate.statsDailySeeded.get()) {
                val todayStart = LocalDate.now()
                    .atStartOfDay(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli()
                var chars = 0L
                var secs = 0L
                for (entry in DictateHistoryStore.flow(context).first()) {
                    if (!entry.failed && entry.createdAt >= todayStart) {
                        chars += entry.text.length
                        secs += entry.durationSecs
                    }
                }
                DictateStats.seedDailyTotalsFromHistory(prefs, chars, secs)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(surface)
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // --- Warnings carried over from the old start screen (IME state, settings recovery) ---
            val isFlorisBoardEnabled by InputMethodUtils.observeIsFlorisboardEnabled(foregroundOnly = true)
            val isFlorisBoardSelected by InputMethodUtils.observeIsFlorisboardSelected(foregroundOnly = true)
            if (!isFlorisBoardEnabled) {
                FlorisErrorCard(
                    modifier = Modifier.fillMaxWidth(),
                    showIcon = false,
                    text = stringRes(R.string.settings__home__ime_not_enabled),
                    onClick = { InputMethodUtils.showImeEnablerActivity(context) },
                )
            } else if (!isFlorisBoardSelected) {
                FlorisWarningCard(
                    modifier = Modifier.fillMaxWidth(),
                    showIcon = false,
                    text = stringRes(R.string.settings__home__ime_not_selected),
                    onClick = { InputMethodUtils.showImePicker(context) },
                )
            }

            val settingsUnreadable by PreferenceRecovery.pending.collectFlowAsState()
            var showRecoveryDialog by remember { mutableStateOf(false) }
            val recoveryScope = rememberCoroutineScope()
            if (settingsUnreadable) {
                FlorisErrorCard(
                    modifier = Modifier.fillMaxWidth(),
                    showIcon = false,
                    text = stringRes(R.string.dictate__settings_unreadable_card),
                    onClick = { showRecoveryDialog = true },
                )
            }
            if (showRecoveryDialog) {
                JetPrefAlertDialog(
                    title = stringRes(R.string.dictate__settings_unreadable_title),
                    confirmLabel = stringRes(R.string.action__restore),
                    onConfirm = {
                        showRecoveryDialog = false
                        recoveryScope.launch {
                            PreferenceRecovery.restore(context).onFailure {
                                context.showLongToast(R.string.dictate__settings_restore_failed)
                            }
                        }
                    },
                    neutralLabel = stringRes(R.string.action__delete),
                    onNeutral = {
                        showRecoveryDialog = false
                        PreferenceRecovery.discard(context)
                    },
                    dismissLabel = stringRes(R.string.action__cancel),
                    onDismiss = { showRecoveryDialog = false },
                ) {
                    Text(stringRes(R.string.dictate__settings_unreadable_message))
                }
            }

            // --- Pon-chan + greeting bubble ---
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Image(
                    painter = painterResource(DictateHomeCharacterDrawable),
                    contentDescription = null,
                    modifier = Modifier
                        .size(200.dp)
                        .clip(RoundedCornerShape(24.dp)),
                    contentScale = ContentScale.Crop,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = accent, contentColor = textColor),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(
                        text = stringRes(R.string.dictate__home_greeting),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }

            // --- "What your voice made today" card ---
            val dailyCharsRaw by prefs.dictate.statsDailyChars.collectAsState()
            val dailySecsRaw by prefs.dictate.statsDailySecs.collectAsState()
            val streakCurrent by prefs.dictate.statsStreakCurrent.collectAsState()
            val lastDayEpoch by prefs.dictate.statsLastDayEpoch.collectAsState()
            val today = LocalDate.now().toEpochDay()
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color.White, contentColor = textColor),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringRes(R.string.dictate__home_today_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = primary,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        HomeStatItem(
                            value = NumberFormat.getIntegerInstance()
                                .format(DictateStats.dailyChars(dailyCharsRaw, today)),
                            label = stringRes(R.string.dictate__stats_chars),
                            valueColor = primary,
                            labelColor = textColor,
                        )
                        HomeStatItem(
                            value = formatHomeDuration(DictateStats.dailySeconds(dailySecsRaw, today)),
                            label = stringRes(R.string.dictate__stats_spoken),
                            valueColor = primary,
                            labelColor = textColor,
                        )
                        HomeStatItem(
                            value = NumberFormat.getIntegerInstance()
                                .format(DictateStats.displayStreak(streakCurrent, lastDayEpoch, today).toLong()),
                            label = stringRes(R.string.dictate__stats_streak),
                            valueColor = primary,
                            labelColor = textColor,
                        )
                    }
                }
            }

            // --- Most recent transcriptions (tap through to the full history) ---
            val entries by remember { DictateHistoryStore.flow(context) }
                .collectFlowAsState(initial = emptyList())
            val recent = entries
                .filter { !it.failed }
                .sortedByDescending { it.createdAt }
                .take(3)
            Text(
                text = stringRes(R.string.dictate__home_recent_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = textColor,
            )
            if (recent.isEmpty()) {
                Text(
                    text = stringRes(R.string.dictate__home_recent_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = textColor,
                )
            } else {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color.White, contentColor = textColor),
                ) {
                    Column {
                        recent.forEachIndexed { index, entry ->
                            if (index > 0) {
                                HorizontalDivider(color = accent.copy(alpha = 0.4f))
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { navController.navigate(Routes.Settings.DictateHistory) }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = DateUtils.formatDateTime(
                                        context, entry.createdAt, DateUtils.FORMAT_SHOW_TIME,
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = primary,
                                )
                                Text(
                                    text = entry.text,
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = textColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeStatItem(value: String, label: String, valueColor: Color, labelColor: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = valueColor,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = labelColor,
        )
    }
}

/** Compact duration for the home card: `3h`, `3h 12m`, `12m`, `45s` (same shape as the stats screen). */
private fun formatHomeDuration(totalSeconds: Long): String {
    val s = totalSeconds.coerceAtLeast(0L)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return when {
        h > 0 -> if (m > 0) "${h}h ${m}m" else "${h}h"
        m > 0 -> "${m}m"
        else -> "${sec}s"
    }
}
