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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceModel
import dev.patrickgold.florisboard.app.settings.search.settingsSearchAnchor
import dev.patrickgold.florisboard.dictate.data.prompts.CustomWordList
import dev.patrickgold.jetpref.datastore.model.PreferenceData
import dev.patrickgold.jetpref.datastore.model.collectAsState
import dev.patrickgold.jetpref.datastore.ui.Preference
import dev.patrickgold.jetpref.datastore.ui.PreferenceUiScope
import dev.patrickgold.jetpref.material.ui.JetPrefAlertDialog
import kotlinx.coroutines.launch
import org.florisboard.lib.compose.florisDialogScroll
import org.florisboard.lib.compose.stringRes

/**
 * The words-to-cut list on the formatting screen (fork customization #15), directly under
 * the custom-words list it is edited like.
 *
 * The two lists are neighbours on purpose: both are the owner's own vocabulary, kept in the
 * same format (one word per line, or comma-separated — [CustomWordList.parse] reads this
 * one too), and both are edited as a block of text rather than row by row. What differs is
 * what a word in the list *does*: a custom word is spelled, a word here is cut — under the
 * strict built-in fillers' shapes, and only while the filler-cut switch on the output
 * screen is on. That switch is the one place the whole cut is governed from, so this
 * section has no switch of its own.
 *
 * Deliberately plainer than the custom-words editor beside it: no import/export and no
 * budget to explain, because a registered word costs nothing per dictation — the list is
 * matched locally against the finished text and never sent anywhere.
 */
@Composable
internal fun PreferenceUiScope<FlorisPreferenceModel>.CustomFillersSection(pref: PreferenceData<String>) {
    val scope = rememberCoroutineScope()

    val raw by pref.collectAsState()
    val words = remember(raw) { CustomWordList.parse(raw) }

    // The editor's text while it is open; saveable for the same reason as the custom-words
    // editor's — a low-memory device may rebuild this screen underneath the dialog.
    var editorText by rememberSaveable { mutableStateOf<String?>(null) }

    Preference(
        icon = Icons.Default.ContentCut,
        modifier = Modifier.settingsSearchAnchor("dictate__custom_fillers_title"),
        title = stringRes(R.string.dictate__custom_fillers_title),
        // The count in every state since #20 (an empty list reads "0"), so this row and the
        // custom-words row above it answer "how many" in exactly the same shape. How the
        // list works is explained inside the editor dialog, where it can be acted on.
        summary = stringRes(R.string.dictate__custom_fillers_summary, "count" to words.size),
        onClick = { editorText = raw },
    )

    editorText?.let { text ->
        JetPrefAlertDialog(
            modifier = Modifier.fillMaxWidth(0.96f),
            properties = DialogProperties(usePlatformDefaultWidth = false),
            scrollModifier = florisDialogScroll(),
            title = stringRes(R.string.dictate__custom_fillers_title),
            confirmLabel = stringRes(R.string.action__ok),
            dismissLabel = stringRes(R.string.action__cancel),
            onConfirm = {
                scope.launch { pref.set(text.trim()) }
                editorText = null
            },
            onDismiss = { editorText = null },
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringRes(R.string.dictate__custom_fillers_info),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { editorText = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .heightIn(min = 160.dp, max = 280.dp),
                    singleLine = false,
                    placeholder = { Text(stringRes(R.string.dictate__custom_fillers_placeholder)) },
                )
            }
        }
    }
}
