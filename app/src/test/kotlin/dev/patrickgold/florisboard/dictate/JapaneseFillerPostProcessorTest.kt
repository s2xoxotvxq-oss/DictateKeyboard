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

    fun cutCustom(text: String, vararg words: String) =
        JapaneseFillerPostProcessor.process(text, "ja", words.toList())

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
        cut("そのままにしておいて。") shouldBe "そのままにしておいて。"
        cut("ていうかさ、明日行こう。") shouldBe "ていうかさ、明日行こう。"
        cut("彼はていうか、忙しい。") shouldBe "彼はていうか、忙しい。"
    }

    test("shapes that are not on the list stay") {
        cut("えっと、待ってください。") shouldBe "えっと、待ってください。"
        cut("えーっと、困った。") shouldBe "えーっと、困った。"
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

    test("thinking aloud goes at a sentence head (fix 3)") {
        cut("何だろう、明日の天気は。") shouldBe "明日の天気は。"
        cut("なんだろう、たぶん雨だ。") shouldBe "たぶん雨だ。"
        cut("何だろうな、困ったな。") shouldBe "困ったな。"
        cut("なんだろうね、誰か来るかな。") shouldBe "誰か来るかな。"
        cut("何だろう。") shouldBe ""
        cut("分かった。何だろう。次に行こう。") shouldBe "分かった。次に行こう。"
    }

    test("thinking aloud stays inside a sentence (fix 3)") {
        cut("何だろうと思う。") shouldBe "何だろうと思う。"
        cut("何だろうと彼は言った。") shouldBe "何だろうと彼は言った。"
        cut("なんだろうか、困った。") shouldBe "なんだろうか、困った。"
        cut("彼は何だろう、と考えた。") shouldBe "彼は何だろう、と考えた。"
    }

    test("a standalone ee sentence goes (fix 3)") {
        cut("ええ。") shouldBe ""
        cut("分かった。ええ。次です。") shouldBe "分かった。次です。"
    }

    test("ee stays as an answer or a mention (fix 3)") {
        cut("ええ、そうですね。") shouldBe "ええ、そうですね。"
        cut("ええと言った。") shouldBe "ええと言った。"
        cut("彼はええ。") shouldBe "彼はええ。"
    }

    test("maa goes in its filler shapes (fix 3)") {
        cut("まぁ、明日にしよう。") shouldBe "明日にしよう。"
        cut("まぁ。") shouldBe ""
        cut("分かった。まぁ。次です。") shouldBe "分かった。次です。"
    }

    test("maa stays when it accepts or is another word (fix 3)") {
        cut("まぁいいか。") shouldBe "まぁいいか。"
        cut("まあまあだね。") shouldBe "まあまあだね。"
        cut("まぁまぁ、落ち着いて。") shouldBe "まぁまぁ、落ち着いて。"
    }

    test("toriaezu goes only at a sentence head with its comma (fix 3)") {
        cut("とりあえず、明日の分をやる。") shouldBe "明日の分をやる。"
        cut("分かった。とりあえず、進めよう。") shouldBe "分かった。進めよう。"
        cut("今日はとりあえず進める。") shouldBe "今日はとりあえず進める。"
        cut("とりあえず明日やる。") shouldBe "とりあえず明日やる。"
    }

    test("nanka goes in its filler shapes (fix 3)") {
        cut("なんか、今日は暑い。") shouldBe "今日は暑い。"
        cut("なんか。") shouldBe ""
        cut("分かった。なんか。次です。") shouldBe "分かった。次です。"
    }

    test("nanka stays as the indefinite pronoun (fix 3)") {
        cut("なんか食べたい。") shouldBe "なんか食べたい。"
        cut("何か食べたい。") shouldBe "何か食べたい。"
        cut("今日はなんか、暑い。") shouldBe "今日はなんか、暑い。"
    }

    test("iya goes in front of another hesitation (fix 3)") {
        cut("いや。") shouldBe ""
        cut("いや、うん、そうだね。") shouldBe "そうだね。"
        cut("いや、まあ、明日にしよう。") shouldBe "明日にしよう。" // fix 4: まあ is a filler now too
        cut("いや、えーと、考えます。") shouldBe "考えます。"
        cut("分かった。いや。次です。") shouldBe "分かった。次です。"
    }

    test("iya stays when it denies or corrects (fix 3)") {
        cut("いや、違う。") shouldBe "いや、違う。"
        cut("いや、それは違う。") shouldBe "いや、それは違う。"
        cut("いや、明日にしよう。") shouldBe "いや、明日にしよう。"
        cut("いや、うんと言った。") shouldBe "いや、うんと言った。"
    }

    test("uunto is a filler of its own (fix 3)") {
        cut("うーんと、考え中です。") shouldBe "考え中です。"
        cut("うーんと今日は晴れです。") shouldBe "今日は晴れです。"
        cut("みんなうーんと唸った。") shouldBe "みんなうーんと唸った。"
    }

    test("teka takes teiu ka's conditions (fix 3)") {
        cut("てか、明日の方がいい。") shouldBe "明日の方がいい。"
        cut("今日は、てか、明日行こう。") shouldBe "今日は、明日行こう。"
        cut("てかさ、明日行こう。") shouldBe "てかさ、明日行こう。"
        cut("彼はてか、忙しい。") shouldBe "彼はてか、忙しい。"
    }

    test("aredana goes as thinking aloud (fix 3)") {
        cut("あれだな。") shouldBe ""
        cut("あれだな、明日の件だ。") shouldBe "明日の件だ。"
        cut("分かった。あれだな。次です。") shouldBe "分かった。次です。"
        cut("それはあれだな。") shouldBe "それはあれだな。"
        cut("あれだなと思った。") shouldBe "あれだなと思った。"
    }

    test("a repeated phrase collapses to its first copy (fix 3)") {
        cut("文章を作るにあたって、文章を作るにあたって、次が大事です。") shouldBe "文章を作るにあたって、次が大事です。"
        cut("彼は学校へ行く。彼は学校へ行く。") shouldBe "彼は学校へ行く。"
        cut("テストです。テストです。テストです。") shouldBe "テストです。"
        cut("買い物に行く、買い物に行く、買い物に行く、次は野菜だ。") shouldBe "買い物に行く、次は野菜だ。"
    }

    test("short or partial repeats stay (fix 3)") {
        cut("すごい、すごい。") shouldBe "すごい、すごい。"
        cut("やばいやばい。") shouldBe "やばいやばい。"
        cut("今日は寒い。明日も寒い。") shouldBe "今日は寒い。明日も寒い。"
        cut("同じ言、同じ言葉です。") shouldBe "同じ言、同じ言葉です。"
    }

    test("a chain of fillers is judged as one block (fix 4)") {
        cut("ええ、いや、まあ、っていうか。文章のつながりも大事です。") shouldBe "文章のつながりも大事です。"
        cut("分かった。うん、なんだろう。次に行こう。") shouldBe "分かった。次に行こう。"
        cut("ええ、いや、まあ、今日は暑い。") shouldBe "今日は暑い。"
        cut("分かった。ま。次です。") shouldBe "分かった。次です。"
        cut("えーと、今日は、うん、暑い。") shouldBe "今日は、うん、暑い。"
    }

    test("a chain with nothing real behind it stays (fix 4)") {
        cut("うーん、いや、明日にしよう。") shouldBe "いや、明日にしよう。"
    }

    test("tteiuka takes teiu ka's conditions (fix 4)") {
        cut("っていうか、明日の方がいい。") shouldBe "明日の方がいい。"
        cut("今日は、っていうか、明日行こう。") shouldBe "今日は、明日行こう。"
        cut("っていうかさ、明日行こう。") shouldBe "っていうかさ、明日行こう。"
        cut("彼はっていうか、忙しい。") shouldBe "彼はっていうか、忙しい。"
    }

    test("a trailing ma at the end of the text goes (fix 4)") {
        cut("文章のつながりも大事ですよね、ま。") shouldBe "文章のつながりも大事ですよね。"
        cut("分かった。ま。") shouldBe "分かった。"
        cut("ま。") shouldBe "ま。"
        cut("彼はま。") shouldBe "彼はま。"
    }

    test("maa in Soniox's spelling goes in maa's shapes (fix 4)") {
        cut("まあ、明日にしよう。") shouldBe "明日にしよう。"
        cut("まあ、いいか。") shouldBe "いいか。"
        cut("まあ。") shouldBe ""
        cut("分かった。まあ。次です。") shouldBe "分かった。次です。"
        cut("まあいいか。") shouldBe "まあいいか。"
        cut("今日はまあ、暑い。") shouldBe "今日はまあ、暑い。"
    }

    test("toriaezu also goes as a mid-sentence insertion (fix 4)") {
        cut("今日は、とりあえず、進めよう。") shouldBe "今日は、進めよう。"
        cut("雨だから、とりあえず、傘を持つ。") shouldBe "雨だから、傘を持つ。"
        cut("今日はとりあえず、進める。") shouldBe "今日はとりあえず、進める。"
    }

    test("areyana takes aredana's conditions (fix 4)") {
        cut("あれやな。") shouldBe ""
        cut("あれやな、明日の件だ。") shouldBe "明日の件だ。"
        cut("分かった。あれやな。次です。") shouldBe "分かった。次です。"
        cut("それはあれやな。") shouldBe "それはあれやな。"
        cut("あれやなと思った。") shouldBe "あれやなと思った。"
    }

    test("ano goes in its filler shapes (fix 5)") {
        cut("あの、今日は寒いです。") shouldBe "今日は寒いです。"
        cut("分かった。あの、明日の件です。") shouldBe "分かった。明日の件です。"
        cut("あの。") shouldBe ""
        cut("分かった。あの。次です。") shouldBe "分かった。次です。"
    }

    test("ano joins a chain and can close one (fix 5)") {
        cut("あの、えーと、始めます。") shouldBe "始めます。"
        cut("えーと、あの、今日は暑い。") shouldBe "今日は暑い。"
    }

    test("ano stays when it points at something (fix 5)") {
        cut("あの人にもう一度聞いた。") shouldBe "あの人にもう一度聞いた。"
        cut("あの時、雨が降っていた。") shouldBe "あの時、雨が降っていた。"
        cut("あの頃は良かった。") shouldBe "あの頃は良かった。"
        cut("今日は、あの、明日の件だ。") shouldBe "今日は、あの、明日の件だ。" // not a sentence head
        cut("あのね、今日は暑い。") shouldBe "あのね、今日は暑い。"
    }

    test("a dictation of nothing but fillers goes (fix 6)") {
        cut("まぁ、まあ、") shouldBe ""
        cut("ええ、いや、まあ、っていうか。") shouldBe ""
        cut("ま、") shouldBe ""
        cut("あの、") shouldBe ""
        cut("うん。まあ、") shouldBe ""
        cut("ま。") shouldBe "ま。" // no 、-closed token: fix 4's keep stands
    }

    test("a filler-only tail behind a finished statement goes (fix 6)") {
        cut("今日は終わりました。まあ、") shouldBe "今日は終わりました。"
        cut("文章のつながりも大事です。ええ、いや、まあ。") shouldBe "文章のつながりも大事です。"
        cut("分かった。うん、") shouldBe "分かった。"
    }

    test("a fragment sentence at a head goes whole (fix 6)") {
        cut("ええ、いや。次です。") shouldBe "次です。"
        cut("分かった。うん、ええ。また明日。") shouldBe "分かった。また明日。"
    }

    test("aredane and areka take aredana's conditions (fix 6)") {
        cut("あれだね。") shouldBe ""
        cut("あれだね、明日の件だ。") shouldBe "明日の件だ。"
        cut("分かった。あれだね。次です。") shouldBe "分かった。次です。"
        cut("それはあれだね。") shouldBe "それはあれだね。"
        cut("あれだねと思った。") shouldBe "あれだねと思った。"
        cut("あれか。") shouldBe ""
        cut("あれか、明日の件だ。") shouldBe "明日の件だ。"
        cut("分かった。あれか。次です。") shouldBe "分かった。次です。"
        cut("それはあれか。") shouldBe "それはあれか。"
        cut("あれかと思った。") shouldBe "あれかと思った。"
        cut("あれから始める。") shouldBe "あれから始める。"
    }

    test("sokka goes as a sentence of its own and as a trailing closer (fix 6)") {
        cut("そっか。") shouldBe ""
        cut("分かった。そっか。次です。") shouldBe "分かった。次です。"
        cut("今日は暑いね、そっか。") shouldBe "今日は暑いね。"
        cut("なるほど。そっか。") shouldBe "なるほど。"
    }

    test("sokka stays in reports and other shapes (fix 6)") {
        cut("そっかと言った。") shouldBe "そっかと言った。"
        cut("彼はそっか。") shouldBe "彼はそっか。"
        cut("そっか、今日は暑い。") shouldBe "そっか、今日は暑い。" // a head with 、 is not a named shape
    }

    test("a registered word goes in the strict shapes (customization #15)") {
        cutCustom("なんだっけ、今日は暑い。", "なんだっけ") shouldBe "今日は暑い。"
        cutCustom("分かった。なんだっけ、明日の件だ。", "なんだっけ") shouldBe "分かった。明日の件だ。"
        cutCustom("なんだっけ。", "なんだっけ") shouldBe ""
        cutCustom("分かった。なんだっけ。次です。", "なんだっけ") shouldBe "分かった。次です。"
    }

    test("a registered word stays when it is part of the sentence (customization #15)") {
        cutCustom("なんだっけと言った。", "なんだっけ") shouldBe "なんだっけと言った。"
        cutCustom("なんだっけの歌を歌った。", "なんだっけ") shouldBe "なんだっけの歌を歌った。"
        cutCustom("今日は、なんだっけ、明日の件だ。", "なんだっけ") shouldBe "今日は、なんだっけ、明日の件だ。" // not a sentence head
        cutCustom("彼はなんだっけ。", "なんだっけ") shouldBe "彼はなんだっけ。"
    }

    test("an unregistered word is not a filler (customization #15)") {
        cut("なんだっけ、今日は暑い。") shouldBe "なんだっけ、今日は暑い。"
        cut("なんだっけ。") shouldBe "なんだっけ。"
        cutCustom("なんだっけ、今日は暑い。") shouldBe "なんだっけ、今日は暑い。"
    }

    test("a registered word joins a chain and can close one (customization #15)") {
        cutCustom("えーと、なんだっけ、始めます。", "なんだっけ") shouldBe "始めます。"
        cutCustom("うーん、なんだっけ、今日は暑い。", "なんだっけ") shouldBe "今日は暑い。"
        cutCustom("まあ、なんだっけ、", "なんだっけ") shouldBe ""
    }

    test("the longest registered word wins (customization #15)") {
        cutCustom("それでね、行こう。", "それで", "それでね") shouldBe "行こう。"
        cutCustom("それで、行こう。", "それで", "それでね") shouldBe "行こう。"
    }

    test("registering a built-in word changes nothing (customization #15)") {
        cutCustom("えーと今日は晴れです。", "えーと") shouldBe "今日は晴れです。"
        cutCustom("うん。", "うん") shouldBe ""
    }

    test("an entry holding punctuation never matches (customization #15)") {
        cutCustom("なんだっけ、今日は暑い。", "なんだっけ、") shouldBe "なんだっけ、今日は暑い。"
    }

    test("a registered word goes at a sentence head even without its comma (#15 fix 1)") {
        cutCustom("いやさあ今日は暑い。", "いやさあ") shouldBe "今日は暑い。"
        cutCustom("いやさあ、今日は暑い。", "いやさあ") shouldBe "今日は暑い。" // the comma shape, unchanged
        cutCustom("なんだっけこの本の名前。", "なんだっけ") shouldBe "この本の名前。"
    }

    test("a registered word stays in front of a grammatical continuation (#15 fix 1)") {
        cutCustom("いやさあ、という言葉がある。", "いやさあ") shouldBe "いやさあ、という言葉がある。"
        cutCustom("いやさあという言葉がある。", "いやさあ") shouldBe "いやさあという言葉がある。"
        cutCustom("あれから来た。", "あれ") shouldBe "あれから来た。"
    }

    test("the demonstratives never take the comma-less cut (#15 fix 1)") {
        cutCustom("その本は高い。", "その") shouldBe "その本は高い。"
        cutCustom("この本は高い。", "この") shouldBe "この本は高い。"
        cutCustom("どの本が高い。", "どの") shouldBe "どの本が高い。"
        // Their comma shape and standalone shape are unchanged.
        cutCustom("その、今日は暑い。", "その") shouldBe "今日は暑い。"
        cutCustom("その。", "その") shouldBe ""
    }

    test("the built-in cut does not gain the comma-less shape (#15 fix 1)") {
        cut("まあ今日は暑い。") shouldBe "まあ今日は暑い。"
        cut("あの人は来た。") shouldBe "あの人は来た。"
    }

    test("only Japanese dictations are touched") {
        JapaneseFillerPostProcessor.process("えーと、hello world", "en") shouldBe "えーと、hello world"
        JapaneseFillerPostProcessor.process("えーと、今日は", DictateLanguages.DETECT) shouldBe "今日は"
        JapaneseFillerPostProcessor.process("hello。。", "en") shouldBe "hello。。"
    }
})
