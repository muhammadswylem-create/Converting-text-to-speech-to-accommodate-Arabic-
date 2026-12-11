package com.example.tts

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.coroutines.coroutineContext

sealed interface PlaybackState {
    data object Idle : PlaybackState
    data class Preparing(val progress: Float = 0f) : PlaybackState
    data class Playing(val activeTokenIndices: Set<Int>, val progress: Float) : PlaybackState
    data class Error(val message: String) : PlaybackState
}

class SakinAudioPlayer(private val backendBridge: BackendTtsBridge) {

    private val _playbackState = MutableStateFlow<PlaybackState>(PlaybackState.Idle)
    val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private val _lastExportableWav = MutableStateFlow<ByteArray?>(null)
    val lastExportableWav: StateFlow<ByteArray?> = _lastExportableWav.asStateFlow()

    @Volatile
    private var currentTrack: AudioTrack? = null

    @Volatile
    private var cancelRequested = false

    suspend fun play(
        processResult: SukunProcessResult,
        config: SukunConfig,
        enginePackage: String
    ) = withContext(Dispatchers.IO) {
        stop()
        cancelRequested = false

        val tokens = processResult.tokens
        if (tokens.isEmpty() || processResult.processedText.isBlank()) {
            _playbackState.value = PlaybackState.Idle
            return@withContext
        }

        try {
            _playbackState.value = PlaybackState.Preparing(0f)

            if (processResult.isInputSsml) {
                val wav = backendBridge.synthesizeWordOrTextToWav(
                    text = processResult.ssmlText,
                    speechRate = config.speechRate,
                    pitch = config.pitch,
                    preferredEngine = enginePackage,
                    preferredVoiceName = config.preferredVoiceName,
                    trimSilence = false,
                    useCache = false
                ) ?: backendBridge.synthesizeWordOrTextToWav(
                    text = processResult.processedText,
                    speechRate = config.speechRate,
                    pitch = config.pitch,
                    preferredEngine = enginePackage,
                    preferredVoiceName = config.preferredVoiceName,
                    trimSilence = false,
                    useCache = false
                )
                playSingleWav(wav)
                return@withContext
            }

            when (config.synthesisMode) {
                SukunSynthesisMode.WORD_BY_WORD_STITCH -> {
                    if (config.sukunScopeMode == SukunScopeMode.PAUSE_ONLY_PRESERVE_WASL) {
                        playClauseByClause(processResult.clauseChunks, config, enginePackage)
                    } else {
                        playWordByWord(tokens, config, enginePackage)
                    }
                }
                SukunSynthesisMode.SSML_MICRO_BREAK -> {
                    val wav = backendBridge.synthesizeWordOrTextToWav(
                        text = processResult.ssmlText,
                        speechRate = config.speechRate,
                        pitch = config.pitch,
                        preferredEngine = enginePackage,
                        preferredVoiceName = config.preferredVoiceName,
                        trimSilence = false,
                        useCache = false
                    ) ?: backendBridge.synthesizeWordOrTextToWav(
                        text = processResult.processedText,
                        speechRate = config.speechRate,
                        pitch = config.pitch,
                        preferredEngine = enginePackage,
                        preferredVoiceName = config.preferredVoiceName,
                        trimSilence = false,
                        useCache = false
                    )
                    playSingleWav(wav)
                }
                SukunSynthesisMode.DIRECT_TEXT_SUKUN -> {
                    val wav = backendBridge.synthesizeWordOrTextToWav(
                        text = processResult.processedText,
                        speechRate = config.speechRate,
                        pitch = config.pitch,
                        preferredEngine = enginePackage,
                        preferredVoiceName = config.preferredVoiceName,
                        trimSilence = false,
                        useCache = false
                    )
                    playSingleWav(wav)
                }
            }
        } catch (t: Throwable) {
            if (!cancelRequested) {
                _playbackState.value = PlaybackState.Error(
                    t.localizedMessage ?: "تعذر تشغيل الصوت من محرك النطق"
                )
            } else {
                _playbackState.value = PlaybackState.Idle
            }
        } finally {
            releaseTrack()
        }
    }

