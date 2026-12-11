package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.SakinViewModel
import com.example.ui.screens.RulesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.SakinTtsTheme
import kotlinx.coroutines.launch

private enum class SakinTab(
    val route: String,
    val labelAr: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    STUDIO("studio", "الاستوديو", Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq, "nav_studio"),
    RULES("rules", "القواعد", Icons.Rounded.MenuBook, Icons.Outlined.MenuBook, "nav_rules"),
    SETTINGS("settings", "الإعدادات", Icons.Rounded.Tune, Icons.Outlined.Tune, "nav_settings")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                SakinTtsTheme {
                    SakinAppRoot()
                }
            }
        }
    }
}

@Composable
private fun SakinAppRoot(
    viewModel: SakinViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: SakinTab.STUDIO.route
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.checkSystemDefaultEngine()
    }

    val wavExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/wav")
    ) { uri ->
        if (uri != null) {
            val bytes = viewModel.getExportableWavBytes()
            if (bytes != null && bytes.isNotEmpty()) {
                try {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(bytes)
                    }
                    scope.launch {
                        snackbarHostState.showSnackbar("تم حفظ ملف الصوت بنجاح.")
                    }
                } catch (_: Throwable) {
                    scope.launch {
                        snackbarHostState.showSnackbar("تعذر حفظ ملف الصوت في المسار المحدد.")
                    }
                }
            }
        }
    }

    val openSystemTtsSettings: () -> Unit = {
        try {
            val intent = Intent("com.android.settings.TTS_SETTINGS")
            context.startActivity(intent)
        } catch (_: Throwable) {
            try {
                context.startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
            } catch (_: Throwable) {
                viewModel.showBanner("افتح إعدادات الجهاز > إمكانية الوصول > تحويل النص إلى كلام واختر «نُطق سكون».")
            }
        }
    }

    val navigateToTab: (SakinTab) -> Unit = { tab ->
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        SakinTab.entries.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.labelAr
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.labelAr,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        SakinTab.entries.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.labelAr
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.labelAr,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = SakinTab.STUDIO.route
                    ) {
                        composable(SakinTab.STUDIO.route) {
                            StudioScreen(
                                uiState = uiState,
                                onTextChange = viewModel::updateInputText,
                                onSelectPreset = viewModel::applyPresetText,
                                onClearText = viewModel::clearInputText,
                                onSetSukunScopeMode = viewModel::setSukunScopeMode,
                                onSetPunctuationVerbosity = viewModel::setPunctuationVerbosity,
                                onSelectVoice = viewModel::setPreferredVoice,
                                onPreviewVoice = viewModel::previewVoice,
                                onSpeakAll = viewModel::speakAll,
                                onStopSpeaking = viewModel::stopSpeaking,
                                onSpeakToken = viewModel::speakSingleToken,
                                onExportWav = { wavExportLauncher.launch("sakin_speech.wav") },
                                onOpenSystemTtsSettings = openSystemTtsSettings,
                                onRefreshEngines = viewModel::refreshEngineStatus,
                                onDismissBanner = viewModel::dismissBanner
                            )
                        }
                        composable(SakinTab.RULES.route) {
                            RulesScreen(
                                onTrySentenceInStudio = { sentence ->
                                    viewModel.applyPresetText(sentence)
                                    navigateToTab(SakinTab.STUDIO)
                                    viewModel.speakAll()
                                }
                            )
                        }
                        composable(SakinTab.SETTINGS.route) {
                            SettingsScreen(
                                uiState = uiState,
                                onSetSukunScopeMode = viewModel::setSukunScopeMode,
                                onSetSynthesisMode = viewModel::setSynthesisMode,
                                onSetPunctuationVerbosity = viewModel::setPunctuationVerbosity,
                                onSetTaaMarbutaRule = viewModel::setTaaMarbutaRule,
                                onSetTanwinRule = viewModel::setTanwinRule,
                                onSetForceSukunOnWawYa = viewModel::setForceSukunOnWawYa,
                                onSetSpeechRate = viewModel::setSpeechRate,
                                onSetPitch = viewModel::setPitch,
                                onSetWordPauseMs = viewModel::setWordPauseMs,
                                onSetPunctuationPauseMs = viewModel::setPunctuationPauseMs,
                                onSelectBackendEngine = viewModel::setPreferredBackendEngine,
                                onSelectVoice = viewModel::setPreferredVoice,
                                onPreviewVoice = viewModel::previewVoice,
                                onClearCache = viewModel::clearAudioCache,
                                onOpenSystemTtsSettings = openSystemTtsSettings
                            )
                        }
                    }
                }
            }
        }
    }
}
