package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.ai.SpaidyBrainUiState
import com.example.control.SpaidyAccessibilityService
import com.example.control.SpaidyActionHistoryEntry
import com.example.control.SpaidyActionUiState
import com.example.overlay.SpaidyOverlayPermissionHelper
import com.example.overlay.SpaidyOverlayService
import com.example.overlay.SpaidyOverlayStateHolder
import com.example.ui.animation.SpaidyCharacterUiState
import com.example.ui.components.SpaidyAccessibilityDisclosureDialog
import com.example.ui.components.SpaidyCharacterStage
import com.example.ui.components.SpaidyLiveTranscriptCard
import com.example.ui.components.SpaidyMicPermissionBanner
import com.example.ui.components.SpaidyOverlayDisclosureDialog
import com.example.ui.components.SpaidyPhoneControlCard
import com.example.ui.components.SpaidyScreenShareDisclosureDialog
import com.example.ui.components.SpaidyScreenVisionCard
import com.example.ui.components.SpaidyStateSelector
import com.example.ui.components.SpaidyStatusLine
import com.example.ui.components.SpaidyTopBar
import com.example.ui.components.SpaidyVoiceControlsRow
import com.example.ui.model.SpaidyVisualState
import com.example.ui.theme.SpaidyObsidian
import com.example.ui.theme.SpaidyRedDeep
import com.example.ui.theme.SpaidyVoid
import com.example.ui.theme.SpaidyWhite
import com.example.vision.ScreenCaptureService
import com.example.vision.ScreenCaptureState
import com.example.vision.SpaidyVisionUiState
import com.example.voice.SpaidyAudioSessionState
import com.example.voice.SpaidyVoiceSnapshot
import com.example.voice.SpaidyVoiceViewModel

/**
 * Full-screen responsive main dashboard preserving Phase 1 visual design and Phase 2
 * living character animations while connecting real Phase 3 voice input/output.
 */
