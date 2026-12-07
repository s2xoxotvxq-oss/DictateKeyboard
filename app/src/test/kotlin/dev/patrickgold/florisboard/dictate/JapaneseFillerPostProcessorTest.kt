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

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class JapaneseFillerPostProcessorTest : FunSpec({

    fun cut(text: String) = JapaneseFillerPostProcessor.process(text, "ja")

    test("a filler at the start goes, with its comma") {
        cut("えーと、今日は寒いです。") shouldBe "今日は寒いです。"
        cut("うーん、どうしようか。") shouldBe "どうしようか。"
        cut("なんかね、最近忙しくて。") shouldBe "最近忙しくて。"
        cut("えー、すごい。") shouldBe "すごい。"
    }

    test("a filler in the middle goes and leaves one comma") {
        cut("今日は、えーと、明日の予定を話します。") shouldBe "今日は、明日の予定を話します。"
        cut("それは、なんかね、難しい問題だ。") shouldBe "それは、難しい問題だ。"
        cut("寒い、えー。暑い。") shouldBe "寒い。暑い。"
    }

    test("a filler behind a sentence end goes") {
        cut("会議は三時からです。うーん、場所は後で送ります。") shouldBe "会議は三時からです。場所は後で送ります。"
    }

    test("a filler running into the next word still goes") {
        cut("えーと今日は晴れです。") shouldBe "今日は晴れです。"
    }

    test("the on-device model's seam spaces mark the boundary") {
        cut("今日は えーと 次の話です") shouldBe "今日は 次の話です"
    }

    test("a row of fillers all go") {
        cut("えーと、うーん、なんかね、始めます。") shouldBe "始めます。"
        cut("ま、うん、そうだね。") shouldBe "そうだね。"
    }

    test("a filler at the very end goes, and so does the comma it leaves") {
        cut("次は、えーと") shouldBe "次は"
    }

    test("the strict three go in their filler shape") {
        cut("うん、そうだね。") shouldBe "そうだね。"
        cut("分かった。うん、任せて。") shouldBe "分かった。任せて。"
        cut("ま、いいか。") shouldBe "いいか。"
        cut("ま、とりあえず進めよう。") shouldBe "とりあえず進めよう。"
        cut("ていうか、明日の方がいい。") shouldBe "明日の方がいい。"
        cut("今日は、ていうか、明日行こう。") shouldBe "今日は、明日行こう。"
    }

    test("a standalone un sentence goes (fix 1)") {
        cut("うん。") shouldBe ""
        cut("うん。分かった。") shouldBe "分かった。"
        cut("分かった。うん。また明日。") shouldBe "分かった。また明日。"
        cut("分かった。うん。 また明日。") shouldBe "分かった。また明日。"
        cut("分かった。 うん。また明日。") shouldBe "分かった。また明日。"
        cut("行く。\nうん。\n次。") shouldBe "行く。\n次。"
        cut("うん。うん。") shouldBe ""
    }

    test("a run of punctuation collapses to one mark (fix 2)") {
        cut("今日は。。明日も晴れです。") shouldBe "今日は。明日も晴れです。"
        cut("あの、、それで進めます。") shouldBe "あの、それで進めます。"
        cut("終わりました。、次に行きます。") shouldBe "終わりました。次に行きます。"
        cut("そうですね、。では始めます。") shouldBe "そうですね。では始めます。"
        cut("そうです。。") shouldBe "そうです。"
    }

    test("the punctuation pass also catches what a cut leaves behind (fix 2)") {
        cut("えーと、今日は。。寒いです。") shouldBe "今日は。寒いです。"
        cut("うーん、決めた。。、次だ。") shouldBe "決めた。次だ。"
    }

    test("emphasis and leader dots are not punctuation runs (fix 2)") {
        cut("すごい！！本当ですか？！") shouldBe "すごい！！本当ですか？！"
        cut("本当！？うそ！") shouldBe "本当！？うそ！"
        cut("彼は言った……その後、黙った。") shouldBe "彼は言った……その後、黙った。"
    }

    test("the strict three stay when they carry meaning") {
        cut("うんと言った。") shouldBe "うんと言った。"
        cut("彼はうん。") shouldBe "彼はうん。" // not a sentence head
        cut("うんうん。") shouldBe "うんうん。"
        cut("うんうん、そうだね。") shouldBe "うんうん、そうだね。"
        cut("彼はうんと頷いた。") shouldBe "彼はうんと頷いた。"
        cut("まあ、いいか。") shouldBe "まあ、いいか。"
        cut("そのままにしておいて。") shouldBe "そのままにしておいて。"
        cut("ま、") shouldBe "ま、" // nothing behind it
        cut("ていうかさ、明日行こう。") shouldBe "ていうかさ、明日行こう。"
        cut("彼はていうか、忙しい。") shouldBe "彼はていうか、忙しい。"
    }

    test("shapes that are not on the list stay") {
        cut("えっと、待ってください。") shouldBe "えっと、待ってください。"
        cut("えーっと、困った。") shouldBe "えーっと、困った。"
        cut("なんか、今日は暑い。") shouldBe "なんか、今日は暑い。"
        cut("うーんと、考え中です。") shouldBe "うーんと、考え中です。"
        cut("なんかねえ、すごいね。") shouldBe "なんかねえ、すごいね。"
    }

    test("a filler glued to the word in front of it stays") {
        cut("みんななんかね、知らないけど。") shouldBe "みんななんかね、知らないけど。"
    }

    test("no filler, no change") {
        cut("今日はいい天気です。") shouldBe "今日はいい天気です。"
        cut("") shouldBe ""
    }

    test("a trailing mitaina goes only behind a complete statement") {
        cut("用意しておくみたいな。") shouldBe "用意しておく。"
        cut("先に言っておくみたいな") shouldBe "先に言っておく"
        cut("明日行くみたいな。") shouldBe "明日行く。"
        cut("準備しておく。みたいな。") shouldBe "準備しておく。"
        cut("えーと、用意しておくみたいな。") shouldBe "用意しておく。"
    }

    test("a mitaina that compares stays") {
        cut("猫みたいな動きをする。") shouldBe "猫みたいな動きをする。"
        cut("春みたいな感じがする。") shouldBe "春みたいな感じがする。"
        cut("夢みたいな。") shouldBe "夢みたいな。"
        cut("まるで夢みたいな。") shouldBe "まるで夢みたいな。"
        cut("食べてみたいな。") shouldBe "食べてみたいな。"
        cut("彼が来たみたいな。") shouldBe "彼が来たみたいな。"
        cut("寝ているみたいな。") shouldBe "寝ているみたいな。"
        cut("まるで波が打つみたいな。") shouldBe "まるで波が打つみたいな。"
        cut("学生みたいな人だ。") shouldBe "学生みたいな人だ。"
        cut("みたいな。") shouldBe "みたいな。"
    }

    test("only Japanese dictations are touched") {
        JapaneseFillerPostProcessor.process("えーと、hello world", "en") shouldBe "えーと、hello world"
        JapaneseFillerPostProcessor.process("えーと、今日は", DictateLanguages.DETECT) shouldBe "今日は"
        JapaneseFillerPostProcessor.process("hello。。", "en") shouldBe "hello。。"
    }
})
