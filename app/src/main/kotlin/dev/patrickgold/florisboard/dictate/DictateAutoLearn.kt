/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate

import dev.patrickgold.florisboard.dictate.data.prompts.CustomWordList

/**
 * Learning from the owner's hand corrections (fork customization #16).
 *
 * The idea, in the owner's shape: he dictates, notices a word the engine heard wrong or a
 * filler he wants gone, and fixes the text by hand. The next dictation he starts in the
 * same field is where that fix becomes visible — what the field holds now, against what
 * the dictation put there. A word he *replaced* teaches the vocabulary: the corrected
 * word joins `dictate__custom_words`, so the transcription prompt spells it that way next
 * time. A word he *deleted* teaches the cut: it joins `dictate__custom_fillers` (#15) and
 * is cut from then on, from the first deletion — no counting to a threshold, because the
 * owner wants to see the effect at once, and a word learned by mistake leaves again in
 * the same two list editors everything else leaves through.
 *
 * ## How the edit is observed
 *
 * Only the keyboard path can observe it. When a dictation lands, [DictateController]
 * keeps a [Pending]: the field's key (the package of the app that owns the field, from
 * the editor info), up to [PREFIX_CHARS] characters that stood in front of the dictation,
 * and the dictation exactly as written. The record lives in a preference, on this device
 * only, and is compared once — at the next dictation start in a field with the same key,
 * the text in front of the cursor is read back, the prefix anchors the dictation's old
 * place in it, and everything between the prefix and the cursor is the dictation as the
 * owner left it. The floating button's path has no field key to pin the comparison to
 * (an accessibility focus node names no field, and the next tap may land in another app),
 * so nothing is recorded or learned there; the system voice-input path has no field at
 * all. A field that cannot be read, a prefix that is gone, a different field — each just
 * spends the record without learning anything. Guessing is not an option here: a wrong
 * lesson would silently rewrite future dictations.
 *
 * ## What counts as a lesson
 *
 * The comparison is a character diff (an LCS alignment), grouped into hunks. A hunk that
 * swaps one short run for another is a replacement; a hunk that only removes a short run
 * is a deletion; insertions teach nothing (words the owner *added* were never the
 * engine's mistake). Punctuation at a hunk's edges is trimmed before judging it, so
 * deleting 「えーと、」 teaches 「えーと」. The guards exist because a diff of a rewrite
 * fragments into many small hunks that each look like a word fix:
 *
 * - a text over [MAX_ORIGINAL] / [MAX_EDITED] characters is never compared;
 * - more than [MAX_DELETE_TOTAL] deleted characters, when that is also more than a
 *   third of the dictation, reads as a rewrite, not as fixes;
 * - inserted characters outnumbering the deleted ones past [MIN_REWRITE_INSERT] reads
 *   as new text, not as fixes;
 * - more than [MAX_HUNKS] hunks, a replaced run over [MAX_REPLACE_PART] characters, or
 *   a deleted run over [MAX_DELETE_PART] characters each spend the whole comparison.
 *
 * What that deliberately gives up: a deletion that shares a hunk with a replacement
 * (「えーと、カイテン」→「改善」) teaches only the corrected word — which of the old
 * words the new one replaces cannot be told, so none of them is called deleted. And a
 * replacement teaches the corrected *word*, not a find-and-replace pair: `customWords`
 * is a word list (its entries bias the transcription prompt), so the mishearing itself
 * is not stored anywhere. Deterministic pairs remain what custom mappings are for.
 */
object DictateAutoLearn {

    /** What one comparison teaches. */
    data class Learnings(
        /** (heard, corrected) pairs; only the corrected word is registered. */
        val replacements: List<Pair<String, String>>,
        /** Words deleted outright; each joins the words-to-cut list. */
        val deletions: List<String>,
    ) {
        companion object {
            val NONE = Learnings(emptyList(), emptyList())
        }
    }

    /** A dictation still standing in its field, waiting for its one comparison. */
    data class Pending(
        /** What identifies the field: the owning app's package, or an internal marker. */
        val fieldKey: String,
        /** The text that stood in front of the dictation (at most [PREFIX_CHARS]). */
        val prefix: String,
        /** The dictation exactly as it was written into the field. */
        val text: String,
    )

    /** How much of the text in front of a dictation is kept as its anchor. */
    const val PREFIX_CHARS = 120

    /**
     * How much longer than the dictation the compared region may be: the owner may have
     * typed on behind his correction before dictating again, and pure insertions teach
     * nothing, so a longer tail is safe to compare — up to a point where the anchor has
     * plainly stopped meaning "the same place".
     */
    const val REGION_SLACK = 400

    private const val SEPARATOR = "\u0001"

    private const val MAX_ORIGINAL = 600
    private const val MAX_EDITED = 700
    private const val MAX_HUNKS = 6
    private const val MAX_REPLACE_PART = 12
    private const val MAX_DELETE_PART = 10
    private const val MAX_DELETE_TOTAL = 12
    private const val MIN_REWRITE_INSERT = 8

