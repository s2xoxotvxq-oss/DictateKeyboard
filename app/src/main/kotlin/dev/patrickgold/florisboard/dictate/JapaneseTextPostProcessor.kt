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

/**
 * Japanese cleanup for a finished transcript (fork customization #1).
 *
 * The on-device SenseVoice model writes Japanese the way it hears it in chunks: a space at every
 * chunk seam ("変換され た") and a "。" at nearly every breath, so a single flowing dictation comes
 * out as a chain of fragments — "なるほどどんどんどんどん。 最初から辞書に。 入れた状態にしておく。"
 * Neither is how the text would ever be typed, and the full stops are the worse half: they chop one
 * thought into pseudo-sentences the speaker never made. Typeless, the benchmark this fork is measured
 * against, leaves the text flowing; this is the deterministic part of closing that gap.
 *
 * Two rules, both deliberately narrow:
 *
 * - **Spaces between Japanese characters go.** A half- or full-width space whose neighbours on both
 *   sides are Japanese (kana, kanji, or Japanese punctuation) is dropped. A space with a Latin
 *   neighbour stays, so "POCO F7" and "Whisper Small" — and a mapping's Latin replacement sitting
 *   between Japanese words — keep theirs.
 * - **A "。" with more text behind it goes.** Only the stop that ends the whole result (nothing but
 *   whitespace after it) is kept. "、", "？" and "！" are never touched.
 *
 * Runs in [DictateController.finalizeAndCommit] after the custom mappings, so the mappings keep
 * seeing the raw transcript they were verified against. Applies when the dictation language is
 * Japanese; under auto-detect ("detect") the *detected* language is not plumbed into the finalize
 * step, so the text itself decides: no Japanese letter in it, no cleanup.
 */
object JapaneseTextPostProcessor {

    private val MULTI_SPACE = Regex(" {2,}")

    /** [text] tidied for Japanese dictation, or [text] itself when the rules do not apply. */
    fun process(text: String, languageCode: String): String {
        if (text.isEmpty()) return text
        val japanese = when (languageCode) {
            "ja" -> true
            DictateLanguages.DETECT -> text.any { isJapaneseLetter(it) }
            else -> false
        }
        if (!japanese) return text
        return collapseSpaces(suppressInnerFullStops(removeJapaneseSpaces(text)))
    }

    /** Kana or kanji: what marks a text as Japanese in the first place. */
    private fun isJapaneseLetter(c: Char): Boolean =
        c in 'ぁ'..'ー' || // hiragana + katakana, incl. the long-vowel mark ー
            c in '一'..'鿿' || // kanji (U+4E00..U+9FFF)
            c == '々' // iteration mark

    /** A character a space inside Japanese text can lean on: a letter, or Japanese punctuation. */
    private fun isJapaneseSide(c: Char): Boolean =
        isJapaneseLetter(c) || c in "、。！？・：；「」『』（）"

    private fun removeJapaneseSpaces(text: String): String {
        if (text.none { it == ' ' || it == '　' }) return text
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c != ' ' && c != '　') {
                out.append(c)
                i++
                continue
            }
            // A run of spaces stands or falls as one: judge it by the characters around the run.
            var j = i + 1
            while (j < text.length && (text[j] == ' ' || text[j] == '　')) j++
            val prev = out.lastOrNull()
            val next = text.getOrNull(j)
            if (prev == null || next == null || !isJapaneseSide(prev) || !isJapaneseSide(next)) {
                out.append(c)
            }
            i++
        }
        return out.toString()
    }

    private fun suppressInnerFullStops(text: String): String {
        if ('。' !in text) return text
        // The one stop that may stay is the last non-whitespace character, when it is a stop.
        val lastContent = text.indexOfLast { !it.isWhitespace() }
        if (lastContent < 0) return text
        val out = StringBuilder(text.length)
        for (i in text.indices) {
            if (text[i] == '。' && i != lastContent) continue
            out.append(text[i])
        }
        return out.toString()
    }

    /** Double spaces the stop removal can leave behind in mixed text ("word 。 word" -> "word word"). */
    private fun collapseSpaces(text: String): String = text.replace(MULTI_SPACE, " ")
}
