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

import dev.patrickgold.florisboard.dictate.DictateAutoLearn.Learnings
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class DictateAutoLearnTest : FunSpec({

    fun learn(original: String, edited: String) = DictateAutoLearn.learn(original, edited)

    test("a replaced word teaches the corrected word") {
        learn("今日はカイテンに行きます", "今日は改善に行きます") shouldBe
            Learnings(listOf("カイテン" to "改善"), emptyList())
    }

    test("a deleted filler at the head goes to the cut list, comma and all") {
        learn("えーと、今日は暑いです", "今日は暑いです") shouldBe
            Learnings(emptyList(), listOf("えーと"))
    }

    test("a deleted word in the middle is learned") {
        learn("今日はえーと暑いです", "今日は暑いです") shouldBe
            Learnings(emptyList(), listOf("えーと"))
        learn("それはなるほど難しい問題だ", "それは難しい問題だ") shouldBe
            Learnings(emptyList(), listOf("なるほど"))
    }

    test("a punctuation-only change teaches nothing") {
        learn("今日は暑い、明日も暑い", "今日は暑い。明日も暑い") shouldBe Learnings.NONE
    }

    test("an untouched dictation teaches nothing") {
        learn("今日は暑いです", "今日は暑いです") shouldBe Learnings.NONE
    }

    test("a long deletion spends the whole comparison, however it fragments") {
        // The LCS finds 暑 and い inside the deleted run and splits it into small hunks;
        // the totals are what give the rewrite away.
        learn("今日はとても暑くて外に出たくない気分です", "今日は暑いです") shouldBe Learnings.NONE
    }

    test("a wholesale rewrite teaches nothing") {
        learn("今日は暑いです", "明日は雪が降るでしょう") shouldBe Learnings.NONE
    }

    test("text typed on behind the dictation teaches nothing") {
        learn("今日は暑いです", "今日は暑いです。明日も暑いです") shouldBe Learnings.NONE
    }

    test("a deletion merged into one hunk with a replacement teaches only the corrected word") {
        // えーと and カイテン leave in a single hunk against 改善; which of them the new
        // word replaces cannot be told, so neither is called deleted.
        learn("えーと、カイテンは大事です", "改善は大事です") shouldBe
            Learnings(listOf("えーと、カイテン" to "改善"), emptyList())
    }

    test("a deletion in front of an untouched word is learned on its own") {
        learn("なるほど、カイテンは大事です", "カイテン改は大事です") shouldBe
            Learnings(emptyList(), listOf("なるほど"))
    }

    test("an over-long dictation is never compared") {
        learn("あ".repeat(601), "あ".repeat(600) + "い") shouldBe Learnings.NONE
    }

    test("a deleted run over the word limit spends the comparison") {
        learn("あいうえおかきくけこさし今日は", "今日は") shouldBe Learnings.NONE
    }

    test("the region is what stands behind the anchor prefix") {
        val pending = DictateAutoLearn.Pending("com.example", "前の文章です。", "今日はカイテンです")
        DictateAutoLearn.extractRegion("前の文章です。今日はカイテンです", pending) shouldBe
            "今日はカイテンです"
    }

    test("a missing anchor means no region") {
        val pending = DictateAutoLearn.Pending("com.example", "前の文章です。", "今日はカイテンです")
        DictateAutoLearn.extractRegion("別の欄の文章です", pending) shouldBe null
    }

    test("an anchorless record takes the field as it stands, up to the slack") {
        val pending = DictateAutoLearn.Pending("com.example", "", "今日は暑いです")
        DictateAutoLearn.extractRegion("今日は暑いです", pending) shouldBe "今日は暑いです"
        DictateAutoLearn.extractRegion("あ".repeat(500), pending) shouldBe null
    }

    test("a word is appended in the list's own style") {
        DictateAutoLearn.appendWord("", "改善") shouldBe "改善"
        DictateAutoLearn.appendWord("回転\n天気", "改善") shouldBe "回転\n天気\n改善"
        DictateAutoLearn.appendWord("回転, 天気", "改善") shouldBe "回転, 天気, 改善"
    }

    test("a word already in the list is not appended again") {
        DictateAutoLearn.appendWord("改善\n天気", "改善") shouldBe null
    }

    test("the pending record survives its encoding") {
        val pending = DictateAutoLearn.Pending("com.example.app", "前の文。", "今日は暑いです")
        DictateAutoLearn.decode(DictateAutoLearn.encode(pending)) shouldBe pending
        DictateAutoLearn.decode("no separators here") shouldBe null
        DictateAutoLearn.decode("") shouldBe null
    }

    test("a word is removed from a list in the list's own style (#20)") {
        DictateAutoLearn.removeWord("回転\n改善\n天気", "改善") shouldBe "回転\n天気"
        DictateAutoLearn.removeWord("回転, 改善, 天気", "改善") shouldBe "回転, 天気"
        DictateAutoLearn.removeWord("改善", "改善") shouldBe ""
        DictateAutoLearn.removeWord("回転\n天気", "改善") shouldBe null
    }

    test("the learning record round-trips and refreshes a re-learned word (#20)") {
        var raw = DictateAutoLearn.appendRecord("", DictateAutoLearn.LearnedKind.WORD, "改善", 100L)
        raw = DictateAutoLearn.appendRecord(raw, DictateAutoLearn.LearnedKind.CUT, "えーと", 200L)
        DictateAutoLearn.parseRecord(raw) shouldBe listOf(
            DictateAutoLearn.LearnedEntry(100L, DictateAutoLearn.LearnedKind.WORD, "改善"),
            DictateAutoLearn.LearnedEntry(200L, DictateAutoLearn.LearnedKind.CUT, "えーと"),
        )
        // Learning the same word again moves its entry to the newest lesson, not a copy.
        raw = DictateAutoLearn.appendRecord(raw, DictateAutoLearn.LearnedKind.WORD, "改善", 300L)
        DictateAutoLearn.parseRecord(raw) shouldBe listOf(
            DictateAutoLearn.LearnedEntry(200L, DictateAutoLearn.LearnedKind.CUT, "えーと"),
            DictateAutoLearn.LearnedEntry(300L, DictateAutoLearn.LearnedKind.WORD, "改善"),
        )
    }

    test("a record entry can be deleted on its own (#20)") {
        var raw = DictateAutoLearn.appendRecord("", DictateAutoLearn.LearnedKind.WORD, "改善", 100L)
        raw = DictateAutoLearn.appendRecord(raw, DictateAutoLearn.LearnedKind.CUT, "えーと", 200L)
        val entry = DictateAutoLearn.LearnedEntry(100L, DictateAutoLearn.LearnedKind.WORD, "改善")
        DictateAutoLearn.parseRecord(DictateAutoLearn.removeRecordEntry(raw, entry)) shouldBe
            listOf(DictateAutoLearn.LearnedEntry(200L, DictateAutoLearn.LearnedKind.CUT, "えーと"))
    }

    test("a malformed record line is skipped, never fatal (#20)") {
        DictateAutoLearn.parseRecord("garbage\n100\tW\t改善\n12x\tC\tえーと") shouldBe
            listOf(DictateAutoLearn.LearnedEntry(100L, DictateAutoLearn.LearnedKind.WORD, "改善"))
        DictateAutoLearn.parseRecord("") shouldBe emptyList()
        DictateAutoLearn.parseRecord(null) shouldBe emptyList()
    }
})
