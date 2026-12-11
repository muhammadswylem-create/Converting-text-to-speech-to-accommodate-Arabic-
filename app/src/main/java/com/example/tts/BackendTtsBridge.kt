package com.example.tts

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.LruCache
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

data class InstalledTtsEngine(
    val packageName: String,
    val label: String,
    val isGoogleTts: Boolean
)

data class InstalledArabicVoice(
    val name: String,
    val displayNameAr: String,
    val localeTag: String,
    val isNetworkRequired: Boolean,
    val isInstalled: Boolean,
    val qualityLabelAr: String
)

data class BackendEngineStatus(
    val engines: List<InstalledTtsEngine>,
    val activeEnginePackage: String?,
    val activeEngineLabel: String?,
    val arabicVoices: List<InstalledArabicVoice> = emptyList(),
    val activeVoiceName: String? = null,
    val isArabicSupported: Boolean,
    val availabilityCode: Int,
    val errorMessage: String? = null
)

class BackendTtsBridge(private val context: Context) {

    private val mutex = Mutex()
    private var tts: TextToSpeech? = null
    private var currentEnginePkg: String? = null
    private var currentVoiceName: String? = null
    private var currentSpeechRate: Float = -1f
    private var currentPitch: Float = -1f
    private var initDeferred: CompletableDeferred<Boolean>? = null

    private val pendingUtterances = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
    private val wordWavCache = LruCache<String, WavData>(220)

    suspend fun resolveActiveEnginePackage(
        preferredEngine: String,
        preferredVoiceName: String = ""
    ): String? {
        val cachedPkg = currentEnginePkg
        if (tts != null && !cachedPkg.isNullOrBlank() && (preferredEngine.isBlank() || cachedPkg == preferredEngine)) {
            if (ensureInitialized(cachedPkg, preferredVoiceName)) {
                return cachedPkg
            }
        }
        return discoverEngines(preferredEngine, preferredVoiceName).activeEnginePackage
    }