@Composable
fun SpaidyDashboardScreen(
    onReplaySplash: () -> Unit,
    modifier: Modifier = Modifier,
    voiceViewModel: SpaidyVoiceViewModel = viewModel(),
) {
    val characterState by voiceViewModel.characterUiState.collectAsStateWithLifecycle()
    val voiceSnapshot by voiceViewModel.voiceSnapshot.collectAsStateWithLifecycle()
    val brainState by voiceViewModel.brainUiState.collectAsStateWithLifecycle()
    val visionState by voiceViewModel.visionUiState.collectAsStateWithLifecycle()
    val screenCaptureState by voiceViewModel.screenCaptureState.collectAsStateWithLifecycle()
    val actionState by voiceViewModel.actionUiState.collectAsStateWithLifecycle()
    val actionHistory by voiceViewModel.actionHistoryEntries.collectAsStateWithLifecycle()
    val accessibilityConnected by voiceViewModel.accessibilityConnected.collectAsStateWithLifecycle()
    val wakeWordSnapshot by voiceViewModel.wakeWordSnapshot.collectAsStateWithLifecycle()
    val overlayStatus by SpaidyOverlayStateHolder.status.collectAsStateWithLifecycle()

    val context = LocalContext.current
    var showSettingsSheet by rememberSaveable { mutableStateOf(false) }
    var showOverlayDisclosure by rememberSaveable { mutableStateOf(false) }
    var showScreenShareDisclosure by rememberSaveable { mutableStateOf(false) }
    var showAccessibilityDisclosure by rememberSaveable { mutableStateOf(false) }
    var pendingAccessibilitySettingsLaunch by rememberSaveable { mutableStateOf(false) }
    var accessibilityEnabledInSettings by rememberSaveable {
        mutableStateOf(SpaidyAccessibilityService.isEnabledInSettings(context))
    }
    var accessibilityDeniedHint by rememberSaveable { mutableStateOf(false) }
    var screenPermissionDeniedHint by rememberSaveable { mutableStateOf(false) }
    var pendingOverlaySettingsLaunch by rememberSaveable { mutableStateOf(false) }
    var hasOverlayPermission by rememberSaveable {
        mutableStateOf(SpaidyOverlayPermissionHelper.canDrawOverlays(context))
    }
    var overlayPermissionDeniedHint by rememberSaveable { mutableStateOf(false) }
    var micPermissionDenied by rememberSaveable { mutableStateOf(false) }
    var micPermanentlyDenied by rememberSaveable { mutableStateOf(false) }

    val screenCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            screenPermissionDeniedHint = false
            ScreenCaptureService.start(context, result.resultCode, data)
        } else {
            screenPermissionDeniedHint = true
        }
    }

    val screenshotPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            voiceViewModel.analyzeScreenshotUri(uri)
        }
    }

    val launchScreenCaptureConsent: () -> Unit = {
        val projectionManager = context.getSystemService(MediaProjectionManager::class.java)
        if (projectionManager != null) {
            runCatching {
                screenCaptureLauncher.launch(projectionManager.createScreenCaptureIntent())
            }.onFailure {
                screenPermissionDeniedHint = true
            }
        } else {
            screenPermissionDeniedHint = true
        }
    }

    val handleStartScreenSharing: () -> Unit = {
        showScreenShareDisclosure = true
    }

    val handleStopScreenSharing: () -> Unit = {
        voiceViewModel.stopScreenSharing()
    }

    val handleScreenMedallionClick: () -> Unit = {
        if (screenCaptureState.isSharing) {
            handleStopScreenSharing()
        } else {
            handleStartScreenSharing()
        }
    }

    val handlePickScreenshot: () -> Unit = {
        screenshotPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
        )
    }

    val startOverlayServiceSafely: () -> Unit = {
        if (SpaidyOverlayPermissionHelper.canDrawOverlays(context)) {
            hasOverlayPermission = true
            overlayPermissionDeniedHint = false
            SpaidyOverlayService.start(context)
        } else {
            hasOverlayPermission = false
            showOverlayDisclosure = true
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        // Proceed even if notification permission is denied; foreground service still requires explicit start
        startOverlayServiceSafely()
    }

    val handleRequestStartOverlay: () -> Unit = {
        if (SpaidyOverlayPermissionHelper.canDrawOverlays(context)) {
            hasOverlayPermission = true
            overlayPermissionDeniedHint = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !SpaidyOverlayPermissionHelper.hasNotificationPermission(context)
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                startOverlayServiceSafely()
            }
        } else {
            hasOverlayPermission = false
            showOverlayDisclosure = true
        }
    }

    val handleFloatToggle: () -> Unit = {
        if (overlayStatus.isRunning) {
            SpaidyOverlayService.stop(context)
        } else {
            handleRequestStartOverlay()
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            micPermissionDenied = false
            micPermanentlyDenied = false
            voiceViewModel.toggleListening()
        } else {
            micPermissionDenied = true
            val activity = context as? Activity
            micPermanentlyDenied = activity != null &&
                !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.RECORD_AUDIO)
        }
    }

    val handleMicClick: () -> Unit = {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED

        if (hasPermission) {
            micPermissionDenied = false
            micPermanentlyDenied = false
            voiceViewModel.toggleListening()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val openAppSettings: () -> Unit = {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    // Pause character animations & stop active microphone/speech safely when app leaves foreground,
    // and refresh overlay permission whenever user returns from Android Settings.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, voiceViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    voiceViewModel.onHostResumed()
                    val grantedNow = SpaidyOverlayPermissionHelper.canDrawOverlays(context)
                    hasOverlayPermission = grantedNow
                    if (pendingOverlaySettingsLaunch) {
                        pendingOverlaySettingsLaunch = false
                        if (grantedNow) {
                            overlayPermissionDeniedHint = false
                        } else {
                            overlayPermissionDeniedHint = true
                        }
                    }
                    val a11yEnabled = SpaidyAccessibilityService.isEnabledInSettings(context)
                    accessibilityEnabledInSettings = a11yEnabled
                    if (pendingAccessibilitySettingsLaunch) {
                        pendingAccessibilitySettingsLaunch = false
                        accessibilityDeniedHint = !a11yEnabled
                    }
                }
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP,
                -> voiceViewModel.onHostPaused()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to SpaidyObsidian,
                        0.32f to SpaidyRedDeep.copy(alpha = 0.12f),
                        0.56f to SpaidyVoid,
                        1.0f to SpaidyObsidian,
                    ),
                ),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            SpaidyTopBar(
                onSettingsClick = { showSettingsSheet = true },
                isOverlayRunning = overlayStatus.isRunning,
                onFloatClick = handleFloatToggle,
            )

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
            ) {
                val isExpanded = maxWidth >= 700.dp

                if (isExpanded) {
                    ExpandedDashboardLayout(
                        characterState = characterState,
                        voiceSnapshot = voiceSnapshot,
                        brainState = brainState,
                        screenCaptureState = screenCaptureState,
                        visionState = visionState,
                        actionState = actionState,
                        actionHistory = actionHistory,
                        accessibilityEnabledInSettings = accessibilityEnabledInSettings,
                        accessibilityConnected = accessibilityConnected,
                        accessibilityDeniedHint = accessibilityDeniedHint,
                        screenPermissionDeniedHint = screenPermissionDeniedHint,
                        micPermissionDenied = micPermissionDenied,
                        micPermanentlyDenied = micPermanentlyDenied,
                        onScreenClick = handleScreenMedallionClick,
                        onStartScreenSharing = handleStartScreenSharing,
                        onStopScreenSharing = handleStopScreenSharing,
                        onAnalyzeScreen = { voiceViewModel.analyzeCurrentScreen() },
                        onPickScreenshot = handlePickScreenshot,
                        onRequestEnableAccessibility = { showAccessibilityDisclosure = true },
                        onRunQuickCommand = { cmd -> voiceViewModel.executeActionCommand(cmd) },
                        onConfirmAction = voiceViewModel::approvePendingAction,
                        onCancelPendingAction = voiceViewModel::cancelPendingAction,
                        onCancelActiveAction = voiceViewModel::cancelActiveAction,
                        onMicClick = handleMicClick,
                        onStopAudioClick = voiceViewModel::stopAudio,
                        onRequestPermission = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        onOpenSettings = openAppSettings,
                        onSendText = voiceViewModel::sendTextMessage,
                        onCancelAi = voiceViewModel::cancelAiRequest,
                        onSpeakBack = voiceViewModel::speakLastReply,
                        onClearTranscript = voiceViewModel::clearTranscript,
                        onSelectState = voiceViewModel::selectAnimationState,
                    )
                } else {
                    CompactDashboardLayout(
                        characterState = characterState,
                        voiceSnapshot = voiceSnapshot,
                        brainState = brainState,
                        screenCaptureState = screenCaptureState,
                        visionState = visionState,
                        actionState = actionState,
                        actionHistory = actionHistory,
                        accessibilityEnabledInSettings = accessibilityEnabledInSettings,
                        accessibilityConnected = accessibilityConnected,
                        accessibilityDeniedHint = accessibilityDeniedHint,
                        screenPermissionDeniedHint = screenPermissionDeniedHint,
                        micPermissionDenied = micPermissionDenied,
                        micPermanentlyDenied = micPermanentlyDenied,
                        onScreenClick = handleScreenMedallionClick,
                        onStartScreenSharing = handleStartScreenSharing,
                        onStopScreenSharing = handleStopScreenSharing,
                        onAnalyzeScreen = { voiceViewModel.analyzeCurrentScreen() },
                        onPickScreenshot = handlePickScreenshot,
                        onRequestEnableAccessibility = { showAccessibilityDisclosure = true },
                        onRunQuickCommand = { cmd -> voiceViewModel.executeActionCommand(cmd) },
                        onConfirmAction = voiceViewModel::approvePendingAction,
                        onCancelPendingAction = voiceViewModel::cancelPendingAction,
                        onCancelActiveAction = voiceViewModel::cancelActiveAction,
                        onMicClick = handleMicClick,
                        onStopAudioClick = voiceViewModel::stopAudio,
                        onRequestPermission = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        onOpenSettings = openAppSettings,
                        onSendText = voiceViewModel::sendTextMessage,
                        onCancelAi = voiceViewModel::cancelAiRequest,
                        onSpeakBack = voiceViewModel::speakLastReply,
                        onClearTranscript = voiceViewModel::clearTranscript,
                        onSelectState = voiceViewModel::selectAnimationState,
                    )
                }
            }
        }
    }

    if (showAccessibilityDisclosure) {
        SpaidyAccessibilityDisclosureDialog(
            onOpenSettings = {
                showAccessibilityDisclosure = false
                pendingAccessibilitySettingsLaunch = true
                runCatching {
                    context.startActivity(SpaidyAccessibilityService.createAccessibilitySettingsIntent())
                }.onFailure {
                    pendingAccessibilitySettingsLaunch = false
                    accessibilityDeniedHint = true
                }
            },
            onDismiss = {
                showAccessibilityDisclosure = false
                accessibilityDeniedHint = true
            },
        )
    }

    if (showScreenShareDisclosure) {
        SpaidyScreenShareDisclosureDialog(
            onContinue = {
                showScreenShareDisclosure = false
                launchScreenCaptureConsent()
            },
            onDismiss = {
                showScreenShareDisclosure = false
                screenPermissionDeniedHint = true
            },
        )
    }

    if (showOverlayDisclosure) {
        SpaidyOverlayDisclosureDialog(
            onOpenSettings = {
                showOverlayDisclosure = false
                pendingOverlaySettingsLaunch = true
                runCatching {
                    context.startActivity(SpaidyOverlayPermissionHelper.createOverlaySettingsIntent(context))
                }.onFailure {
                    pendingOverlaySettingsLaunch = false
                    overlayPermissionDeniedHint = true
                    runCatching {
                        context.startActivity(SpaidyOverlayPermissionHelper.createAppDetailsSettingsIntent(context))
                    }
                }
            },
            onDismiss = {
                showOverlayDisclosure = false
                overlayPermissionDeniedHint = true
            },
        )
    }

    if (showSettingsSheet) {
        SpaidyDesignSystemSheet(
            selectedState = characterState.currentState,
            voiceSnapshot = voiceSnapshot,
            brainState = brainState,
            overlayStatus = overlayStatus,
            hasOverlayPermission = hasOverlayPermission,
            overlayPermissionDeniedHint = overlayPermissionDeniedHint,
            wakeWordSnapshot = wakeWordSnapshot,
            onRequestStartOverlay = handleRequestStartOverlay,
            onStopOverlay = { SpaidyOverlayService.stop(context) },
            onToggleWakeWord = voiceViewModel::updateWakeWordEnabled,
            onUpdateVoiceSettings = voiceViewModel::updateSettings,
            onTestVoice = voiceViewModel::speakText,
            onStopVoice = voiceViewModel::stopAudio,
            onToggleSaveHistory = voiceViewModel::setSaveHistoryEnabled,
            onToggleUseMemories = voiceViewModel::setUseApprovedMemories,
            onSaveApprovedMemory = voiceViewModel::saveApprovedMemory,
            onDeleteApprovedMemory = voiceViewModel::deleteApprovedMemory,
            onClearHistory = voiceViewModel::clearConversationHistory,
            onClearAllMemories = voiceViewModel::clearAllApprovedMemories,
            onSelectState = voiceViewModel::selectAnimationState,
            onReplaySplash = {
                showSettingsSheet = false
                onReplaySplash()
            },
            onDismiss = { showSettingsSheet = false },
        )
    }
}

