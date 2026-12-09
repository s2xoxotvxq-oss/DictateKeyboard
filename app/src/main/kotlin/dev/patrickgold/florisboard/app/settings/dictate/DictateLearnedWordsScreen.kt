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

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.dictate.DictateAutoLearn
import dev.patrickgold.florisboard.dictate.data.prompts.CustomWordList
import dev.patrickgold.florisboard.lib.compose.FlorisScreen
import dev.patrickgold.jetpref.datastore.model.collectAsState
import dev.patrickgold.jetpref.datastore.ui.Preference
import kotlinx.coroutines.launch
import org.florisboard.lib.compose.stringRes
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * The learning record (fork customization #20): every word the correction learning (#16)
 * actually added, newest first — which list it joined and when — with the two undo paths
 * the owner asked for, per word:
 *
 * - **take it out of its list** (the eye-off button): the word stops applying from the
 *   next dictation, but the record of the lesson stays, marked as no longer in the list;
 * - **delete the record** (the bin): the entry here goes away. The word itself is not
 *   touched — if it is still in its list, it keeps applying.
 *
 * The record is its own pref ([DictateAutoLearn.LearnedEntry]); the lists keep their
 * plain one-word-per-line shape, so nothing here can break an existing list. Words the
 * owner typed by hand never appear, and neither do words learned before the record
 * existed — the lists carry no mark of where a word came from, so there is nothing
 * honest to show for them.
 */
@Composable
fun DictateLearnedWordsScreen() = FlorisScreen {
    title = stringRes(R.string.dictate__learned_title)
    previewFieldVisible = false

    val prefs by FlorisPreferenceStore

    content {
        val scope = rememberCoroutineScope()
        val recordRaw by prefs.dictate.autoLearnRecord.collectAsState()
        val wordsRaw by prefs.dictate.customWords.collectAsState()
        val fillersRaw by prefs.dictate.customFillers.collectAsState()
        val entries = remember(recordRaw) { DictateAutoLearn.parseRecord(recordRaw) }
        val words = remember(wordsRaw) { CustomWordList.parse(wordsRaw) }
        val fillers = remember(fillersRaw) { CustomWordList.parse(fillersRaw) }

        if (entries.isEmpty()) {
            Text(
                text = stringRes(R.string.dictate__learned_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
            )
        }
        for (entry in entries.asReversed()) {
            val inList = when (entry.kind) {
                DictateAutoLearn.LearnedKind.WORD ->
                    words.any { it.equals(entry.word, ignoreCase = true) }
                DictateAutoLearn.LearnedKind.CUT ->
                    fillers.any { it.equals(entry.word, ignoreCase = true) }
            }
            val kindLabel = when (entry.kind) {
                DictateAutoLearn.LearnedKind.WORD -> stringRes(R.string.dictate__custom_words_title)
                DictateAutoLearn.LearnedKind.CUT -> stringRes(R.string.dictate__custom_fillers_title)
            }
            val notAppliedLabel = if (inList) null else stringRes(R.string.dictate__learned_not_applied)
            Preference(
                icon = when (entry.kind) {
                    DictateAutoLearn.LearnedKind.WORD -> Icons.Default.MenuBook
                    DictateAutoLearn.LearnedKind.CUT -> Icons.Default.ContentCut
                },
                title = entry.word,
                summary = listOfNotNull(kindLabel, learnedEntryDate(entry.learnedAtMs), notAppliedLabel)
                    .joinToString(" · "),
                trailing = {
                    // Switch the lesson off: the word leaves its list and stops applying,
                    // the record stays. Greyed out once the word is no longer in the list.
                    Row {
                    IconButton(
                        enabled = inList,
                        onClick = {
                            scope.launch {
                                when (entry.kind) {
                                    DictateAutoLearn.LearnedKind.WORD ->
                                        DictateAutoLearn.removeWord(
                                            prefs.dictate.customWords.get(), entry.word,
                                        )?.let { prefs.dictate.customWords.set(it) }
                                    DictateAutoLearn.LearnedKind.CUT ->
                                        DictateAutoLearn.removeWord(
                                            prefs.dictate.customFillers.get(), entry.word,
                                        )?.let { prefs.dictate.customFillers.set(it) }
                                }
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Default.VisibilityOff,
                            contentDescription = stringRes(R.string.dictate__learned_remove_from_list),
                        )
                    }
                    // Delete the record entry itself; the word (and its effect) is untouched.
                    IconButton(
                        onClick = {
                            scope.launch {
                                prefs.dictate.autoLearnRecord.set(
                                    DictateAutoLearn.removeRecordEntry(
                                        prefs.dictate.autoLearnRecord.get(), entry,
                                    ),
                                )
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = stringRes(R.string.dictate__learned_delete_record),
                        )
                    }
                    }
                },
            )
        }
    }
}

/** A learned entry's day, in the device's locale and zone (e.g. "9 Dec 2026" / "2026/12/09"). */
internal fun learnedEntryDate(learnedAtMs: Long): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        .withLocale(Locale.getDefault())
        .format(
            Instant.ofEpochMilli(learnedAtMs)
                .atZone(ZoneId.systemDefault())
                .toLocalDate(),
        )