    private suspend fun playWordByWord(
        tokens: List<ProcessedToken>,
        config: SukunConfig,
        enginePackage: String
    ) {
        val speakableIndices = tokens.indices.filter { idx ->
            val t = tokens[idx]
            !t.isWhitespace && !t.isPunctuation
        }
        if (speakableIndices.isEmpty()) {
            _playbackState.value = PlaybackState.Idle
            return
        }

        var track: AudioTrack? = null
        var sampleRate = 22050
        var channels = 1
        var bitsPerSample = 16
        val fullPcm = ByteArrayOutputStream()

        val totalSteps = tokens.size.coerceAtLeast(1)

        for ((idx, token) in tokens.withIndex()) {
            if (cancelRequested || !coroutineContext.isActive) break

            if (token.isWhitespace && !token.isPunctuation) continue

            if (token.isPunctuation) {
                val activeTrack = track
                if (activeTrack != null && token.pauseAfterMs > 0) {
                    val silence = WavAudioProcessor.createSilencePcm(
                        durationMs = token.pauseAfterMs,
                        sampleRate = sampleRate,
                        channels = channels,
                        bitsPerSample = bitsPerSample
                    )
                    fullPcm.write(silence)
                    writeToAudioTrack(activeTrack, silence)
                }
                continue
            }

            val isSingleToken = speakableIndices.size == 1
            val wordWav = backendBridge.synthesizeWordOrTextToWav(
                text = token.transformed,
                speechRate = config.speechRate,
                pitch = config.pitch,
                preferredEngine = enginePackage,
                preferredVoiceName = config.preferredVoiceName,
                trimSilence = !isSingleToken,
                useCache = !isSingleToken
            ) ?: continue

            if (cancelRequested || !coroutineContext.isActive) break

            if (track == null) {
                sampleRate = wordWav.sampleRate
                channels = wordWav.channels
                bitsPerSample = wordWav.bitsPerSample
                track = createAudioTrack(sampleRate, channels)
                currentTrack = track
                track.play()
            }

            val progress = (idx + 1).toFloat() / totalSteps
            _playbackState.value = PlaybackState.Playing(activeTokenIndices = setOf(idx), progress = progress)

            fullPcm.write(wordWav.pcmData)
            writeToAudioTrack(track, wordWav.pcmData)

            if (!cancelRequested && !isSingleToken && config.wordPauseMs > 0) {
                val gap = WavAudioProcessor.createSilencePcm(
                    durationMs = config.wordPauseMs,
                    sampleRate = sampleRate,
                    channels = channels,
                    bitsPerSample = bitsPerSample
                )
                fullPcm.write(gap)
                writeToAudioTrack(track, gap)
            }
        }

        if (!cancelRequested && fullPcm.size() > 0) {
            _lastExportableWav.value = WavAudioProcessor.encodeWav(
                pcmData = fullPcm.toByteArray(),
                sampleRate = sampleRate,
                channels = channels,
                bitsPerSample = bitsPerSample
            )
            // Small tail wait so AudioTrack drains cleanly
            track?.let {
                try {
                    it.stop()
                } catch (_: Throwable) {
                }
            }
            _playbackState.value = PlaybackState.Idle
        } else if (fullPcm.size() == 0 && !cancelRequested) {
            _playbackState.value = PlaybackState.Error(
                "لم يُرجع محرك النطق الأساسي صوتاً. تأكد من تثبيت حزمة الصوت العربية."
            )
        } else {
            _playbackState.value = PlaybackState.Idle
        }
    }