@Composable
private fun CompactDashboardLayout(
    characterState: SpaidyCharacterUiState,
    voiceSnapshot: SpaidyVoiceSnapshot,
    brainState: SpaidyBrainUiState,
    screenCaptureState: ScreenCaptureState,
    visionState: SpaidyVisionUiState,
    actionState: SpaidyActionUiState,
    actionHistory: List<SpaidyActionHistoryEntry>,
    accessibilityEnabledInSettings: Boolean,
    accessibilityConnected: Boolean,
    accessibilityDeniedHint: Boolean,
    screenPermissionDeniedHint: Boolean,
    micPermissionDenied: Boolean,
    micPermanentlyDenied: Boolean,
    onScreenClick: () -> Unit,
    onStartScreenSharing: () -> Unit,
    onStopScreenSharing: () -> Unit,
    onAnalyzeScreen: () -> Unit,
    onPickScreenshot: () -> Unit,
    onRequestEnableAccessibility: () -> Unit,
    onRunQuickCommand: (String) -> Unit,
    onConfirmAction: () -> Unit,
    onCancelPendingAction: () -> Unit,
    onCancelActiveAction: () -> Unit,
    onMicClick: () -> Unit,
    onStopAudioClick: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onSendText: (String) -> Unit,
    onCancelAi: () -> Unit,
    onSpeakBack: () -> Unit,
    onClearTranscript: () -> Unit,
    onSelectState: (SpaidyVisualState) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = stringResource(R.string.spaidy_greeting),
            style = MaterialTheme.typography.displaySmall,
            color = SpaidyWhite,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(6.dp))

        SpaidyStatusLine(
            visualState = characterState.currentState,
            voiceState = voiceSnapshot.sessionState,
            isPaused = characterState.isPaused,
        )

        Spacer(modifier = Modifier.height(8.dp))

        SpaidyCharacterStage(
            characterState = characterState,
            showWaveform = true,
            waveformHeight = 38.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 310.dp),
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (micPermissionDenied) {
            SpaidyMicPermissionBanner(
                isPermanentlyDenied = micPermanentlyDenied,
                onRequestPermission = onRequestPermission,
                onOpenSettings = onOpenSettings,
                modifier = Modifier.widthIn(max = 460.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        // Live speech recognition, streaming Gemini AI reply & typed input card
        SpaidyLiveTranscriptCard(
            snapshot = voiceSnapshot,
            brainState = brainState,
            visionState = visionState,
            onSendText = onSendText,
            onCancelAi = onCancelAi,
            onSpeakBack = onSpeakBack,
            onClear = onClearTranscript,
            modifier = Modifier.widthIn(max = 460.dp),
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Active Screen Share, Mic button, and Stop Audio/AI button
        SpaidyVoiceControlsRow(
            sessionState = voiceSnapshot.sessionState,
            isAiBusy = brainState.isBusy || visionState.isAnalyzing,
            isScreenSharing = screenCaptureState.isSharing,
            onScreenClick = onScreenClick,
            onMicClick = onMicClick,
            onStopAudioClick = onStopAudioClick,
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Phase 6 Screen Vision & Understanding card
        SpaidyScreenVisionCard(
            captureState = screenCaptureState,
            visionState = visionState,
            history = brainState.history,
            permissionDeniedHint = screenPermissionDeniedHint,
            onStartSharing = onStartScreenSharing,
            onStopSharing = onStopScreenSharing,
            onAnalyzeScreen = onAnalyzeScreen,
            onPickScreenshot = onPickScreenshot,
            modifier = Modifier.widthIn(max = 460.dp),
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Phase 7 Real Android Phone Control card
        SpaidyPhoneControlCard(
            actionState = actionState,
            history = actionHistory,
            enabledInSettings = accessibilityEnabledInSettings,
            isConnected = accessibilityConnected,
            permissionDeniedHint = accessibilityDeniedHint,
            onRequestEnableAccessibility = onRequestEnableAccessibility,
            onRunQuickCommand = onRunQuickCommand,
            onConfirmAction = onConfirmAction,
            onCancelPendingAction = onCancelPendingAction,
            onCancelActiveAction = onCancelActiveAction,
            modifier = Modifier.widthIn(max = 460.dp),
        )

        Spacer(modifier = Modifier.height(18.dp))

        // Preserved Phase 2 six-state animation triggers
        SpaidyStateSelector(
            selectedState = characterState.currentState,
            audioLevel = characterState.audioLevel,
            isLiveMicSignal = voiceSnapshot.sessionState == SpaidyAudioSessionState.LISTENING,
            isSimulatedSignalActive = characterState.isSimulatedSignalActive,
            onSelectState = onSelectState,
            modifier = Modifier.widthIn(max = 420.dp),
        )
    }
}

@Composable
private fun ExpandedDashboardLayout(
    characterState: SpaidyCharacterUiState,
    voiceSnapshot: SpaidyVoiceSnapshot,
    brainState: SpaidyBrainUiState,
    screenCaptureState: ScreenCaptureState,
    visionState: SpaidyVisionUiState,
    actionState: SpaidyActionUiState,
    actionHistory: List<SpaidyActionHistoryEntry>,
    accessibilityEnabledInSettings: Boolean,
    accessibilityConnected: Boolean,
    accessibilityDeniedHint: Boolean,
    screenPermissionDeniedHint: Boolean,
    micPermissionDenied: Boolean,
    micPermanentlyDenied: Boolean,
    onScreenClick: () -> Unit,
    onStartScreenSharing: () -> Unit,
    onStopScreenSharing: () -> Unit,
    onAnalyzeScreen: () -> Unit,
    onPickScreenshot: () -> Unit,
    onRequestEnableAccessibility: () -> Unit,
    onRunQuickCommand: (String) -> Unit,
    onConfirmAction: () -> Unit,
    onCancelPendingAction: () -> Unit,
    onCancelActiveAction: () -> Unit,
    onMicClick: () -> Unit,
    onStopAudioClick: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onSendText: (String) -> Unit,
    onCancelAi: () -> Unit,
    onSpeakBack: () -> Unit,
    onClearTranscript: () -> Unit,
    onSelectState: (SpaidyVisualState) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(32.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            SpaidyCharacterStage(
                characterState = characterState,
                showWaveform = true,
                waveformHeight = 42.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 390.dp),
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 480.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.spaidy_greeting),
                    style = MaterialTheme.typography.displaySmall,
                    color = SpaidyWhite,
                )
                SpaidyStatusLine(
                    visualState = characterState.currentState,
                    voiceState = voiceSnapshot.sessionState,
                    isPaused = characterState.isPaused,
                )
            }

            if (micPermissionDenied) {
                SpaidyMicPermissionBanner(
                    isPermanentlyDenied = micPermanentlyDenied,
                    onRequestPermission = onRequestPermission,
                    onOpenSettings = onOpenSettings,
                )
            }

            SpaidyLiveTranscriptCard(
                snapshot = voiceSnapshot,
                brainState = brainState,
                visionState = visionState,
                onSendText = onSendText,
                onCancelAi = onCancelAi,
                onSpeakBack = onSpeakBack,
                onClear = onClearTranscript,
            )

            SpaidyVoiceControlsRow(
                sessionState = voiceSnapshot.sessionState,
                isAiBusy = brainState.isBusy || visionState.isAnalyzing,
                isScreenSharing = screenCaptureState.isSharing,
                onScreenClick = onScreenClick,
                onMicClick = onMicClick,
                onStopAudioClick = onStopAudioClick,
            )

            SpaidyScreenVisionCard(
                captureState = screenCaptureState,
                visionState = visionState,
                history = brainState.history,
                permissionDeniedHint = screenPermissionDeniedHint,
                onStartSharing = onStartScreenSharing,
                onStopSharing = onStopScreenSharing,
                onAnalyzeScreen = onAnalyzeScreen,
                onPickScreenshot = onPickScreenshot,
            )

            SpaidyPhoneControlCard(
                actionState = actionState,
                history = actionHistory,
                enabledInSettings = accessibilityEnabledInSettings,
                isConnected = accessibilityConnected,
                permissionDeniedHint = accessibilityDeniedHint,
                onRequestEnableAccessibility = onRequestEnableAccessibility,
                onRunQuickCommand = onRunQuickCommand,
                onConfirmAction = onConfirmAction,
                onCancelPendingAction = onCancelPendingAction,
                onCancelActiveAction = onCancelActiveAction,
            )

            SpaidyStateSelector(
                selectedState = characterState.currentState,
                audioLevel = characterState.audioLevel,
                isLiveMicSignal = voiceSnapshot.sessionState == SpaidyAudioSessionState.LISTENING,
                isSimulatedSignalActive = characterState.isSimulatedSignalActive,
                onSelectState = onSelectState,
            )
        }
    }
}
