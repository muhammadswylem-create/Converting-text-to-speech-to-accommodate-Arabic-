package com.example.tts

import android.media.AudioFormat
import android.speech.tts.SynthesisCallback
import android.speech.tts.SynthesisRequest
import android.speech.tts.TextToSpeech
import android.speech.tts.TextToSpeechService
import com.example.data.SakinSettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.Locale

class SakinTtsService : TextToSpeechService() {

    private lateinit var backendBridge: BackendTtsBridge
    private lateinit var settingsRepository: SakinSettingsRepository
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var cachedConfig: SukunConfig? = null

    @Volatile
    private var isStopped = false

    override fun onCreate() {
        super.onCreate()
        backendBridge = BackendTtsBridge(applicationContext)
        settingsRepository = SakinSettingsRepository(applicationContext)
        serviceScope.launch {
            settingsRepository.configFlow.collect { config ->
                cachedConfig = config
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        backendBridge.shutdown()
        super.onDestroy()
    }

    override fun onIsLanguageAvailable(lang: String?, country: String?, variant: String?): Int {
        val normalized = lang?.lowercase(Locale.ROOT) ?: return TextToSpeech.LANG_NOT_SUPPORTED
        return if (normalized == "ar" || normalized == "ara") {
            if (!country.isNullOrBlank()) {
                TextToSpeech.LANG_COUNTRY_AVAILABLE
            } else {
                TextToSpeech.LANG_AVAILABLE
            }
        } else {
            TextToSpeech.LANG_NOT_SUPPORTED
        }
    }

    override fun onGetLanguage(): Array<String> {
        return arrayOf("ara", "SAU", "")
    }

    override fun onLoadLanguage(lang: String?, country: String?, variant: String?): Int {
        return onIsLanguageAvailable(lang, country, variant)
    }

    override fun onStop() {
        isStopped = true
        backendBridge.stopBackend()
    }

    override fun onSynthesizeText(request: SynthesisRequest?, callback: SynthesisCallback?) {
        if (request == null || callback == null) return
        isStopped = false

        val rawText = request.charSequenceText?.toString()?.trim().orEmpty()
        if (rawText.isEmpty()) {
            callback.done()
            return
        }

        runBlocking {
            val baseConfig = cachedConfig ?: settingsRepository.getCurrentConfig()
            val requestRate = (request.speechRate / 100f).coerceIn(0.4f, 2.5f)
            val requestPitch = (request.pitch / 100f).coerceIn(0.5f, 2.0f)

            val effectiveConfig = baseConfig.copy(
                speechRate = requestRate,
                pitch = requestPitch
            )

            val processed = ArabicSukunProcessor.process(rawText, effectiveConfig)
            val enginePkg = backendBridge.resolveActiveEnginePackage(
                preferredEngine = effectiveConfig.preferredBackendEngine,
                preferredVoiceName = effectiveConfig.preferredVoiceName
            ) ?: effectiveConfig.preferredBackendEngine

            if (processed.isInputSsml) {
                val wav = backendBridge.synthesizeWordOrTextToWav(
                    text = processed.ttsSsmlText,
                    speechRate = effectiveConfig.speechRate,
                    pitch = effectiveConfig.pitch,
                    preferredEngine = enginePkg,
                    preferredVoiceName = effectiveConfig.preferredVoiceName,
                    trimSilence = false,
                    useCache = false
                ) ?: backendBridge.synthesizeWordOrTextToWav(
                    text = processed.ttsText,
                    speechRate = effectiveConfig.speechRate,
                    pitch = effectiveConfig.pitch,
                    preferredEngine = enginePkg,
                    preferredVoiceName = effectiveConfig.preferredVoiceName,
                    trimSilence = false,
                    useCache = false
                )
                streamSingleWav(wav, callback)
                return@runBlocking
            }

            val speakableTokens = processed.tokens.filter { !it.isWhitespace && !it.isPunctuation }
            if (speakableTokens.isEmpty()) {
                callback.done()
                return@runBlocking
            }
            if (speakableTokens.size == 1 && processed.clauseChunks.size <= 1) {
                val wav = backendBridge.synthesizeWordOrTextToWav(
                    text = speakableTokens[0].ttsText,
                    speechRate = effectiveConfig.speechRate,
                    pitch = effectiveConfig.pitch,
                    preferredEngine = enginePkg,
                    preferredVoiceName = effectiveConfig.preferredVoiceName,
                    trimSilence = false,
                    useCache = false
                )
                streamSingleWav(wav, callback)
                return@runBlocking
            }

            when (effectiveConfig.synthesisMode) {
                SukunSynthesisMode.WORD_BY_WORD_STITCH -> {
                    if (effectiveConfig.sukunScopeMode == SukunScopeMode.PAUSE_ONLY_PRESERVE_WASL) {
                        synthesizeClauseByClause(processed, effectiveConfig, enginePkg, callback)
                    } else {
                        synthesizeWordByWord(processed, effectiveConfig, enginePkg, callback)
                    }
                }
                SukunSynthesisMode.SSML_MICRO_BREAK -> {
                    val wav = backendBridge.synthesizeWordOrTextToWav(
                        text = processed.ttsSsmlText,
                        speechRate = effectiveConfig.speechRate,
                        pitch = effectiveConfig.pitch,
                        preferredEngine = enginePkg,
                        preferredVoiceName = effectiveConfig.preferredVoiceName,
                        trimSilence = false,
                        useCache = false
                    ) ?: backendBridge.synthesizeWordOrTextToWav(
                        text = processed.ttsText,
                        speechRate = effectiveConfig.speechRate,
                        pitch = effectiveConfig.pitch,
                        preferredEngine = enginePkg,
                        preferredVoiceName = effectiveConfig.preferredVoiceName,
                        trimSilence = false,
                        useCache = false
                    )
                    streamSingleWav(wav, callback)
                }
                SukunSynthesisMode.DIRECT_TEXT_SUKUN -> {
                    val wav = backendBridge.synthesizeWordOrTextToWav(
                        text = processed.ttsText,
                        speechRate = effectiveConfig.speechRate,
                        pitch = effectiveConfig.pitch,
                        preferredEngine = enginePkg,
                        preferredVoiceName = effectiveConfig.preferredVoiceName,
                        trimSilence = false,
                        useCache = false
                    )
                    streamSingleWav(wav, callback)
                }
            }
        }
    }

    private suspend fun synthesizeClauseByClause(
        processed: SukunProcessResult,
        config: SukunConfig,
        enginePkg: String,
        callback: SynthesisCallback
    ) {
        var callbackStarted = false
        var activeSampleRate = 22050
        var activeChannels = 1
        var activeBits = 16

        for (clause in processed.clauseChunks) {
            if (isStopped) {
                if (callbackStarted) callback.done()
                return
            }

            val clauseWav = backendBridge.synthesizeWordOrTextToWav(
                text = clause.ttsText,
                speechRate = config.speechRate,
                pitch = config.pitch,
                preferredEngine = enginePkg,
                preferredVoiceName = config.preferredVoiceName,
                trimSilence = processed.clauseChunks.size > 1,
                useCache = false
            )

            if (clauseWav != null && clauseWav.pcmData.isNotEmpty()) {
                if (!callbackStarted) {
                    activeSampleRate = clauseWav.sampleRate
                    activeChannels = clauseWav.channels
                    activeBits = clauseWav.bitsPerSample
                    callback.start(
                        activeSampleRate,
                        AudioFormat.ENCODING_PCM_16BIT,
                        activeChannels
                    )
                    callbackStarted = true
                }

                writePcmChunks(clauseWav.pcmData, callback)

                if (!isStopped && clause.pauseAfterMs > 0) {
                    val silence = WavAudioProcessor.createSilencePcm(
                        durationMs = clause.pauseAfterMs,
                        sampleRate = activeSampleRate,
                        channels = activeChannels,
                        bitsPerSample = activeBits
                    )
                    writePcmChunks(silence, callback)
                }
            }
        }

        if (!callbackStarted) {
            callback.error()
        } else {
            callback.done()
        }
    }

    private suspend fun synthesizeWordByWord(
        processed: SukunProcessResult,
        config: SukunConfig,
        enginePkg: String,
        callback: SynthesisCallback
    ) {
        var callbackStarted = false
        var activeSampleRate = 22050
        var activeChannels = 1
        var activeBits = 16

        for (token in processed.tokens) {
            if (isStopped) {
                if (callbackStarted) callback.done()
                return
            }

            if (token.isWhitespace && !token.isPunctuation) {
                continue
            }

            if (token.isPunctuation) {
                if (callbackStarted && token.pauseAfterMs > 0) {
                    val silence = WavAudioProcessor.createSilencePcm(
                        durationMs = token.pauseAfterMs,
                        sampleRate = activeSampleRate,
                        channels = activeChannels,
                        bitsPerSample = activeBits
                    )
                    writePcmChunks(silence, callback)
                }
                continue
            }

            val wordWav = backendBridge.synthesizeWordOrTextToWav(
                text = token.ttsText,
                speechRate = config.speechRate,
                pitch = config.pitch,
                preferredEngine = enginePkg,
                preferredVoiceName = config.preferredVoiceName,
                trimSilence = true,
                useCache = true
            )

            if (wordWav != null && wordWav.pcmData.isNotEmpty()) {
                if (!callbackStarted) {
                    activeSampleRate = wordWav.sampleRate
                    activeChannels = wordWav.channels
                    activeBits = wordWav.bitsPerSample
                    callback.start(
                        activeSampleRate,
                        AudioFormat.ENCODING_PCM_16BIT,
                        activeChannels
                    )
                    callbackStarted = true
                }

                writePcmChunks(wordWav.pcmData, callback)

                if (!isStopped && config.wordPauseMs > 0) {
                    val gap = WavAudioProcessor.createSilencePcm(
                        durationMs = config.wordPauseMs,
                        sampleRate = activeSampleRate,
                        channels = activeChannels,
                        bitsPerSample = activeBits
                    )
                    writePcmChunks(gap, callback)
                }
            }
        }

        if (!callbackStarted) {
            callback.error()
        } else {
            callback.done()
        }
    }

    private fun streamSingleWav(wav: WavData?, callback: SynthesisCallback) {
        if (wav == null || wav.pcmData.isEmpty()) {
            callback.error()
            return
        }
        callback.start(wav.sampleRate, AudioFormat.ENCODING_PCM_16BIT, wav.channels)
        writePcmChunks(wav.pcmData, callback)
        callback.done()
    }

    private fun writePcmChunks(pcm: ByteArray, callback: SynthesisCallback) {
        if (pcm.isEmpty() || isStopped) return
        val maxBuf = callback.maxBufferSize.coerceAtLeast(1024)
        var offset = 0
        while (offset < pcm.size && !isStopped) {
            val chunkLen = minOf(maxBuf, pcm.size - offset)
            val result = callback.audioAvailable(pcm, offset, chunkLen)
            if (result != TextToSpeech.SUCCESS) {
                break
            }
            offset += chunkLen
        }
    }
}
