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

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.School
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.app.settings.DictateBottomBar
import dev.patrickgold.florisboard.app.settings.DictateTab
import dev.patrickgold.florisboard.app.settings.search.settingsSearchAnchor
import dev.patrickgold.florisboard.lib.compose.FlorisScreen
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
 * One thing this screen cannot show yet: which words in the lists were learned automatically
 * and which were typed by hand. Learning (#16) writes straight into the two list prefs, with
 * no mark of where a word came from, so there is nothing to badge. The switch's summary says
 * where learned words land; telling them apart in the lists is future work (it needs a
 * provenance record in the prefs, which is a data change, not a layout one).
 */
@Composable
fun DictateDictionaryScreen() = FlorisScreen {
    title = stringRes(R.string.dictate__settings_dictionary_title)
    navigationIconVisible = false
    previewFieldVisible = false
    iconSpaceReserved = false

    val prefs by FlorisPreferenceStore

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
    }
}
