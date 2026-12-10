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

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat

/**
 * The 7-byte ADTS header that precedes every raw AAC access unit in an ADTS stream. Pure bit packing
 * with no Android dependency, kept apart from the codec so it can be tested off-device.
 */
internal object AdtsHeader {
    private val SAMPLE_RATES = intArrayOf(
        96_000, 88_200, 64_000, 48_000, 44_100, 32_000, 24_000, 22_050, 16_000, 12_000, 11_025, 8_000, 7_350,
    )

    /** The sampling-frequency index ADTS assigns to [sampleRate], or -1 where ADTS cannot name it. */
    fun sampleRateIndex(sampleRate: Int): Int = SAMPLE_RATES.indexOf(sampleRate)

    /**
     * The header for one AAC-LC access unit of [payloadSize] bytes. Protection absent (no CRC),
     * buffer fullness 0x7FF (the variable-bit-rate marker), one raw data block per frame.
     */
    fun header(payloadSize: Int, sampleRate: Int, channels: Int = 1): ByteArray {
        val sfIndex = sampleRateIndex(sampleRate)
        require(sfIndex >= 0) { "ADTS cannot name sample rate $sampleRate" }
        val frameLength = payloadSize + HEADER_SIZE
        require(frameLength in HEADER_SIZE until 8192) { "ADTS frame too large: $frameLength" }
        return byteArrayOf(
            0xFF.toByte(),
            // Syncword (continued), MPEG-4, layer 00, protection absent.
            0xF1.toByte(),
            // Profile (AAC LC), sampling index, top bit of the channel configuration.
            ((PROFILE_LC shl 6) or (sfIndex shl 2) or (channels shr 2)).toByte(),
            // Low bits of the channel configuration, top bits of the frame length.
            (((channels and 0x3) shl 6) or (frameLength shr 11)).toByte(),
            ((frameLength shr 3) and 0xFF).toByte(),
            // Low bits of the frame length, top bits of the fullness.
            (((frameLength and 0x7) shl 5) or 0x1F).toByte(),
            // Low bits of the fullness (0x7FF), zero raw data blocks.
            0xFC.toByte(),
        )
    }

    /** [payload] with its ADTS header prepended, ready to put on the wire. */
    fun frame(payload: ByteArray, sampleRate: Int, channels: Int = 1): ByteArray =
        header(payload.size, sampleRate, channels) + payload

    private const val HEADER_SIZE = 7

    /** The ADTS profile field value for AAC LC (the field carries the AAC profile minus one). */
    private const val PROFILE_LC = 1
}

/**
 * Streaming AAC-LC encoder for the Soniox realtime uplink (customization #21): turns the microphone's
 * 16 kHz mono PCM16 into ADTS frames at [BIT_RATE] — about a fifth of the 256 kbps the raw PCM stream
 * needs, which is what lets a throttled mobile uplink keep up.
 *
 * Why AAC and not Opus: Soniox's realtime socket documents no raw Opus format — its raw formats are
 * the PCM family plus mulaw/alaw, and compressed audio is accepted only through the `auto` format
 * detection, whose documented list is "aac, aiff, amr, asf, flac, mp3, ogg, wav, webm"
 * (docs.soniox.com/stt/rt/real-time-transcription#audio-formats, read 2026-12-10). Opus would have to
 * travel inside a WebM/Ogg container, and the platform offers no incremental muxer for a socket
 * (MediaMuxer writes files), while an AAC encoder is part of Android itself and ADTS framing is the
 * seven header bytes in [AdtsHeader]. This is also the codec the batch path already packs with (#281).
 *
 * Not thread-safe: the owning session serializes [encode]/[release]. Codec failures after [create]
 * are thrown to the caller; [create] itself never throws and yields null instead, which the session
 * reads as "no compression on this device" and falls back to streaming PCM.
 */