    /** Punctuation and whitespace trimmed from a hunk's edges before it is judged. */
    private const val EDGE_CHARS = "、。，．・:：;；!！?？ \t\n\r　"

    // --- The pending record -------------------------------------------------------------

    /** [pending] as the one preference string that holds it. */
    fun encode(pending: Pending): String =
        listOf(pending.fieldKey, pending.prefix, pending.text)
            .joinToString(SEPARATOR) { it.replace(SEPARATOR, "") }

    /** The record [encode] wrote, or null for anything that is not one. */
    fun decode(raw: String?): Pending? {
        if (raw.isNullOrEmpty()) return null
        val parts = raw.split(SEPARATOR)
        if (parts.size != 3 || parts[2].isEmpty()) return null
        return Pending(parts[0], parts[1], parts[2])
    }

    /**
     * The dictation's place in [beforeText] (what stands in front of the cursor now):
     * everything behind the anchor prefix, up to the cursor. Null when the anchor is
     * gone — another field, or the text in front of the dictation was itself rewritten —
     * or when what follows it is far longer than the dictation ever was.
     */
    fun extractRegion(beforeText: String, pending: Pending): String? {
        val region = if (pending.prefix.isNotEmpty()) {
            val idx = beforeText.lastIndexOf(pending.prefix)
            if (idx < 0) return null
            beforeText.substring(idx + pending.prefix.length)
        } else {
            beforeText
        }
        return region.takeIf { it.length <= pending.text.length + REGION_SLACK }
    }

    // --- The comparison -----------------------------------------------------------------

    /** What [edited] teaches against the dictation [original]; [Learnings.NONE] for a rewrite. */
    fun learn(original: String, edited: String): Learnings {
        if (original == edited) return Learnings.NONE
        if (original.length > MAX_ORIGINAL || edited.length > MAX_EDITED) return Learnings.NONE
        val ops = diffOps(original, edited)
        // A long deletion fragments into small hunks wherever the alignment finds a stray
        // matching character inside it, so the per-hunk limits below cannot see it; the
        // totals are what tell a rewrite apart from a word fix.
        val delChars = ops.count { it.kind == OP_DEL }
        val insChars = ops.count { it.kind == OP_INS }
        if (delChars > MAX_DELETE_TOTAL && delChars > original.length / 3) return Learnings.NONE
        if (insChars >= MIN_REWRITE_INSERT && insChars > delChars) return Learnings.NONE
        val hs = hunks(ops)
        if (hs.size > MAX_HUNKS) return Learnings.NONE
        val replacements = mutableListOf<Pair<String, String>>()
        val deletions = mutableListOf<String>()
        for ((oldSeg, newSeg) in hs) {
            val oldWord = oldSeg.trim { it in EDGE_CHARS }
            val newWord = newSeg.trim { it in EDGE_CHARS }
            if (oldWord.isEmpty() && newWord.isEmpty()) continue // punctuation only
            if (oldWord.isNotEmpty() && newWord.isNotEmpty()) {
                if (oldWord.length > MAX_REPLACE_PART || newWord.length > MAX_REPLACE_PART) {
                    return Learnings.NONE
                }
                if (oldWord != newWord) replacements += oldWord to newWord
            } else if (oldWord.isNotEmpty()) {
                if (oldWord.length > MAX_DELETE_PART) return Learnings.NONE
                deletions += oldWord
            }
            // A pure insertion teaches nothing.
        }
        return Learnings(replacements, deletions)
    }

    // --- The lists ----------------------------------------------------------------------

    /**
     * [raw] with [word] appended, or null when there is nothing to write — the word is
     * blank, or already in the list. The existing text is appended to, never rewritten,
     * in the same shape [CustomWordList.plan] merges an import: the separator follows
     * the list's own style, and a list the owner wrote keeps its form.
     */
    fun appendWord(raw: String?, word: String): String? {
        if (word.isEmpty()) return null
        if (CustomWordList.parse(raw).any { it.equals(word, ignoreCase = true) }) return null
        if (raw.isNullOrBlank()) return word
        val separator = if (raw.contains('\n')) "\n" else ", "
        return raw.trimEnd().trimEnd(',').trimEnd() + separator + word
    }

    /**
     * [raw] with every entry equal to [word] (case-insensitively) taken out, or null when
     * the word is not in the list. The surviving entries keep their order and are re-joined
     * in the list's own style (newline when it uses newlines, ", " otherwise), the same
     * convention [appendWord] follows. Used by the learning record screen (#20) to switch
     * one learned word off without opening the whole list editor.
     */
    fun removeWord(raw: String?, word: String): String? {
        val words = CustomWordList.parse(raw)
        if (words.none { it.equals(word, ignoreCase = true) }) return null
        val kept = words.filterNot { it.equals(word, ignoreCase = true) }
        val separator = if (raw.orEmpty().contains('\n')) "\n" else ", "
        return kept.joinToString(separator)
    }

