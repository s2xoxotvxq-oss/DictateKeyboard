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

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.app.LocalNavController
import dev.patrickgold.florisboard.app.Routes
import dev.patrickgold.florisboard.app.settings.DictateBottomBar
import dev.patrickgold.florisboard.app.settings.DictateHomeCharacterDrawable
import dev.patrickgold.florisboard.app.settings.DictateTab
import dev.patrickgold.florisboard.app.settings.search.settingsSearchAnchor
import dev.patrickgold.florisboard.dictate.DictateAutoLearn
import dev.patrickgold.florisboard.lib.compose.FlorisScreen
import dev.patrickgold.jetpref.datastore.model.collectAsState
import dev.patrickgold.jetpref.datastore.ui.Preference
import dev.patrickgold.jetpref.datastore.ui.PreferenceGroup
import dev.patrickgold.jetpref.datastore.ui.SwitchPreference
import org.florisboard.lib.compose.stringRes

/**
 * The dictionary tab (fork customization #19): the owner's vocabulary in one top-level place —
 * the custom words, the words to cut, and the correction-learning switch that writes into both.
 *
 * All three lived on the formatting screen until now, two levels down from the settings tab,
 * while the words themselves are what the owner tunes most. The tab order (home / history /
 * dictionary / settings) follows the layout the owner chose; the screen itself is assembled
 * from the same sections that were on the formatting screen, unchanged — [CustomWordsSection]
 * and [CustomFillersSection] moved as they were, anchors included, so settings search keeps
 * landing on the rows themselves. The formatting screen keeps a single row pointing here.
 *
 * Customization #20 added the learning record below the switch: what the learning added
 * (kept in its own pref by [DictateAutoLearn], so the lists keep their plain shape), the
 * newest three of it inline, and the full record one tap away, where a single lesson can
 * be switched off or deleted. Words learned before the record existed have no entry —
 * the lists carry no mark of where a word came from, so there is nothing honest to show
 * for them — and neither do words the owner typed by hand.
 *
 * The heading carries the character's small round face, the same form the history tab's
 * heading uses (#20) — the tab screens show the face one way, not as a square crop.
 */
@Composable
fun DictateDictionaryScreen() = FlorisScreen {
    title = stringRes(R.string.dictate__settings_dictionary_title)
    navigationIconVisible = false
    previewFieldVisible = false
    iconSpaceReserved = false

    val prefs by FlorisPreferenceStore
    val navController = LocalNavController.current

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
                text = stringRes(R.string.dictate__settings_dictionary_title),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    bottomBar { DictateBottomBar(DictateTab.DICTIONARY) }

    content {
        // The editor, what the list costs on every request, and the file import/export (issue #389).
        CustomWordsSection(prefs.dictate.customWords)
        // The owner's own cut list (fork customization #15), beside the vocabulary list it is
        // edited like. The words are cut by the filler cut, whose switch stays on the output
        // screen with the other output transforms — this row only holds the list.
        CustomFillersSection(prefs.dictate.customFillers)
        // Correction learning (fork customization #16): the one switch for learning from
        // hand fixes, beside the two lists it writes into — a corrected word lands in the
        // custom words above, a deleted word in the words to cut. Its own switch rather
        // than a share of either list's, because learning is a behaviour of its own: the
        // lists stay fully usable by hand with it off.
        SwitchPreference(
            prefs.dictate.autoLearnCorrections,
            icon = Icons.Default.School,
            modifier = Modifier.settingsSearchAnchor("dictate__auto_learn_title"),
            title = stringRes(R.string.dictate__auto_learn_title),
            summary = stringRes(R.string.dictate__auto_learn_summary),
        )

        // The learning record (#20): the door to everything the learning added, and the
        // newest three lessons inline, so the bottom of this tab is not empty space and a
        // wrong lesson is visible the next time the owner opens the tab. Both lead to the
        // record screen, where a lesson can be switched off or its record deleted.
        val recordRaw by prefs.dictate.autoLearnRecord.collectAsState()
        val learned = remember(recordRaw) { DictateAutoLearn.parseRecord(recordRaw) }
        Preference(
            icon = Icons.Default.History,
            modifier = Modifier.settingsSearchAnchor("dictate__learned_title"),
            title = stringRes(R.string.dictate__learned_title),
            summary = if (learned.isEmpty()) {
                stringRes(R.string.dictate__learned_summary_empty)
            } else {
                stringRes(R.string.dictate__learned_summary_count, "count" to learned.size)
            },
            onClick = { navController.navigate(Routes.Settings.DictateLearned) },
        )
        if (learned.isNotEmpty()) {
            PreferenceGroup(title = stringRes(R.string.dictate__learned_recent_title)) {
                for (entry in learned.takeLast(3).asReversed()) {
                    val kindLabel = when (entry.kind) {
                        DictateAutoLearn.LearnedKind.WORD ->
                            stringRes(R.string.dictate__custom_words_title)
                        DictateAutoLearn.LearnedKind.CUT ->
                            stringRes(R.string.dictate__custom_fillers_title)
                    }
                    Preference(
                        icon = when (entry.kind) {
                            DictateAutoLearn.LearnedKind.WORD -> Icons.Default.MenuBook
                            DictateAutoLearn.LearnedKind.CUT -> Icons.Default.ContentCut
                        },
                        title = entry.word,
                        summary = "$kindLabel · ${learnedEntryDate(entry.learnedAtMs)}",
                        onClick = { navController.navigate(Routes.Settings.DictateLearned) },
                    )
                }
            }
        }
    }
}
