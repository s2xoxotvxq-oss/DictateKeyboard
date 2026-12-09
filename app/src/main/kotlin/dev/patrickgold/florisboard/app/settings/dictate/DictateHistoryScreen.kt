/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.app.settings.dictate

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DriveFolderUpload
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.collectAsState as collectFlowAsState
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.app.settings.DictateBottomBar
import dev.patrickgold.florisboard.app.settings.DictateHomeCharacterDrawable
import dev.patrickgold.florisboard.app.settings.DictateTab
import dev.patrickgold.florisboard.dictate.DictateController
import dev.patrickgold.florisboard.dictate.data.history.DictateHistoryEntry
import dev.patrickgold.florisboard.dictate.data.history.DictateHistoryExporter
import dev.patrickgold.florisboard.dictate.data.history.DictateHistoryStore
import dev.patrickgold.florisboard.dictate.ui.formatHistoryDuration
import dev.patrickgold.florisboard.dictate.ui.formatHistorySize
import dev.patrickgold.florisboard.lib.compose.FlorisScreen
import dev.patrickgold.florisboard.lib.compose.SwitchRow
import dev.patrickgold.jetpref.datastore.model.collectAsState
import dev.patrickgold.jetpref.material.ui.JetPrefAlertDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.florisboard.lib.compose.FlorisIconButton
import org.florisboard.lib.compose.florisDialogScroll
import org.florisboard.lib.compose.stringRes
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/**
 * Transcription history (issue #140), redesigned in customization #9 after design ver.1: the screen's
 * two jobs are picking a dictation back up and holding the audio for a later re-transcription, so the
 * list is the whole screen — a heading with the character's face, an always-visible search field, and
 * entries grouped by day (today / yesterday / date) on the home screen's fixed cream palette. Each row
 * shows the time, the first two lines, the character count and recording length, and an always-visible
 * copy button; tapping a row opens the detail dialog with the full text on a cream card, "Copy" as the
 * main action, playback when audio was kept, and delete at the bottom in red. Re-insert and
 * re-transcribe are not wired here (they output into the keyboard, see the in-keyboard panel).
 *
 * The capture settings (keep history / keep audio / storage limits / retained-audio size) moved to the
 * Dictate settings screen in customization #9 — they are settings, not list content. Folder export and
 * clear-all stay in this screen's app bar, as before.
 *
 * Customization #17 (plan B) adds a month layer on top of the day groups: a month heading above each
 * month's days, a month selector under the search field that jumps straight to a chosen month's
 * heading, and sticky day headings so the day in view stays readable while scrolling. Months with no
 * entries never appear, and with a single month of history the selector stays hidden.
 *
 * Fix 1 of #17: a day heading always names its concrete date ("12月9日（水）"); "today" and
 * "yesterday" survive only as a suffix on the current and previous day, never as the whole label.
 *
 * The in-keyboard history panel ([dev.patrickgold.florisboard.dictate.ui.DictateHistoryLayout]) is the
 * fast insert/re-transcribe surface; this screen is the full management view.
 */
