package com.example.feature.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.example.CodeSunApp
import com.example.R
import com.example.core.common.Formatters
import com.example.core.permissions.PermissionManager
import com.example.core.storage.ToolbarEdgePosition
import com.example.feature.annotation.AnnotationOverlayService
import com.example.feature.recorder.RecordingPhase
import com.example.feature.recorder.RecordingStateHolder
import com.example.feature.recorder.ScreenRecordingService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class FloatingControlService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var containerView: LinearLayout? = null
    private var timerText: TextView? = null
    private var pauseButton: TextView? = null
    private var drawButton: TextView? = null
    private var expandButton: TextView? = null
    private var expandedRow: LinearLayout? = null
    private var isExpanded = true
    private var layoutParams: WindowManager.LayoutParams? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        val notif = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!PermissionManager.hasOverlayPermission(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (containerView == null) {
            scope.launch {
                val repo = (application as CodeSunApp).repository
                val settings = repo.settings.first()
                isExpanded = !settings.floatingCompactMode
                attachOverlay(settings.floatingOpacity, settings.floatingPosition)
                observeState()
            }
        }
        return START_NOT_STICKY
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun attachOverlay(opacity: Float, position: ToolbarEdgePosition) {
        windowManager = getSystemService(WindowManager::class.java)
        val dm = resources.displayMetrics

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = when (position) {
                ToolbarEdgePosition.LEFT -> dp(12)
                ToolbarEdgePosition.RIGHT -> dm.widthPixels - dp(210)
                else -> (dm.widthPixels - dp(220)) / 2
            }
            y = when (position) {
                ToolbarEdgePosition.BOTTOM -> dm.heightPixels - dp(160)
                else -> dp(110)
            }
        }
        layoutParams = params

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            alpha = opacity
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E6101010"))
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), Color.parseColor("#FF292929"))
            }
        }

        val dot = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply { rightMargin = dp(6) }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#FF10B981"))
            }
        }

        val timer = TextView(this).apply {
            text = "00:00"
            setTextColor(Color.WHITE)
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setPadding(dp(2), dp(4), dp(8), dp(4))
        }
        timerText = timer

        val actionsWrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = if (isExpanded) View.VISIBLE else View.GONE
        }
        expandedRow = actionsWrap

        val pause = makePillButton("❚❚", Color.parseColor("#FF181818"), Color.WHITE) {
            ScreenRecordingService.sendAction(this, ScreenRecordingService.ACTION_PAUSE_RESUME)
        }
        pauseButton = pause

        val stop = makePillButton("■", Color.parseColor("#FFEF4444"), Color.WHITE) {
            ScreenRecordingService.sendAction(this, ScreenRecordingService.ACTION_STOP)
        }

        val shot = makePillButton("◎", Color.parseColor("#FF181818"), Color.WHITE) {
            ScreenRecordingService.sendAction(this, ScreenRecordingService.ACTION_SCREENSHOT)
        }

        val draw = makePillButton("✎", Color.parseColor("#FF181818"), Color.parseColor("#FF10B981")) {
            val active = RecordingStateHolder.state.value.isDrawingOverlayActive
            if (active) {
                AnnotationOverlayService.stop(this)
                RecordingStateHolder.update { it.copy(isDrawingOverlayActive = false) }
            } else {
                AnnotationOverlayService.start(this)
                RecordingStateHolder.update { it.copy(isDrawingOverlayActive = true) }
            }
        }
        drawButton = draw

        val close = makePillButton("✕", Color.TRANSPARENT, Color.parseColor("#FF929292")) {
            stopSelf()
        }

        actionsWrap.addView(pause)
        actionsWrap.addView(stop)
        actionsWrap.addView(shot)
        actionsWrap.addView(draw)
        actionsWrap.addView(close)

        val toggle = makePillButton(if (isExpanded) "‹" else "›", Color.TRANSPARENT, Color.WHITE) {
            isExpanded = !isExpanded
            expandedRow?.visibility = if (isExpanded) View.VISIBLE else View.GONE
            expandButton?.text = if (isExpanded) "‹" else "›"
        }
        expandButton = toggle

        root.addView(dot)
        root.addView(timer)
        root.addView(actionsWrap)
        root.addView(toggle)

        enableDrag(root)
        containerView = root
        runCatching { windowManager?.addView(root, params) }
        RecordingStateHolder.update { it.copy(isFloatingOverlayActive = true) }
    }

    private fun makePillButton(
        label: String,
        bgColor: Int,
        fgColor: Int,
        onClick: () -> Unit,
    ): TextView = TextView(this).apply {
        text = label
        textSize = 13f
        gravity = Gravity.CENTER
        setTextColor(fgColor)
        minWidth = dp(34)
        minHeight = dp(34)
        layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply { leftMargin = dp(4) }
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(bgColor)
        }
        setOnClickListener { onClick() }
    }

    private fun enableDrag(view: View) {
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        view.setOnTouchListener { _, event ->
            val p = layoutParams ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = p.x
                    initialY = p.y
                    touchX = event.rawX
                    touchY = event.rawY
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    p.x = initialX + (event.rawX - touchX).toInt()
                    p.y = (initialY + (event.rawY - touchY).toInt()).coerceAtLeast(dp(24))
                    runCatching { windowManager?.updateViewLayout(view, p) }
                    true
                }
                else -> false
            }
        }
    }

    private fun observeState() {
        scope.launch {
            RecordingStateHolder.state.collect { state ->
                timerText?.text = when (state.phase) {
                    RecordingPhase.COUNTDOWN -> "-${state.countdownRemaining}s"
                    RecordingPhase.PAUSED -> "PAUSED"
                    RecordingPhase.SAVING -> "SAVING"
                    else -> Formatters.formatDuration(state.elapsedMs)
                }
                pauseButton?.text = if (state.phase == RecordingPhase.PAUSED) "▶" else "❚❚"
                drawButton?.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(
                        if (state.isDrawingOverlayActive) Color.parseColor("#FF10B981")
                        else Color.parseColor("#FF181818")
                    )
                }
                drawButton?.setTextColor(
                    if (state.isDrawingOverlayActive) Color.BLACK else Color.parseColor("#FF10B981")
                )
            }
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val ch = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_overlay),
                NotificationManager.IMPORTANCE_MIN,
            )
            nm?.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(): Notification = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_menu_view)
        .setContentTitle("Floating Controls Active")
        .setContentText("CodeSun Screen Studio toolbar")
        .setSilent(true)
        .build()

    override fun onDestroy() {
        containerView?.let { runCatching { windowManager?.removeView(it) } }
        containerView = null
        RecordingStateHolder.update { it.copy(isFloatingOverlayActive = false) }
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "codesun_overlay_channel"
        const val NOTIF_ID = 1002
        const val ACTION_STOP = "com.example.overlay.STOP"

        fun start(context: Context) {
            val i = Intent(context, FloatingControlService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(i)
            } else {
                context.startService(i)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingControlService::class.java))
        }
    }
}
