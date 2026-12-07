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
 * Filler cut for a finished Japanese transcript (fork customization #11).
 *
 * Speech models write hesitation sounds down with everything else: a dictation opens with
 * "えーと、" or stalls on a "うーん、" in the middle, and those words are never what the user
 * meant to write. This cleanup takes out eight fillers, in three tiers:
 *
 * - **The plain four — えーと, うーん, なんかね, えー.** A word on this list is never meant
 *   as writing, so cutting it needs no judgement call. "えっと" is deliberately *not* here
 *   (the owner's call), and neither are あの, そのー or any other hesitation.
 * - **The strict three — うん, ま, ていうか.** These can carry meaning, so they are cut only
 *   in the one shape that is unmistakably a filler (see [isStrictlyPlaced]): a sentence head
 *   for うん and ま, and for all three a 、 of their own with real text behind it. Where the
 *   shape is anything else — "うんと言った", "まあ", "ていうかさ" — the word stays. One
 *   exception, added by fix 1 of this customization: a うん that stands as a whole sentence
 *   of its own at a sentence head ("うん。", "分かった。うん。また明日。") is cut too — the
 *   owner decided a written dictation never wants that reply sentence. See
 *   [isStandaloneUnSentence].
 * - **The strictest one — みたいな.** Mostly it is a real simile ("猫みたいな動き"), so it
 *   is cut only where it trails at the very end of the text behind an already complete
 *   statement ("用意しておくみたいな。"), or stands as a fragment behind one
 *   ("準備しておく。みたいな。"). See [cutTrailingMitaina]; anything doubtful keeps it.
 *
 * When a plain filler counts as standing on its own (and so is cut):
 *
 * - **Its left side is a boundary** — the start of the text, whitespace, or punctuation. A
 *   filler glued to the word in front of it ("みんななんかね") is left alone: telling a real
 *   word that merely contains the same letters from a hesitation is beyond a rule, and where
 *   it is unsure it keeps the text.
 * - **Its right side does not grow it into something else.** A filler may run straight into
 *   the next word ("えーと今日は"), so a letter on the right does not by itself save it — but
 *   a few followers do: えー keeps itself in front of と (an "えーと" the SenseVoice seam
 *   split with a space, which the token above would otherwise have caught), っ ("えーっと",
 *   "えーっ") and ー; うーん in front of と ("うーんと" is a different shape and stays whole);
 *   なんかね in front of え ("なんかねえ" is なんか + ねえ, not the filler).
 *
 * A cut takes one trailing 、 with it ("えーと、今日は" → "今日は"), and the punctuation the
 * cut leaves behind is tidied: a doubled 、 or 。 collapses, a 、 in front of 。 goes, and a
 * 、 or 。 stranded at the start of the text goes. That tidying runs only when something was
 * actually cut, so a dictation without fillers comes out byte for byte as it went in.
 *
 * A second, independent cleanup (fix 2 of this customization) squashes a run of 、 and 。
 * into a single mark — "。。", "、、", "。、", "、。" all become one mark, 。 winning
 * whenever the run holds one. Speech models double these marks at a pause, and unlike the
 * tidying above this pass runs on *every* Japanese dictation, filler or not: a doubled 。
 * is never what the user meant to write. It runs after the filler cut, so it also catches
 * the overlaps a cut itself can leave behind (a "。、" the cut's own tidying does not
 * know). Runs of ！ and ？ ("！！", "？！", "！？") are emphasis and stay untouched, as do
 * the leader dots … and ‥.
 *
 * Runs in [DictateController.finalizeAndCommit] *before* [JapaneseTextPostProcessor]: the
 * on-device model's chunk-seam spaces are what mark a filler as standing on its own, and the
 * Japanese cleanup would glue "今日は えーと 次" into "今日はえーと次" and hide it. The
 * cleanup then tidies whatever the cut leaves. Like the cleanup, this applies when the
 * dictation language is Japanese; under auto-detect the text itself decides.
 */
object JapaneseFillerPostProcessor {

    /** All seven fillers, longest first so うーん wins over うん and えーと over えー. */
    private val FILLERS = listOf("ていうか", "なんかね", "えーと", "うーん", "えー", "うん", "ま")

    /** The fillers that can carry meaning and are cut only in one strict shape. */
    private val STRICT_FILLERS = setOf("うん", "ま", "ていうか")

    /** The godan verb endings: what a complete statement can end in in front of みたいな. */
    private const val GODAN_ENDINGS = "うくぐすつぬぶむ"

    /** Punctuation that marks a boundary on either side of a filler. */
    private const val PUNCTUATION = "、。！？・：；「」『』（）【】…‥〜,.!?;:\"'()"

    private val DOUBLE_COMMA = Regex("、{2,}")
    private val DOUBLE_STOP = Regex("。{2,}")
    private val COMMA_BEFORE_STOP = Regex("、(?=[。！？])")
    private val MULTI_SPACE = Regex(" {2,}")
    private val PUNCTUATION_RUN = Regex("[、。]+")

    /** [text] with its standing-alone fillers cut, or [text] itself when nothing was cut. */
    fun process(text: String, languageCode: String): String {
        if (text.isEmpty()) return text
        val japanese = when (languageCode) {
            "ja" -> true
            DictateLanguages.DETECT -> text.any { isJapaneseLetter(it) }
            else -> false
        }
        if (!japanese) return text
        if (FILLERS.none { it in text } && "みたいな" !in text) return collapsePunctuationRuns(text)
        val trailed = cutTrailingMitaina(text)
        val base = trailed ?: text
        return collapsePunctuationRuns(stripFillers(base) ?: base)
    }

    /** Kana or kanji: what marks a text as Japanese in the first place. */
    private fun isJapaneseLetter(c: Char): Boolean =
        c in 'ぁ'..'ー' || // hiragana + katakana, incl. the long-vowel mark ー
            c in '一'..'鿿' || // kanji (U+4E00..U+9FFF)
            c == '々' // iteration mark

    private fun isSpace(c: Char): Boolean = c == ' ' || c == '　'

    /** A character a filler can lean on: nothing (start of text), whitespace, or punctuation. */
    private fun isBoundary(c: Char?): Boolean =
        c == null || isSpace(c) || c == '\n' || c == '\t' || c in PUNCTUATION

    /**
     * The filler starting at [index], or null when none stands there on its own. [before] is
     * what the output already ends in — the effective left neighbour, which is what counts
     * when an earlier cut took the original neighbour (a 、) with it.
     */
    private fun fillerAt(text: String, index: Int, before: Char?): String? {
        for (filler in FILLERS) {
            if (!text.startsWith(filler, index)) continue
            if (filler in STRICT_FILLERS) {
                if (isStrictlyPlaced(text, index, filler, before)) return filler
                continue
            }
            if (!isBoundary(before)) continue
            var next = index + filler.length
            while (next < text.length && isSpace(text[next])) next++
            val following = text.getOrNull(next) ?: return filler
            if (isSpace(following) || following == '\n' || following in PUNCTUATION) return filler
            // A letter on the right: the filler runs into the next word, which is normal —
            // except for the followers that grow it into a shape that is not on the list.
            val growsIntoSomethingElse = when (filler) {
                "えー" -> following == 'と' || following == 'っ' || following == 'ー'
                "うーん" -> following == 'と'
                "なんかね" -> following == 'え'
                else -> false
            }
            if (!growsIntoSomethingElse) return filler
        }
        return null
    }

    /**
     * Whether one of the strict three ([STRICT_FILLERS]) stands at [index] in the one shape
     * that is unmistakably a filler. These words can be real text — うん is an answer, ま is
     * part of other words, ていうか can connect for real — so the bar is deliberately high,
     * and anything short of it keeps the word:
     *
     * - **Left:** うん and ま only at the head of a sentence (the start of the text, or right
     *   behind 。！？ or a line break) — a mid-sentence うん can be the affirmation itself.
     *   ていうか may lean on any boundary like the plain fillers, but never on a letter.
     * - **Right:** a 、 of its own, with real text behind it. Without the 、 the word is doing
     *   work ("うんと言った", "まあ、…", "ていうかさ、…"); without the text behind it, the
     *   word *is* the dictation — a reply the user actually meant ("うん、" on its own).
     */
    private fun isStrictlyPlaced(text: String, index: Int, filler: String, before: Char?): Boolean {
        val leftOk = when (filler) {
            "うん", "ま" ->
                before == null || before == '。' || before == '！' || before == '？' || before == '\n'
            else -> isBoundary(before)
        }
        if (!leftOk) return false
        var next = index + filler.length
        while (next < text.length && isSpace(text[next])) next++
        if (next >= text.length || text[next] != '、') return false
        next++
        while (next < text.length && isSpace(text[next])) next++
        if (next >= text.length) return false
        val head = text[next]
        return isJapaneseLetter(head) || head.isLetterOrDigit() || head == '「' || head == '『'
    }

    /**
     * [text] without a trailing みたいな, or null when it does not trail there as a filler.
     *
     * みたいな is a real simile most of the time, so this is the narrowest rule in the file:
     * it only ever looks at the very end of the text, and only two shapes are cut —
     *
     * - **A fragment behind a finished sentence:** "準備しておく。みたいな。" The statement
     *   was already complete at the 。; the みたいな behind it adds nothing and goes,
     *   together with its own 。
     * - **Behind a complete plain-form statement:** "用意しておくみたいな。" What stands in
     *   front of it already says everything, so the みたいな is the spoken habit of trailing
     *   off, not a comparison. "Complete" is judged by the last kana: a godan verb ending
     *   (おく, 行く, 話す…). A noun in front of it ("夢みたいな。") is a comparison and
     *   stays; so does a る-form ("寝ているみたいな。" reads as an inference), a た-form
     *   ("来たみたいな。", inference again), a て in front of it ("食べてみたいな。" is
     *   "want to try"), and anything behind まるで, the explicit simile marker.
     */
    private fun cutTrailingMitaina(text: String): String? {
        val hasStop = text.endsWith('。')
        val core = if (hasStop) text.dropLast(1) else text
        if (!core.endsWith("みたいな")) return null
        val head = core.dropLast("みたいな".length)
        if (head.isEmpty()) return null
        if (head.endsWith('。')) {
            return head.takeIf { h -> h.dropLast(1).any { isJapaneseLetter(it) } }
        }
        if ("まるで" in head) return null
        return if (head.last() in GODAN_ENDINGS) head + (if (hasStop) "。" else "") else null
    }

    /**
     * Whether a うん at [index] stands as a whole sentence of its own (fix 1): at the head
     * of a sentence — the start of the text or right behind 。！？ or a line break, counting
     * [out] back over any spaces — and closed by its own 。. A うん glued to the word in
     * front of it ("彼はうん。") is not a sentence head and stays, as does every mention
     * ("うんと言った").
     */
    private fun isStandaloneUnSentence(text: String, index: Int, out: StringBuilder): Boolean {
        if (!text.startsWith("うん", index)) return false
        var j = out.length - 1
        while (j >= 0 && isSpace(out[j])) j--
        val left = if (j >= 0) out[j] else null
        if (left != null && left != '。' && left != '！' && left != '？' && left != '\n') return false
        var next = index + "うん".length
        while (next < text.length && isSpace(text[next])) next++
        return next < text.length && text[next] == '。'
    }

    /** [text] with every standing-alone filler cut out, or null when there was none. */
    private fun stripFillers(text: String): String? {
        val out = StringBuilder(text.length)
        var removed = false
        var i = 0
        while (i < text.length) {
            if (isStandaloneUnSentence(text, i, out)) {
                removed = true
                // A space the cut would strand behind a sentence end goes with it:
                // "分かった。 うん。また明日" cuts to "分かった。また明日", not "分かった。 また明日".
                while (out.isNotEmpty() && isSpace(out.last()) &&
                    (out.length == 1 || out[out.length - 2] in "。！？")
                ) {
                    out.deleteCharAt(out.length - 1)
                }
                i += "うん".length
                while (i < text.length && isSpace(text[i])) i++
                i++ // the 。 that closed the うん sentence; isStandaloneUnSentence promised it
                while (i < text.length && isSpace(text[i])) i++
                // A line break the cut doubles up collapses to the one already written.
                if (i < text.length && text[i] == '\n' && out.lastOrNull() == '\n') i++
                continue
            }
            val filler = fillerAt(text, i, out.lastOrNull())
            if (filler == null) {
                out.append(text[i])
                i++
                continue
            }
            removed = true
            i += filler.length
            // The cut takes the filler's own trailing 、 with it, plus the spaces around it:
            // "、えー、次" keeps its first 、 and loses the second, "えーと 、今日は" loses both.
            while (i < text.length && isSpace(text[i])) i++
            if (i < text.length && text[i] == '、') {
                i++
                while (i < text.length && isSpace(text[i])) i++
            }
        }
        if (!removed) return null
        return tidy(out.toString())
    }

    /**
     * A run of 、 and 。 squashed into a single mark (fix 2): 。 wins whenever the run
     * holds one, so "。。" and "。、" and "、。" all become "。", and "、、" becomes "、".
     * A lone mark is a run of one and comes out as itself. Only 、 and 。 are looked at —
     * ！, ？ and the leader dots … ‥ never join a run and stay exactly as written. Runs on
     * every Japanese dictation, after the filler cut (see the class doc).
     */
    private fun collapsePunctuationRuns(text: String): String =
        PUNCTUATION_RUN.replace(text) { match -> if ('。' in match.value) "。" else "、" }

    /** The punctuation a cut can leave behind, straightened out. Only ever run after a cut. */
    private fun tidy(text: String): String {
        var out = text
            .replace(DOUBLE_COMMA, "、")
            .replace(DOUBLE_STOP, "。")
            .replace(COMMA_BEFORE_STOP, "")
            .replace(MULTI_SPACE, " ")
        out = out.trimStart(' ', '　', '、', '。', '\n')
        out = out.trimEnd(' ', '　')
        if (out.endsWith('、')) out = out.dropLast(1).trimEnd(' ', '　')
        return out
    }
}
