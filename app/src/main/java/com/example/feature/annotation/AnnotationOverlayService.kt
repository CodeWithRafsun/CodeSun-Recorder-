package com.example.feature.annotation

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.example.core.permissions.PermissionManager
import com.example.feature.recorder.RecordingStateHolder

class AnnotationOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var canvasView: AnnotationCanvasView? = null
    private var toolbarContainer: LinearLayout? = null
    private var isToolbarHidden = false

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
        if (!PermissionManager.hasOverlayPermission(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (canvasView == null) {
            attachOverlays()
        }
        return START_NOT_STICKY
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun attachOverlays() {
        windowManager = getSystemService(WindowManager::class.java)
        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val canvas = AnnotationCanvasView(this)
        val canvasParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        )
        canvasView = canvas
        runCatching { windowManager?.addView(canvas, canvasParams) }

        val barParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dp(24)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(10), 0, dp(10), 0)
        }

        val toolsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EB101010"))
                cornerRadius = dp(22).toFloat()
                setStroke(dp(1), Color.parseColor("#FF292929"))
            }
        }

        val quickTools = listOf(
            AnnotationTool.PEN to "Pen",
            AnnotationTool.HIGHLIGHTER to "Hi",
            AnnotationTool.ARROW to "↗",
            AnnotationTool.RECTANGLE to "□",
            AnnotationTool.CIRCLE to "○",
            AnnotationTool.NUMBERED_MARKER to "#",
            AnnotationTool.LASER to "◉",
            AnnotationTool.SPOTLIGHT to "◎",
            AnnotationTool.ERASER to "⌫",
            AnnotationTool.SELECT_MOVE to "✥",
        )

        val buttons = mutableListOf<Pair<AnnotationTool, TextView>>()
        fun refreshToolStyles() {
            buttons.forEach { (tool, tv) ->
                val selected = canvas.activeTool == tool
                tv.background = GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setColor(if (selected) Color.parseColor("#FF10B981") else Color.parseColor("#FF181818"))
                }
                tv.setTextColor(if (selected) Color.BLACK else Color.WHITE)
            }
        }

        quickTools.forEach { (tool, label) ->
            val tv = TextView(this).apply {
                text = label
                textSize = 11f
                gravity = Gravity.CENTER
                minWidth = dp(38)
                minHeight = dp(34)
                setPadding(dp(8), dp(4), dp(8), dp(4))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    dp(34),
                ).apply { rightMargin = dp(4) }
                setOnClickListener {
                    canvas.activeTool = tool
                    refreshToolStyles()
                }
            }
            buttons.add(tool to tv)
            toolsRow.addView(tv)
        }
        refreshToolStyles()

        // Color swatches
        AnnotationPalette.colors.take(5).forEach { colorInt ->
            val swatch = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(dp(24), dp(24)).apply {
                    leftMargin = dp(4)
                    rightMargin = dp(4)
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(colorInt)
                    setStroke(dp(1), Color.parseColor("#FF525252"))
                }
                setOnClickListener { canvas.activeColor = colorInt }
            }
            toolsRow.addView(swatch)
        }

        fun actionPill(text: String, fg: Int = Color.WHITE, onClick: () -> Unit): TextView = TextView(this).apply {
            this.text = text
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(fg)
            minWidth = dp(36)
            minHeight = dp(34)
            setPadding(dp(6), dp(4), dp(6), dp(4))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(34)).apply {
                leftMargin = dp(4)
            }
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#FF181818"))
            }
            setOnClickListener { onClick() }
        }

        toolsRow.addView(actionPill("↶") { canvas.undo() })
        toolsRow.addView(actionPill("↷") { canvas.redo() })
        toolsRow.addView(actionPill("Clear", Color.parseColor("#FFF59E0B")) { canvas.clearAll() })
        toolsRow.addView(actionPill("✕", Color.parseColor("#FFEF4444")) { stopSelf() })

        val scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(toolsRow)
        }
        root.addView(scroll)

        var hideToggle: TextView? = null
        val toggleView = actionPill("Hide Bar") {
            isToolbarHidden = !isToolbarHidden
            scroll.visibility = if (isToolbarHidden) View.GONE else View.VISIBLE
            hideToggle?.text = if (isToolbarHidden) "Show Tools" else "Hide Bar"
        }
        hideToggle = toggleView
        root.addView(toggleView.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(30),
            ).apply { topMargin = dp(6) }
        })

        toolbarContainer = root
        runCatching { windowManager?.addView(root, barParams) }
        RecordingStateHolder.update { it.copy(isDrawingOverlayActive = true) }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Live Annotation Overlay", NotificationManager.IMPORTANCE_MIN)
            )
        }
    }

    private fun buildNotification(): Notification = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_menu_edit)
        .setContentTitle("Annotation Layer Active")
        .setContentText("Drawing tools enabled over screen")
        .setSilent(true)
        .build()

    override fun onDestroy() {
        toolbarContainer?.let { runCatching { windowManager?.removeView(it) } }
        canvasView?.let { runCatching { windowManager?.removeView(it) } }
        toolbarContainer = null
        canvasView = null
        RecordingStateHolder.update { it.copy(isDrawingOverlayActive = false) }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "codesun_annotation_channel"
        const val NOTIF_ID = 1003

        fun start(context: Context) {
            val i = Intent(context, AnnotationOverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(i)
            } else {
                context.startService(i)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AnnotationOverlayService::class.java))
        }
    }
}