@Composable
fun DictateHistoryScreen() = FlorisScreen {
    title = stringRes(R.string.dictate__history_title)
    previewFieldVisible = false
    scrollable = false

    bottomBar { DictateBottomBar(DictateTab.HISTORY) }

    val context = LocalContext.current
    val prefs by FlorisPreferenceStore
    val scope = rememberCoroutineScope()

    val historyEnabled by prefs.dictate.historyEnabled.collectAsState()
    val audioRetention by prefs.dictate.historyAudioRetention.collectAsState()
    val entries by remember { DictateHistoryStore.flow(context) }.collectFlowAsState(initial = emptyList())

    var confirmClear by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    // --- Folder export (issue #379) -------------------------------------------------------------
    val exportFolderUri by prefs.dictate.historyExportFolderUri.collectAsState()
    val exportFolderName by prefs.dictate.historyExportFolderName.collectAsState()
    val exportAudio by prefs.dictate.historyExportAudio.collectAsState()
    val exportLastFailure by prefs.dictate.historyExportLastFailure.collectAsState()
    var showExport by remember { mutableStateOf(false) }
    // Consent comes before the picker, never after: the folder is chosen knowing what will land in it.
    var showExportWarning by remember { mutableStateOf(false) }
    var showHistoryOffNotice by remember { mutableStateOf(false) }
    var bulkProgress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var bulkResult by remember { mutableStateOf<DictateHistoryExporter.BulkResult?>(null) }
    // Re-checked whenever the folder changes: a grant can be revoked, and a restored backup brings the
    // preference to a device that never had one.
    val exportFolderWritable = remember(exportFolderUri) {
        exportFolderUri.isNotBlank() && DictateHistoryExporter.canWrite(context, Uri.parse(exportFolderUri))
    }

    val exportFolderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (!DictateHistoryExporter.takeGrant(context, uri)) {
            Toast.makeText(context, R.string.dictate__history_export_pick_failed, Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            // Give the old folder's grant back before taking the new one to the bank: persisted URI
            // permissions are capped per app, and a user who re-picks often would eventually run out.
            DictateHistoryExporter.releaseGrant(context, prefs.dictate.historyExportFolderUri.get(), uri.toString())
            val name = withContext(Dispatchers.IO) { DictateHistoryExporter.folderName(context, uri) }
            prefs.dictate.historyExportFolderUri.set(uri.toString())
            prefs.dictate.historyExportFolderName.set(name)
            prefs.dictate.historyExportLastFailure.set(0L)
            bulkResult = null
        }
    }
    // Only the id is kept, never the entry itself: the row is an immutable snapshot, so holding it would
    // freeze the dialog at the state it had when opened — pinning from inside it did not light up the icon
    // until the dialog was closed and reopened. Resolved against the live list on every recomposition.
    var detailEntryId by remember { mutableStateOf<Long?>(null) }

    val filtered = remember(entries, query) {
        val q = query.trim()
        // Searches the raw transcript too (issue #240): after a rewrite, what you remember saying is often
        // exactly the wording that only survives in the original.
        if (q.isEmpty()) {
            entries
        } else {
            entries.filter {
                it.text.contains(q, ignoreCase = true) || it.originalText.contains(q, ignoreCase = true)
            }
        }
    }

    // The heading carries the character's small face next to the title (design ver.1). The app bar
    // itself keeps the app theme, exactly like the home screen's bar.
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
                text = stringRes(R.string.dictate__history_title),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    actions {
        FlorisIconButton(
            // Not greyed out when history is off — a dead icon explains nothing (see issue #297).
            // It opens and offers to switch history on, which is the thing the user would go looking for.
            onClick = { if (historyEnabled) showExport = true else showHistoryOffNotice = true },
            icon = Icons.Default.DriveFolderUpload,
        )
        FlorisIconButton(
            onClick = { if (entries.isNotEmpty()) confirmClear = true },
            icon = Icons.Default.DeleteSweep,
        )
    }

    content {
        val surface = colorResource(R.color.dictate_home_surface)
        val primary = colorResource(R.color.dictate_home_primary)
        val accent = colorResource(R.color.dictate_home_accent)
        val textColor = colorResource(R.color.dictate_home_text)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(surface),
        ) {
            // Always-visible search field (design ver.1: "言葉で探す"). It filters the raw transcript
            // as well, like the old app-bar search did.
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                singleLine = true,
                placeholder = { Text(stringRes(R.string.dictate__history_search_hint)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Close, contentDescription = null)
                        }
                    }
                } else {
                    null
                },
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = textColor,
                    unfocusedTextColor = textColor,
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White,
                    cursorColor = primary,
                    focusedBorderColor = primary,
                    unfocusedBorderColor = accent,
                    focusedLeadingIconColor = primary,
                    unfocusedLeadingIconColor = textColor.copy(alpha = 0.6f),
                    focusedTrailingIconColor = textColor.copy(alpha = 0.6f),
                    unfocusedTrailingIconColor = textColor.copy(alpha = 0.6f),
                    focusedPlaceholderColor = textColor.copy(alpha = 0.6f),
                    unfocusedPlaceholderColor = textColor.copy(alpha = 0.6f),
                ),
            )

            if (filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        // While history is off the empty list is a settings state, not "nothing yet":
                        // say where the switch lives instead of leaving a bare, unexplained blank.
                        text = if (!historyEnabled && entries.isEmpty()) {
                            stringRes(R.string.dictate__history_off_hint)
                        } else {
                            stringRes(R.string.dictate__history_empty)
                        },
                        modifier = Modifier.padding(horizontal = 32.dp),
                        color = textColor.copy(alpha = 0.7f),
                    )
                }
            } else {
                // Day groups (today / yesterday / date). The store's order is pinned-first, so re-sort
                // by creation time before grouping — a pinned old entry must not land in "today".
                // Pinned entries stay in their day group and keep their pin mark on the row.
                val zone = remember { ZoneId.systemDefault() }
                val groups = remember(filtered, zone) {
                    val today = LocalDate.now(zone)
                    val yesterday = today.minusDays(1)
                    filtered
                        .sortedByDescending { it.createdAt }
                        .groupBy { Instant.ofEpochMilli(it.createdAt).atZone(zone).toLocalDate() }
                        .entries
                        .sortedByDescending { it.key }
                        .map { (date, dayEntries) ->
                            HistoryGroup(
                                label = when (date) {
                                    today -> HistoryGroupLabel.Today(date)
                                    yesterday -> HistoryGroupLabel.Yesterday(date)
                                    else -> HistoryGroupLabel.Date(date)
                                },
                                key = date.toString(),
                                date = date,
                                entries = dayEntries,
                            )
                        }
                }
                // Month sections (customization #17, plan B): the day groups keep their order and
                // gain a month heading above each month's days. The sections are built from the
                // groups themselves, so a month with no entries never appears anywhere.
                val monthSections = remember(groups) {
                    val byMonth = LinkedHashMap<YearMonth, MutableList<HistoryGroup>>()
                    for (group in groups) {
                        byMonth.getOrPut(YearMonth.from(group.date)) { ArrayList() }.add(group)
                    }
                    byMonth.map { (month, monthGroups) -> HistoryMonthSection(month, monthGroups) }
                }
                // Flat item index of each month heading, for the selector's jump: a month heading
                // is one item, a day heading is one item, then that day's rows.
                val monthStartIndex = remember(monthSections) {
                    val starts = HashMap<YearMonth, Int>()
                    var index = 0
                    for (section in monthSections) {
                        starts[section.month] = index
                        index += 1
                        for (group in section.groups) {
                            index += 1 + group.entries.size
                        }
                    }
                    starts
                }
                val listState = rememberLazyListState()
                Column(modifier = Modifier.fillMaxSize()) {
                    // Month selector (customization #17): one chip per month that has entries,
                    // jumping straight to that month's heading. Hidden while the history spans a
                    // single month, so it cannot crowd a short list.
                    if (monthSections.size > 1) {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(monthSections, key = { it.month.toString() }) { section ->
                                HistoryMonthChip(
                                    label = historyMonthLabel(section.month),
                                    primary = primary,
                                    accent = accent,
                                    onClick = {
                                        monthStartIndex[section.month]?.let { target ->
                                            scope.launch { listState.scrollToItem(target) }
                                        }
                                    },
                                )
                            }
                        }
                    }
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .historyScrollbar(listState, textColor.copy(alpha = 0.3f)),
                        state = listState,
                        contentPadding = PaddingValues(bottom = 16.dp),
                    ) {
                        for (section in monthSections) {
                            item(key = "month-${section.month}") {
                                HistoryMonthHeader(text = historyMonthLabel(section.month), color = textColor)
                            }
                            for (group in section.groups) {
                                // Sticky, so the day in view stays readable at the top while
                                // scrolling (customization #17). The cream background keeps the
                                // rows underneath from showing through the stuck heading.
                                stickyHeader(key = "group-${group.key}") {
                                    HistoryGroupHeader(label = group.label, color = textColor, background = surface)
                                }
                                items(group.entries, key = { it.id }) { entry ->
                                    Card(
                                        modifier = Modifier
                                            .animateItem()
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 4.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = Color.White,
                                            contentColor = textColor,
                                        ),
                                    ) {
                                        HistoryRow(
                                            entry = entry,
                                            primary = primary,
                                            textColor = textColor,
                                            onOpen = { detailEntryId = entry.id },
                                            onCopy = {
                                                copyToClipboard(context, entry.text)
                                                Toast.makeText(
                                                    context, R.string.dictate__history_copied, Toast.LENGTH_SHORT,
                                                ).show()
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Deliberately resolved from `entries` rather than the filtered list, so an active search query
        // cannot pull the dialog out from under the user. A deleted entry resolves to null and closes it.
        val detailEntry = detailEntryId?.let { id -> entries.firstOrNull { it.id == id } }
        detailEntry?.let { entry ->
            DetailDialog(
                entry = entry,
                onCopy = {
                    copyToClipboard(context, entry.text)
                    Toast.makeText(context, R.string.dictate__history_copied, Toast.LENGTH_SHORT).show()
                },
                onShare = { shareText(context, entry.text) },
                onExport = { DictateController.exportHistoryAudio(context, entry) },
                onTogglePin = { scope.launch { DictateHistoryStore.setPinned(context, entry.id, !entry.pinned) } },
                onDelete = { scope.launch { DictateHistoryStore.delete(context, entry) } },
                onDismiss = { detailEntryId = null },
            )
        }

        if (showExport) {
            ExportDialog(
                folderName = exportFolderName,
                folderSet = exportFolderUri.isNotBlank(),
                folderWritable = exportFolderWritable,
                exportAudio = exportAudio,
                audioRetention = audioRetention,
                lastFailure = exportLastFailure,
                progress = bulkProgress,
                result = bulkResult,
                onPick = {
                    // Already consented once; changing folders does not ask again.
                    if (exportFolderUri.isBlank()) showExportWarning = true else exportFolderPicker.launch(null)
                },
                onDisconnect = {
                    scope.launch {
                        DictateHistoryExporter.releaseGrant(context, prefs.dictate.historyExportFolderUri.get())
                        prefs.dictate.historyExportFolderUri.set("")
                        prefs.dictate.historyExportFolderName.set("")
                        prefs.dictate.historyExportLastFailure.set(0L)
                        bulkResult = null
                    }
                },
                onToggleAudio = { scope.launch { prefs.dictate.historyExportAudio.set(it) } },
                onExportAll = {
                    scope.launch {
                        bulkResult = null
                        bulkProgress = 0 to entries.size
                        bulkResult = DictateHistoryExporter.exportAll(context, entries) { done, total ->
                            bulkProgress = done to total
                        }
                        bulkProgress = null
                    }
                },
                onDismiss = { showExport = false; bulkResult = null },
            )
        }

        if (showExportWarning) {
            JetPrefAlertDialog(
                scrollModifier = florisDialogScroll(),
                title = stringRes(R.string.dictate__history_export_warning_title),
                confirmLabel = stringRes(R.string.dictate__history_export_choose),
                onConfirm = {
                    showExportWarning = false
                    exportFolderPicker.launch(null)
                },
                dismissLabel = stringRes(android.R.string.cancel),
                onDismiss = { showExportWarning = false },
            ) {
                Text(stringRes(R.string.dictate__history_export_warning_message))
            }
        }

        if (showHistoryOffNotice) {
            JetPrefAlertDialog(
                scrollModifier = florisDialogScroll(),
                title = stringRes(R.string.dictate__history_export_title),
                confirmLabel = stringRes(R.string.dictate__history_export_enable_history),
                onConfirm = {
                    scope.launch { prefs.dictate.historyEnabled.set(true) }
                    showHistoryOffNotice = false
                    showExport = true
                },
                dismissLabel = stringRes(android.R.string.cancel),
                onDismiss = { showHistoryOffNotice = false },
            ) {
                Text(stringRes(R.string.dictate__history_export_needs_history))
            }
        }

        if (confirmClear) {
            JetPrefAlertDialog(
                scrollModifier = florisDialogScroll(),
                title = stringRes(R.string.dictate__history_clear_title),
                confirmLabel = stringRes(R.string.dictate__history_clear_confirm),
                onConfirm = {
                    scope.launch { DictateHistoryStore.clearAll(context) }
                    confirmClear = false
                },
                dismissLabel = stringRes(android.R.string.cancel),
                onDismiss = { confirmClear = false },
            ) {
                Text(stringRes(R.string.dictate__history_clear_message))
            }
        }
    }
}

/**
 * One day bucket of the history list (customization #9). Every variant carries its concrete
 * date: since customization #17 fix 1 the heading always names the real date, and "today" /
 * "yesterday" are only a suffix on it — a bare relative label cannot say which day it was.
 */
private sealed interface HistoryGroupLabel {
    val date: LocalDate

    data class Today(override val date: LocalDate) : HistoryGroupLabel
    data class Yesterday(override val date: LocalDate) : HistoryGroupLabel
    data class Date(override val date: LocalDate) : HistoryGroupLabel
}

private class HistoryGroup(
    val label: HistoryGroupLabel,
    val key: String,
    val date: LocalDate,
    val entries: List<DictateHistoryEntry>,
)

/** One month bucket of the history list (customization #17): its day groups, newest first. */
private class HistoryMonthSection(
    val month: YearMonth,
    val groups: List<HistoryGroup>,
)

/**
 * "2026年12月" in Japanese, "December 2026" in English — the month heading and selector label
 * (customization #17). Formatted from the locale rather than a string resource, so the word order
 * follows the user's language.
 */
private fun historyMonthLabel(month: YearMonth): String {
    val locale = Locale.getDefault()
    return if (locale.language == "ja") {
        "${month.year}年${month.monthValue}月"
    } else {
        "${month.month.getDisplayName(TextStyle.FULL, locale)} ${month.year}"
    }
}

@Composable
private fun HistoryMonthHeader(text: String, color: Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = color,
        modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 2.dp),
    )
}

/** One month chip of the selector under the search field (customization #17): a white pill in the
 * home palette, like the list's cards. Tapping it jumps the list to that month's heading. */
@Composable
private fun HistoryMonthChip(
    label: String,
    primary: Color,
    accent: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White)
            .border(1.dp, accent, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = primary,
        )
    }
}

