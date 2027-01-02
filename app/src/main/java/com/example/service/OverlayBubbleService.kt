package com.example.service

import android.Manifest
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.ScreenPulseApp
import com.example.data.live.LiveSessionManager
import com.example.data.model.ActionTaskStatus
import com.example.data.model.CaptureStatus
import com.example.data.model.EmotionMood
import com.example.data.model.ScreenPointerTarget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Floating draggable corner bubble (`SYSTEM_ALERT_WINDOW`) with snap-to-edge behavior
 * and an expandable compact chat sheet that never forces the user to leave their active app.
 * Long-pressing the bubble or tapping Stop tears down capture, audio, and the overlay cleanly.
 */
class OverlayBubbleService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var sessionManager: LiveSessionManager
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var bubbleView: FrameLayout? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var bubbleRing: GradientDrawable? = null
    private var bubbleDot: View? = null
    private var bubbleGlyph: TextView? = null

    private var sheetView: LinearLayout? = null
    private var sheetParams: WindowManager.LayoutParams? = null
    private var sheetStatusText: TextView? = null
    private var sheetReplyText: TextView? = null
    private var sheetInput: EditText? = null
    private var sheetMuteButton: Button? = null
    private var sheetInterruptButton: Button? = null
    private var sheetReadAllButton: Button? = null
    private var sheetModeNotice: TextView? = null
    private var magicPointerView: MagicPointerOverlayView? = null

    private var isSheetExpanded = false
    private var lastForegroundMicIncluded: Boolean? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WindowManager::class.java)
        sessionManager = (application as ScreenPulseApp).container.liveSessionManager
        ScreenControlBridge.overlayVisibilitySetter = { visible ->
            setOverlaysVisibleForCapture(visible)
        }
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                tearDownAll(stopCaptureAndSession = false)
                return START_NOT_STICKY
            }

            ACTION_STOP_ALL -> {
                tearDownAll(stopCaptureAndSession = true)
                return START_NOT_STICKY
            }

            else -> {
                if (!Settings.canDrawOverlays(this)) {
                    Log.w(TAG, "SYSTEM_ALERT_WINDOW permission not granted.")
                    sessionManager.setOverlayActive(false)
                    stopSelf()
                    return START_NOT_STICKY
                }
                promoteToForeground()
                if (bubbleView == null) {
                    attachBubble()
                    observeSessionState()
                }
                sessionManager.setOverlayActive(true)
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        lastForegroundMicIncluded = null
        ScreenControlBridge.overlayVisibilitySetter = null
        removeOverlayViews()
        serviceScope.cancel()
        sessionManager.setOverlayActive(false)
        super.onDestroy()
    }

    private fun setOverlaysVisibleForCapture(visible: Boolean) {
        val alpha = if (visible) 1f else 0f
        val visibility = if (visible) View.VISIBLE else View.INVISIBLE
        bubbleView?.let {
            it.alpha = alpha
            it.visibility = visibility
        }
        sheetView?.let {
            it.alpha = alpha
            it.visibility = visibility
        }
        magicPointerView?.let {
            it.alpha = alpha
            it.visibility = visibility
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun promoteToForeground(micActive: Boolean = sessionManager.snapshot.value.isMicActive) {
        val hasMicPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val includeMicFgs = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && micActive && hasMicPermission
        if (lastForegroundMicIncluded == includeMicFgs) return
        lastForegroundMicIncluded = includeMicFgs

        val openIntent = PendingIntent.getActivity(
            this,
            200,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val closeIntent = PendingIntent.getService(
            this,
            201,
            stopAllIntent(this),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("ScreenPulse floating bubble active")
            .setContentText("Tap bubble to chat, long-press to stop capture & audio.")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openIntent)
            .addAction(0, "Stop All", closeIntent)
            .build()

        val fgsType = when {
            includeMicFgs -> ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            else -> 0
        }
        runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
        }.onFailure { err ->
            Log.w(TAG, "Unable to set foreground type=$fgsType, falling back to DATA_SYNC", err)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    ServiceCompat.startForeground(
                        this,
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    )
                }
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachBubble() {
        val sizePx = dp(58)
        val marginPx = dp(12)

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = screenWidth() - sizePx - marginPx
            y = (screenHeight() * 0.28f).toInt()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        }
        broadcastBubbleCenter(params, sizePx)

        val ringDrawable = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#EE121826"))
            setStroke(dp(3), Color.parseColor("#22D3EE"))
        }
        bubbleRing = ringDrawable

        val container = FrameLayout(this).apply {
            background = ringDrawable
            elevation = dp(10).toFloat()
            contentDescription = "ScreenPulse Live bubble. Tap to open chat, long-press to stop."
        }

        val glyph = TextView(this).apply {
            text = "SP"
            setTextColor(Color.parseColor("#E6F7FF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        bubbleGlyph = glyph
        container.addView(
            glyph,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        val dotSize = dp(11)
        val dot = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#34D399"))
                setStroke(dp(2), Color.parseColor("#0B0F17"))
            }
        }
        bubbleDot = dot
        container.addView(
            dot,
            FrameLayout.LayoutParams(dotSize, dotSize).apply {
                gravity = Gravity.TOP or Gravity.END
                topMargin = dp(4)
                marginEnd = dp(4)
            }
        )

        val longPressHandler = Handler(Looper.getMainLooper())
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false
        var longPressed = false

        val longPressRunnable = Runnable {
            longPressed = true
            vibrateLight()
            tearDownAll(stopCaptureAndSession = true)
        }

        container.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    longPressed = false
                    longPressHandler.postDelayed(longPressRunnable, 650L)
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) {
                        moved = true
                        longPressHandler.removeCallbacks(longPressRunnable)
                    }
                    params.x = (initialX + dx).coerceIn(0, screenWidth() - sizePx)
                    params.y = (initialY + dy).coerceIn(dp(48), screenHeight() - sizePx - dp(64))
                    runCatching { windowManager.updateViewLayout(container, params) }
                    broadcastBubbleCenter(params, sizePx)
                    if (isSheetExpanded) {
                        positionSheetNearBubble()
                    }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    longPressHandler.removeCallbacks(longPressRunnable)
                    if (!longPressed) {
                        if (!moved) {
                            toggleChatSheet()
                        } else {
                            snapBubbleToEdge(params, container, sizePx, marginPx)
                        }
                    }
                    true
                }

                else -> false
            }
        }

        bubbleParams = params
        bubbleView = container
        runCatching { windowManager.addView(container, params) }
            .onFailure {
                Log.e(TAG, "Failed adding bubble overlay", it)
                stopSelf()
            }
    }

    private fun snapBubbleToEdge(
        params: WindowManager.LayoutParams,
        view: View,
        bubbleSize: Int,
        margin: Int
    ) {
        val currentX = params.x
        val midpoint = screenWidth() / 2
        val targetX = if (currentX + bubbleSize / 2 < midpoint) {
            margin
        } else {
            screenWidth() - bubbleSize - margin
        }

        ValueAnimator.ofInt(currentX, targetX).apply {
            duration = 220L
            interpolator = DecelerateInterpolator()
            addUpdateListener { animator ->
                params.x = animator.animatedValue as Int
                runCatching { windowManager.updateViewLayout(view, params) }
                broadcastBubbleCenter(params, bubbleSize)
                if (isSheetExpanded) positionSheetNearBubble()
            }
            start()
        }
    }

    private fun broadcastBubbleCenter(params: WindowManager.LayoutParams, bubbleSize: Int) {
        val w = screenWidth().toFloat().coerceAtLeast(1f)
        val h = screenHeight().toFloat().coerceAtLeast(1f)
        val cx = (params.x + bubbleSize * 0.5f) / w
        val cy = (params.y + bubbleSize * 0.5f) / h
        ScreenControlBridge.updateBubbleNormCenter(cx, cy)
        magicPointerView?.updateBubbleCenter(cx, cy)
    }

    private fun toggleChatSheet() {
        if (isSheetExpanded) {
            collapseChatSheet()
        } else {
            expandChatSheet()
        }
    }

    private fun expandChatSheet() {
        ScreenControlBridge.refreshAccessibilityState(this)
        if (sheetView != null) {
            isSheetExpanded = true
            positionSheetNearBubble()
            return
        }

        val sheetWidth = (screenWidth() - dp(32)).coerceAtMost(dp(340))
        val params = WindowManager.LayoutParams(
            sheetWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            elevation = dp(16).toFloat()
            background = GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setColor(Color.parseColor("#F50E1420"))
                setStroke(dp(1), Color.parseColor("#2A3A57"))
            }
        }

        // Header row
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val statusTv = TextView(this).apply {
            text = "ScreenPulse · Standby"
            setTextColor(Color.parseColor("#22D3EE"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.MONOSPACE
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        sheetStatusText = statusTv
        header.addView(statusTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val openAppBtn = buildCompactActionButton("App", "#1E293B", "#E2E8F0") {
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            startActivity(intent)
            collapseChatSheet()
        }
        header.addView(openAppBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(36)).apply {
            marginEnd = dp(6)
        })

        val closeSheetBtn = buildCompactActionButton("Hide", "#1E293B", "#94A3B8") {
            collapseChatSheet()
        }
        header.addView(closeSheetBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(36)))
        card.addView(header)

        // Live AI / capture mode status pill
        val noticeTv = TextView(this).apply {
            text = "Battery-smart snapshot · Bubble auto-hides before capture"
            setTextColor(Color.parseColor("#34D399"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setPadding(0, dp(4), 0, dp(6))
        }
        sheetModeNotice = noticeTv
        card.addView(noticeTv)

        // Latest reply container
        val replyTv = TextView(this).apply {
            text = "Ask a question about what is on your screen."
            setTextColor(Color.parseColor("#E2E8F0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 5
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#182235"))
            }
        }
        sheetReplyText = replyTv
        card.addView(
            replyTv,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        )

        // Input row
        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val input = EditText(this).apply {
            hint = "Ask about this screen…"
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            maxLines = 2
            imeOptions = EditorInfo.IME_ACTION_SEND
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor("#1A2336"))
                setStroke(dp(1), Color.parseColor("#2B3B59"))
            }
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    sendFromSheet()
                    true
                } else {
                    false
                }
            }
        }
        sheetInput = input
        inputRow.addView(
            input,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
        )

        val sendBtn = buildCompactActionButton("Send", "#22D3EE", "#081018") {
            sendFromSheet()
        }
        inputRow.addView(sendBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(42)))
        card.addView(inputRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(8)
        })

        // Quick screen-control row (Read All + gestures)
        val gestureRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val readAllBtn = buildCompactActionButton("Read All", "#0F3D4C", "#22D3EE") {
            val snap = sessionManager.snapshot.value
            if (snap.isAutoReading) {
                sessionManager.stopAutoRead()
            } else if (!snap.accessibilityConnected) {
                collapseChatSheet()
                val intent = Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(MainActivity.EXTRA_OPEN_ACCESSIBILITY_GUIDE, true)
                }
                startActivity(intent)
            } else {
                collapseChatSheet()
                sessionManager.startAutoRead()
            }
        }
        sheetReadAllButton = readAllBtn
        gestureRow.addView(readAllBtn, LinearLayout.LayoutParams(0, dp(36), 1.4f).apply {
            marginEnd = dp(5)
        })

        val scrollDownBtn = buildCompactActionButton("↓", "#1E293B", "#E2E8F0") {
            sessionManager.performManualGesture("scroll down")
        }
        gestureRow.addView(scrollDownBtn, LinearLayout.LayoutParams(0, dp(36), 0.7f).apply {
            marginEnd = dp(5)
        })

        val scrollUpBtn = buildCompactActionButton("↑", "#1E293B", "#E2E8F0") {
            sessionManager.performManualGesture("scroll up")
        }
        gestureRow.addView(scrollUpBtn, LinearLayout.LayoutParams(0, dp(36), 0.7f).apply {
            marginEnd = dp(5)
        })

        val backBtn = buildCompactActionButton("Back", "#1E293B", "#E2E8F0") {
            sessionManager.performManualGesture("back")
        }
        gestureRow.addView(backBtn, LinearLayout.LayoutParams(0, dp(36), 0.9f))
        card.addView(
            gestureRow,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        )

        // Bottom controls row
        val controlsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val muteBtn = buildCompactActionButton("Mute", "#1E293B", "#E2E8F0") {
            sessionManager.toggleMute()
        }
        sheetMuteButton = muteBtn
        controlsRow.addView(muteBtn, LinearLayout.LayoutParams(0, dp(38), 1f).apply {
            marginEnd = dp(6)
        })

        val interruptBtn = buildCompactActionButton("Barge-In", "#2D1E38", "#C4B5FD") {
            sessionManager.interruptCurrentTurn(recordInterruption = true)
        }
        sheetInterruptButton = interruptBtn
        controlsRow.addView(interruptBtn, LinearLayout.LayoutParams(0, dp(38), 1f).apply {
            marginEnd = dp(6)
        })

        val stopAllBtn = buildCompactActionButton("Stop", "#3B1822", "#FB7185") {
            val snap = sessionManager.snapshot.value
            when {
                snap.actionGuide.status == ActionTaskStatus.GUIDING -> sessionManager.stopActionTask(announce = true)
                snap.isAutoReading -> sessionManager.stopAutoRead()
                else -> tearDownAll(stopCaptureAndSession = true)
            }
        }
        controlsRow.addView(stopAllBtn, LinearLayout.LayoutParams(0, dp(38), 1f))
        card.addView(controlsRow)

        sheetParams = params
        sheetView = card
        isSheetExpanded = true
        positionSheetNearBubble()
        runCatching { windowManager.addView(card, params) }
        renderLatestSnapshot()
    }

    private fun buildCompactActionButton(
        label: String,
        bgHex: String,
        textHex: String,
        onClick: () -> Unit
    ): Button = Button(this).apply {
        text = label
        isAllCaps = false
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setTextColor(Color.parseColor(textHex))
        setPadding(dp(10), 0, dp(10), 0)
        background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(Color.parseColor(bgHex))
        }
        setOnClickListener { onClick() }
    }

    private fun sendFromSheet() {
        val text = sheetInput?.text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) return
        sheetInput?.setText("")
        hideKeyboard()
        collapseChatSheet()
        sessionManager.sendPrompt(text)
    }

    private fun hideKeyboard() {
        sheetInput?.let { view ->
            val imm = getSystemService(InputMethodManager::class.java)
            imm?.hideSoftInputFromWindow(view.windowToken, 0)
        }
    }

    private fun positionSheetNearBubble() {
        val bParams = bubbleParams ?: return
        val sParams = sheetParams ?: return
        val sView = sheetView ?: return

        val sheetWidth = sParams.width
        sParams.x = ((screenWidth() - sheetWidth) / 2).coerceAtLeast(dp(12))
        val targetY = if (bParams.y < screenHeight() / 2) {
            bParams.y + dp(68)
        } else {
            (bParams.y - dp(250)).coerceAtLeast(dp(56))
        }
        sParams.y = targetY
        runCatching {
            if (sView.isAttachedToWindow) {
                windowManager.updateViewLayout(sView, sParams)
            }
        }
    }

    private fun collapseChatSheet() {
        hideKeyboard()
        sheetView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        sheetView = null
        sheetParams = null
        isSheetExpanded = false
    }

    private fun syncMagicPointerOverlay(
        target: ScreenPointerTarget?,
        guidingActive: Boolean,
        spotlightEnabled: Boolean
    ) {
        if (target != null || guidingActive) {
            if (magicPointerView == null) {
                val overlay = MagicPointerOverlayView(this)
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    overlayWindowType(),
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.START
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    }
                }
                val added = runCatching { windowManager.addView(overlay, params) }.isSuccess
                if (added) {
                    magicPointerView = overlay
                    val (bx, by) = ScreenControlBridge.bubbleNormCenter.value
                    overlay.updateBubbleCenter(bx, by)
                } else {
                    return
                }
            }
            magicPointerView?.updateState(target, guidingActive, spotlight = spotlightEnabled)
        } else {
            magicPointerView?.let { view ->
                runCatching { windowManager.removeView(view) }
            }
            magicPointerView = null
        }
    }

    private fun observeSessionState() {
        serviceScope.launch {
            combine(sessionManager.snapshot, sessionManager.settings) { snap, prefs ->
                snap to prefs
            }.collect { (snap, prefs) ->
                promoteToForeground(snap.isMicActive)
                val isActionGuiding = snap.actionGuide.status == ActionTaskStatus.GUIDING
                syncMagicPointerOverlay(
                    target = snap.actionGuide.activePointer,
                    guidingActive = isActionGuiding,
                    spotlightEnabled = prefs.spotlightOverlayEnabled
                )

                val isAffectionateMood = snap.currentMood == EmotionMood.FLIRTY ||
                    snap.currentMood == EmotionMood.CLINGY ||
                    snap.currentMood == EmotionMood.POUTY

                val ringColor = when {
                    isActionGuiding -> Color.parseColor("#A78BFA")
                    snap.isAutoReading -> Color.parseColor("#A78BFA")
                    isAffectionateMood -> Color.parseColor("#FB7185")
                    snap.isSpeaking -> Color.parseColor("#818CF8")
                    snap.frameTelemetry.captureStatus == CaptureStatus.PRIVACY_SHIELD ->
                        Color.parseColor("#FBBF24")
                    snap.frameTelemetry.captureStatus == CaptureStatus.CAPTURING ->
                        Color.parseColor("#22D3EE")
                    snap.accessibilityConnected -> Color.parseColor("#34D399")
                    else -> Color.parseColor("#475569")
                }
                bubbleRing?.setStroke(dp(3), ringColor)

                val dotColor = when {
                    isActionGuiding -> Color.parseColor("#22D3EE")
                    snap.isAutoReading || isAffectionateMood -> Color.parseColor("#F43F5E")
                    snap.isSpeaking -> Color.parseColor("#818CF8")
                    snap.frameTelemetry.captureStatus == CaptureStatus.PRIVACY_SHIELD ->
                        Color.parseColor("#FBBF24")
                    snap.frameTelemetry.captureStatus == CaptureStatus.CAPTURING || snap.accessibilityConnected ->
                        Color.parseColor("#34D399")
                    else -> Color.parseColor("#64748B")
                }
                (bubbleDot?.background as? GradientDrawable)?.setColor(dotColor)

                bubbleGlyph?.text = if (isAffectionateMood || (prefs.clingyFlirtyEnabled && snap.isSpeaking)) {
                    "♡"
                } else {
                    "SP"
                }

                if (isSheetExpanded) {
                    val moodTag = if (snap.currentMood != EmotionMood.NEUTRAL) " · ${snap.currentMood.label}" else ""
                    sheetStatusText?.text = when {
                        isActionGuiding -> "Action Step #${snap.actionGuide.stepCount.coerceAtLeast(1)} · ${snap.actionGuide.secondsUntilNextCheck}s check"
                        snap.isAutoReading -> "Reading page #${snap.autoReadPageIndex} · tap Stop"
                        else -> "${snap.companionVibe.companionName}$moodTag · ♡${snap.companionVibe.affectionLevel}%"
                    }
                    sheetModeNotice?.text = when {
                        isActionGuiding -> "Goal: ${snap.actionGuide.goal}"
                        snap.isAutoReading && snap.autoReadStatus.isNotBlank() -> snap.autoReadStatus
                        !snap.statusNotice.isNullOrBlank() -> snap.statusNotice
                        snap.companionVibe.innerThought.isNotBlank() -> "💭 ${snap.companionVibe.innerThought}"
                        snap.accessibilityConnected -> "Battery-smart snapshot · Bubble auto-hides before snap"
                        else -> "Screen Control OFF — tap Enable Control to snap & scroll"
                    }
                    sheetModeNotice?.setTextColor(
                        Color.parseColor(
                            when {
                                isActionGuiding || snap.isAutoReading -> "#22D3EE"
                                isAffectionateMood -> "#FB7185"
                                snap.accessibilityConnected -> "#34D399"
                                else -> "#FBBF24"
                            }
                        )
                    )
                    sheetReadAllButton?.text = when {
                        snap.isAutoReading -> "Stop Read"
                        !snap.accessibilityConnected -> "Enable Control"
                        else -> "Read All"
                    }
                    sheetReadAllButton?.setTextColor(
                        Color.parseColor(
                            when {
                                snap.isAutoReading -> "#FB7185"
                                !snap.accessibilityConnected -> "#FBBF24"
                                else -> "#22D3EE"
                            }
                        )
                    )
                    val previewText = when {
                        isActionGuiding && snap.actionGuide.currentInstruction.isNotBlank() ->
                            snap.actionGuide.currentInstruction
                        snap.streamingDraft.isNotBlank() -> snap.streamingDraft
                        snap.lastAssistantReply.isNotBlank() -> snap.lastAssistantReply
                        !snap.accessibilityConnected -> "Tap 'Enable Control' below so ScreenPulse can take a clean screenshot when you ask and scroll for you."
                        else -> "Ask a question about what is currently on your screen."
                    }
                    sheetReplyText?.text = previewText
                    sheetMuteButton?.text = if (prefs.isMuted) "Unmute" else "Mute"
                    sheetInterruptButton?.isEnabled = snap.isGenerating || snap.isSpeaking || snap.isAutoReading || isActionGuiding
                }
            }
        }
    }

    private fun renderLatestSnapshot() {
        val snap = sessionManager.snapshot.value
        val prefs = sessionManager.settings.value
        val moodTag = if (snap.currentMood != EmotionMood.NEUTRAL) " · ${snap.currentMood.label}" else ""
        sheetStatusText?.text = if (snap.isAutoReading) {
            "Reading page #${snap.autoReadPageIndex} · tap Stop"
        } else {
            "${snap.companionVibe.companionName}$moodTag · ♡${snap.companionVibe.affectionLevel}%"
        }
        sheetModeNotice?.text = when {
            !snap.statusNotice.isNullOrBlank() -> snap.statusNotice
            snap.companionVibe.innerThought.isNotBlank() -> "💭 ${snap.companionVibe.innerThought}"
            snap.accessibilityConnected -> "Battery-smart snapshot · Bubble auto-hides before snap"
            else -> "Screen Control OFF — tap Enable Control to snap & scroll"
        }
        sheetModeNotice?.setTextColor(
            Color.parseColor(if (snap.accessibilityConnected) "#34D399" else "#FBBF24")
        )
        sheetReadAllButton?.text = when {
            snap.isAutoReading -> "Stop Read"
            !snap.accessibilityConnected -> "Enable Control"
            else -> "Read All"
        }
        sheetReadAllButton?.setTextColor(
            Color.parseColor(
                when {
                    snap.isAutoReading -> "#FB7185"
                    !snap.accessibilityConnected -> "#FBBF24"
                    else -> "#22D3EE"
                }
            )
        )
        sheetReplyText?.text = snap.streamingDraft.ifBlank {
            snap.lastAssistantReply.ifBlank {
                if (!snap.accessibilityConnected) {
                    "Tap 'Enable Control' below so ScreenPulse can take a clean screenshot when you ask and scroll for you."
                } else {
                    "Ask a question about what is currently on your screen."
                }
            }
        }
        sheetMuteButton?.text = if (prefs.isMuted) "Unmute" else "Mute"
    }

    private fun tearDownAll(stopCaptureAndSession: Boolean) {
        collapseChatSheet()
        removeOverlayViews()
        if (stopCaptureAndSession) {
            runCatching { startService(ScreenCaptureService.stopIntent(this)) }
            sessionManager.disconnectAll()
        }
        sessionManager.setOverlayActive(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun removeOverlayViews() {
        magicPointerView?.let { runCatching { windowManager.removeView(it) } }
        magicPointerView = null
        bubbleView?.let { runCatching { windowManager.removeView(it) } }
        bubbleView = null
        sheetView?.let { runCatching { windowManager.removeView(it) } }
        sheetView = null
        isSheetExpanded = false
    }

    private fun vibrateLight() {
        runCatching {
            val vibrator = getSystemService(Vibrator::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createOneShot(35L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(35L)
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "ScreenPulse Floating Bubble",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps the draggable ScreenPulse Live corner bubble active over other apps."
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun overlayWindowType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    private fun screenWidth(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        windowManager.maximumWindowMetrics.bounds.width().coerceAtLeast(360)
    } else {
        resources.displayMetrics.widthPixels
    }

    private fun screenHeight(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        windowManager.maximumWindowMetrics.bounds.height().coerceAtLeast(640)
    } else {
        resources.displayMetrics.heightPixels
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()

    companion object {
        private const val TAG = "OverlayBubbleService"
        private const val CHANNEL_ID = "screenpulse_overlay"
        private const val NOTIFICATION_ID = 4102

        const val ACTION_SHOW = "com.example.action.OVERLAY_SHOW"
        const val ACTION_STOP = "com.example.action.OVERLAY_STOP"
        const val ACTION_STOP_ALL = "com.example.action.OVERLAY_STOP_ALL"

        fun showIntent(context: Context): Intent =
            Intent(context, OverlayBubbleService::class.java).apply { action = ACTION_SHOW }

        fun stopIntent(context: Context): Intent =
            Intent(context, OverlayBubbleService::class.java).apply { action = ACTION_STOP }

        fun stopAllIntent(context: Context): Intent =
            Intent(context, OverlayBubbleService::class.java).apply { action = ACTION_STOP_ALL }
    }
}