internal class AacAdtsEncoder private constructor(
    private val codec: MediaCodec,
    private val sampleRate: Int,
) {
    private val bufferInfo = MediaCodec.BufferInfo()

    /** PCM accepted but not yet handed to the codec, because no input buffer was free at the time. */
    private var pending = ByteArray(0)
    private var samplesQueued = 0L
    private var eosQueued = false
    @Volatile private var released = false

    /**
     * Feeds [len] bytes of PCM16 and returns the ADTS frames the codec has produced since the last
     * call (possibly none — an AAC frame covers 1024 samples). With [endOfStream] the remaining PCM
     * is flushed and the returned list ends with the codec's last frame.
     */
    fun encode(pcm16: ByteArray, len: Int, endOfStream: Boolean): List<ByteArray> {
        if (released) return emptyList()
        val safeLen = len.coerceIn(0, pcm16.size)
        if (safeLen > 0) pending += pcm16.copyOf(safeLen)
        feed(endOfStream)
        return drain(endOfStream)
    }

    /** Stops and releases the codec. Safe to call more than once. */
    fun release() {
        if (released) return
        released = true
        runCatching { codec.stop() }
        runCatching { codec.release() }
    }

    private fun feed(endOfStream: Boolean) {
        while (pending.isNotEmpty() || (endOfStream && !eosQueued)) {
            val index = codec.dequeueInputBuffer(if (endOfStream) TIMEOUT_US else 0L)
            if (index < 0) return
            val input = codec.getInputBuffer(index) ?: return
            input.clear()
            val n = minOf(input.remaining(), pending.size)
            input.put(pending, 0, n)
            pending = pending.copyOfRange(n, pending.size)
            val isEos = endOfStream && pending.isEmpty()
            codec.queueInputBuffer(
                index, 0, n,
                samplesQueued * 1_000_000L / sampleRate,
                if (isEos) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0,
            )
            samplesQueued += n / 2
            if (isEos) eosQueued = true
        }
    }

    private fun drain(waitForEos: Boolean): List<ByteArray> {
        val frames = ArrayList<ByteArray>()
        var steps = 0
        while (steps++ < MAX_DRAIN_STEPS) {
            // Streaming waits [TIMEOUT_US] for the first frame instead of polling with 0 (customization
            // #23): a frame the codec finishes just after a poll would otherwise sit inside the codec
            // until the next [encode] call — one whole capture chunk later — although it was ready
            // within milliseconds. The wait only ever bites when nothing is ready, and the loop then
            // breaks on the first try-again, so each [encode] call waits at most once.
            val index = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
            if (index == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!waitForEos) break
                continue
            }
            if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) continue
            if (index < 0) break
            val isConfig = bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
            val isEos = bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
            if (!isConfig && bufferInfo.size > 0) {
                val output = codec.getOutputBuffer(index)
                if (output != null) {
                    val payload = ByteArray(bufferInfo.size)
                    output.position(bufferInfo.offset)
                    output.limit(bufferInfo.offset + bufferInfo.size)
                    output.get(payload)
                    frames += AdtsHeader.frame(payload, sampleRate)
                }
            }
            codec.releaseOutputBuffer(index, false)
            if (isEos) break
        }
        return frames
    }

    companion object {
        const val SAMPLE_RATE = 16_000

        /** AAC-LC for speech: a fifth of the PCM stream's 256 kbps, far under a throttled uplink. */
        const val BIT_RATE = 48_000

        private const val TIMEOUT_US = 5_000L
        private const val MAX_DRAIN_STEPS = 100
        private const val MAX_INPUT_SIZE = 32_768

        /** A started encoder, or null where the device cannot create, configure or start one. */
        fun create(sampleRate: Int = SAMPLE_RATE, bitRate: Int = BIT_RATE): AacAdtsEncoder? = runCatching {
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, MAX_INPUT_SIZE)
            }
            val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            try {
                codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                codec.start()
            } catch (t: Throwable) {
                runCatching { codec.release() }
                throw t
            }
            AacAdtsEncoder(codec, sampleRate)
        }.getOrNull()
    }
}
