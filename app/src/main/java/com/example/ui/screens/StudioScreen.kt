package com.example.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsApplications
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.SampleTexts
import com.example.tts.EndingTransformationType
import com.example.tts.InstalledArabicVoice
import com.example.tts.PlaybackState
import com.example.tts.ProcessedToken
import com.example.tts.PunctuationVerbosity
import com.example.tts.SukunScopeMode
import com.example.ui.SakinUiState
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.GoldBright
import com.example.ui.theme.SuccessGreen

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun StudioScreen(
    uiState: SakinUiState,
    onTextChange: (String) -> Unit,
    onSelectPreset: (String) -> Unit,
    onClearText: () -> Unit,
    onSetSukunScopeMode: (SukunScopeMode) -> Unit,
    onSetPunctuationVerbosity: (PunctuationVerbosity) -> Unit,
    onSelectVoice: (String) -> Unit,
    onPreviewVoice: (String) -> Unit,
    onSpeakAll: () -> Unit,
    onStopSpeaking: () -> Unit,
    onSpeakToken: (ProcessedToken) -> Unit,
    onExportWav: () -> Unit,
    onOpenSystemTtsSettings: () -> Unit,
    onRefreshEngines: () -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isPlayingOrPreparing =
        uiState.playbackState is PlaybackState.Playing || uiState.playbackState is PlaybackState.Preparing
    var showVoiceSheet by remember { mutableStateOf(false) }

    if (showVoiceSheet) {
        ArabicVoicePickerBottomSheet(
            voices = uiState.engineStatus?.arabicVoices.orEmpty(),
            activeVoiceName = uiState.config.preferredVoiceName.ifBlank {
                uiState.engineStatus?.activeVoiceName.orEmpty()
            },
            onSelectVoice = { name ->
                onSelectVoice(name)
                showVoiceSheet = false
            },
            onPreviewVoice = onPreviewVoice,
            onDismiss = { showVoiceSheet = false }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Box(modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                HeroEngineCard(
                    uiState = uiState,
                    onOpenSystemTtsSettings = onOpenSystemTtsSettings,
                    onRefreshEngines = onRefreshEngines
                )
            }
        }

        if (uiState.statusBannerMessage != null || uiState.playbackState is PlaybackState.Error) {
            item {
                val msg = (uiState.playbackState as? PlaybackState.Error)?.message
                    ?: uiState.statusBannerMessage.orEmpty()
                Surface(
                    modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = "تنبيه",
                            tint = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onDismissBanner,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Clear,
                                contentDescription = "إغلاق التنبيه",
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }

        item {
            SukunScopeSwitcherCard(
                selectedMode = uiState.config.sukunScopeMode,
                onSelectMode = onSetSukunScopeMode,
                selectedPunctuationVerbosity = uiState.config.punctuationVerbosity,
                onSelectPunctuationVerbosity = onSetPunctuationVerbosity,
                voices = uiState.engineStatus?.arabicVoices.orEmpty(),
                activeVoiceName = uiState.config.preferredVoiceName.ifBlank {
                    uiState.engineStatus?.activeVoiceName.orEmpty()
                },
                onOpenVoicePicker = { showVoiceSheet = true },
                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()
            )
        }

        item {
            Column(
                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "نماذج سريعة للاختبار",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(SampleTexts.PRESETS, key = { it.id }) { preset ->
                        AssistChip(
                            onClick = { onSelectPreset(preset.text) },
                            label = {
                                Text(
                                    text = preset.titleAr,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.AutoFixHigh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("preset_chip_${preset.id}")
                        )
                    }
                }
            }
        }

        item {
            ElevatedCard(
                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "النص العربي المراد نطقه",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "سواء كان النص مشكولاً أو غير مشكول، سيتم تسكين آخر كل كلمة",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                                    if (!clip.isNullOrBlank()) {
                                        onTextChange(clip)
                                    }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("paste_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentPaste,
                                    contentDescription = "لصق من الحافظة"
                                )
                            }
                            if (uiState.inputText.isNotEmpty()) {
                                IconButton(
                                    onClick = onClearText,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("clear_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Clear,
                                        contentDescription = "مسح النص"
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = uiState.inputText,
                        onValueChange = onTextChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("arabic_input_field"),
                        minLines = 3,
                        maxLines = 7,
                        textStyle = TextStyle(
                            fontFamily = AmiriFontFamily,
                            fontSize = 21.sp,
                            lineHeight = 34.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        placeholder = {
                            Text(
                                text = "أدخل النص العربي هنا لتجربة النطق بالتسكين...",
                                style = MaterialTheme.typography.bodyLarge
                            )
                        },
                        shape = MaterialTheme.shapes.medium,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatBadge(
                                label = "${uiState.processResult.arabicWordCount} كلمة"
                            )
                            StatBadge(
                                label = "${uiState.processResult.sukunModifiedCount} مسكّنة",
                                isAccent = true
                            )
                            if (uiState.config.sukunScopeMode == SukunScopeMode.PAUSE_ONLY_PRESERVE_WASL) {
                                StatBadge(
                                    label = "${uiState.processResult.preservedWaslCount} بالتشكيل (وصل)"
                                )
                            }
                        }
                        Text(
                            text = uiState.config.sukunScopeMode.shortTitleAr,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    AnimatedVisibility(visible = isPlayingOrPreparing) {
                        val progress = when (val p = uiState.playbackState) {
                            is PlaybackState.Preparing -> p.progress
                            is PlaybackState.Playing -> p.progress
                            else -> 0f
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (uiState.playbackState is PlaybackState.Preparing) {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth().clip(CircleShape)
                                )
                                Text(
                                    text = "جارٍ تجهيز النطق الساكن...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                LinearProgressIndicator(
                                    progress = { progress.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().clip(CircleShape)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { if (isPlayingOrPreparing) onStopSpeaking() else onSpeakAll() },
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .testTag(if (isPlayingOrPreparing) "stop_button" else "speak_button"),
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isPlayingOrPreparing) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                        ) {
                            Icon(
                                imageVector = if (isPlayingOrPreparing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlayingOrPreparing) "إيقاف النطق" else "تشغيل النطق"
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    isPlayingOrPreparing -> "إيقاف القراءة"
                                    uiState.config.sukunScopeMode == SukunScopeMode.PAUSE_ONLY_PRESERVE_WASL ->
                                        "نطق بالتشكيل وسكون الوقف"
                                    else -> "نطق بتسكين الأواخر"
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        FilledTonalButton(
                            onClick = onExportWav,
                            enabled = uiState.hasExportableWav && !isPlayingOrPreparing,
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("export_wav_button"),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "حفظ ملف الصوت WAV"
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "حفظ WAV",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }

        item {
            SukunLiveInspectorCard(
                uiState = uiState,
                onSpeakToken = onSpeakToken
            )
        }

        item {
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun HeroEngineCard(
    uiState: SakinUiState,
    onOpenSystemTtsSettings: () -> Unit,
    onRefreshEngines: () -> Unit
) {
    val engineStatus = uiState.engineStatus
    Card(
        shape = MaterialTheme.shapes.large,
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_sakin_banner),
                contentDescription = "خلفية محرك نطق سكون",
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xCC062425),
                                Color(0xEB083334)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = GoldBright.copy(alpha = 0.2f),
                            border = BorderStroke(1.dp, GoldBright.copy(alpha = 0.55f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = GoldBright,
                                modifier = Modifier.padding(10.dp).size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "محرك نُطق سكون",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White
                            )
                            Text(
                                text = "تسكين أواخر الكلمات في الوصل والوقف",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFD2E5E4)
                            )
                        }
                    }

                    IconButton(
                        onClick = onRefreshEngines,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("refresh_engines_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "تحديث حالة المحرك",
                            tint = Color.White
                        )
                    }
                }

                // Engine readiness & system registration status row
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = Color.White.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val isReady = engineStatus?.isArabicSupported == true
                            Icon(
                                imageVector = if (isReady) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = if (isReady) Color(0xFF7BE3A8) else GoldBright,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = when {
                                    uiState.isCheckingEngines -> "جارٍ فحص محركات النطق المثبتة..."
                                    engineStatus?.isArabicSupported == true ->
                                        "المحرك الأساسي: ${engineStatus.activeEngineLabel ?: "Google TTS"} (العربية جاهزة)"
                                    engineStatus?.errorMessage != null -> engineStatus.errorMessage
                                    else -> "تحقق من توفر حزمة الصوت العربية في النظام"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (uiState.isDefaultSystemEngine) {
                                    "مفعّل كمحرك النطق الافتراضي للنظام ✓"
                                } else {
                                    "يمكنك تفعيله كمحرك نطق افتراضي لكل التطبيقات"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (uiState.isDefaultSystemEngine) Color(0xFF7BE3A8) else Color(0xFFE0ECEB),
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = onOpenSystemTtsSettings,
                                border = BorderStroke(1.dp, GoldBright.copy(alpha = 0.7f)),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("open_system_tts_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SettingsApplications,
                                    contentDescription = null,
                                    tint = GoldBright,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (uiState.isDefaultSystemEngine) "إعدادات النظام" else "تفعيل بالنظام",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GoldBright
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SukunLiveInspectorCard(
    uiState: SakinUiState,
    onSpeakToken: (ProcessedToken) -> Unit
) {
    val activeIndices = (uiState.playbackState as? PlaybackState.Playing)?.activeTokenIndices.orEmpty()
    val tokens = uiState.processResult.tokens
    val goldColor = MaterialTheme.colorScheme.secondary
    val primaryColor = MaterialTheme.colorScheme.primary

    ElevatedCard(
        modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "المعاينة الصوتية والتشكيل بالسكون",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "اضغط على أي كلمة لسماع نطقها منفردةً ومعرفة قاعدة التسكين",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Full transformed sentence with highlighted Sukun endings
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                val annotated = remember(uiState.processResult.processedText, goldColor, primaryColor) {
                    buildHighlightedSukunText(
                        text = uiState.processResult.processedText,
                        sukunColor = goldColor
                    )
                }
                Text(
                    text = if (uiState.processResult.processedText.isBlank()) {
                        buildAnnotatedString { append("سيظهر النص بعد تسكين أواخر الكلمات هنا...") }
                    } else {
                        annotated
                    },
                    style = TextStyle(
                        fontFamily = AmiriFontFamily,
                        fontSize = 22.sp,
                        lineHeight = 38.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier.padding(14.dp)
                )
            }

            // Interactive word-by-word tokens
            val wordTokens = remember(tokens) {
                tokens.mapIndexedNotNull { idx, token ->
                    if (token.isArabicWord) idx to token else null
                }
            }

            if (wordTokens.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "أدخل كلمات عربية لعرض تحليل تسكين كل كلمة.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    wordTokens.forEach { (idx, token) ->
                        val isActive = idx in activeIndices
                        val isSelected = uiState.selectedTokenForInspection == token
                        val isPreservedWasl =
                            token.transformationType == EndingTransformationType.WASL_HARAKAT_PRESERVED
                        val containerColor by animateColorAsState(
                            targetValue = when {
                                isActive -> MaterialTheme.colorScheme.primary
                                isSelected -> MaterialTheme.colorScheme.secondaryContainer
                                !isPreservedWasl && uiState.config.sukunScopeMode == SukunScopeMode.PAUSE_ONLY_PRESERVE_WASL ->
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            },
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "chipColor"
                        )
                        val contentColor = when {
                            isActive -> MaterialTheme.colorScheme.onPrimary
                            isSelected -> MaterialTheme.colorScheme.onSecondaryContainer
                            else -> MaterialTheme.colorScheme.onSurface
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = containerColor,
                            border = BorderStroke(
                                width = if (isActive || isSelected || (!isPreservedWasl && uiState.config.sukunScopeMode == SukunScopeMode.PAUSE_ONLY_PRESERVE_WASL)) 1.5.dp else 1.dp,
                                color = when {
                                    isActive -> MaterialTheme.colorScheme.primary
                                    !isPreservedWasl && uiState.config.sukunScopeMode == SukunScopeMode.PAUSE_ONLY_PRESERVE_WASL ->
                                        MaterialTheme.colorScheme.secondary
                                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                }
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSpeakToken(token) }
                                .testTag("word_chip_$idx")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = token.transformed,
                                    style = TextStyle(
                                        fontFamily = AmiriFontFamily,
                                        fontSize = 19.sp,
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                        color = contentColor
                                    )
                                )
                                Icon(
                                    imageVector = Icons.Rounded.VolumeUp,
                                    contentDescription = "استماع للكلمة ${token.transformed}",
                                    tint = contentColor.copy(alpha = 0.7f),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = uiState.selectedTokenForInspection != null) {
                uiState.selectedTokenForInspection?.let { token ->
                    val isWasl =
                        token.transformationType == EndingTransformationType.WASL_HARAKAT_PRESERVED
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = token.transformationType.labelAr,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    text = if (isWasl) {
                                        token.transformed
                                    } else {
                                        "${token.original}  ←  ${token.transformed}"
                                    },
                                    style = TextStyle(
                                        fontFamily = AmiriFontFamily,
                                        fontSize = 20.sp,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = if (isWasl) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                } else {
                                    SuccessGreen.copy(alpha = 0.15f)
                                }
                            ) {
                                Text(
                                    text = if (isWasl) "وصل مشكول" else "وقف ساكن",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isWasl) MaterialTheme.colorScheme.primary else SuccessGreen,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatBadge(label: String, isAccent: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (isAccent) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        }
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (isAccent) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onPrimaryContainer
            },
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

private fun buildHighlightedSukunText(text: String, sukunColor: Color) = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        val ch = text[i]
        if (ch == '\u0652') {
            withStyle(
                SpanStyle(
                    color = sukunColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp
                )
            ) {
                append(ch)
            }
        } else if (i + 1 < text.length && text[i + 1] == '\u0652') {
            withStyle(
                SpanStyle(
                    color = sukunColor,
                    fontWeight = FontWeight.Bold
                )
            ) {
                append(ch)
            }
        } else {
            append(ch)
        }
        i++
    }
}

@Composable
private fun SukunScopeSwitcherCard(
    selectedMode: SukunScopeMode,
    onSelectMode: (SukunScopeMode) -> Unit,
    selectedPunctuationVerbosity: PunctuationVerbosity,
    onSelectPunctuationVerbosity: (PunctuationVerbosity) -> Unit,
    voices: List<InstalledArabicVoice>,
    activeVoiceName: String,
    onOpenVoicePicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeVoiceObj = voices.firstOrNull { it.name == activeVoiceName } ?: voices.firstOrNull()

    ElevatedCard(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "وضع النطق والتسكين",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SukunScopeMode.entries.forEach { mode ->
                    val isSelected = selectedMode == mode
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectMode(mode) }
                            .testTag("scope_${mode.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = mode.shortTitleAr,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Text(
                                text = if (mode == SukunScopeMode.ALL_WORDS_ALWAYS) {
                                    "كل كلمة تنتهي بسكون دائماً"
                                } else {
                                    "تسكين عند التوقف، وتشكيل بالوصل"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 2
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "قراءة علامات الترقيم والنجوم (*)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PunctuationVerbosity.entries.forEach { level ->
                        val isSelected = selectedPunctuationVerbosity == level
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            },
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectPunctuationVerbosity(level) }
                                .testTag("studio_punct_${level.id}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = level.shortTitleAr,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            if (voices.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenVoicePicker)
                        .testTag("studio_voice_picker_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RecordVoiceOver,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = activeVoiceObj?.displayNameAr ?: "الصوت العربي الافتراضي",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = activeVoiceObj?.qualityLabelAr ?: "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = "تغيير الصوت (${voices.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArabicVoicePickerBottomSheet(
    voices: List<InstalledArabicVoice>,
    activeVoiceName: String,
    onSelectVoice: (String) -> Unit,
    onPreviewVoice: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "اختيار الصوت العربي (${voices.size})",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "اختر من أصوات جوجل العربية المدعومة أو اضغط على زر التشغيل للاستماع قبل الاختيار:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(voices, key = { it.name }) { voice ->
                    val isSelected = activeVoiceName == voice.name
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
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
                            .testTag("sheet_voice_${voice.name}")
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
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = "${voice.qualityLabelAr} • ${voice.name}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            FilledTonalIconButton(
                                onClick = { onPreviewVoice(voice.name) },
                                modifier = Modifier.minimumInteractiveComponentSize()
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
}