    suspend fun discoverEngines(
        preferredEngine: String,
        preferredVoiceName: String = ""
    ): BackendEngineStatus = withContext(Dispatchers.Main) {
        val selfPkg = context.packageName

        try {
            val pm = context.packageManager
            val intent = android.content.Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE)
            @Suppress("DEPRECATION")
            val resolveInfos = pm.queryIntentServices(intent, 0)

            val allEngines = resolveInfos
                .mapNotNull { info ->
                    val pkg = info.serviceInfo?.packageName ?: return@mapNotNull null
                    if (pkg == selfPkg) return@mapNotNull null
                    val label = info.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
                    InstalledTtsEngine(
                        packageName = pkg,
                        label = label,
                        isGoogleTts = pkg == GOOGLE_TTS_PACKAGE
                    )
                }
                .distinctBy { it.packageName }
                .sortedByDescending { it.isGoogleTts }

            val chosen = allEngines.firstOrNull { it.packageName == preferredEngine }
                ?: allEngines.firstOrNull { it.isGoogleTts }
                ?: allEngines.firstOrNull()

            if (chosen == null) {
                return@withContext BackendEngineStatus(
                    engines = emptyList(),
                    activeEnginePackage = null,
                    activeEngineLabel = null,
                    arabicVoices = emptyList(),
                    activeVoiceName = null,
                    isArabicSupported = false,
                    availabilityCode = TextToSpeech.LANG_NOT_SUPPORTED,
                    errorMessage = "لم يتم العثور على محرك نطق أساسي (مثل محرك جوجل) على هذا الجهاز."
                )
            }

            val ready = ensureInitialized(chosen.packageName, preferredVoiceName)
            val availability = if (ready) {
                checkArabicAvailability()
            } else {
                TextToSpeech.LANG_NOT_SUPPORTED
            }

            val voices = if (ready) extractArabicVoices(tts) else emptyList()
            val activeVoice = tts?.voice?.name ?: currentVoiceName

            val isSupported = availability >= TextToSpeech.LANG_AVAILABLE || voices.isNotEmpty()
            val errorMsg = when {
                !ready -> "تعذر تشغيل محرك النطق الأساسي (${chosen.label})."
                !isSupported && availability == TextToSpeech.LANG_MISSING_DATA ->
                    "بيانات الصوت العربي غير مكتملة في ${chosen.label}. يُرجى تنزيل حزمة الصوت العربي من إعدادات النظام."
                !isSupported && availability == TextToSpeech.LANG_NOT_SUPPORTED ->
                    "المحرك (${chosen.label}) لا يدعم اللغة العربية حالياً."
                else -> null
            }

            BackendEngineStatus(
                engines = allEngines,
                activeEnginePackage = chosen.packageName,
                activeEngineLabel = chosen.label,
                arabicVoices = voices,
                activeVoiceName = activeVoice,
                isArabicSupported = isSupported,
                availabilityCode = availability,
                errorMessage = errorMsg
            )
        } catch (t: Throwable) {
            BackendEngineStatus(
                engines = emptyList(),
                activeEnginePackage = null,
                activeEngineLabel = null,
                arabicVoices = emptyList(),
                activeVoiceName = null,
                isArabicSupported = false,
                availabilityCode = TextToSpeech.LANG_NOT_SUPPORTED,
                errorMessage = t.localizedMessage ?: "خطأ في تهيئة محرك النطق"
            )
        }
    }

    suspend fun ensureInitialized(
        preferredEngine: String,
        preferredVoiceName: String = ""
    ): Boolean = mutex.withLock {
        val existing = tts
        if (existing != null && currentEnginePkg == preferredEngine) {
            if (preferredVoiceName != currentVoiceName) {
                withContext(Dispatchers.Main) {
                    applyPreferredVoice(existing, preferredVoiceName)
                }
            }
            return true
        }

        shutdownInternal()

        val deferred = CompletableDeferred<Boolean>()
        initDeferred = deferred

        val selfPkg = context.packageName
        val targetEngine = if (preferredEngine == selfPkg || preferredEngine.isBlank()) null else preferredEngine

        val instance = withContext(Dispatchers.Main) {
            if (targetEngine != null) {
                TextToSpeech(context.applicationContext, { status ->
                    deferred.complete(status == TextToSpeech.SUCCESS)
                }, targetEngine)
            } else {
                TextToSpeech(context.applicationContext) { status ->
                    deferred.complete(status == TextToSpeech.SUCCESS)
                }
            }
        }

        val ok = withTimeoutOrNull(5000L) { deferred.await() } ?: false
        if (!ok) {
            withContext(Dispatchers.Main) {
                instance.shutdown()
            }
            return false
        }

        instance.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}

            override fun onDone(utteranceId: String?) {
                utteranceId?.let { pendingUtterances.remove(it)?.complete(true) }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                utteranceId?.let { pendingUtterances.remove(it)?.complete(false) }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                utteranceId?.let { pendingUtterances.remove(it)?.complete(false) }
            }
        })

        withContext(Dispatchers.Main) {
            // Configure best Arabic locale available on the backend engine first
            val arLocales = listOf(
                Locale("ar", "SA"),
                Locale("ar", "EG"),
                Locale("ar")
            )
            for (loc in arLocales) {
                val res = instance.isLanguageAvailable(loc)
                if (res >= TextToSpeech.LANG_AVAILABLE) {
                    instance.language = loc
                    break
                }
            }
            applyPreferredVoice(instance, preferredVoiceName)
        }

        tts = instance
        currentEnginePkg = targetEngine ?: instance.defaultEngine
        return true
    }

    private fun applyPreferredVoice(instance: TextToSpeech, preferredVoiceName: String) {
        try {
            val allVoices = instance.voices.orEmpty()
            val arabicVoices = allVoices.filter { isArabicVoice(it) }
            if (preferredVoiceName.isNotBlank()) {
                val matched = arabicVoices.firstOrNull { it.name == preferredVoiceName }
                    ?: allVoices.firstOrNull { it.name == preferredVoiceName }
                if (matched != null) {
                    instance.voice = matched
                    currentVoiceName = matched.name
                    return
                }
            }
            // If no explicit voice selected, keep engine's default Arabic voice or pick best installed
            val defaultVoice = instance.voice?.takeIf { isArabicVoice(it) }
                ?: arabicVoices.firstOrNull { isVoiceInstalled(it) && !it.isNetworkConnectionRequired }
                ?: arabicVoices.firstOrNull { isVoiceInstalled(it) }
                ?: arabicVoices.firstOrNull()
            if (defaultVoice != null) {
                instance.voice = defaultVoice
                currentVoiceName = defaultVoice.name
            } else {
                currentVoiceName = ""
            }
        } catch (_: Throwable) {
            currentVoiceName = ""
        }
    }

    private fun extractArabicVoices(instance: TextToSpeech?): List<InstalledArabicVoice> {
        if (instance == null) return emptyList()
        return try {
            val raw = instance.voices.orEmpty()
                .filter { isArabicVoice(it) }
                .sortedWith(
                    compareByDescending<Voice> { isVoiceInstalled(it) }
                        .thenBy { it.isNetworkConnectionRequired }
                        .thenByDescending { it.quality }
                        .thenBy { it.name }
                )

            raw.mapIndexed { idx, voice ->
                val installed = isVoiceInstalled(voice)
                val shortCode = extractVoiceShortCode(voice.name)
                val region = formatArabicRegion(voice.locale)
                val qualityLabel = when {
                    voice.quality >= Voice.QUALITY_VERY_HIGH -> "جودة فائقة"
                    voice.quality >= Voice.QUALITY_HIGH -> "جودة عالية"
                    else -> "جودة قياسية"
                }
                val connLabel = when {
                    !installed -> "غير محمّل"
                    voice.isNetworkConnectionRequired -> "متصل"
                    else -> "محلي"
                }
                InstalledArabicVoice(
                    name = voice.name,
                    displayNameAr = "صوت ${idx + 1} ($shortCode) • $region",
                    localeTag = voice.locale?.toLanguageTag() ?: "ar",
                    isNetworkRequired = voice.isNetworkConnectionRequired,
                    isInstalled = installed,
                    qualityLabelAr = "$qualityLabel • $connLabel"
                )
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun isArabicVoice(voice: Voice): Boolean {
        val lang = voice.locale?.language?.lowercase(Locale.ROOT) ?: return false
        return lang == "ar" || lang == "ara"
    }

    private fun isVoiceInstalled(voice: Voice): Boolean {
        val features = voice.features ?: return true
        return !features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
    }

    private fun extractVoiceShortCode(voiceName: String): String {
        val parts = voiceName.split('-').filter {
            it.isNotBlank() &&
                !it.equals("ar", ignoreCase = true) &&
                !it.equals("xa", ignoreCase = true) &&
                !it.equals("x", ignoreCase = true) &&
                !it.equals("local", ignoreCase = true) &&
                !it.equals("network", ignoreCase = true) &&
                !it.equals("language", ignoreCase = true)
        }
        return parts.lastOrNull()?.uppercase(Locale.ROOT) ?: voiceName.take(8)
    }

    private fun formatArabicRegion(locale: Locale?): String {
        if (locale == null) return "العربية"
        val country = locale.country.uppercase(Locale.ROOT)
        if (country.isBlank() || country == "XA") return "الفصحى الدولية"
        val display = locale.getDisplayCountry(Locale("ar"))
        return if (display.isNotBlank()) display else country
    }

    private fun checkArabicAvailability(): Int {
        val instance = tts ?: return TextToSpeech.LANG_NOT_SUPPORTED
        val arLocales = listOf(Locale("ar", "SA"), Locale("ar", "EG"), Locale("ar"))
        var best = TextToSpeech.LANG_NOT_SUPPORTED
        for (loc in arLocales) {
            val res = instance.isLanguageAvailable(loc)
            if (res > best) best = res
        }
        return best
    }

    suspend fun synthesizeWordOrTextToWav(
        text: String,
        speechRate: Float,
        pitch: Float,
        preferredEngine: String,
        preferredVoiceName: String = "",
        trimSilence: Boolean,
        useCache: Boolean
    ): WavData? {
        val trimmedText = text.trim()
        if (trimmedText.isEmpty()) return null

        if (!ensureInitialized(preferredEngine, preferredVoiceName)) return null
        val engine = tts ?: return null
        val activeVoice = currentVoiceName ?: engine.voice?.name ?: ""

        val cacheKey = "${preferredEngine}|${activeVoice}|${speechRate}|${pitch}|${trimSilence}|$trimmedText"
        if (useCache) {
            wordWavCache.get(cacheKey)?.let { return it }
        }

        val tempFile = withContext(Dispatchers.IO) {
            File.createTempFile("sakin_utt_", ".wav", context.cacheDir)
        }

        return try {
            val utteranceId = UUID.randomUUID().toString()
            val doneDeferred = CompletableDeferred<Boolean>()
            pendingUtterances[utteranceId] = doneDeferred

            val targetRate = speechRate.coerceIn(0.4f, 2.5f)
            val targetPitch = pitch.coerceIn(0.5f, 2.0f)
            if (currentSpeechRate != targetRate || currentPitch != targetPitch) {
                withContext(Dispatchers.Main) {
                    engine.setSpeechRate(targetRate)
                    engine.setPitch(targetPitch)
                }
                currentSpeechRate = targetRate
                currentPitch = targetPitch
            }

            val params = Bundle()
            val enqueueStatus = engine.synthesizeToFile(trimmedText, params, tempFile, utteranceId)
            if (enqueueStatus != TextToSpeech.SUCCESS) {
                pendingUtterances.remove(utteranceId)
                return null
            }

            val completed = withTimeoutOrNull(15000L) {
                suspendCancellableCoroutine<Boolean> { cont ->
                    doneDeferred.invokeOnCompletion { throwable ->
                        if (throwable == null && cont.isActive) {
                            cont.resume(doneDeferred.getCompleted())
                        } else if (cont.isActive) {
                            cont.resume(false)
                        }
                    }
                    cont.invokeOnCancellation {
                        pendingUtterances.remove(utteranceId)
                    }
                }
            } ?: false

            if (!completed || !tempFile.exists() || tempFile.length() <= 44L) {
                return null
            }

            val rawBytes = withContext(Dispatchers.IO) { tempFile.readBytes() }
            val parsed = WavAudioProcessor.parseWav(rawBytes) ?: return null
            val finalWav = if (trimSilence) {
                WavAudioProcessor.trimSilenceAndFade(parsed)
            } else {
                parsed
            }

            if (useCache && trimmedText.length <= 48 && finalWav.pcmData.size >= 800) {
                wordWavCache.put(cacheKey, finalWav)
            }
            finalWav
        } finally {
            withContext(Dispatchers.IO) {
                tempFile.delete()
            }
        }
    }

    fun stopBackend() {
        tts?.stop()
        pendingUtterances.values.forEach { it.complete(false) }
        pendingUtterances.clear()
    }

    fun clearCache() {
        wordWavCache.evictAll()
    }

    fun shutdown() {
        shutdownInternal()
    }

    private fun shutdownInternal() {
        pendingUtterances.values.forEach { it.complete(false) }
        pendingUtterances.clear()
        tts?.stop()
        tts?.shutdown()
        tts = null
        currentEnginePkg = null
        currentVoiceName = null
        currentSpeechRate = -1f
        currentPitch = -1f
    }

    companion object {
        const val GOOGLE_TTS_PACKAGE = "com.google.android.tts"
    }
}