    private suspend fun playClauseByClause(
        clauses: List<SpeechClauseChunk>,
        config: SukunConfig,
        enginePackage: String
    ) {
        if (clauses.isEmpty()) {
            _playbackState.value = PlaybackState.Idle
            return
        }

        var track: AudioTrack? = null
        var sampleRate = 22050
        var channels = 1
        var bitsPerSample = 16
        val fullPcm = ByteArrayOutputStream()
        val totalClauses = clauses.size.coerceAtLeast(1)

        for ((idx, clause) in clauses.withIndex()) {
            if (cancelRequested || !coroutineContext.isActive) break

            val clauseWav = backendBridge.synthesizeWordOrTextToWav(
                text = clause.text,
                speechRate = config.speechRate,
                pitch = config.pitch,
                preferredEngine = enginePackage,
                preferredVoiceName = config.preferredVoiceName,
                trimSilence = true,
                useCache = false
            ) ?: continue

            if (cancelRequested || !coroutineContext.isActive) break

            if (track == null) {
                sampleRate = clauseWav.sampleRate
                channels = clauseWav.channels
                bitsPerSample = clauseWav.bitsPerSample
                track = createAudioTrack(sampleRate, channels)
                currentTrack = track
                track.play()
            }

            val progress = (idx + 1).toFloat() / totalClauses
            _playbackState.value = PlaybackState.Playing(
                activeTokenIndices = clause.tokenIndices.toSet(),
                progress = progress
            )

            fullPcm.write(clauseWav.pcmData)
            writeToAudioTrack(track, clauseWav.pcmData)

            if (!cancelRequested && clause.pauseAfterMs > 0) {
                val silence = WavAudioProcessor.createSilencePcm(
                    durationMs = clause.pauseAfterMs,
                    sampleRate = sampleRate,
                    channels = channels,
                    bitsPerSample = bitsPerSample
                )
                fullPcm.write(silence)
                writeToAudioTrack(track, silence)
            }
        }

        if (!cancelRequested && fullPcm.size() > 0) {
            _lastExportableWav.value = WavAudioProcessor.encodeWav(
                pcmData = fullPcm.toByteArray(),
                sampleRate = sampleRate,
                channels = channels,
                bitsPerSample = bitsPerSample
            )
            track?.let {
                try {
                    it.stop()
                } catch (_: Throwable) {
                }
            }
            _playbackState.value = PlaybackState.Idle
        } else if (fullPcm.size() == 0 && !cancelRequested) {
            _playbackState.value = PlaybackState.Error(
                "لم يُرجع محرك النطق الأساسي صوتاً. تأكد من تثبيت حزمة الصوت العربية."
            )
        } else {
            _playbackState.value = PlaybackState.Idle
        }
    }

    private fun playSingleWav(wav: WavData?) {
        if (wav == null || wav.pcmData.isEmpty()) {
            _playbackState.value = PlaybackState.Error(
                "تعذر توليد الصوت من المحرك الأساسي. تأكد من توفر اللغة العربية في إعدادات النظام."
            )
            return
        }

        _lastExportableWav.value = WavAudioProcessor.encodeWav(
            pcmData = wav.pcmData,
            sampleRate = wav.sampleRate,
            channels = wav.channels,
            bitsPerSample = wav.bitsPerSample
        )

        val track = createAudioTrack(wav.sampleRate, wav.channels)
        currentTrack = track
        track.play()
        _playbackState.value = PlaybackState.Playing(activeTokenIndices = emptySet(), progress = 0.5f)
        writeToAudioTrack(track, wav.pcmData)
        if (!cancelRequested) {
            try {
                track.stop()
            } catch (_: Throwable) {
            }
        }
        _playbackState.value = PlaybackState.Idle
    }

    private fun createAudioTrack(sampleRate: Int, channels: Int): AudioTrack {
        val channelMask = if (channels >= 2) {
            AudioFormat.CHANNEL_OUT_STEREO
        } else {
            AudioFormat.CHANNEL_OUT_MONO
        }
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            channelMask,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(channelMask)
                    .build()
            )
            .setBufferSizeInBytes(minBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    private fun writeToAudioTrack(track: AudioTrack, pcm: ByteArray) {
        if (pcm.isEmpty() || cancelRequested) return
        val chunkSize = 4096
        var offset = 0
        while (offset < pcm.size && !cancelRequested) {
            val len = minOf(chunkSize, pcm.size - offset)
            val written = track.write(pcm, offset, len)
            if (written <= 0) break
            offset += written
        }
    }

    fun stop() {
        cancelRequested = true
        backendBridge.stopBackend()
        releaseTrack()
        _playbackState.value = PlaybackState.Idle
    }

    private fun releaseTrack() {
        val t = currentTrack
        currentTrack = null
        if (t != null) {
            try {
                t.pause()
                t.flush()
                t.release()
            } catch (_: Throwable) {
            }
        }
    }
}