    // --- The learning record (#20) --------------------------------------------------------

    /** Which list a learned word joined. */
    enum class LearnedKind { WORD, CUT }

    /**
     * One word the learning actually added: when, to which list, and the word itself.
     * Kept apart from the lists (a dedicated pref, one entry per line as
     * `epochMs \t kind \t word`) so the lists keep their plain shape — and so a word the
     * owner typed by hand never appears here. Words learned before the record existed
     * have no entry; there is no way to tell them apart in the lists, and inventing one
     * would be guessing.
     */
    data class LearnedEntry(val learnedAtMs: Long, val kind: LearnedKind, val word: String)

    /** How many lessons the record keeps; older ones fall off the top. */
    const val MAX_RECORD_ENTRIES = 200

    private const val RECORD_FIELD_SEPARATOR = "\t"

    /** The record [raw] holds, oldest first; malformed lines are skipped, never fatal. */
    fun parseRecord(raw: String?): List<LearnedEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split('\n').mapNotNull { line ->
            val parts = line.split(RECORD_FIELD_SEPARATOR)
            if (parts.size != 3) return@mapNotNull null
            val at = parts[0].toLongOrNull() ?: return@mapNotNull null
            val kind = when (parts[1]) {
                "W" -> LearnedKind.WORD
                "C" -> LearnedKind.CUT
                else -> return@mapNotNull null
            }
            val word = parts[2]
            if (word.isEmpty()) return@mapNotNull null
            LearnedEntry(at, kind, word)
        }
    }

    /** [entries] as the one preference string that holds them, oldest first. */
    fun encodeRecord(entries: List<LearnedEntry>): String =
        entries.joinToString("\n") { entry ->
            val kind = if (entry.kind == LearnedKind.WORD) "W" else "C"
            listOf(entry.learnedAtMs.toString(), kind, sanitizeRecordWord(entry.word))
                .joinToString(RECORD_FIELD_SEPARATOR)
        }

    /**
     * The record with one more lesson in it, capped at [MAX_RECORD_ENTRIES]. A word the
     * record already holds for the same list is not written twice — its entry is refreshed
     * to the newest lesson instead, so re-learning a word moves it back to the top of the
     * "recently learned" list rather than duplicating it.
     */
    fun appendRecord(raw: String?, kind: LearnedKind, word: String, nowMs: Long): String {
        val clean = sanitizeRecordWord(word)
        val entries = parseRecord(raw)
            .filterNot { it.kind == kind && it.word.equals(clean, ignoreCase = true) }
            .toMutableList()
        entries += LearnedEntry(nowMs, kind, clean)
        return encodeRecord(entries.takeLast(MAX_RECORD_ENTRIES))
    }

    /** The record with [entry] taken out (the record screen's "delete this record"). */
    fun removeRecordEntry(raw: String?, entry: LearnedEntry): String =
        encodeRecord(parseRecord(raw).filterNot { it == entry })

    /** A word as it may appear inside a record line: no tabs, no newlines, no padding. */
    private fun sanitizeRecordWord(word: String): String =
        word.replace('\t', ' ').replace('\n', ' ').trim()

    // --- The diff -----------------------------------------------------------------------

    private const val OP_EQ = 0
    private const val OP_DEL = 1
    private const val OP_INS = 2

    private class Op(val kind: Int, val ch: Char)

    /** A character alignment of [a] onto [b] by longest common subsequence. */
    private fun diffOps(a: String, b: String): List<Op> {
        val n = a.length
        val m = b.length
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                dp[i][j] = if (a[i] == b[j]) {
                    dp[i + 1][j + 1] + 1
                } else {
                    maxOf(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }
        val ops = ArrayList<Op>(n + m)
        var i = 0
        var j = 0
        while (i < n && j < m) {
            when {
                a[i] == b[j] -> {
                    ops += Op(OP_EQ, a[i]); i++; j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    ops += Op(OP_DEL, a[i]); i++
                }
                else -> {
                    ops += Op(OP_INS, b[j]); j++
                }
            }
        }
        while (i < n) {
            ops += Op(OP_DEL, a[i]); i++
        }
        while (j < m) {
            ops += Op(OP_INS, b[j]); j++
        }
        return ops
    }

    /** The maximal runs of change in [ops], as (removed, inserted) character runs. */
    private fun hunks(ops: List<Op>): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        var old: StringBuilder? = null
        var new: StringBuilder? = null
        fun flush() {
            val o = old ?: return
            out += o.toString() to (new?.toString() ?: "")
            old = null
            new = null
        }
        for (op in ops) {
            when (op.kind) {
                OP_EQ -> flush()
                OP_DEL -> {
                    if (old == null) {
                        old = StringBuilder(); new = StringBuilder()
                    }
                    old!!.append(op.ch)
                }
                else -> {
                    if (old == null) {
                        old = StringBuilder(); new = StringBuilder()
                    }
                    new!!.append(op.ch)
                }
            }
        }
        flush()
        return out
    }
}
