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
 * meant to write. This cleanup takes out its fillers, in three tiers:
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
 *   [standaloneWordAt].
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
 *   "えーっ") and ー; なんかね in front of え ("なんかねえ" is なんか + ねえ, not the
 *   filler). (うーん in front of と used to keep itself for the same reason; since fix 3
 *   the run-together うーんと is a filler of its own and is tried first.)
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
 * Fix 3 widens the net, still on the owner's word-by-word calls:
 *
 * - **Thinking aloud — 何だろう / なんだろう** (with a trailing な or ね). Strict like the
 *   three above, and then some: only a sentence head with its own 、 and real text behind
 *   it, or a sentence of its own ("何だろう。"). Inside a sentence it is part of the
 *   grammar ("何だろうと思う", "何だろうと彼は言った") and stays.
 * - **More strict words — まぁ, なんか, とりあえず, てか, あれだな.** まぁ and なんか
 *   follow the standalone pattern too (a sentence head with 、 and real text behind it,
 *   or a sentence of their own); "まぁいいか" (acceptance) and "なんか食べたい" (the
 *   indefinite pronoun) stay. とりあえず is cut only at a sentence head with its 、 —
 *   a rule cannot tell a meaningless opener from a real "first, …", so the owner
 *   accepted that the meaningful shape goes too; mid-sentence it always stays. てか is
 *   ていうか's short form and takes its conditions unchanged. あれだな is thinking
 *   aloud: a sentence head with 、, or a sentence of its own; an あれ that points at
 *   something ("それはあれだな") stays.
 * - **うーんと joins the plain tier** — the run-together shape is the same hesitation as
 *   うーん, so it takes うーん's conditions. (Until fix 3 it was the follower that kept
 *   うーん itself whole.)
 * - **The standalone-sentence cut grows** beyond うん: ええ, まぁ, なんか, いや,
 *   あれだな and the 何だろう family, each as a whole sentence at a sentence head —
 *   see [standaloneWordAt]. いや also goes at a sentence head when another hesitation
 *   follows it ("いや、うん、…"); an いや that denies or corrects ("いや、違う") stays.
 * - **Repeated phrases collapse.** The same phrase of five or more characters said
 *   twice in a row — only 、, 。 or whitespace between the copies — is a restart, not
 *   writing, so the copies after the first go; three or more copies collapse the same
 *   way. Short repeats ("すごい、すごい") can be emphasis and stay, and a half-finished
 *   restart ("同じ言、同じ言葉") is beyond a rule and stays too. Like the punctuation
 *   squash, this pass runs on every Japanese dictation, after the filler cut and before
 *   that squash, so it sees the text the cut settled on. See [collapseRepeatedPhrases].
 *
 * Runs in [DictateController.finalizeAndCommit] *before* [JapaneseTextPostProcessor]: the
 * on-device model's chunk-seam spaces are what mark a filler as standing on its own, and the
 * Japanese cleanup would glue "今日は えーと 次" into "今日はえーと次" and hide it. The
 * cleanup then tidies whatever the cut leaves. Like the cleanup, this applies when the
 * dictation language is Japanese; under auto-detect the text itself decides.
 */
object JapaneseFillerPostProcessor {

    /**
     * All the fillers, longest first so うーんと wins over うーん, なんかね over なんか,
     * 何だろうな over 何だろう, まぁ over ま and えーと over えー.
     */
    private val FILLERS = listOf(
        "何だろうな", "何だろうね", "なんだろうな", "なんだろうね",
        "何だろう", "なんだろう", "あれだな", "とりあえず", "ていうか", "なんかね", "うーんと",
        "えーと", "うーん", "なんか", "てか", "えー", "うん", "まぁ", "ま",
    )

    /** The fillers that can carry meaning and are cut only in one strict shape. */
    private val STRICT_FILLERS = setOf(
        "うん", "ま", "ていうか", "まぁ", "なんか", "とりあえず", "てか", "あれだな",
        "何だろう", "何だろうな", "何だろうね", "なんだろう", "なんだろうな", "なんだろうね",
    )

    /**
     * The words cut when they stand as a whole sentence of their own at a sentence head
     * (fix 1's うん, the rest added by fix 3), longest first like [FILLERS].
     */
    private val STANDALONE_WORDS = listOf(
        "何だろうな", "何だろうね", "なんだろうな", "なんだろうね",
        "何だろう", "なんだろう", "あれだな", "なんか", "まぁ", "いや", "ええ", "うん",
    )

    /** What may follow a sentence-head いや for the いや to count as a hesitation (fix 3). */
    private val IYA_FOLLOWERS = FILLERS + "まあ"

