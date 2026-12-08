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

import dev.patrickgold.florisboard.dictate.provider.ProviderRegistry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * When a recording is packed into AAC before upload (issue #281).
 *
 * Recording is 16 kHz mono 16-bit WAV, so the arithmetic below reads in seconds: 32 kB per second.
 * The rule has to hold two things apart — packing is *worth it* on a long dictation, and *necessary*
 * once the provider would refuse the WAV outright. Customization #13 moved the "worth it" line down
 * to two seconds, so ordinary dictations are packed too; the limit clause remains as the backstop.
 */
class ShouldPackTest {

    private val kbPerSecond = 32L * 1024
    private fun seconds(n: Int) = n * kbPerSecond
    private fun mib(n: Int) = n * 1024L * 1024L

    /** OpenAI, Groq and OpenRouter; every other provider reports 0, meaning "we do not know". */
    private val known = mib(25)
    private val unknown = 0L

    private fun pack(bytes: Long, limit: Long = unknown) = DictateController.shouldPack(bytes, limit)

    @Test
    fun `clips under two seconds are left exactly as they were`() {
        // The customization #13 floor: below 64 KiB the whole WAV is at most ~64 kB, and the encoder's
        // fixed setup costs about as much as the upload it would save.
        assertFalse(pack(seconds(1)))
        assertFalse(pack(seconds(2) - 1))
    }

    @Test
    fun `ordinary dictations are packed (customization #13)`() {
        // On a slow uplink the upload dominates the wait, and the AAC copy carries a second of speech
        // in a quarter of the WAV's bytes — so the common path packs now, it does not leave them.
        assertTrue(pack(seconds(3)))
        assertTrue(pack(seconds(30)))
        assertTrue(pack(seconds(60 * 5)))
        assertTrue(pack(seconds(60 * 8)))
    }

    @Test
    fun `a long dictation is packed well before the limit is in sight`() {
        assertTrue(pack(mib(16) + 1))
        assertTrue(pack(seconds(60 * 9)))
        assertTrue(pack(seconds(60 * 14)))
    }

    @Test
    fun `the reported case is packed`() {
        // 14 minutes: 26.9 MB of WAV against a 25 MiB limit — refused outright before this existed.
        assertTrue(pack(seconds(60 * 14), known))
    }

    @Test
    fun `a known limit never postpones the decision`() {
        // Since customization #13 the general floor (64 KiB) decides long before any limit is in
        // sight, so the limit clause is a backstop now. What must still hold is its direction: it may
        // only ever add cases, never switch a packing decision off.
        assertTrue(pack(mib(17), known))
        assertTrue(pack(mib(10), known))
        // A provider with a smaller limit is caught by it as well: three quarters of 8 MiB is 6.
        assertTrue(pack(mib(7), mib(8)))
        assertTrue(pack(mib(5), mib(8)))
    }

    @Test
    fun `nothing is packed into a container the provider refuses`() {
        // Azure's MAI models refuse M4A (measured 2026-11-03); the WAV fits its 300 MiB for over two hours.
        val azure = ProviderRegistry.AZURE.acceptedAudioContainers
        assertFalse(DictateController.shouldPack(seconds(60 * 30), mib(300), azure))
        // A provider that takes M4A, or one whose formats are unknown, is packed as before.
        assertTrue(DictateController.shouldPack(seconds(60 * 14), known, ProviderRegistry.OPENAI.acceptedAudioContainers))
        assertTrue(DictateController.shouldPack(seconds(60 * 14), known, emptySet()))
    }

    @Test
    fun `an unknown limit is not read as permission`() {
        // 0 means "no figure documented", not "no ceiling". A big recording is packed either way.
        assertTrue(pack(mib(20), unknown))
        assertEqualsDecision(pack(mib(20), unknown), pack(mib(20), known))
    }

    @Test
    fun `gemini is packed by the general rule before its own limit matters`() {
        // Gemini caps the whole request at 20 MB and carries the audio base64-inline, so the audio may
        // not pass ~15 MB — under the old 16 MiB rule, where three quarters of that (11.25 MiB, about
        // six minutes of speech) is where its own limit clause had to start the packing. Since
        // customization #13 the general floor sits far below that, so the clause is a backstop here
        // rather than the deciding rule.
        val gemini = ProviderRegistry.maxUploadBytes("gemini")
        assertTrue(gemini in 1 until mib(16), "gemini limit $gemini is not below the old general threshold")
        assertTrue(pack(mib(12), gemini))
        assertTrue(pack(mib(12)), "the general rule packs this size for every provider now")
    }

    @Test
    fun `providers with room to spare never trip the limit clause`() {
        // Their ceilings are in gigabytes, so only the general threshold can ever decide for them.
        for (id in listOf("elevenlabs", "deepgram", "assemblyai", "ovhcloud")) {
            val limit = ProviderRegistry.maxUploadBytes(id)
            assertTrue(limit > mib(1024), "$id should have a documented ceiling far above a dictation")
            assertTrue(pack(mib(10), limit), "$id must follow the general threshold (customization #13)")
            assertTrue(pack(mib(20), limit), "$id must still follow the general threshold")
        }
    }

    @Test
    fun `the provider reachable from mainland china carries its own ceiling`() {
        // SiliconFlow (#262) documents 50 MB. Three quarters of that is 37.5 MiB, well above the general
        // threshold, so the general rule keeps deciding — the limit clause may only ever add cases.
        val siliconflow = ProviderRegistry.maxUploadBytes("siliconflow")
        assertTrue(siliconflow == mib(50), "expected a documented 50 MiB ceiling, got $siliconflow")
        assertTrue(pack(mib(10), siliconflow))
        assertTrue(pack(mib(20), siliconflow))
    }

    @Test
    fun `scaleway carries the ceiling its beta endpoint enforces`() {
        // #423: documented as 25 MB and measured as 25 MiB. Without it the file-import path would send a
        // shared recording whole, the way #321 found OpenRouter doing, and let the server refuse it.
        val scaleway = ProviderRegistry.maxUploadBytes("scaleway")
        assertTrue(scaleway == mib(25), "expected a documented 25 MiB ceiling, got $scaleway")
    }

    @Test
    fun `openrouter carries a ceiling at all, which is the half that was missing`() {
        // #321: OpenRouter documents 25 MB for a multipart upload, and the table simply did not know it.
        // Packing was never the part that suffered — three quarters of 25 MiB is above the general
        // threshold, so the general rule keeps deciding here as it does for OpenAI. What suffered is
        // every caller that asks "is there a figure at all": the import screen's size check and the
        // splitter both read 0 as "nothing to check against", so a shared recording went out whole and
        // came back refused. A number, any number, is what turns those two back on.
        val openrouter = ProviderRegistry.maxUploadBytes("openrouter")
        assertTrue(openrouter > 0L, "openrouter must document a ceiling, not report 0 = unknown")
        assertEquals(mib(25), openrouter)
        assertTrue(pack(mib(10), openrouter))
        assertTrue(pack(mib(20), openrouter))
    }

    @Test
    fun `a provider without a documented size stays unknown rather than unlimited`() {
        // Mistral and Soniox document a duration, not a size. Guessing bytes from hours would be
        // inventing a number; 0 keeps the general threshold in charge.
        for (id in listOf("mistral", "soniox")) {
            assertTrue(ProviderRegistry.maxUploadBytes(id) == 0L, "$id should report an unknown limit")
        }
        assertTrue(pack(mib(20), 0L))
        assertTrue(pack(mib(10), 0L))
    }

    @Test
    fun `an empty or tiny file is never packed`() {
        assertFalse(pack(0L))
        assertFalse(pack(0L, known))
        assertFalse(pack(1024L, known))
    }

    private fun assertEqualsDecision(a: Boolean, b: Boolean) = assertTrue(a == b, "decisions differ")
}
