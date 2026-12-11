package com.example.tts

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.min

data class WavData(
    val sampleRate: Int,
    val channels: Int,
    val bitsPerSample: Int,
    val pcmData: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is WavData) return false
        return sampleRate == other.sampleRate &&
            channels == other.channels &&
            bitsPerSample == other.bitsPerSample &&
            pcmData.contentEquals(other.pcmData)
    }

    override fun hashCode(): Int {
        var result = sampleRate
        result = 31 * result + channels
        result = 31 * result + bitsPerSample
        result = 31 * result + pcmData.contentHashCode()
        return result
    }
}

object WavAudioProcessor {

    fun parseWav(bytes: ByteArray): WavData? {
        if (bytes.size < 44) return null
        val riff = String(bytes, 0, 4, Charsets.US_ASCII)
        val wave = String(bytes, 8, 4, Charsets.US_ASCII)
        if (riff != "RIFF" || wave != "WAVE") return null

        var offset = 12
        var sampleRate = 22050
        var channels = 1
        var bitsPerSample = 16
        var pcmData: ByteArray? = null

        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        while (offset + 8 <= bytes.size) {
            val chunkId = String(bytes, offset, 4, Charsets.US_ASCII)
            val chunkSize = buffer.getInt(offset + 4)
            val dataStart = offset + 8
            if (chunkSize < 0 || dataStart + chunkSize > bytes.size) {
                if (chunkId == "data" && dataStart < bytes.size) {
                    pcmData = bytes.copyOfRange(dataStart, bytes.size)
                }
                break
            }

            when (chunkId) {
                "fmt " -> {
                    if (chunkSize >= 16) {
                        channels = buffer.getShort(dataStart + 2).toInt() and 0xFFFF
                        sampleRate = buffer.getInt(dataStart + 4)
                        bitsPerSample = buffer.getShort(dataStart + 14).toInt() and 0xFFFF
                    }
                }
                "data" -> {
                    pcmData = bytes.copyOfRange(dataStart, dataStart + chunkSize)
                }
            }

            // WAV chunks are word-aligned (padded to even byte boundary)
            val paddedSize = chunkSize + (chunkSize % 2)
            offset = dataStart + paddedSize
        }

        val data = pcmData ?: return null
        return WavData(
            sampleRate = sampleRate,
            channels = channels.coerceAtLeast(1),
            bitsPerSample = bitsPerSample,
            pcmData = data
        )
    }

    /**
     * Trims excessive leading/trailing silence while keeping a small natural consonant-release tail,
     * and applies short fade-in/fade-out ramps to prevent boundary clicks when stitching words.
     */
    fun trimSilenceAndFade(
        wav: WavData,
        amplitudeThreshold: Int = 75,
        leadingMarginMs: Int = 22,
        trailingMarginMs: Int = 40,
        fadeMs: Int = 4
    ): WavData {
        if (wav.bitsPerSample != 16 || wav.pcmData.size < 4) return wav

        val bytesPerFrame = 2 * wav.channels
        val totalFrames = wav.pcmData.size / bytesPerFrame
        if (totalFrames <= 0) return wav

        val buf = ByteBuffer.wrap(wav.pcmData).order(ByteOrder.LITTLE_ENDIAN)
        val samples = ShortArray(totalFrames * wav.channels)
        for (i in samples.indices) {
            samples[i] = buf.getShort(i * 2)
        }

        var firstActiveFrame = -1
        var lastActiveFrame = -1

        for (frame in 0 until totalFrames) {
            var maxAbs = 0
            val base = frame * wav.channels
            for (ch in 0 until wav.channels) {
                val v = abs(samples[base + ch].toInt())
                if (v > maxAbs) maxAbs = v
            }
            if (maxAbs >= amplitudeThreshold) {
                if (firstActiveFrame == -1) firstActiveFrame = frame
                lastActiveFrame = frame
            }
        }

        if (firstActiveFrame == -1 || lastActiveFrame == -1) {
            // Very quiet utterance (e.g. soft consonant/letter); keep untouched instead of clipping
            return wav
        }

        val leadingFrames = (wav.sampleRate * leadingMarginMs) / 1000
        val trailingFrames = (wav.sampleRate * trailingMarginMs) / 1000

        val startFrame = (firstActiveFrame - leadingFrames).coerceAtLeast(0)
        val endFrame = (lastActiveFrame + trailingFrames).coerceAtMost(totalFrames - 1)
        val trimmedFrameCount = (endFrame - startFrame + 1).coerceAtLeast(1)

        val outSamples = ShortArray(trimmedFrameCount * wav.channels)
        System.arraycopy(
            samples,
            startFrame * wav.channels,
            outSamples,
            0,
            trimmedFrameCount * wav.channels
        )

        val fadeFrames = min((wav.sampleRate * fadeMs) / 1000, trimmedFrameCount / 3)
        if (fadeFrames > 1) {
            for (f in 0 until fadeFrames) {
                val gainIn = f.toFloat() / fadeFrames
                val baseIn = f * wav.channels
                for (ch in 0 until wav.channels) {
                    outSamples[baseIn + ch] = (outSamples[baseIn + ch] * gainIn).toInt().toShort()
                }

                val outIdx = trimmedFrameCount - 1 - f
                val gainOut = f.toFloat() / fadeFrames
                val baseOut = outIdx * wav.channels
                for (ch in 0 until wav.channels) {
                    outSamples[baseOut + ch] = (outSamples[baseOut + ch] * gainOut).toInt().toShort()
                }
            }
        }

        val outBytes = ByteArray(outSamples.size * 2)
        val outBuf = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN)
        for (s in outSamples) {
            outBuf.putShort(s)
        }

        return wav.copy(pcmData = outBytes)
    }

    fun createSilencePcm(durationMs: Int, sampleRate: Int, channels: Int, bitsPerSample: Int = 16): ByteArray {
        if (durationMs <= 0) return ByteArray(0)
        val bytesPerSample = bitsPerSample / 8
        val frames = ((sampleRate.toLong() * durationMs) / 1000L).toInt().coerceAtLeast(0)
        return ByteArray(frames * channels * bytesPerSample)
    }

    fun encodeWav(pcmData: ByteArray, sampleRate: Int, channels: Int, bitsPerSample: Int = 16): ByteArray {
        val byteRate = sampleRate * channels * (bitsPerSample / 8)
        val blockAlign = channels * (bitsPerSample / 8)
        val out = ByteArrayOutputStream(44 + pcmData.size)
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)

        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(36 + pcmData.size)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16) // PCM fmt chunk size
        header.putShort(1) // PCM format = 1
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort(blockAlign.toShort())
        header.putShort(bitsPerSample.toShort())
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(pcmData.size)

        out.write(header.array())
        out.write(pcmData)
        return out.toByteArray()
    }
}