    /** The godan verb endings: what a complete statement can end in in front of みたいな. */
    private const val GODAN_ENDINGS = "うくぐすつぬぶむ"

    /** Punctuation that marks a boundary on either side of a filler. */
    private const val PUNCTUATION = "、。！？・：；「」『』（）【】…‥〜,.!?;:\"'()"

    private val DOUBLE_COMMA = Regex("、{2,}")
    private val DOUBLE_STOP = Regex("。{2,}")
    private val COMMA_BEFORE_STOP = Regex("、(?=[。！？])")
    private val MULTI_SPACE = Regex(" {2,}")
    private val PUNCTUATION_RUN = Regex("[、。]+")

    /** The longest run of separators two copies of a repeated phrase may have between them. */
    private const val MAX_SEPARATOR_RUN = 4

    /** [text] with its standing-alone fillers cut, or [text] itself when nothing was cut. */
    fun process(text: String, languageCode: String): String {
        if (text.isEmpty()) return text
        val japanese = when (languageCode) {
            "ja" -> true
            DictateLanguages.DETECT -> text.any { isJapaneseLetter(it) }
            else -> false
        }
        if (!japanese) return text
        val anyFiller = FILLERS.any { it in text } || "みたいな" in text ||
            STANDALONE_WORDS.any { it in text }
        val base = if (anyFiller) {
            val trailed = cutTrailingMitaina(text)
            val settled = trailed ?: text
            stripFillers(settled) ?: settled
        } else {
            text
        }
        return collapsePunctuationRuns(collapseRepeatedPhrases(base))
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
     * - **Left:** every strict filler except ていうか and てか only at the head of a
     *   sentence (the start of the text, or right behind 。！？ or a line break) — a
     *   mid-sentence うん can be the affirmation itself, and a mid-sentence なんか or
     *   とりあえず is doing real work. ていうか and てか may lean on any boundary like
     *   the plain fillers, but never on a letter.
     * - **Right:** a 、 of its own, with real text behind it. Without the 、 the word is doing
     *   work ("うんと言った", "まあ、…", "ていうかさ、…"); without the text behind it, the
     *   word *is* the dictation — a reply the user actually meant ("うん、" on its own).
     */
    private fun isStrictlyPlaced(text: String, index: Int, filler: String, before: Char?): Boolean {
        val leftOk = when (filler) {
            "ていうか", "てか" -> isBoundary(before)
            else ->
                before == null || before == '。' || before == '！' || before == '？' || before == '\n'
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
     * The [STANDALONE_WORDS] word standing at [index] as a whole sentence of its own, or
     * null: at the head of a sentence — the start of the text or right behind 。！？ or a
     * line break, counting [out] back over any spaces — and closed by its own 。. Fix 1
     * added this for うん; fix 3 extended the list. A word glued to the word in front of
     * it ("彼はうん。") is not a sentence head and stays, as does every mention
     * ("うんと言った", "ええと言った").
     */
    private fun standaloneWordAt(text: String, index: Int, out: StringBuilder): String? {
        for (word in STANDALONE_WORDS) {
            if (isStandaloneSentence(text, index, out, word)) return word
        }
        return null
    }

    /** Whether [word] at [index] is a sentence head (counting [out] back over spaces). */
    private fun isSentenceHead(out: StringBuilder): Boolean {
        var j = out.length - 1
        while (j >= 0 && isSpace(out[j])) j--
        val left = if (j >= 0) out[j] else null
        return left == null || left == '。' || left == '！' || left == '？' || left == '\n'
    }

    private fun isStandaloneSentence(text: String, index: Int, out: StringBuilder, word: String): Boolean {
        if (!text.startsWith(word, index)) return false
        if (!isSentenceHead(out)) return false
        var next = index + word.length
        while (next < text.length && isSpace(text[next])) next++
        return next < text.length && text[next] == '。'
    }

    /**
     * How many characters a sentence-head いや spans when another hesitation follows it
     * (fix 3) — the いや itself plus its own 、 and the spaces around them — or 0 when
     * the いや stays. The word behind it must stand in a filler shape of its own (a 、
     * or 。 behind it), so a mention like "いや、うんと言った" keeps its いや, and an
     * いや that denies or corrects ("いや、違う", "いや、それは") is never followed by a
     * hesitation and stays as well.
     */
    private fun iyaCutLength(text: String, index: Int, out: StringBuilder): Int {
        if (!text.startsWith("いや", index)) return 0
        if (!isSentenceHead(out)) return 0
        var next = index + "いや".length
        while (next < text.length && isSpace(text[next])) next++
        if (next < text.length && text[next] == '、') {
            next++
            while (next < text.length && isSpace(text[next])) next++
        }
        for (token in IYA_FOLLOWERS) {
            if (!text.startsWith(token, next)) continue
            var after = next + token.length
            while (after < text.length && isSpace(text[after])) after++
            if (after < text.length && (text[after] == '、' || text[after] == '。')) {
                return next - index
            }
        }
        return 0
    }

    /** [text] with every standing-alone filler cut out, or null when there was none. */
    private fun stripFillers(text: String): String? {
        val out = StringBuilder(text.length)
        var removed = false
        var i = 0
        while (i < text.length) {
            val standalone = standaloneWordAt(text, i, out)
            if (standalone != null) {
                removed = true
                // A space the cut would strand behind a sentence end goes with it:
                // "分かった。 うん。また明日" cuts to "分かった。また明日", not "分かった。 また明日".
                while (out.isNotEmpty() && isSpace(out.last()) &&
                    (out.length == 1 || out[out.length - 2] in "。！？")
                ) {
                    out.deleteCharAt(out.length - 1)
                }
                i += standalone.length
                while (i < text.length && isSpace(text[i])) i++
                i++ // the 。 that closed the sentence; standaloneWordAt promised it
                while (i < text.length && isSpace(text[i])) i++
                // A line break the cut doubles up collapses to the one already written.
                if (i < text.length && text[i] == '\n' && out.lastOrNull() == '\n') i++
                continue
            }
            val iyaSkip = iyaCutLength(text, i, out)
            if (iyaSkip > 0) {
                removed = true
                i += iyaSkip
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

    /** A character two copies of a repeated phrase may be separated by, and nothing else. */
    private fun isSeparator(c: Char): Boolean =
        c == '、' || c == '。' || c == '\n' || c == '\t' || isSpace(c)

    private fun skipSeparators(text: String, from: Int): Int {
        var j = from
        while (j < text.length && isSeparator(text[j])) j++
        return j
    }

    /** The separators between or behind copies, as the single mark they amount to. */
    private fun normalizeSeparator(sep: String): String = when {
        '。' in sep -> "。"
        '、' in sep -> "、"
        '\n' in sep -> "\n"
        sep.isNotEmpty() -> " "
        else -> ""
    }

    /**
     * [text] with every immediately repeated phrase collapsed to its first copy (fix 3).
     * A repeat is an exact copy of a phrase of five or more characters, with nothing but
     * 、, 。 or whitespace between the copies; the separator behind the last copy (or,
     * at the end of the text, the one between the copies) survives as a single mark, and
     * the punctuation squash behind this pass straightens anything left over. Runs on
     * every Japanese dictation, like [collapsePunctuationRuns]: a phrase said twice in a
     * row is a restart, filler or not.
     */
    private fun collapseRepeatedPhrases(text: String): String {
        if (text.length < 10) return text
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val repeat = repeatAt(text, i)
            if (repeat == null) {
                out.append(text[i])
                i++
            } else {
                out.append(text, i, i + repeat.first)
                out.append(repeat.second)
                i = repeat.third
            }
        }
        return out.toString()
    }

    /**
     * The repeat starting at [start], as (phrase length, surviving separator, index just
     * behind the last copy and its separator), or null when no phrase repeats there. The
     * longest phrase wins, so a repeated sentence collapses as a sentence, not as two
     * halves of itself.
     */
    private fun repeatAt(text: String, start: Int): Triple<Int, String, Int>? {
        val first = text[start]
        if (isSeparator(first) || !(isJapaneseLetter(first) || first.isLetterOrDigit())) return null
        val maxUnit = (text.length - start) / 2
        for (unitLength in maxUnit downTo 5) {
            val unitEnd = start + unitLength
            if (isSeparator(text[unitEnd - 1])) continue
            val unit = text.substring(start, unitEnd)
            val copyStart = skipSeparators(text, unitEnd)
            if (copyStart - unitEnd > MAX_SEPARATOR_RUN) continue
            if (!text.startsWith(unit, copyStart)) continue
            val between = text.substring(unitEnd, copyStart)
            var end = copyStart + unitLength
            var trailing = ""
            while (true) {
                val sepEnd = skipSeparators(text, end)
                val sep = text.substring(end, sepEnd)
                // A long separator run is a paragraph break, not part of the repeat:
                // leave it in the text and let the between-copies mark speak for the end.
                if (sep.length > MAX_SEPARATOR_RUN) break
                if (text.startsWith(unit, sepEnd)) {
                    end = sepEnd + unitLength
                } else {
                    trailing = sep
                    end = sepEnd
                    break
                }
            }
            return Triple(unitLength, normalizeSeparator(trailing.ifEmpty { between }), end)
        }
        return null
    }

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