/**
 * The concrete date a day heading names (customization #17 fix 1): "12月8日（火）" in Japanese,
 * weekday included; the year joins in only when the date falls outside the current year
 * ("2025年12月30日（火）"), since the month heading above already fixes the year within one.
 * Other locales go through [DateUtils] with the same year rule.
 */
private fun historyDayLabel(context: Context, date: LocalDate): String {
    val locale = Locale.getDefault()
    val showYear = date.year != LocalDate.now().year
    return if (locale.language == "ja") {
        val weekday = date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
        buildString {
            if (showYear) append("${date.year}年")
            append("${date.monthValue}月${date.dayOfMonth}日（$weekday）")
        }
    } else {
        var flags = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY
        if (showYear) flags = flags or DateUtils.FORMAT_SHOW_YEAR
        DateUtils.formatDateTime(
            context,
            date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            flags,
        )
    }
}

@Composable
private fun HistoryGroupHeader(label: HistoryGroupLabel, color: Color, background: Color) {
    val context = LocalContext.current
    // The real date always leads; today / yesterday only trail it as a hint
    // (customization #17 fix 1: "12月9日（水）・今日").
    val base = historyDayLabel(context, label.date)
    val separator = if (Locale.getDefault().language == "ja") "・" else " · "
    val text = when (label) {
        is HistoryGroupLabel.Today -> base + separator + stringRes(R.string.dictate__history_today)
        is HistoryGroupLabel.Yesterday -> base + separator + stringRes(R.string.dictate__history_yesterday)
        is HistoryGroupLabel.Date -> base
    }
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = color,
        modifier = Modifier
            .fillMaxWidth()
            .background(background)
            .padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun HistoryRow(
    entry: DictateHistoryEntry,
    primary: Color,
    textColor: Color,
    onOpen: () -> Unit,
    onCopy: () -> Unit,
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (entry.pinned) {
                    Icon(
                        imageVector = Icons.Default.PushPin,
                        contentDescription = stringRes(R.string.emoji__history__pinned),
                        modifier = Modifier.size(12.dp).padding(end = 2.dp),
                        tint = primary,
                    )
                }
                Text(
                    text = DateUtils.formatDateTime(
                        context, entry.createdAt, DateUtils.FORMAT_SHOW_TIME,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = primary,
                )
            }
            Text(
                // A failed entry's text is the failure placeholder; it stays readable in the normal
                // text colour here (the placeholder wording itself says it failed) instead of the old
                // red-only treatment. Its character count is the placeholder's, so the stats line
                // below omits it — only the recording length is real.
                text = entry.text,
                style = MaterialTheme.typography.bodyMedium,
                color = textColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val stats = historyRowStats(entry)
            if (stats.isNotEmpty()) {
                Text(
                    text = stats,
                    style = MaterialTheme.typography.labelSmall,
                    color = textColor.copy(alpha = 0.7f),
                )
            }
        }
        // The one always-visible row action (design ver.1): copy. Share and delete live in the detail
        // dialog now. Disabled for a failed entry (no committed text yet) until it is re-transcribed.
        IconButton(onClick = onCopy, enabled = !entry.failed, modifier = Modifier.size(44.dp)) {
            Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = stringRes(R.string.dictate__history_copy),
                modifier = Modifier.size(24.dp),
                tint = primary,
            )
        }
    }
}

