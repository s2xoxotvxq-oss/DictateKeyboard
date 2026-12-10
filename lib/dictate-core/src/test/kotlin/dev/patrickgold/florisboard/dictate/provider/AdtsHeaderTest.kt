/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.provider

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

/**
 * The ADTS framing of the compressed Soniox uplink (#21). The expected bytes are the ADTS fields for
 * AAC-LC, 16 kHz, mono, worked out from the format definition rather than from the code under test.
 */
class AdtsHeaderTest : FunSpec({

    test("header bytes for a 100-byte payload at 16 kHz mono") {
        val header = AdtsHeader.header(100, 16_000)

        header.size shouldBe 7
        header[0] shouldBe 0xFF.toByte()
        // Syncword tail, MPEG-4, no layer, protection absent.
        header[1] shouldBe 0xF1.toByte()
        // Profile LC (1) in bits 7-6, sampling index 8 (16 kHz) in bits 5-2, channel bit 0.
        header[2] shouldBe 0x60.toByte()
        // Channel configuration 1 in bits 7-6; frame length 107 fits in the remaining bits as 0.
        header[3] shouldBe 0x40.toByte()
        header[4] shouldBe 13.toByte()
        // Frame length low bits (3) then fullness high bits (0x1F).
        header[5] shouldBe 0x7F.toByte()
        header[6] shouldBe 0xFC.toByte()
    }

    test("the frame length field round-trips for a larger payload") {
        val frame = AdtsHeader.frame(ByteArray(500) { 0x2A }, 16_000)

        frame.size shouldBe 507
        val length = ((frame[3].toInt() and 0x3) shl 11) or
            ((frame[4].toInt() and 0xFF) shl 3) or
            ((frame[5].toInt() shr 5) and 0x7)
        length shouldBe 507
        frame[7] shouldBe 0x2A.toByte()
        frame[506] shouldBe 0x2A.toByte()
    }

    test("sample rate index follows the ADTS table") {
        AdtsHeader.sampleRateIndex(44_100) shouldBe 4
        AdtsHeader.sampleRateIndex(16_000) shouldBe 8
        AdtsHeader.sampleRateIndex(8_000) shouldBe 11
        AdtsHeader.sampleRateIndex(12_345) shouldBe -1
    }
})
