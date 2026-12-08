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
 *   (the owner's call), and neither is そのー or any other hesitation.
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
 *   indefinite pronoun) stay. とりあえず starts out cut only at a sentence head with
 *   its 、 — a rule cannot tell a meaningless opener from a real "first, …", so the
 *   owner accepted that the meaningful shape goes too (fix 4 widens it; see below). てか is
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
 * Fix 4 answers what the first real-device test runs (against Soniox) showed:
 *
 * - **Chains are judged as a block.** Soniox often delivers a whole sentence of
 *   nothing but hesitations strung together with 、 ("ええ、いや、まあ、っていうか。"),
 *   where no single word meets its own strict shape and the row survives whole. At a
 *   sentence head, a run of filler tokens separated only by 、 and spaces is now
 *   judged as one block (see [chainCutLength]): the block goes when real text stands
 *   behind it — behind its closing 、, or in the sentence behind its closing 。. A
 *   block with nothing real behind it is the dictation itself and stays, and a block
 *   stops in front of the first real word ("えーと、今日は、うん、…" loses only its
 *   えーと). ええ and いや can be members of a block but never its last word: an
 *   いや in front of real text denies ("いや、違う") and an ええ in front of it
 *   answers ("ええ、そうです"). A chain of one is judged the same way, which is why
 *   a lone "ま。" in front of a real sentence goes here while the standalone list
 *   does not know ま.
 * - **まあ joins まぁ.** Soniox writes the hesitation as まあ, never まぁ, so the
 *   fix 3 entry could never fire on the owner's provider. まあ takes まぁ's shapes
 *   unchanged — a sentence of its own, or a sentence head with 、 and real text
 *   behind it — which means "まあ、いいか" now goes with the rest of the comma
 *   shapes; the comma-less "まあいいか" and "まあまあ" still stay.
 * - **っていうか joins ていうか**, the small-っ spelling Soniox produces, under
 *   the same conditions.
 * - **A trailing ま。 goes.** A ま that stands alone at the very end of the text,
 *   leaning on a 、 or 。 in front of it ("大事ですよね、ま。"), is cut; its 。
 *   stays, and the tidying and the punctuation squash straighten the join. A ま。
 *   anywhere else is untouched by this rule.
 * - **とりあえず widens.** Besides the sentence head, the 、-wrapped mid-sentence
 *   insertion ("今日は、とりあえず、進めよう。") is now cut too — the owner's call
 *   that the word is never wanted in his dictations. A rule still cannot tell the
 *   meaningful "first, …" use apart, so that shape goes with it; that limit stands.
 * - **あれやな joins あれだな**, its Kansai-flavoured twin, under the same
 *   conditions: a sentence of its own, or a sentence head with 、; an あれ that
 *   points at something ("それはあれやな") stays.
 *
 * Fix 5 adds one word on the owner's call:
 *
 * - **あの joins the strict tier.** It is cut only in the shapes that cannot be
 *   the demonstrative: a sentence head with its own 、 and real text behind it
 *   ("あの、今日は…"), or a sentence of its own ("あの。"). An あの that points
 *   at something runs straight into its noun — "あの人", "あの時", "あの頃" —
 *   and never carries the 、 these shapes require, so it always stays; so does
 *   a mid-sentence あの ("今日は、あの、…"), like the rest of the strict tier.
 *   In a chain あの is an ordinary member and may also be the chain's last
 *   word: unlike ええ and いや it does not turn into an answer or a denial in
 *   front of real text, so "えーと、あの、今日は" loses both words.
 *
 * Fix 6 cuts the fragments the earlier fixes deliberately left, on the owner's
 * call to cut everything that looks unneeded now and think later:
 *
 * - **A dictation of nothing but fillers goes.** When the whole text parses as
 *   chain tokens and their marks (and at least one token is closed by a 、),
 *   there is no statement in it at all, so it all goes: "まぁ、まあ、" and
 *   "ええ、いや、まあ、っていうか。" both come out empty. A lone "ま。" is
 *   not this shape — no 、-closed token — and keeps fix 4's behaviour.
 * - **A filler-only tail goes.** A chain at a sentence head that runs to the
 *   end of the text with nothing but marks behind it ("〜しました。まあ、")
 *   is cut when real text already stands in front of it. What fix 4 kept as
 *   "the dictation itself" was a chain with nothing on *either* side; a chain
 *   behind a finished statement is a trailing fragment, not a reply.
 * - **A fragment sentence at a head goes whole.** The soft-token hand-back in
 *   [chainCutLength] now applies only to 、-closed chains, where the word
 *   behind the chain belongs to the same sentence. A chain closed by its own
 *   。 is a finished fragment sentence, so "ええ、いや。次です。" loses both
 *   words — the 。 already ended whatever the いや might have denied.
 * - **あれだね and あれか join あれだな**, under its conditions unchanged: a
 *   sentence of their own, or a sentence head with 、 and real text behind
 *   it. An あれ that points at something ("それはあれだね", "あれかと
 *   思った", "あれから") never takes those shapes and stays.
 * - **そっか joins the standalone list**, and also goes as a trailing closer
 *   at the very end of the text, leaning on a 、 or 。 in front of it with
 *   real text in front of that ("今日は暑いね、そっか。") — the trailing ま
 *   rule's shape. A そっか that reports or quotes ("そっかと言った") is
 *   followed by と, never by the 。 these shapes need, and stays; so does a
 *   sentence-head "そっか、" — the owner named only the sentence of its own
 *   and the closer.
 *
 * Customization #15 lets the owner register words of his own (the `dictate__custom_fillers`
 * preference, edited next to the custom-words list). A registered word is treated exactly
 * like a strict built-in: it is cut at a sentence head with its own 、 and real text
 * behind it, and as a sentence of its own ("なんだっけ。"); inside a sentence — glued to
 * a noun, quoted, reported — it is part of the writing and stays. Registered words are
 * also ordinary chain members and may close a chain: they never answer or deny, so the
 * soft-token hand-back does not apply to them. A word the built-in lists already know
 * keeps its built-in behaviour — registering it changes nothing — and an entry holding
 * whitespace or punctuation is ignored, because no shape in this file could ever match
 * it. With no words registered the cut is exactly the built-in one.
 *
 * Fix 1 of #15 widens the registered words only (the built-ins are untouched): whether
 * a hesitation carries its own 、 is the speech model's call, so a registered word at
 * a sentence head now goes even without the 、, as long as real text stands behind it.
 * One guard keeps the grammar safe: when what follows the word (behind its 、 when it
 * has one) opens with a grammatical continuation of it — という, a particle, a copula
 * or verb ending, see [CONTINUATIONS] — the word is part of the sentence and stays,
 * in the 、 shape and the comma-less shape alike; the same guard holds a chain that
 * closes on a registered word. The demonstratives その, この, あの and どの never
 * take the comma-less shape at all: they glue straight onto their noun, so cutting
 * them there would break the sentence ("その本は高い" keeps its その); their 、
 * shape and their sentence-of-their-own shape are unchanged. A registered word that
 * is not a demonstrative takes the comma-less cut even in front of a noun — "その"
 * style protection is deliberately limited to the four demonstratives, and any other
 * word the owner registers is cut as registered.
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
     * 何だろうな over 何だろう, まぁ and まあ over ま and えーと over えー.
     */
    private val FILLERS = listOf(
        "何だろうな", "何だろうね", "なんだろうな", "なんだろうね",
        "何だろう", "なんだろう", "あれだな", "あれだね", "あれやな", "あれか", "とりあえず", "っていうか", "ていうか",
        "なんかね", "うーんと",
        "えーと", "うーん", "なんか", "てか", "あの", "えー", "うん", "まぁ", "まあ", "ま",
    )

    /** The fillers that can carry meaning and are cut only in one strict shape. */
    private val STRICT_FILLERS = setOf(
        "うん", "ま", "ていうか", "っていうか", "まぁ", "まあ", "なんか", "とりあえず", "てか", "あの",
        "あれだな", "あれだね", "あれやな", "あれか",
        "何だろう", "何だろうな", "何だろうね", "なんだろう", "なんだろうな", "なんだろうね",
    )

    /**
     * The words cut when they stand as a whole sentence of their own at a sentence head
     * (fix 1's うん, the rest added by fixes 3 and 4), longest first like [FILLERS].
     */
    private val STANDALONE_WORDS = listOf(
        "何だろうな", "何だろうね", "なんだろうな", "なんだろうね",
        "何だろう", "なんだろう", "あれだな", "あれだね", "あれやな", "あれか", "なんか", "そっか", "まぁ", "まあ", "いや", "ええ", "うん", "あの",
    )

    /** What may follow a sentence-head いや for the いや to count as a hesitation (fix 3). */
    private val IYA_FOLLOWERS = FILLERS + "まあ"

    /**
     * Every token that can be a member of a filler chain (fix 4): [FILLERS] plus the
     * two words that otherwise only ever stand as a sentence of their own.
     */
    private val CHAIN_TOKENS = FILLERS + listOf("いや", "ええ")

    /**
     * The chain members that can never be a chain's last word (fix 4): with real text
     * right behind them they stop being hesitations — いや denies, ええ answers.
     */
    private val CHAIN_SOFT_TOKENS = setOf("ええ", "いや")

    /**
     * What can grammatically continue a word (fix 1 of #15): quotatives, particles,
     * copulas and verb endings, longest first so という wins over と and だった over
     * だ. A registered word with one of these right behind it (behind its 、 when it
     * has one) is part of the sentence, not a hesitation, and stays.
     */
    private val CONTINUATIONS = listOf(
        "という", "だった", "けれど",
        "から", "まで", "より", "です", "ます", "する", "した", "して", "たら", "ても", "でも", "けど", "ので", "のに", "って",
        "が", "は", "を", "に", "へ", "と", "の", "だ", "し", "な", "ね", "よ", "か", "も", "や", "で", "ば",
    )

    /**
     * The demonstratives (fix 1 of #15): they glue straight onto their noun, so the
     * comma-less sentence-head cut never applies to them. あの is a built-in strict
     * filler and can never be a registered word; it is listed so the rule reads whole.
     */
    private val DEMONSTRATIVES = setOf("その", "この", "あの", "どの")

    /** The word lists one [process] call works with; see [vocabularyFor]. */
    private class Vocabulary(
        /** The registered words that take part, longest first. Empty for the built-in cut. */
        val extras: List<String>,
        val fillers: List<String>,
        val strictFillers: Set<String>,
        val standaloneWords: List<String>,
        val chainTokens: List<String>,
        val iyaFollowers: List<String>,
    )

    /** The built-in lists on their own, exactly as declared above: the no-registration cut. */
    private val BUILTIN_VOCABULARY = Vocabulary(
        extras = emptyList(),
        fillers = FILLERS,
        strictFillers = STRICT_FILLERS,
        standaloneWords = STANDALONE_WORDS,
        chainTokens = CHAIN_TOKENS,
        iyaFollowers = IYA_FOLLOWERS,
    )

    /**
     * The lists for one call: the built-ins, plus the owner's registered words
     * (customization #15) merged into every list a strict built-in sits on, longest first
     * like the lists they join — so a registered それでね wins over a registered それで.
     * With nothing usable registered this is [BUILTIN_VOCABULARY] itself, so an empty
     * registration is the built-in cut in every byte.
     *
     * A registered word is usable when a shape in this file could ever match it. An entry
     * the built-in lists already know is dropped: it keeps its built-in behaviour, so
     * registering えーと does not demote it to the strict shapes. An entry holding
     * whitespace or punctuation is dropped too: the shapes here lean on marks and spaces
     * as boundaries, so such an entry could never stand in one, and letting it into the
     * lists would only risk it matching across a boundary.
     */
    private fun vocabularyFor(customFillers: List<String>): Vocabulary {
        val extras = customFillers.map { it.trim() }
            .filter { it.isNotEmpty() }
            .filter { word -> word.none { isSpace(it) || it in PUNCTUATION } }
            .filter { it !in FILLERS && it !in STANDALONE_WORDS && it !in CHAIN_TOKENS }
            .distinct()
            .sortedByDescending { it.length }
        if (extras.isEmpty()) return BUILTIN_VOCABULARY
        return Vocabulary(
            extras = extras,
            fillers = (FILLERS + extras).sortedByDescending { it.length },
            strictFillers = STRICT_FILLERS + extras,
            standaloneWords = (STANDALONE_WORDS + extras).sortedByDescending { it.length },
            chainTokens = (CHAIN_TOKENS + extras).sortedByDescending { it.length },
            iyaFollowers = (IYA_FOLLOWERS + extras).sortedByDescending { it.length },
        )
    }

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
    fun process(text: String, languageCode: String): String =
        process(text, languageCode, emptyList())

    /**
     * [text] with its fillers cut, the owner's registered [customFillers] (customization
     * #15) counting as strict fillers of their own. An empty list is the built-in cut,
     * unchanged in every byte.
     */
    fun process(text: String, languageCode: String, customFillers: List<String>): String {
        if (text.isEmpty()) return text
        val japanese = when (languageCode) {
            "ja" -> true
            DictateLanguages.DETECT -> text.any { isJapaneseLetter(it) }
            else -> false
        }
        if (!japanese) return text
        val vocab = vocabularyFor(customFillers)
        val anyFiller = vocab.fillers.any { it in text } || "みたいな" in text ||
            vocab.standaloneWords.any { it in text }
        val base = if (anyFiller) {
            val trailed = cutTrailingMitaina(text)
            val settled = trailed ?: text
            stripFillers(settled, vocab) ?: settled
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
     * The filler starting at [index], or null when none stands there on its own. The
     * output built so far ([out]) supplies the effective left neighbour — what counts
     * when an earlier cut took the original neighbour (a 、) with it — and the
     * sentence-head judgement the registered words' placement needs.
     */
    private fun fillerAt(text: String, index: Int, out: StringBuilder, vocab: Vocabulary): String? {
        val before = out.lastOrNull()
        for (filler in vocab.fillers) {
            if (!text.startsWith(filler, index)) continue
            if (filler in vocab.strictFillers) {
                // A registered word answers to isExtraPlaced (fix 1 of #15); the
                // built-in strict fillers keep isStrictlyPlaced, unchanged.
                val placed = if (filler in vocab.extras) {
                    isExtraPlaced(text, index, filler, out, vocab)
                } else {
                    isStrictlyPlaced(text, index, filler, before)
                }
                if (placed) return filler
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
     * - **Left:** every strict filler except ていうか, っていうか and てか only at the
     *   head of a sentence (the start of the text, or right behind 。！？ or a line
     *   break) — a mid-sentence うん can be the affirmation itself, and a mid-sentence
     *   なんか is doing real work. ていうか, っていうか and てか may lean on any
     *   boundary like the plain fillers, but never on a letter. とりあえず alone may
     *   also lean on a 、 (fix 4): wrapped in commas mid-sentence it is an insertion,
     *   and the owner does not want the word at all.
     * - **Right:** a 、 of its own, with real text behind it. Without the 、 the word is doing
     *   work ("うんと言った", "まあ、…", "ていうかさ、…"); without the text behind it, the
     *   word *is* the dictation — a reply the user actually meant ("うん、" on its own).
     */
    private fun isStrictlyPlaced(text: String, index: Int, filler: String, before: Char?): Boolean {
        val leftOk = when (filler) {
            "ていうか", "てか", "っていうか" -> isBoundary(before)
            "とりあえず" ->
                before == null || before == '。' || before == '！' || before == '？' ||
                    before == '\n' || before == '、'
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

    /** Whether a grammatical continuation of a word (see [CONTINUATIONS]) opens at [index]. */
    private fun startsWithContinuation(text: String, index: Int): Boolean =
        CONTINUATIONS.any { text.startsWith(it, index) }

    /**
     * Whether a registered word (fix 1 of #15) stands at [index] in a shape that is
     * cut: at a sentence head, with real text behind it — behind its own 、 when it
     * has one, or straight behind the word when it has none, because whether a
     * hesitation carries a 、 is the speech model's call, not the speaker's. Two
     * keeps: what follows may not open with a grammatical continuation of the word
     * ([CONTINUATIONS]) — "いやさあという言葉がある" names the word, it does not
     * hesitate with it — and the comma-less shape never applies to the
     * demonstratives ([DEMONSTRATIVES]), which glue onto their noun.
     */
    private fun isExtraPlaced(text: String, index: Int, word: String, out: StringBuilder, vocab: Vocabulary): Boolean {
        if (!isSentenceHead(out)) return false
        var next = index + word.length
        while (next < text.length && isSpace(text[next])) next++
        if (next < text.length && text[next] == '、') {
            next++
            while (next < text.length && isSpace(text[next])) next++
        } else if (word in DEMONSTRATIVES) {
            return false
        }
        if (next >= text.length) return false
        if (startsWithContinuation(text, next)) return false
        return isRealTextStart(text, next, vocab)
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
    private fun standaloneWordAt(
        text: String,
        index: Int,
        out: StringBuilder,
        vocab: Vocabulary,
    ): String? {
        for (word in vocab.standaloneWords) {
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
    private fun iyaCutLength(text: String, index: Int, out: StringBuilder, vocab: Vocabulary): Int {
        if (!text.startsWith("いや", index)) return 0
        if (!isSentenceHead(out)) return 0
        var next = index + "いや".length
        while (next < text.length && isSpace(text[next])) next++
        if (next < text.length && text[next] == '、') {
            next++
            while (next < text.length && isSpace(text[next])) next++
        }
        for (token in vocab.iyaFollowers) {
            if (!text.startsWith(token, next)) continue
            var after = next + token.length
            while (after < text.length && isSpace(text[after])) after++
            if (after < text.length && (text[after] == '、' || text[after] == '。')) {
                return next - index
            }
        }
        return 0
    }

    /**
     * The chain member starting at [index], or null: one of [CHAIN_TOKENS] closed by
     * its own 、 or 。 (spaces may sit in front of the mark). The mark requirement is
     * what keeps the members honest — a token running straight into a letter is doing
     * work ("うんと言った", "まあいいか", "なんか食べたい") and is no member, and the
     * plain members' grow-into-something-else followers (えー in front of っ, なんかね
     * in front of え) fail the same way, so no separate guard is needed here.
     */
    private fun chainTokenAt(text: String, index: Int, vocab: Vocabulary): String? {
        for (token in vocab.chainTokens) {
            if (!text.startsWith(token, index)) continue
            var q = index + token.length
            while (q < text.length && isSpace(text[q])) q++
            if (q < text.length && (text[q] == '、' || text[q] == '。')) return token
        }
        return null
    }

    /** Whether real text — not another filler token — starts at [index]. */
    private fun isRealTextStart(text: String, index: Int, vocab: Vocabulary): Boolean {
        if (index >= text.length) return false
        val c = text[index]
        if (!isJapaneseLetter(c) && !c.isLetterOrDigit() && c != '「' && c != '『') return false
        return chainTokenAt(text, index, vocab) == null
    }

    /** Whether nothing but spaces and sentence marks stands in [text] from [from] on. */
    private fun isOnlyMarks(text: String, from: Int): Boolean {
        var p = from
        while (p < text.length) {
            val c = text[p]
            if (!isSpace(c) && c != '\n' && c != '\t' && c != '、' && c != '。' && c != '！' && c != '？') {
                return false
            }
            p++
        }
        return true
    }

    /**
     * Whether [text] is chain tokens and their marks from one end to the other, with
     * at least one token closed by a 、 (fix 6): a dictation with no statement in it
     * at all. The 、 requirement is what keeps a lone "ま。" out — no 、-closed
     * token — so fix 4's keep for that shape stands; a lone standalone word
     * ("うん。") needs no help from here either, the standalone cut takes it.
     */
    private fun isAllFiller(text: String, vocab: Vocabulary): Boolean {
        var p = 0
        var sawCommaClosed = false
        while (true) {
            while (p < text.length && (isSpace(text[p]) || text[p] == '\n' || text[p] == '\t')) p++
            if (p >= text.length) return sawCommaClosed
            val token = chainTokenAt(text, p, vocab) ?: return false
            p += token.length
            while (p < text.length && isSpace(text[p])) p++
            if (p >= text.length || (text[p] != '、' && text[p] != '。')) return false
            if (text[p] == '、') sawCommaClosed = true
            p++
        }
    }

    /**
     * How many characters a chain of fillers at [index] spans — the tokens, the 、
     * between them and the chain's own closing 、 or 。 — or 0 when the chain stays
     * (fix 4). Only a sentence head can open a chain (counting [out] back over
     * spaces, like the standalone cut). The members are parsed greedily; a member in
     * [CHAIN_SOFT_TOKENS] can sit inside a chain but never close a 、-closed one,
     * because the real text behind that 、 belongs to the same sentence and the
     * member could be answering or denying it — trailing soft members of a
     * 、-closed chain are handed back to the ordinary rules. A chain closed by
     * its own 。 keeps its soft members (fix 6): the fragment sentence is already
     * finished, so its last word answers and denies nothing. The chain is cut when
     * real text stands behind it: behind the closing 、, or — when the chain
     * closes with its own 。 — in the sentence that follows. Fix 6 adds the
     * mirror image: a chain that runs out the end of the text with nothing but
     * marks behind it is cut when real text already stands in [out] in front of
     * it — a trailing fragment behind a finished statement. A chain with nothing
     * real on either side stays here; [isAllFiller] judges that case for the
     * text as a whole.
     */
    private fun chainCutLength(text: String, index: Int, out: StringBuilder, vocab: Vocabulary): Int {
        if (!isSentenceHead(out)) return 0
        val parsed = mutableListOf<Triple<String, Char, Int>>()
        var p = index
        while (true) {
            val token = chainTokenAt(text, p, vocab) ?: break
            var q = p + token.length
            while (q < text.length && isSpace(text[q])) q++
            val mark = text[q] // chainTokenAt promised a 、 or 。 here
            parsed += Triple(token, mark, q + 1)
            if (mark == '。') break
            p = q + 1
            while (p < text.length && isSpace(text[p])) p++
        }
        if (parsed.isEmpty()) return 0
        val fullEnd = parsed.last().third
        val elements = parsed.toMutableList()
        while (elements.isNotEmpty() && elements.last().second == '、' &&
            elements.last().first in CHAIN_SOFT_TOKENS
        ) {
            elements.removeAt(elements.lastIndex)
        }
        if (elements.isNotEmpty()) {
            val (lastToken, lastMark, sepEnd) = elements.last()
            var r = sepEnd
            if (lastMark == '。') {
                while (r < text.length && (isSpace(text[r]) || text[r] == '\n')) r++
            } else {
                while (r < text.length && isSpace(text[r])) r++
            }
            if (isRealTextStart(text, r, vocab)) {
                // Fix 1 of #15: a chain closing on a registered word keeps that
                // word — and with it the chain — when the text behind its 、 is a
                // grammatical continuation of it, exactly as in isExtraPlaced.
                val guarded = lastMark == '、' && lastToken in vocab.extras &&
                    startsWithContinuation(text, r)
                if (!guarded) return sepEnd - index
            }
        }
        // Fix 6: the chain trails out the end of the text behind real text.
        val hasRealBefore = out.any { isJapaneseLetter(it) || it.isLetterOrDigit() }
        return if (hasRealBefore && isOnlyMarks(text, fullEnd)) fullEnd - index else 0
    }

    /**
     * Whether the ま at [index] is the trailing filler of fix 4: a ま of its own at
     * the very end of the text, closed by a 。 (spaces may sit in front of it) with
     * nothing behind that 。 but spaces and line breaks, and leaning on a 、 or 。
     * in the output in front of it, with real text in front of that. A ま that is
     * the whole text, or leans on a letter ("彼はま。"), is not this shape and
     * stays; so does a ま。 anywhere before the end of the text.
     */
    private fun isTrailingMa(text: String, index: Int, out: StringBuilder): Boolean {
        if (text[index] != 'ま') return false
        var next = index + 1
        while (next < text.length && isSpace(text[next])) next++
        if (next >= text.length || text[next] != '。') return false
        var rest = next + 1
        while (rest < text.length && (isSpace(text[rest]) || text[rest] == '\n')) rest++
        if (rest < text.length) return false
        var j = out.length - 1
        while (j >= 0 && isSpace(out[j])) j--
        if (j < 0) return false
        if (out[j] != '、' && out[j] != '。') return false
        return (0..j).any { isJapaneseLetter(out[it]) }
    }

    /**
     * Whether the そっか at [index] is the trailing closer of fix 6: the trailing
     * ま rule's shape with a longer word — そっか at the very end of the text,
     * closed by a 。 (spaces may sit in front of it) with nothing behind that 。
     * but spaces and line breaks, and leaning on a 、 or 。 in the output in
     * front of it, with real text in front of that. A そっか followed by と
     * ("そっかと言った") never reaches the 。 and stays, as does one glued to a
     * letter in front of it ("彼はそっか。").
     */
    private fun isTrailingSokka(text: String, index: Int, out: StringBuilder): Boolean {
        if (!text.startsWith("そっか", index)) return false
        var next = index + "そっか".length
        while (next < text.length && isSpace(text[next])) next++
        if (next >= text.length || text[next] != '。') return false
        var rest = next + 1
        while (rest < text.length && (isSpace(text[rest]) || text[rest] == '\n')) rest++
        if (rest < text.length) return false
        var j = out.length - 1
        while (j >= 0 && isSpace(out[j])) j--
        if (j < 0) return false
        if (out[j] != '、' && out[j] != '。') return false
        return (0..j).any { isJapaneseLetter(out[it]) }
    }

    /** [text] with every standing-alone filler cut out, or null when there was none. */
    private fun stripFillers(text: String, vocab: Vocabulary): String? {
        // Fix 6: a dictation of nothing but fillers has nothing to keep.
        if (isAllFiller(text, vocab)) return ""
        val out = StringBuilder(text.length)
        var removed = false
        var i = 0
        while (i < text.length) {
            val chain = chainCutLength(text, i, out, vocab)
            if (chain > 0) {
                removed = true
                // The same space cleanup as the standalone cut below: a space the cut
                // would strand behind a sentence end goes with it.
                while (out.isNotEmpty() && isSpace(out.last()) &&
                    (out.length == 1 || out[out.length - 2] in "。！？")
                ) {
                    out.deleteCharAt(out.length - 1)
                }
                i += chain
                while (i < text.length && isSpace(text[i])) i++
                // A line break the cut doubles up collapses to the one already written.
                if (i < text.length && text[i] == '\n' && out.lastOrNull() == '\n') i++
                continue
            }
            val standalone = standaloneWordAt(text, i, out, vocab)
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
            val iyaSkip = iyaCutLength(text, i, out, vocab)
            if (iyaSkip > 0) {
                removed = true
                i += iyaSkip
                continue
            }
            if (isTrailingMa(text, i, out)) {
                removed = true
                // Only the ま goes; its 。 is written out as usual, and the tidying
                // and the punctuation squash straighten the join it leaves behind.
                i++
                while (i < text.length && isSpace(text[i])) i++
                continue
            }
            if (isTrailingSokka(text, i, out)) {
                removed = true
                // Only the そっか goes, exactly like the trailing ま above; its 。
                // is written out as usual.
                i += "そっか".length
                while (i < text.length && isSpace(text[i])) i++
                continue
            }
            val filler = fillerAt(text, i, out, vocab)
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
