package com.example.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.MainActivity
import com.example.R
import com.example.accessibility.AuraAccessibilityService
import com.example.keyboard.FloatingKeyboardState
import com.example.keyboard.KeyboardMoveDirection
import com.example.media.TvMediaController
import com.example.optimization.TvMemoryCacheOptimizer
import com.example.ui.OverlayDisplayMode
import com.example.ui.TvDynamicBubbleView
import com.example.ui.theme.AuraRemoteTheme
import com.example.video.ActivePlayerBridge
import com.example.volume.TvVolumeController
import com.example.volume.VolumeStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference
import kotlin.math.abs

class AuraOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var overlayContainer: DraggableOverlayContainer? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null

    private lateinit var prefs: SharedPreferences
    private lateinit var volumeController: TvVolumeController
    private lateinit var mediaController: TvMediaController
    private val keyboardState = FloatingKeyboardState()
    private var prefListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    private var displayMode by mutableStateOf(OverlayDisplayMode.MINIMIZED_BUBBLE)
    private var isBubbleCollapsed by mutableStateOf(false)
    private var secondsRemaining by mutableIntStateOf(30)
    private var bubbleOpacity by mutableFloatStateOf(0.90f)
    private var keyboardOpacity by mutableFloatStateOf(0.90f)
    private var gestureStatusFeedback by mutableStateOf<String?>(null)
    private var volumeStatus by mutableStateOf(
        VolumeStatus(0, 100, 0, false, false, "Ready")
    )

    private val serviceJob = Job()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)
    private var timerJob: Job? = null
    private var feedbackJob: Job? = null

    // Drag tracking anchor coordinates
    private var dragAnchorX = 0
    private var dragAnchorY = 0

    companion object {
        private const val TAG = "AuraOverlayService"
        private const val CHANNEL_ID = "aura_tv_remote_channel"
        private const val NOTIFICATION_ID = 4031
        const val PREFS_NAME = "aura_remote_overlay_prefs"
        const val KEY_POS_X = "overlay_x"
        const val KEY_POS_Y = "overlay_y"
        const val KEY_KB_POS_X = "keyboard_pos_x"
        const val KEY_KB_POS_Y = "keyboard_pos_y"
        const val KEY_BUBBLE_OPACITY = "bubble_opacity"
        const val KEY_KEYBOARD_OPACITY = "keyboard_opacity"
        const val KEY_AUTO_SHOW_KEYBOARD = "auto_show_keyboard"
        const val ACTION_OPEN_KEYBOARD = "com.example.ACTION_OPEN_KEYBOARD"

        private var currentInstance: WeakReference<AuraOverlayService>? = null

        var isRunning: Boolean = false
            private set

        fun start(context: Context): Boolean {
            return try {
                val intent = Intent(context, AuraOverlayService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                true
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start AuraOverlayService", e)
                false
            }
        }

        fun stop(context: Context) {
            try {
                val intent = Intent(context, AuraOverlayService::class.java)
                context.stopService(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to stop AuraOverlayService", e)
            }
        }

        /**
         * Automatically triggers display of the floating keyboard on the TV.
         */
        fun triggerFloatingKeyboard(context: Context) {
            val service = currentInstance?.get()
            if (service != null && isRunning) {
                service.serviceScope.launch(Dispatchers.Main) {
                    service.isBubbleCollapsed = false
                    service.handleModeChange(OverlayDisplayMode.FLOATING_KEYBOARD)
                }
            } else {
                try {
                    val intent = Intent(context, AuraOverlayService::class.java).apply {
                        action = ACTION_OPEN_KEYBOARD
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        context.startForegroundService(intent)
                    } else {
                        context.startService(intent)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to trigger floating keyboard service", e)
                }
            }
        }

        /**
         * Moves the active floating keyboard in the specified direction.
         */
        fun moveCurrentKeyboard(direction: KeyboardMoveDirection) {
            val service = currentInstance?.get()
            service?.moveKeyboard(direction)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        currentInstance = WeakReference(this)
        prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        bubbleOpacity = prefs.getFloat(KEY_BUBBLE_OPACITY, 0.90f)
        keyboardOpacity = prefs.getFloat(KEY_KEYBOARD_OPACITY, 0.90f)

        prefListener = SharedPreferences.OnSharedPreferenceChangeListener { sp, key ->
            if (key == KEY_BUBBLE_OPACITY) {
                bubbleOpacity = sp.getFloat(KEY_BUBBLE_OPACITY, 0.90f)
            } else if (key == KEY_KEYBOARD_OPACITY) {
                keyboardOpacity = sp.getFloat(KEY_KEYBOARD_OPACITY, 0.90f)
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(prefListener)

        volumeController = TvVolumeController(this)
        mediaController = TvMediaController(this)
        volumeStatus = volumeController.getStatus()

        startAsForeground()

        if (!Settings.canDrawOverlays(this)) {
            Log.w(TAG, "SYSTEM_ALERT_WINDOW permission not granted. Stopping service.")
            stopSelf()
            return
        }

        initOverlayView()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_OPEN_KEYBOARD) {
            isBubbleCollapsed = false
            handleModeChange(OverlayDisplayMode.FLOATING_KEYBOARD)
        }
        return START_STICKY
    }

    private fun startAsForeground() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Aura TV Remote Floating Assistant",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps the dynamic floating bubble active above TV apps"
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }

        val launchIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.overlay_notification_title))
            .setContentText(getString(R.string.overlay_notification_text))
            .setSmallIcon(R.drawable.ic_stat_aura)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgType)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to promote service to foreground", e)
            stopSelf()
        }
    }

    private fun initOverlayView() {
        if (overlayContainer != null) return

        windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        if (windowManager == null) {
            Log.e(TAG, "WindowManager unavailable")
            stopSelf()
            return
        }

        val owner = OverlayLifecycleOwner().apply { start() }
        lifecycleOwner = owner

        val themedContext = ContextThemeWrapper(this, R.style.Theme_MyApplication)
        val initialX = prefs.getInt(KEY_POS_X, 80)
        val initialY = prefs.getInt(KEY_POS_Y, 80)

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            title = "AuraOverlayWindow"
            gravity = Gravity.TOP or Gravity.START
            x = initialX
            y = initialY
        }

        val composeView = ComposeView(themedContext).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)

            setContent {
                AuraRemoteTheme {
                    TvDynamicBubbleView(
                        mode = displayMode,
                        secondsRemaining = secondsRemaining,
                        volumeStatus = volumeStatus,
                        keyboardState = keyboardState,
                        volumeController = volumeController,
                        bubbleOpacity = bubbleOpacity,
                        keyboardOpacity = keyboardOpacity,
                        isBubbleCollapsed = isBubbleCollapsed,
                        gestureFeedback = gestureStatusFeedback,
                        onToggleBubbleCollapsed = {
                            toggleCollapsedBubbleState()
                        },
                        onHomeAction = {
                            resetInactivityTimer()
                            AuraAccessibilityService.performHomeAction(this@AuraOverlayService)
                            handleModeChange(OverlayDisplayMode.MINIMIZED_BUBBLE)
                        },
                        onModeChange = { newMode ->
                            if (newMode != OverlayDisplayMode.MINIMIZED_BUBBLE) {
                                isBubbleCollapsed = false
                            }
                            handleModeChange(newMode)
                        },
                        onMediaNext = {
                            resetInactivityTimer()
                            if (!ActivePlayerBridge.dispatchNext()) {
                                mediaController.skipNext()
                            }
                        },
                        onMediaPrev = {
                            resetInactivityTimer()
                            if (!ActivePlayerBridge.dispatchPrevious()) {
                                mediaController.skipPrevious()
                            }
                        },
                        onMediaPlayPause = {
                            resetInactivityTimer()
                            if (!ActivePlayerBridge.dispatchPlayPause()) {
                                mediaController.playPause()
                            }
                        },
                        onRightSwipe = {
                            resetInactivityTimer()
                            val swiped = AuraAccessibilityService.performRightSideVideoSwipe(this@AuraOverlayService)
                            if (!swiped) {
                                mediaController.skipNext()
                                showTransientFeedback("NEXT VIDEO")
                            } else {
                                showTransientFeedback("RIGHT SWIPE")
                            }
                        },
                        onBoostMemory = {
                            resetInactivityTimer()
                            serviceScope.launch {
                                val report = TvMemoryCacheOptimizer.optimizeTvPerformance(this@AuraOverlayService)
                                showTransientFeedback("BOOSTED")
                                Toast.makeText(
                                    this@AuraOverlayService,
                                    report.toSummaryText(),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        onResetPosition = {
                            resetBubblePosition()
                        },
                        onCloseService = {
                            stopSelf()
                        },
                        onInteraction = {
                            resetInactivityTimer()
                        },
                        onMoveKeyboard = { direction ->
                            resetInactivityTimer()
                            moveKeyboard(direction)
                        },
                        onSubmitText = {
                            resetInactivityTimer()
                            // Submission itself is handled once inside FloatingKeyboardScreen;
                            // auto-minimize to bubble so user can see results on TV.
                            handleModeChange(OverlayDisplayMode.MINIMIZED_BUBBLE)
                        }
                    )
                }
            }
        }

        val container = DraggableOverlayContainer(themedContext).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            contentDescription = "aura_overlay_root"
            isDragEnabled = true
            dragSlopMultiplier = 1.0f

            onDragStart = {
                val params = this@AuraOverlayService.layoutParams
                if (params != null) {
                    dragAnchorX = params.x
                    dragAnchorY = params.y
                    feedbackJob?.cancel()
                    gestureStatusFeedback = "DRAGGING"
                }
            }

            onDragMove = { dx, dy ->
                val params = this@AuraOverlayService.layoutParams
                if (params != null) {
                    val dm = resources.displayMetrics
                    val (clampedX, clampedY) = OverlayDragBoundsHelper.clampPosition(
                        x = dragAnchorX + dx,
                        y = dragAnchorY + dy,
                        viewWidth = width.coerceAtLeast(100),
                        viewHeight = height.coerceAtLeast(48),
                        screenWidth = dm.widthPixels,
                        screenHeight = dm.heightPixels
                    )
                    params.x = clampedX
                    params.y = clampedY

                    try {
                        windowManager?.updateViewLayout(this, params)
                    } catch (e: Exception) {
                        Log.e(TAG, "updateViewLayout drag error", e)
                    }
                }
            }

            onDragEnd = { wasFling, velocityX, _ ->
                val params = this@AuraOverlayService.layoutParams
                if (params != null) {
                    // If user flings horizontally fast in minimized mode, dock smoothly to that screen edge
                    if (wasFling && displayMode == OverlayDisplayMode.MINIMIZED_BUBBLE && abs(velocityX) > 1200f) {
                        val dm = resources.displayMetrics
                        val (snapX, snapY) = OverlayDragBoundsHelper.snapToNearestEdge(
                            x = params.x,
                            y = params.y,
                            viewWidth = width.coerceAtLeast(100),
                            viewHeight = height.coerceAtLeast(48),
                            screenWidth = dm.widthPixels,
                            screenHeight = dm.heightPixels,
                            velocityX = velocityX
                        )
                        params.x = snapX
                        params.y = snapY
                        try {
                            windowManager?.updateViewLayout(this, params)
                        } catch (e: Exception) {
                            Log.e(TAG, "updateViewLayout edge snap error", e)
                        }
                    }

                    val isKbMode = displayMode == OverlayDisplayMode.FLOATING_KEYBOARD
                    prefs.edit()
                        .putInt(if (isKbMode) KEY_KB_POS_X else KEY_POS_X, params.x)
                        .putInt(if (isKbMode) KEY_KB_POS_Y else KEY_POS_Y, params.y)
                        .apply()
                    Log.i(TAG, "Saved repositioned ${if (isKbMode) "keyboard" else "bubble"} coordinates: (${params.x}, ${params.y})")
                }
                gestureStatusFeedback = null
            }

            onCollapseGesture = {
                collapseToMinimizedState()
            }

            onLongPressGesture = {
                toggleCollapsedOrMinimize()
            }

            onBackKeyPressed = {
                if (displayMode == OverlayDisplayMode.FLOATING_KEYBOARD) {
                    handleModeChange(OverlayDisplayMode.EXPANDED_PANEL)
                    true
                } else {
                    false
                }
            }

            addView(
                composeView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }

        overlayContainer = container
        try {
            windowManager?.addView(overlayContainer, layoutParams)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to add overlay view to WindowManager", e)
            overlayContainer = null
            owner.destroy()
            lifecycleOwner = null
            stopSelf()
        }
    }

    private fun showTransientFeedback(message: String) {
        feedbackJob?.cancel()
        gestureStatusFeedback = message
        feedbackJob = serviceScope.launch {
            delay(1100L)
            if (gestureStatusFeedback == message) {
                gestureStatusFeedback = null
            }
        }
    }

    private fun collapseToMinimizedState() {
        when (displayMode) {
            OverlayDisplayMode.FLOATING_KEYBOARD,
            OverlayDisplayMode.EXPANDED_PANEL -> {
                isBubbleCollapsed = false
                handleModeChange(OverlayDisplayMode.MINIMIZED_BUBBLE)
                showTransientFeedback("MINIMIZED")
            }
            OverlayDisplayMode.MINIMIZED_BUBBLE -> {
                if (!isBubbleCollapsed) {
                    isBubbleCollapsed = true
                    showTransientFeedback("COLLAPSED")
                }
            }
        }
    }

    private fun toggleCollapsedOrMinimize() {
        if (displayMode != OverlayDisplayMode.MINIMIZED_BUBBLE) {
            isBubbleCollapsed = false
            handleModeChange(OverlayDisplayMode.MINIMIZED_BUBBLE)
            showTransientFeedback("MINIMIZED")
        } else {
            toggleCollapsedBubbleState()
        }
    }

    private fun toggleCollapsedBubbleState() {
        isBubbleCollapsed = !isBubbleCollapsed
        showTransientFeedback(if (isBubbleCollapsed) "COLLAPSED" else "EXPANDED")
    }

    private fun computeCenteredKeyboardCoordinates(): Pair<Int, Int> {
        val dm = resources.displayMetrics
        val density = dm.density
        val kbWidthPx = (430f * density).toInt().coerceAtMost((dm.widthPixels * 0.92f).toInt())
        val kbHeightPx = (290f * density).toInt().coerceAtMost((dm.heightPixels * 0.85f).toInt())
        val centerX = ((dm.widthPixels - kbWidthPx) / 2).coerceAtLeast(12)
        val centerY = ((dm.heightPixels - kbHeightPx) / 2).coerceAtLeast(12)
        return centerX to centerY
    }

    private fun handleModeChange(newMode: OverlayDisplayMode) {
        val previousMode = displayMode
        displayMode = newMode
        resetInactivityTimer()

        val container = overlayContainer ?: return
        val params = layoutParams ?: return

        when (newMode) {
            OverlayDisplayMode.MINIMIZED_BUBBLE -> {
                container.isDragEnabled = true
                container.dragSlopMultiplier = 1.0f
                params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                if (previousMode == OverlayDisplayMode.FLOATING_KEYBOARD) {
                    params.x = prefs.getInt(KEY_POS_X, 80)
                    params.y = prefs.getInt(KEY_POS_Y, 80)
                }
                stopTimer()
            }
            OverlayDisplayMode.EXPANDED_PANEL -> {
                container.isDragEnabled = true
                container.dragSlopMultiplier = 1.4f
                params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                if (previousMode == OverlayDisplayMode.FLOATING_KEYBOARD) {
                    params.x = prefs.getInt(KEY_POS_X, 80)
                    params.y = prefs.getInt(KEY_POS_Y, 80)
                }
                startTimer()
            }
            OverlayDisplayMode.FLOATING_KEYBOARD -> {
                // Allow dragging keyboard with higher slop so typing keys remains crisp
                container.isDragEnabled = true
                container.dragSlopMultiplier = 2.5f
                params.flags = WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                val (defaultCenterX, defaultCenterY) = computeCenteredKeyboardCoordinates()
                params.x = prefs.getInt(KEY_KB_POS_X, defaultCenterX)
                params.y = prefs.getInt(KEY_KB_POS_Y, defaultCenterY)
                startTimer()
            }
        }

        try {
            windowManager?.updateViewLayout(container, params)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update layout params for mode change", e)
        }
    }

    private fun startTimer() {
        stopTimer()
        secondsRemaining = 30
        timerJob = serviceScope.launch {
            while (isActive && secondsRemaining > 0) {
                delay(1000L)
                secondsRemaining--
            }
            if (secondsRemaining <= 0 && displayMode != OverlayDisplayMode.MINIMIZED_BUBBLE) {
                handleModeChange(OverlayDisplayMode.MINIMIZED_BUBBLE)
            }
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    private fun resetInactivityTimer() {
        secondsRemaining = 30
        volumeStatus = volumeController.getStatus()
        if (displayMode != OverlayDisplayMode.MINIMIZED_BUBBLE && (timerJob == null || !timerJob!!.isActive)) {
            startTimer()
        }
    }

    private fun resetBubblePosition() {
        val container = overlayContainer ?: return
        val params = layoutParams ?: return
        params.x = 80
        params.y = 80
        prefs.edit().putInt(KEY_POS_X, 80).putInt(KEY_POS_Y, 80).apply()
        try {
            windowManager?.updateViewLayout(container, params)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to reset position", e)
        }
    }

    /**
     * Shifts the custom floating keyboard across the screen in the specified direction.
     */
    fun moveKeyboard(direction: KeyboardMoveDirection) {
        val container = overlayContainer ?: return
        val params = layoutParams ?: return
        val dm = resources.displayMetrics
        val screenWidth = dm.widthPixels
        val screenHeight = dm.heightPixels
        val stepX = (90f * dm.density).toInt()
        val stepY = (70f * dm.density).toInt()

        when (direction) {
            KeyboardMoveDirection.LEFT -> {
                params.x = (params.x - stepX).coerceAtLeast(10)
            }
            KeyboardMoveDirection.RIGHT -> {
                params.x = (params.x + stepX).coerceAtMost((screenWidth - 300).coerceAtLeast(100))
            }
            KeyboardMoveDirection.UP -> {
                params.y = (params.y - stepY).coerceAtLeast(10)
            }
            KeyboardMoveDirection.DOWN -> {
                params.y = (params.y + stepY).coerceAtMost((screenHeight - 200).coerceAtLeast(100))
            }
            KeyboardMoveDirection.CENTER -> {
                val (cx, cy) = computeCenteredKeyboardCoordinates()
                params.x = cx
                params.y = cy
            }
        }

        val isKbMode = displayMode == OverlayDisplayMode.FLOATING_KEYBOARD
        prefs.edit()
            .putInt(if (isKbMode) KEY_KB_POS_X else KEY_POS_X, params.x)
            .putInt(if (isKbMode) KEY_KB_POS_Y else KEY_POS_Y, params.y)
            .apply()

        try {
            windowManager?.updateViewLayout(container, params)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update layout params on move", e)
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            if (displayMode != OverlayDisplayMode.MINIMIZED_BUBBLE) {
                handleModeChange(OverlayDisplayMode.MINIMIZED_BUBBLE)
            }
            TvMemoryCacheOptimizer.trimLightweightMemory()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        if (currentInstance?.get() == this) {
            currentInstance = null
        }
        if (::prefs.isInitialized) {
            prefListener?.let { prefs.unregisterOnSharedPreferenceChangeListener(it) }
        }
        stopTimer()
        feedbackJob?.cancel()
        serviceJob.cancel()
        if (overlayContainer != null && windowManager != null) {
            try {
                windowManager?.removeView(overlayContainer)
            } catch (e: Exception) {
                Log.e(TAG, "Error removing overlay view in onDestroy", e)
            }
            overlayContainer = null
        }
        lifecycleOwner?.destroy()
        lifecycleOwner = null
    }
}
