package com.example.overlay

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.app.NotificationCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.R
import com.example.ai.AIResponseHandler
import com.example.ai.ConversationManager
import com.example.ai.GeminiAIProvider
import com.example.ai.SpaidyBrain
import com.example.ai.SpaidyFirebaseInitializer
import com.example.control.AndroidPhoneControlBridge
import com.example.control.SpaidyActionEngine
import com.example.control.SpaidyActionExecutor
import com.example.control.SpaidyActionHistory
import com.example.control.SpaidyActionPlanner
import com.example.memory.SpaidyDatabase
import com.example.memory.SpaidyMemoryRepository
import com.example.ui.animation.SpaidyCharacterController
import com.example.ui.theme.SpaidyTheme
import com.example.vision.GeminiVisionAIProvider
import com.example.vision.ScreenCaptureManager
import com.example.vision.ScreenCaptureService
import com.example.vision.ScreenImageProcessor
import com.example.vision.SpaidyVisionEngine
import com.example.voice.SpaidyAudioSession
import com.example.voice.SpaidyAudioSessionState
import com.example.voice.SpaidySpeechOutput
import com.example.voice.SpaidySpeechRecognizer
import com.example.voice.SpaidyVoiceEngine
import com.example.voice.SpaidyVoiceSettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground service displaying SPAIDY's draggable floating character bubble and
 * compact expandable assistant panel over other apps — strictly after the user
 * grants Android overlay permission.
 *
 * Connected directly to:
 * - Phase 2 [SpaidyCharacterController] living character animations
 * - Phase 3 [SpaidyAudioSession] (real SpeechRecognizer + TextToSpeech + male voice prefs)
 * - Phase 4 [SpaidyBrain] + [GeminiAIProvider] + Room [SpaidyDatabase]
 * - Phase 6 [SpaidyVisionEngine] (only when user explicitly starts screen sharing)
 * - Phase 7 [SpaidyActionEngine] (only when user manually enables AccessibilityService)
 *
 * Privacy & safety guarantees:
 * - Never captures screens secretly or automates passwords, OTPs, banking, or payments
 * - Persistent notification with immediate Stop action
 * - Explicit visible microphone indicator whenever listening
 */
class SpaidyOverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val overlayLifecycleOwner = SpaidyOverlayLifecycleOwner()

    private lateinit var windowManager: WindowManager
    private lateinit var notificationManager: NotificationManager
    private lateinit var characterController: SpaidyCharacterController
    private lateinit var voiceEngine: SpaidyVoiceEngine
    private lateinit var brain: SpaidyBrain
    private lateinit var visionEngine: SpaidyVisionEngine
    private lateinit var actionEngine: SpaidyActionEngine

    private var bubbleContainer: FrameLayout? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var panelContainer: FrameLayout? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var snapAnimator: ValueAnimator? = null
    private var isExpanded = false
    private var currentNotifShowsMic = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WindowManager::class.java)
        notificationManager = getSystemService(NotificationManager::class.java)
        createNotificationChannel()
        overlayLifecycleOwner.onCreate()

        SpaidyVoiceSettingsStore.ensureLoaded(this)

        characterController = SpaidyCharacterController(scope = serviceScope)
        val speechRecognizer = SpaidySpeechRecognizer(this)
        val speechOutput = SpaidySpeechOutput(this)

        val memoryRepo = SpaidyMemoryRepository(
            dao = SpaidyDatabase.getInstance(this).memoryDao(),
        )
        val conversationManager = ConversationManager(memoryRepo)
        SpaidyFirebaseInitializer.ensureInitialized(this)
        val aiProvider = GeminiAIProvider(context = this)
        val visionProvider = GeminiVisionAIProvider(context = this)

        voiceEngine = SpaidyAudioSession(
            scope = serviceScope,
            speechInput = speechRecognizer,
            speechOutput = speechOutput,
            characterController = characterController,
            onFinalTranscript = { transcript ->
                when {
                    ScreenImageProcessor.classifyScreenIntent(transcript) -> {
                        brain.cancelActiveRequest()
                        actionEngine.cancelActiveAction(silent = true)
                        visionEngine.analyzeCurrentScreen(transcript, speakResponse = true)
                    }
                    SpaidyActionPlanner.isActionCommand(transcript) -> {
                        brain.cancelActiveRequest()
                        visionEngine.cancelAnalysis()
                        actionEngine.handleCommand(transcript, speakResponse = true)
                    }
                    else -> {
                        visionEngine.cancelAnalysis()
                        actionEngine.cancelActiveAction(silent = true)
                        brain.processInput(transcript, speakResponse = true)
                    }
                }
            },
        )
        voiceEngine.updateSettings(SpaidyVoiceSettingsStore.settings.value)

        val responseHandler = AIResponseHandler(voiceEngine)
        brain = SpaidyBrain(
            scope = serviceScope,
            aiProvider = aiProvider,
            conversationManager = conversationManager,
            responseHandler = responseHandler,
            voiceEngine = voiceEngine,
            characterController = characterController,
            isNetworkAvailable = { isNetworkConnected() },
        )

        visionEngine = SpaidyVisionEngine(
            scope = serviceScope,
            visionProvider = visionProvider,
            conversationManager = conversationManager,
            responseHandler = responseHandler,
            voiceEngine = voiceEngine,
            characterController = characterController,
            isNetworkAvailable = { isNetworkConnected() },
        )

        actionEngine = SpaidyActionEngine(
            scope = serviceScope,
            executor = SpaidyActionExecutor(AndroidPhoneControlBridge(this)),
            history = SpaidyActionHistory.shared,
            responseHandler = responseHandler,
            voiceEngine = voiceEngine,
            characterController = characterController,
        )

        // Keep overlay voice settings synchronized with Phase 3 Settings in MainActivity
        serviceScope.launch {
            SpaidyVoiceSettingsStore.settings.collect { latest ->
                if (voiceEngine.snapshot.value.settings != latest) {
                    voiceEngine.updateSettings(latest)
                }
            }
        }

        // Update persistent notification & shared mic state when microphone opens/closes
        serviceScope.launch {
            voiceEngine.snapshot.collect { snap ->
                val micLive = snap.sessionState == SpaidyAudioSessionState.LISTENING
                SpaidyOverlayStateHolder.setMicActive(micLive)
                if (micLive != currentNotifShowsMic && SpaidyOverlayStateHolder.status.value.isRunning) {
                    currentNotifShowsMic = micLive
                    updateForegroundNotification(micLive)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopServiceGracefully()
                return START_NOT_STICKY
            }
            ACTION_COLLAPSE -> {
                collapsePanel()
                return START_STICKY
            }
            ACTION_PAUSE_AUDIO -> {
                brain.cancelActiveRequest()
                voiceEngine.stopAll()
                return START_STICKY
            }
        }

        if (!Settings.canDrawOverlays(this)) {
            SpaidyOverlayStateHolder.setError(getString(R.string.overlay_error_permission_revoked))
            stopServiceGracefully()
            return START_NOT_STICKY
        }

        val startedForeground = startAsForegroundSafely(includeMicType = false)
        if (!startedForeground) {
            SpaidyOverlayStateHolder.setError(getString(R.string.overlay_error_service_blocked))
            stopSelf()
            return START_NOT_STICKY
        }

        overlayLifecycleOwner.onResume()
        SpaidyOverlayStateHolder.setRunning(true)
        SpaidyOverlayStateHolder.setError(null)
        ensureBubbleAttached()
        return START_STICKY
    }

    override fun onDestroy() {
        snapAnimator?.cancel()
        snapAnimator = null
        removePanelView()
        removeBubbleView()
        brain.cancelActiveRequest()
        visionEngine.cancelAnalysis()
        actionEngine.cancelActiveAction(silent = true)
        voiceEngine.release()
        overlayLifecycleOwner.onDestroy()
        serviceScope.cancel()
        SpaidyOverlayStateHolder.setRunning(false)
        super.onDestroy()
    }

    private fun stopServiceGracefully() {
        snapAnimator?.cancel()
        snapAnimator = null
        brain.cancelActiveRequest()
        visionEngine.cancelAnalysis()
        actionEngine.cancelActiveAction(silent = true)
        voiceEngine.stopAll()
        removePanelView()
        removeBubbleView()
        SpaidyOverlayStateHolder.setRunning(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startAsForegroundSafely(includeMicType: Boolean): Boolean {
        val notification = buildNotification(micActive = includeMicType)
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val type = if (includeMicType && SpaidyOverlayPermissionHelper.hasMicrophonePermission(this)) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                } else {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                }
                startForeground(NOTIFICATION_ID, notification, type)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Unable to start foreground overlay service", e)
            false
        }
    }

    private fun updateForegroundNotification(micActive: Boolean) {
        val notification = buildNotification(micActive = micActive)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val type = if (micActive && SpaidyOverlayPermissionHelper.hasMicrophonePermission(this)) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                } else {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                }
                startForeground(NOTIFICATION_ID, notification, type)
            } else {
                notificationManager.notify(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Foreground type update deferred; updating notification only", e)
            runCatching { notificationManager.notify(NOTIFICATION_ID, notification) }
        }
    }

    private fun buildNotification(micActive: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            REQ_OPEN_APP,
            SpaidyOverlayPermissionHelper.createReturnToAppIntent(this),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this,
            REQ_STOP_SERVICE,
            Intent(this, SpaidyOverlayService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val contentText = getString(
            if (micActive) R.string.overlay_notif_mic_active else R.string.overlay_notif_body,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.overlay_notif_title))
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openIntent)
            .addAction(
                0,
                getString(R.string.overlay_notif_action_stop),
                stopIntent,
            )
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.overlay_notif_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.overlay_notif_channel_desc)
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun ensureBubbleAttached() {
        if (bubbleContainer != null) return
        val bounds = computeBubbleBounds()
        val saved = loadSavedBubblePosition(bounds)
        val layoutType = overlayWindowType()

        val params = WindowManager.LayoutParams(
            bounds.bubbleSizePx,
            bounds.bubbleSizePx,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = saved.x
            y = saved.y
        }

        val composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val charState by characterController.uiState.collectAsStateWithLifecycle()
                val voiceSnap by voiceEngine.snapshot.collectAsStateWithLifecycle()
                SpaidyTheme {
                    SpaidyFloatingBubble(
                        characterState = charState,
                        isMicActive = voiceSnap.sessionState == SpaidyAudioSessionState.LISTENING,
                    )
                }
            }
        }

        val container = FrameLayout(this).apply {
            setViewTreeLifecycleOwner(overlayLifecycleOwner)
            setViewTreeViewModelStoreOwner(overlayLifecycleOwner)
            setViewTreeSavedStateRegistryOwner(overlayLifecycleOwner)
            addView(composeView)
        }

        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop.toFloat()
        var startX = 0
        var startY = 0
        var startRawX = 0f
        var startRawY = 0f
        var moved = false

        container.setOnTouchListener { _, event ->
            val currentParams = bubbleParams ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    snapAnimator?.cancel()
                    startX = currentParams.x
                    startY = currentParams.y
                    startRawX = event.rawX
                    startRawY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - startRawX
                    val dy = event.rawY - startRawY
                    if (!moved && !SpaidyBubbleMath.isClickGesture(dx, dy, touchSlop)) {
                        moved = true
                    }
                    if (moved) {
                        val next = SpaidyBubbleMath.clamp(
                            x = (startX + dx).toInt(),
                            y = (startY + dy).toInt(),
                            bounds = computeBubbleBounds(),
                        )
                        currentParams.x = next.x
                        currentParams.y = next.y
                        runCatching { windowManager.updateViewLayout(container, currentParams) }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (!moved && event.actionMasked == MotionEvent.ACTION_UP) {
                        expandPanel()
                    } else {
                        snapBubbleToNearestEdge(currentParams.x, currentParams.y)
                    }
                    true
                }
                else -> false
            }
        }

        try {
            windowManager.addView(container, params)
            bubbleContainer = container
            bubbleParams = params
            SpaidyOverlayStateHolder.setBubblePosition(saved.x, saved.y)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach floating bubble view", e)
            SpaidyOverlayStateHolder.setError(getString(R.string.overlay_error_attach_failed))
            stopServiceGracefully()
        }
    }

    private fun snapBubbleToNearestEdge(currentX: Int, currentY: Int) {
        val container = bubbleContainer ?: return
        val params = bubbleParams ?: return
        val target = SpaidyBubbleMath.snapToNearestEdge(currentX, currentY, computeBubbleBounds())
        snapAnimator?.cancel()
        snapAnimator = ValueAnimator.ofInt(currentX, target.x).apply {
            duration = 180L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                params.x = anim.animatedValue as Int
                params.y = target.y
                runCatching { windowManager.updateViewLayout(container, params) }
            }
            start()
        }
        saveBubblePosition(target)
        SpaidyOverlayStateHolder.setBubblePosition(target.x, target.y)
    }

    private fun expandPanel() {
        if (isExpanded) return
        if (!Settings.canDrawOverlays(this)) {
            SpaidyOverlayStateHolder.setError(getString(R.string.overlay_error_permission_revoked))
            stopServiceGracefully()
            return
        }

        val bounds = computeBubbleBounds()
        val bubblePos = bubbleParams?.let { BubblePosition(it.x, it.y) }
            ?: SpaidyBubbleMath.defaultPosition(bounds)
        val panelWidthPx = dpToPx(308)
        val panelEstHeightPx = dpToPx(430)
        val panelPos = SpaidyBubbleMath.computePanelPosition(
            bubblePosition = bubblePos,
            panelWidthPx = panelWidthPx,
            panelHeightPx = panelEstHeightPx,
            bounds = bounds,
        )

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            // Keeps other apps' keyboard/password inputs completely safe and un-trapped
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = panelPos.x
            y = panelPos.y
        }

        val composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val charState by characterController.uiState.collectAsStateWithLifecycle()
                val voiceSnap by voiceEngine.snapshot.collectAsStateWithLifecycle()
                val brainState by brain.uiState.collectAsStateWithLifecycle()
                val visionState by visionEngine.uiState.collectAsStateWithLifecycle()
                val actionState by actionEngine.uiState.collectAsStateWithLifecycle()
                val captureState by ScreenCaptureManager.state.collectAsStateWithLifecycle()
                val overlayState by SpaidyOverlayStateHolder.status.collectAsStateWithLifecycle()
                val hasMic = SpaidyOverlayPermissionHelper.hasMicrophonePermission(this@SpaidyOverlayService)

                SpaidyTheme {
                    SpaidyFloatingPanel(
                        characterState = charState,
                        voiceSnapshot = voiceSnap,
                        brainState = brainState,
                        visionState = visionState,
                        actionState = actionState,
                        isScreenSharing = captureState.isSharing,
                        overlayError = overlayState.lastError,
                        hasMicPermission = hasMic,
                        onMicClick = ::handlePanelMicClick,
                        onStopClick = ::handlePanelStopClick,
                        onConfirmAction = { actionEngine.approvePendingAction(speakResponse = true) },
                        onCancelAction = { actionEngine.cancelPendingAction(speakResponse = false) },
                        onStopScreenShare = { ScreenCaptureService.stop(this@SpaidyOverlayService) },
                        onClosePanel = ::collapsePanel,
                        onOpenMainApp = ::openMainAppAndCollapse,
                        onDisableService = ::stopServiceGracefully,
                    )
                }
            }
        }

        val container = FrameLayout(this).apply {
            setViewTreeLifecycleOwner(overlayLifecycleOwner)
            setViewTreeViewModelStoreOwner(overlayLifecycleOwner)
            setViewTreeSavedStateRegistryOwner(overlayLifecycleOwner)
            addView(composeView)
        }

        try {
            windowManager.addView(container, params)
            panelContainer = container
            panelParams = params
            bubbleContainer?.visibility = FrameLayout.GONE
            isExpanded = true
            SpaidyOverlayStateHolder.setExpanded(true)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach floating panel view", e)
            SpaidyOverlayStateHolder.setError(getString(R.string.overlay_error_attach_failed))
        }
    }

    private fun collapsePanel() {
        removePanelView()
        bubbleContainer?.visibility = FrameLayout.VISIBLE
        isExpanded = false
        SpaidyOverlayStateHolder.setExpanded(false)
    }

    private fun handlePanelMicClick() {
        if (!SpaidyOverlayPermissionHelper.hasMicrophonePermission(this)) {
            SpaidyOverlayStateHolder.setError(getString(R.string.overlay_mic_permission_needed))
            return
        }
        SpaidyOverlayStateHolder.setError(null)
        brain.cancelActiveRequest()
        if (voiceEngine.snapshot.value.sessionState == SpaidyAudioSessionState.LISTENING) {
            voiceEngine.stopListening()
        } else {
            // Update FGS type before starting real speech capture where Android 14+ permits it
            updateForegroundNotification(micActive = true)
            currentNotifShowsMic = true
            voiceEngine.startListening()
        }
    }

    private fun handlePanelStopClick() {
        brain.cancelActiveRequest()
        visionEngine.cancelAnalysis()
        actionEngine.cancelActiveAction()
        voiceEngine.stopAll()
        SpaidyOverlayStateHolder.setError(null)
    }

    private fun openMainAppAndCollapse() {
        collapsePanel()
        runCatching {
            startActivity(SpaidyOverlayPermissionHelper.createReturnToAppIntent(this))
        }
    }

    private fun removeBubbleView() {
        bubbleContainer?.let { view ->
            runCatching { windowManager.removeViewImmediate(view) }
        }
        bubbleContainer = null
        bubbleParams = null
    }

    private fun removePanelView() {
        panelContainer?.let { view ->
            runCatching { windowManager.removeViewImmediate(view) }
        }
        panelContainer = null
        panelParams = null
    }

    private fun computeBubbleBounds(): BubbleBounds {
        val widthPx: Int
        val heightPx: Int
        val topInset: Int
        val bottomInset: Int

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                android.view.WindowInsets.Type.systemBars(),
            )
            widthPx = metrics.bounds.width()
            heightPx = metrics.bounds.height()
            topInset = insets.top + dpToPx(8)
            bottomInset = insets.bottom + dpToPx(12)
        } else {
            val dm = resources.displayMetrics
            widthPx = dm.widthPixels
            heightPx = dm.heightPixels
            topInset = dpToPx(32)
            bottomInset = dpToPx(24)
        }

        return BubbleBounds(
            screenWidth = widthPx,
            screenHeight = heightPx,
            bubbleSizePx = dpToPx(64),
            horizontalMarginPx = dpToPx(12),
            topInsetPx = topInset,
            bottomInsetPx = bottomInset,
        )
    }

    private fun loadSavedBubblePosition(bounds: BubbleBounds): BubblePosition {
        val prefs = getSharedPreferences(OVERLAY_PREFS, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY_BUBBLE_X) || !prefs.contains(KEY_BUBBLE_Y)) {
            return SpaidyBubbleMath.defaultPosition(bounds)
        }
        return SpaidyBubbleMath.clamp(
            x = prefs.getInt(KEY_BUBBLE_X, bounds.maxX),
            y = prefs.getInt(KEY_BUBBLE_Y, bounds.minY),
            bounds = bounds,
        )
    }

    private fun saveBubblePosition(position: BubblePosition) {
        getSharedPreferences(OVERLAY_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_BUBBLE_X, position.x)
            .putInt(KEY_BUBBLE_Y, position.y)
            .apply()
    }

    private fun overlayWindowType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    private fun dpToPx(dp: Int): Int =
        (dp * resources.displayMetrics.density).toInt()

    private fun isNetworkConnected(): Boolean {
        return try {
            val manager = getSystemService(ConnectivityManager::class.java) ?: return true
            val network = manager.activeNetwork ?: return false
            val caps = manager.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (_: SecurityException) {
            true
        }
    }

    companion object {
        private const val TAG = "SpaidyOverlayService"
        private const val CHANNEL_ID = "spaidy_floating_assistant"
        private const val NOTIFICATION_ID = 4501
        private const val REQ_OPEN_APP = 101
        private const val REQ_STOP_SERVICE = 102

        private const val OVERLAY_PREFS = "spaidy_overlay_prefs"
        private const val KEY_BUBBLE_X = "bubble_x"
        private const val KEY_BUBBLE_Y = "bubble_y"

        const val ACTION_START = "com.spaidy.ai.overlay.START"
        const val ACTION_STOP = "com.spaidy.ai.overlay.STOP"
        const val ACTION_COLLAPSE = "com.spaidy.ai.overlay.COLLAPSE"
        const val ACTION_PAUSE_AUDIO = "com.spaidy.ai.overlay.PAUSE_AUDIO"

        fun start(context: Context): Boolean {
            if (!SpaidyOverlayPermissionHelper.canDrawOverlays(context)) {
                SpaidyOverlayStateHolder.setError(
                    context.getString(R.string.overlay_error_permission_needed),
                )
                return false
            }
            val intent = Intent(context, SpaidyOverlayService::class.java).apply {
                action = ACTION_START
            }
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                true
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start SpaidyOverlayService", e)
                SpaidyOverlayStateHolder.setError(
                    context.getString(R.string.overlay_error_service_blocked),
                )
                false
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, SpaidyOverlayService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.stopService(intent) }
            SpaidyOverlayStateHolder.setRunning(false)
        }

        fun pauseAudio(context: Context) {
            if (!SpaidyOverlayStateHolder.status.value.isRunning) return
            val intent = Intent(context, SpaidyOverlayService::class.java).apply {
                action = ACTION_PAUSE_AUDIO
            }
            runCatching { context.startService(intent) }
        }
    }
}
