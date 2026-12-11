package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.SettingsApplications
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.tts.PunctuationVerbosity
import com.example.tts.SukunScopeMode
import com.example.tts.SukunSynthesisMode
import com.example.tts.TaaMarbutaRule
import com.example.tts.TanwinRule
import com.example.ui.SakinUiState
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    uiState: SakinUiState,
    onSetSukunScopeMode: (SukunScopeMode) -> Unit,
    onSetSynthesisMode: (SukunSynthesisMode) -> Unit,
    onSetPunctuationVerbosity: (PunctuationVerbosity) -> Unit,
    onSetTaaMarbutaRule: (TaaMarbutaRule) -> Unit,
    onSetTanwinRule: (TanwinRule) -> Unit,
    onSetForceSukunOnWawYa: (Boolean) -> Unit,
    onSetSpeechRate: (Float) -> Unit,
    onSetPitch: (Float) -> Unit,
    onSetWordPauseMs: (Int) -> Unit,
    onSetPunctuationPauseMs: (Int) -> Unit,
    onSelectBackendEngine: (String) -> Unit,
    onSelectVoice: (String) -> Unit,
    onPreviewVoice: (String) -> Unit,
    onClearCache: () -> Unit,
    onOpenSystemTtsSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val config = uiState.config

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Surface(
                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(28.dp)
                    )
                    Column {
                        Text(
                            text = "إعدادات محرك نُطق سكون",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "تسري هذه الإعدادات على الاستوديو وعلى خدمة محرك النطق على مستوى النظام بالكامل.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }

        // Sukun Scope Mode
        item {
            SettingsCard(title = "نطاق التسكين (في الوصل والوقف أم عند الوقف فقط)") {
                SukunScopeMode.entries.forEach { scopeMode ->
                    SelectableOptionRow(
                        selected = config.sukunScopeMode == scopeMode,
                        title = scopeMode.titleAr,
                        subtitle = scopeMode.subtitleAr,
                        onClick = { onSetSukunScopeMode(scopeMode) },
                        testTag = "settings_scope_${scopeMode.id}"
                    )
                }
            }
        }

        // Synthesis Mode
        item {
            SettingsCard(title = "استراتيجية النطق بالتسكين") {
                SukunSynthesisMode.entries.forEach { mode ->
                    SelectableOptionRow(
                        selected = config.synthesisMode == mode,
                        title = mode.titleAr,
                        subtitle = mode.subtitleAr,
                        onClick = { onSetSynthesisMode(mode) },
                        testTag = "mode_${mode.id}"
                    )
                }
            }
        }

        // Punctuation Verbosity (TalkBack-compatible Some / Most / All)
        item {
            SettingsCard(title = "مستوى نطق علامات الترقيم والرموز (مثل TalkBack)") {
                PunctuationVerbosity.entries.forEach { level ->
                    SelectableOptionRow(
                        selected = config.punctuationVerbosity == level,
                        title = level.titleAr,
                        subtitle = level.subtitleAr,
                        onClick = { onSetPunctuationVerbosity(level) },
                        testTag = "punct_verbosity_${level.id}"
                    )
                }
            }
        }

        // Speed, Pitch, and Pauses
        item {
            SettingsCard(title = "السرعة والنبرة وأزمنة السكتات") {
                SliderSettingRow(
                    label = "سرعة القراءة",
                    valueText = String.format("%.2fx", config.speechRate),
                    value = config.speechRate,
                    valueRange = 0.5f..2.0f,
                    onValueChange = onSetSpeechRate,
                    testTag = "slider_speech_rate"
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                SliderSettingRow(
                    label = "طبقة الصوت",
                    valueText = String.format("%.2fx", config.pitch),
                    value = config.pitch,
                    valueRange = 0.6f..1.6f,
                    onValueChange = onSetPitch,
                    testTag = "slider_pitch"
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                SliderSettingRow(
                    label = "سكتة الوصل بين الكلمات (الوضع القطعي)",
                    valueText = "${config.wordPauseMs} مللي ثانية",
                    value = config.wordPauseMs.toFloat(),
                    valueRange = 0f..300f,
                    onValueChange = { onSetWordPauseMs(it.roundToInt()) },
                    testTag = "slider_word_pause"
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                SliderSettingRow(
                    label = "سكتة علامات الترقيم (الوقف)",
                    valueText = "${config.punctuationPauseMs} مللي ثانية",
                    value = config.punctuationPauseMs.toFloat(),
                    valueRange = 100f..700f,
                    onValueChange = { onSetPunctuationPauseMs(it.roundToInt()) },
                    testTag = "slider_punctuation_pause"
                )
            }
        }

        // Linguistic rules
        item {
            SettingsCard(title = "قواعد التسكين اللغوية") {
                Text(
                    text = "قاعدة التاء المربوطة (ة)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                TaaMarbutaRule.entries.forEach { rule ->
                    SelectableOptionRow(
                        selected = config.taaMarbutaRule == rule,
                        title = rule.titleAr,
                        subtitle = rule.exampleAr,
                        onClick = { onSetTaaMarbutaRule(rule) },
                        testTag = "taa_rule_${rule.id}"
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 6.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                )

                Text(
                    text = "قاعدة التنوين",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                TanwinRule.entries.forEach { rule ->
                    SelectableOptionRow(
                        selected = config.tanwinRule == rule,
                        title = rule.titleAr,
                        subtitle = rule.exampleAr,
                        onClick = { onSetTanwinRule(rule) },
                        testTag = "tanwin_rule_${rule.id}"
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 6.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSetForceSukunOnWawYa(!config.forceSukunOnWawYa) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "سكون صريح على (و / ي) في آخر الكلمة",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "عند التفعيل، يضع سكوناً حتى على الواو والياء المدّية غير المشكولة",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = config.forceSukunOnWawYa,
                        onCheckedChange = onSetForceSukunOnWawYa,
                        modifier = Modifier.testTag("switch_force_waw_ya")
                    )
                }
            }
        }

        // Arabic Voices supported by active backend engine (Google TTS etc.)
        item {
            SettingsCard(title = "أصوات جوجل العربية المدعومة") {
                val voices = uiState.engineStatus?.arabicVoices.orEmpty()
                val activeVoice = config.preferredVoiceName.ifBlank {
                    uiState.engineStatus?.activeVoiceName.orEmpty()
                }

                if (voices.isEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RecordVoiceOver,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "لم يتم العثور على أصوات عربية إضافية في المحرك المحدد حالياً. تأكد من تثبيت حزمة الأصوات العربية في إعدادات TTS بالنظام.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Text(
                        text = "اختر الصوت العربي المفضل واضغط على زر التشغيل لتجربته فوراً (${voices.size} أصوات متاحة):",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    voices.forEach { voice ->
                        val isSelected = activeVoice == voice.name ||
                            (config.preferredVoiceName.isBlank() && uiState.engineStatus?.activeVoiceName == voice.name)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            },
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectVoice(voice.name) }
                                .testTag("voice_${voice.name}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = { onSelectVoice(voice.name) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = voice.displayNameAr,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${voice.qualityLabelAr} • ${voice.name}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                FilledTonalIconButton(
                                    onClick = { onPreviewVoice(voice.name) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("preview_voice_${voice.name}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "تجربة ${voice.displayNameAr}"
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Backend TTS engine & system integration
        item {
            SettingsCard(title = "المحرك الأساسي والتكامل مع النظام") {
                val engines = uiState.engineStatus?.engines.orEmpty()
                if (engines.isEmpty()) {
                    Text(
                        text = "لم يتم رصد محركات نطق إضافية غير محرك النظام الافتراضي.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    engines.forEach { eng ->
                        SelectableOptionRow(
                            selected = config.preferredBackendEngine == eng.packageName ||
                                (uiState.engineStatus?.activeEnginePackage == eng.packageName &&
                                    engines.none { it.packageName == config.preferredBackendEngine }),
                            title = if (eng.isGoogleTts) "${eng.label} (مُوصى به)" else eng.label,
                            subtitle = eng.packageName,
                            onClick = { onSelectBackendEngine(eng.packageName) },
                            testTag = "backend_${eng.packageName}"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onOpenSystemTtsSettings,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("settings_open_system_tts"),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SettingsApplications,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("إعدادات TTS بالنظام")
                    }

                    OutlinedButton(
                        onClick = onClearCache,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("clear_cache_button"),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = "مسح الذاكرة المؤقتة",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("مسح الكاش")
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    ElevatedCard(
        modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

@Composable
private fun SelectableOptionRow(
    selected: Boolean,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RadioButton(
                selected = selected,
                onClick = onClick,
                modifier = Modifier.minimumInteractiveComponentSize()
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SliderSettingRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier.fillMaxWidth().testTag(testTag)
        )
    }
}
