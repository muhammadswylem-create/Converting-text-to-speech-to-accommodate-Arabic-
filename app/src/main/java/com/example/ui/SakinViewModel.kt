package com.example.ui

import android.app.Application
import android.content.Context
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SakinSettingsRepository
import com.example.data.SampleTexts
import com.example.tts.ArabicSukunProcessor
import com.example.tts.BackendEngineStatus
import com.example.tts.BackendTtsBridge
import com.example.tts.PlaybackState
import com.example.tts.ProcessedToken
import com.example.tts.PunctuationVerbosity
import com.example.tts.SakinAudioPlayer
import com.example.tts.SukunConfig
import com.example.tts.SukunProcessResult
import com.example.tts.SukunScopeMode
import com.example.tts.SukunSynthesisMode
import com.example.tts.TaaMarbutaRule
import com.example.tts.TanwinRule
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SakinUiState(
    val inputText: String = SampleTexts.DEFAULT_TEXT,
    val config: SukunConfig = SukunConfig(),
    val processResult: SukunProcessResult = ArabicSukunProcessor.process(SampleTexts.DEFAULT_TEXT),
    val engineStatus: BackendEngineStatus? = null,
    val isCheckingEngines: Boolean = true,
    val isDefaultSystemEngine: Boolean = false,
    val playbackState: PlaybackState = PlaybackState.Idle,
    val hasExportableWav: Boolean = false,
    val selectedTokenForInspection: ProcessedToken? = null,
    val statusBannerMessage: String? = null
)

class SakinViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext: Context = application.applicationContext
    private val settingsRepo = SakinSettingsRepository(appContext)
    private val backendBridge = BackendTtsBridge(appContext)
    private val audioPlayer = SakinAudioPlayer(backendBridge)

    private val _inputText = MutableStateFlow(SampleTexts.DEFAULT_TEXT)
    private val _engineStatus = MutableStateFlow<BackendEngineStatus?>(null)
    private val _isCheckingEngines = MutableStateFlow(true)
    private val _isDefaultSystemEngine = MutableStateFlow(false)
    private val _selectedToken = MutableStateFlow<ProcessedToken?>(null)
    private val _statusBanner = MutableStateFlow<String?>(null)

    private var playJob: Job? = null

    val uiState: StateFlow<SakinUiState> = combine(
        _inputText,
        settingsRepo.configFlow,
        _engineStatus,
        _isCheckingEngines,
        _isDefaultSystemEngine,
        audioPlayer.playbackState,
        audioPlayer.lastExportableWav,
        _selectedToken,
        _statusBanner
    ) { values ->
        val text = values[0] as String
        val config = values[1] as SukunConfig
        val engineStatus = values[2] as BackendEngineStatus?
        val checking = values[3] as Boolean
        val isDefaultSys = values[4] as Boolean
        val playback = values[5] as PlaybackState
        val wavBytes = values[6] as ByteArray?
        val selectedToken = values[7] as ProcessedToken?
        val banner = values[8] as String?

        val processed = ArabicSukunProcessor.process(text, config)
        SakinUiState(
            inputText = text,
            config = config,
            processResult = processed,
            engineStatus = engineStatus,
            isCheckingEngines = checking,
            isDefaultSystemEngine = isDefaultSys,
            playbackState = playback,
            hasExportableWav = wavBytes != null && wavBytes.isNotEmpty(),
            selectedTokenForInspection = selectedToken,
            statusBannerMessage = banner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = SakinUiState()
    )

    init {
        viewModelScope.launch {
            val savedText = settingsRepo.lastStudioTextFlow.first()
            _inputText.value = savedText
        }
        refreshEngineStatus()
    }

    fun refreshEngineStatus() {
        viewModelScope.launch {
            _isCheckingEngines.value = true
            checkSystemDefaultEngine()
            val config = settingsRepo.getCurrentConfig()
            val status = backendBridge.discoverEngines(
                preferredEngine = config.preferredBackendEngine,
                preferredVoiceName = config.preferredVoiceName
            )
            _engineStatus.value = status
            _isCheckingEngines.value = false
        }
    }

    fun checkSystemDefaultEngine() {
        val currentDefault = try {
            Settings.Secure.getString(appContext.contentResolver, "tts_default_synth")
        } catch (_: Throwable) {
            null
        }
        _isDefaultSystemEngine.value = (currentDefault == appContext.packageName)
    }

    fun updateInputText(newText: String) {
        _inputText.value = newText
        _selectedToken.value = null
        viewModelScope.launch {
            settingsRepo.saveLastStudioText(newText)
        }
    }

    fun applyPresetText(text: String) {
        updateInputText(text)
    }

    fun clearInputText() {
        updateInputText("")
    }

    fun inspectToken(token: ProcessedToken) {
        _selectedToken.value = token
    }

    fun speakAll() {
        val currentState = uiState.value
        if (currentState.inputText.isBlank()) {
            _statusBanner.value = "اكتب نصاً عربياً أولاً لتشغيل النطق."
            return
        }
        val enginePkg = currentState.engineStatus?.activeEnginePackage
            ?: currentState.config.preferredBackendEngine

        playJob?.cancel()
        _statusBanner.value = null
        playJob = viewModelScope.launch {
            audioPlayer.play(
                processResult = currentState.processResult,
                config = currentState.config,
                enginePackage = enginePkg
            )
        }
    }

    fun speakSingleToken(token: ProcessedToken) {
        if (!token.isArabicWord && token.transformed.isBlank()) return
        _selectedToken.value = token
        val currentState = uiState.value
        val enginePkg = currentState.engineStatus?.activeEnginePackage
            ?: currentState.config.preferredBackendEngine
        val singleResult = SukunProcessResult(
            originalText = token.original,
            processedText = token.transformed,
            ssmlText = "<speak>${token.transformed}</speak>",
            tokens = listOf(token),
            clauseChunks = emptyList(),
            arabicWordCount = if (token.isArabicWord) 1 else 0,
            sukunModifiedCount = 0,
            preservedWaslCount = 0,
            isInputSsml = false,
            ttsText = token.ttsText,
            ttsSsmlText = "<speak>${token.ttsText}</speak>"
        )

        playJob?.cancel()
        playJob = viewModelScope.launch {
            audioPlayer.play(
                processResult = singleResult,
                config = currentState.config.copy(synthesisMode = SukunSynthesisMode.DIRECT_TEXT_SUKUN),
                enginePackage = enginePkg
            )
        }
    }

    fun stopSpeaking() {
        playJob?.cancel()
        audioPlayer.stop()
    }

    fun getExportableWavBytes(): ByteArray? = audioPlayer.lastExportableWav.value

    fun dismissBanner() {
        _statusBanner.value = null
    }

    fun showBanner(msg: String) {
        _statusBanner.value = msg
    }

    fun setSukunScopeMode(mode: SukunScopeMode) {
        _selectedToken.value = null
        viewModelScope.launch {
            settingsRepo.updateConfig { it.copy(sukunScopeMode = mode) }
        }
    }

    fun setSynthesisMode(mode: SukunSynthesisMode) {
        viewModelScope.launch {
            settingsRepo.updateConfig { it.copy(synthesisMode = mode) }
        }
    }

    fun setPunctuationVerbosity(verbosity: PunctuationVerbosity) {
        _selectedToken.value = null
        viewModelScope.launch {
            settingsRepo.updateConfig { it.copy(punctuationVerbosity = verbosity) }
        }
    }

    fun setTaaMarbutaRule(rule: TaaMarbutaRule) {
        viewModelScope.launch {
            settingsRepo.updateConfig { it.copy(taaMarbutaRule = rule) }
        }
    }

    fun setTanwinRule(rule: TanwinRule) {
        viewModelScope.launch {
            settingsRepo.updateConfig { it.copy(tanwinRule = rule) }
        }
    }

    fun setForceSukunOnWawYa(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.updateConfig { it.copy(forceSukunOnWawYa = enabled) }
        }
    }

    fun setSpeechRate(rate: Float) {
        viewModelScope.launch {
            settingsRepo.updateConfig { it.copy(speechRate = rate) }
        }
    }

    fun setPitch(pitch: Float) {
        viewModelScope.launch {
            settingsRepo.updateConfig { it.copy(pitch = pitch) }
        }
    }

    fun setWordPauseMs(pauseMs: Int) {
        viewModelScope.launch {
            settingsRepo.updateConfig { it.copy(wordPauseMs = pauseMs) }
        }
    }

    fun setPunctuationPauseMs(pauseMs: Int) {
        viewModelScope.launch {
            settingsRepo.updateConfig { it.copy(punctuationPauseMs = pauseMs) }
        }
    }

    fun setPreferredBackendEngine(packageName: String) {
        viewModelScope.launch {
            settingsRepo.updateConfig {
                it.copy(
                    preferredBackendEngine = packageName,
                    preferredVoiceName = ""
                )
            }
            backendBridge.clearCache()
            refreshEngineStatus()
        }
    }

    fun setPreferredVoice(voiceName: String) {
        viewModelScope.launch {
            settingsRepo.updateConfig { it.copy(preferredVoiceName = voiceName) }
            backendBridge.clearCache()
            refreshEngineStatus()
        }
    }

    fun previewVoice(voiceName: String) {
        val currentState = uiState.value
        val enginePkg = currentState.engineStatus?.activeEnginePackage
            ?: currentState.config.preferredBackendEngine
        val previewConfig = currentState.config.copy(
            preferredVoiceName = voiceName,
            synthesisMode = SukunSynthesisMode.DIRECT_TEXT_SUKUN
        )
        val previewResult = ArabicSukunProcessor.process(
            "مرحباً، هذا نموذجٌ لنُطقِ العربيةِ بتسكينِ الأواخرِ.",
            previewConfig
        )
        playJob?.cancel()
        _statusBanner.value = null
        playJob = viewModelScope.launch {
            settingsRepo.updateConfig { it.copy(preferredVoiceName = voiceName) }
            backendBridge.clearCache()
            audioPlayer.play(
                processResult = previewResult,
                config = previewConfig,
                enginePackage = enginePkg
            )
            refreshEngineStatus()
        }
    }

    fun clearAudioCache() {
        backendBridge.clearCache()
        _statusBanner.value = "تم مسح ذاكرة الكلمات المؤقتة بنجاح."
    }

    override fun onCleared() {
        audioPlayer.stop()
        backendBridge.shutdown()
        super.onCleared()
    }
}