/** "1,234 characters · 0:14" for a list row — the character count is omitted for failed entries. */
@Composable
private fun historyRowStats(entry: DictateHistoryEntry): String {
    val parts = ArrayList<String>(2)
    if (!entry.failed) {
        parts.add(
            stringRes(
                R.string.dictate__history_chars,
                "count" to "%,d".format(entry.text.length),
            )
        )
    }
    formatHistoryDuration(entry.durationSecs)?.let { parts.add(it) }
    return parts.joinToString(" · ")
}

@Composable
private fun DetailDialog(
    entry: DictateHistoryEntry,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onExport: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    // The player itself lives in AudioPlayback.kt and is shared with the import screen (#301): the
    // lifecycle — stop on completion, release on dispose, poll while running — is the part worth
    // having in one place.
    val player = rememberAudioPlayer(entry.audioPath) {
        Toast.makeText(context, R.string.dictate__history_audio_missing, Toast.LENGTH_SHORT).show()
    }
    val playing = player.playing
    val progress = player.progress
    fun stop() = player.stop()
    fun toggle() = player.toggle()

    val surface = colorResource(R.color.dictate_home_surface)
    val primary = colorResource(R.color.dictate_home_primary)
    val textColor = colorResource(R.color.dictate_home_text)

    JetPrefAlertDialog(
        scrollModifier = florisDialogScroll(),
        title = DateUtils.getRelativeDateTimeString(
            context, entry.createdAt, DateUtils.MINUTE_IN_MILLIS, DateUtils.WEEK_IN_MILLIS, 0,
        ).toString(),
        // "Copy" is the dialog's main action (design ver.1). A failed entry has no committed text to
        // copy — its placeholder must not land on the clipboard — so for those the confirm button is
        // a plain OK that only closes.
        confirmLabel = if (entry.failed) {
            stringRes(android.R.string.ok)
        } else {
            stringRes(R.string.dictate__history_copy_button)
        },
        onConfirm = {
            stop()
            if (!entry.failed) onCopy()
            onDismiss()
        },
        dismissLabel = stringRes(android.R.string.cancel),
        onDismiss = { stop(); onDismiss() },
    ) {
        Column {
            // The full text sits on a cream card in the home palette (customization #9); the dialog
            // frame itself keeps the app theme, like the home screen's dialogs.
            // When a prompt rewrote the dictation, both versions are shown (issue #240): the raw transcript
            // is otherwise unrecoverable, since re-transcribing runs the whole prompt chain again. Driven by
            // originalText rather than entry.reworded, which is only set for live prompts and would miss
            // auto-formatting and auto-apply prompts.
            val hasOriginal = entry.originalText.isNotEmpty() && entry.originalText != entry.text
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = surface, contentColor = textColor),
                shape = RoundedCornerShape(12.dp),
            ) {
                SelectionContainer {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = if (hasOriginal) 320.dp else 260.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                    ) {
                        if (hasOriginal) {
                            Column {
                                TranscriptSection(
                                    label = stringRes(R.string.dictate__history_original),
                                    text = entry.originalText,
                                    labelColor = primary,
                                    textColor = textColor,
                                    onCopy = { copyToClipboard(context, entry.originalText) },
                                )
                                Spacer(Modifier.height(12.dp))
                                TranscriptSection(
                                    label = stringRes(R.string.dictate__history_result),
                                    text = entry.text,
                                    labelColor = primary,
                                    textColor = textColor,
                                    onCopy = { copyToClipboard(context, entry.text) },
                                )
                            }
                        } else {
                            Text(
                                text = entry.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (entry.failed) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    textColor
                                },
                            )
                        }
                    }
                }
            }
            val meta = historyRowMeta(entry)
            if (meta.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (entry.audioPath != null) {
                    Box(contentAlignment = Alignment.Center) {
                        if (playing) {
                            CircularProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.size(40.dp),
                                strokeWidth = 2.dp,
                            )
                        }
                        IconButton(onClick = { toggle() }, modifier = Modifier.size(44.dp)) {
                            Icon(
                                imageVector = if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = stringRes(R.string.dictate__history_play),
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                    IconButton(onClick = onExport, modifier = Modifier.size(44.dp)) {
                        Icon(
                            imageVector = Icons.Default.FileDownload,
                            contentDescription = stringRes(R.string.action__export),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                IconButton(onClick = onShare, enabled = !entry.failed, modifier = Modifier.size(44.dp)) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = stringRes(R.string.dictate__stats_share),
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onTogglePin, modifier = Modifier.size(44.dp)) {
                    Icon(
                        imageVector = Icons.Default.PushPin,
                        contentDescription = stringRes(R.string.emoji__history__pinned),
                        modifier = Modifier.size(24.dp),
                        tint = if (entry.pinned) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
            // Delete sits at the very bottom in red (design ver.1). Deleting resolves the detail entry
            // to null, which closes this dialog on its own.
            TextButton(
                onClick = { stop(); onDelete() },
                modifier = Modifier.align(Alignment.End),
            ) {
                Text(
                    text = stringRes(R.string.dictate__history_delete_button),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

/**
 * One labelled block of the detail dialog when a dictation exists in two versions (issue #240): a small
 * caption, its own copy button, and the text itself. Kept inside the dialog's single scroll container so
 * the two versions scroll together and stay comparable.
 */
@Composable
private fun TranscriptSection(
    label: String,
    text: String,
    labelColor: Color,
    textColor: Color,
    onCopy: () -> Unit,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = labelColor,
            )
            Spacer(Modifier.weight(1f))
            // Outside the SelectionContainer's text flow, so copying a whole version stays one tap even
            // though the text itself is also selectable by hand.
            IconButton(onClick = onCopy, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = stringRes(R.string.dictate__legacy_action_copy),
                    modifier = Modifier.size(18.dp),
                    tint = textColor.copy(alpha = 0.7f),
                )
            }
        }
        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = textColor)
    }
}

/**
 * Everything the folder export (issue #379) needs, behind the one app-bar action: which folder, whether
 * the audio goes with it, and the one-off pass that fills the folder.
 *
 * A dialog rather than rows in the screen, because this is set once and then never touched again — and
 * the screen's job is the list of dictations, not a growing stack of switches above it.
 */
@Composable
private fun ExportDialog(
    folderName: String,
    folderSet: Boolean,
    folderWritable: Boolean,
    exportAudio: Boolean,
    audioRetention: Boolean,
    lastFailure: Long,
    progress: Pair<Int, Int>?,
    result: DictateHistoryExporter.BulkResult?,
    onPick: () -> Unit,
    onDisconnect: () -> Unit,
    onToggleAudio: (Boolean) -> Unit,
    onExportAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    JetPrefAlertDialog(
        scrollModifier = florisDialogScroll(),
        title = stringRes(R.string.dictate__history_export_title),
        confirmLabel = stringRes(R.string.action__ok),
        onConfirm = onDismiss,
        onDismiss = onDismiss,
        allowOutsideDismissal = true,
    ) {
        Column {
            Text(
                text = stringRes(R.string.dictate__history_export_summary),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))

            Text(
                text = stringRes(R.string.dictate__history_export_folder),
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                text = when {
                    !folderSet -> stringRes(R.string.dictate__history_export_folder_unset)
                    !folderWritable -> stringRes(R.string.dictate__history_export_folder_unavailable)
                    else -> folderName
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (folderSet && !folderWritable) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onPick) {
                    Text(
                        stringRes(
                            if (folderSet) {
                                R.string.dictate__history_export_change
                            } else {
                                R.string.dictate__history_export_choose
                            }
                        )
                    )
                }
                if (folderSet) {
                    TextButton(onClick = onDisconnect) {
                        Text(stringRes(R.string.dictate__history_export_disconnect))
                    }
                }
            }

            if (folderSet) {
                SwitchRow(
                    title = stringRes(R.string.dictate__history_export_audio_title),
                    // Says why it is off rather than silently doing nothing: without retention the
                    // recording is deleted the moment it has been transcribed, so there is no file
                    // left to put beside the transcript.
                    summary = stringRes(
                        if (audioRetention) {
                            R.string.dictate__history_export_audio_summary
                        } else {
                            R.string.dictate__history_export_audio_needs_retention
                        }
                    ),
                    checked = exportAudio && audioRetention,
                    onCheckedChange = onToggleAudio,
                    enabled = audioRetention,
                )

                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringRes(R.string.dictate__history_export_all_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (progress != null) {
                    val (done, total) = progress
                    Text(
                        text = "$done / $total",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    TextButton(onClick = onExportAll, enabled = folderWritable) {
                        Text(stringRes(R.string.dictate__history_export_all))
                    }
                }
                result?.let {
                    Text(
                        text = stringRes(
                            R.string.dictate__history_export_all_result,
                            "written" to it.written.toString(),
                            "skipped" to it.skipped.toString(),
                            "failed" to it.failed.toString(),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (lastFailure > 0L) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringRes(
                            R.string.dictate__history_export_last_failure,
                            "when" to DateUtils.getRelativeTimeSpanString(
                                lastFailure,
                                System.currentTimeMillis(),
                                DateUtils.MINUTE_IN_MILLIS,
                            ).toString(),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

/** "OpenAI · gpt-4o-mini-transcribe · 0:12 · 0.4 MB" — omits empty parts. */
private fun historyRowMeta(entry: DictateHistoryEntry): String {
    val parts = ArrayList<String>(4)
    if (entry.providerName.isNotBlank()) parts.add(entry.providerName)
    if (entry.model.isNotBlank()) parts.add(entry.model)
    formatHistoryDuration(entry.durationSecs)?.let { parts.add(it) }
    formatHistorySize(entry.audioBytes)?.let { parts.add(it) }
    return parts.joinToString(" · ")
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Dictate", text))
}

private fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, null))
}

/**
 * A correct, always-on thin scrollbar for a variable-height [LazyColumn] list. Unlike the shared
 * `florisScrollbar(LazyListState)` (which approximates every item as `viewport / itemCount` tall and so
 * mis-positions the thumb for tall rows), this estimates content height from the *actual* average size
 * of the currently-visible items, so the thumb tracks the real scroll fraction and reaches the bottom.
 */
private fun Modifier.historyScrollbar(state: LazyListState, color: Color, width: Dp = 4.dp): Modifier =
    drawWithContent {
        drawContent()
        val info = state.layoutInfo
        val total = info.totalItemsCount
        val visible = info.visibleItemsInfo
        if (total == 0 || visible.isEmpty()) return@drawWithContent
        val avgItem = visible.sumOf { it.size }.toFloat() / visible.size
        val viewport = size.height
        val content = avgItem * total
        if (content <= viewport) return@drawWithContent // nothing to scroll
        val first = visible.first()
        val scrolled = (first.index * avgItem - first.offset).coerceAtLeast(0f)
        val maxScroll = content - viewport
        val fraction = (scrolled / maxScroll).coerceIn(0f, 1f)
        val w = width.toPx()
        val thumb = (viewport * viewport / content).coerceIn(w * 6f, viewport)
        val y = fraction * (viewport - thumb)
        drawRoundRect(
            color = color,
            topLeft = Offset(size.width - w, y),
            size = Size(w, thumb),
            cornerRadius = CornerRadius(w / 2f, w / 2f),
        )
    }
