package com.example.feature.annotation

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class AnnotationCanvasView(context: Context) : View(context) {

    var activeTool: AnnotationTool = AnnotationTool.PEN
    var activeColor: Int = AnnotationPalette.colors.first()
    var strokeWidth: Float = 9f
    var opacity: Float = 1.0f
    var pendingText: String = "Note"

    var onHistoryChanged: ((canUndo: Boolean, canRedo: Boolean, count: Int) -> Unit)? = null
    var onRequestTextInput: ((PointF) -> Unit)? = null

    private val elements = mutableListOf<AnnotationElement>()
    private val undoStack = mutableListOf<List<AnnotationElement>>()
    private val redoStack = mutableListOf<List<AnnotationElement>>()
    private var nextId = 1L
    private var nextMarkerNumber = 1

    private var activeElement: AnnotationElement? = null
    private var selectedId: Long? = null
    private var isDraggingResize = false
    private var lastTouch = PointF()

    private val laserTrail = mutableListOf<PointF>()
    private var pointerPos: PointF? = null
    private var isPointerDown = false

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.TRANSPARENT
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val selectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#10B981")
        style = Paint.Style.STROKE
        strokeWidth = 3f
        pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
    }

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.add(elements.toList())
        elements.clear()
        elements.addAll(undoStack.removeAt(undoStack.lastIndex))
        selectedId = null
        notifyHistory()
        invalidate()
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.add(elements.toList())
        elements.clear()
        elements.addAll(redoStack.removeAt(redoStack.lastIndex))
        selectedId = null
        notifyHistory()
        invalidate()
    }

    fun clearAll() {
        if (elements.isEmpty()) return
        pushUndoSnapshot()
        elements.clear()
        redoStack.clear()
        selectedId = null
        nextMarkerNumber = 1
        notifyHistory()
        invalidate()
    }

    fun addTextAnnotation(text: String, position: PointF) {
        if (text.isBlank()) return
        pushUndoSnapshot()
        redoStack.clear()
        elements.add(
            AnnotationElement(
                id = nextId++,
                tool = AnnotationTool.TEXT,
                color = activeColor,
                strokeWidth = strokeWidth,
                alpha = opacity,
                start = position,
                end = position,
                text = text.trim(),
            )
        )
        notifyHistory()
        invalidate()
    }

    fun renderToBitmap(backgroundColor: Int = Color.parseColor("#FF101010")): Bitmap {
        val w = width.coerceAtLeast(1080)
        val h = height.coerceAtLeast(1080)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(backgroundColor)
        draw(c)
        return bmp
    }

    private fun pushUndoSnapshot() {
        undoStack.add(elements.toList())
        if (undoStack.size > 40) undoStack.removeAt(0)
    }

    private fun notifyHistory() {
        onHistoryChanged?.invoke(undoStack.isNotEmpty(), redoStack.isNotEmpty(), elements.size)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val pt = PointF(event.x, event.y)
        pointerPos = pt

        when (activeTool) {
            AnnotationTool.LASER -> {
                handleLaserTouch(event.action, pt)
                return true
            }
            AnnotationTool.TOUCH_HIGHLIGHT, AnnotationTool.SPOTLIGHT -> {
                isPointerDown = event.action != MotionEvent.ACTION_UP && event.action != MotionEvent.ACTION_CANCEL
                if (!isPointerDown) pointerPos = null
                invalidate()
                return true
            }
            AnnotationTool.SELECT_MOVE -> {
                handleSelectMoveTouch(event.action, pt)
                return true
            }
            AnnotationTool.TEXT -> {
                if (event.action == MotionEvent.ACTION_UP) {
                    val cb = onRequestTextInput
                    if (cb != null) cb(pt) else addTextAnnotation(pendingText, pt)
                }
                return true
            }
            AnnotationTool.NUMBERED_MARKER -> {
                if (event.action == MotionEvent.ACTION_UP) {
                    pushUndoSnapshot()
                    redoStack.clear()
                    elements.add(
                        AnnotationElement(
                            id = nextId++,
                            tool = AnnotationTool.NUMBERED_MARKER,
                            color = activeColor,
                            strokeWidth = strokeWidth,
                            alpha = opacity,
                            start = pt,
                            end = pt,
                            number = nextMarkerNumber++,
                        )
                    )
                    notifyHistory()
                    invalidate()
                }
                return true
            }
            else -> handleDrawTouch(event.action, pt)
        }
        return true
    }

    private fun handleLaserTouch(action: Int, pt: PointF) {
        when (action) {
            MotionEvent.ACTION_DOWN -> {
                laserTrail.clear()
                laserTrail.add(pt)
                isPointerDown = true
            }
            MotionEvent.ACTION_MOVE -> {
                laserTrail.add(pt)
                if (laserTrail.size > 22) laserTrail.removeAt(0)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isPointerDown = false
                postDelayed({
                    laserTrail.clear()
                    pointerPos = null
                    invalidate()
                }, 420)
            }
        }
        invalidate()
    }

    private fun handleSelectMoveTouch(action: Int, pt: PointF) {
        when (action) {
            MotionEvent.ACTION_DOWN -> {
                lastTouch = pt
                val current = elements.firstOrNull { it.id == selectedId }
                if (current != null && current.points.isEmpty()) {
                    val b = current.bounds()
                    if (hypot(pt.x - b.right, pt.y - b.bottom) < 52f) {
                        pushUndoSnapshot()
                        isDraggingResize = true
                        return
                    }
                }
                val hit = elements.lastOrNull { it.bounds().contains(pt.x, pt.y) }
                selectedId = hit?.id
                isDraggingResize = false
                if (hit != null) pushUndoSnapshot()
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                val id = selectedId ?: return
                val idx = elements.indexOfFirst { it.id == id }
                if (idx < 0) return
                val dx = pt.x - lastTouch.x
                val dy = pt.y - lastTouch.y
                elements[idx] = if (isDraggingResize && elements[idx].points.isEmpty()) {
                    elements[idx].resized(pt)
                } else {
                    elements[idx].translated(dx, dy)
                }
                lastTouch = pt
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isDraggingResize = false
                notifyHistory()
            }
        }
    }

    private fun handleDrawTouch(action: Int, pt: PointF) {
        val isFreehand = activeTool == AnnotationTool.PEN ||
            activeTool == AnnotationTool.HIGHLIGHTER ||
            activeTool == AnnotationTool.MARKER ||
            activeTool == AnnotationTool.ERASER

        when (action) {
            MotionEvent.ACTION_DOWN -> {
                activeElement = AnnotationElement(
                    id = nextId++,
                    tool = activeTool,
                    color = activeColor,
                    strokeWidth = when (activeTool) {
                        AnnotationTool.HIGHLIGHTER -> strokeWidth * 3.0f
                        AnnotationTool.MARKER -> strokeWidth * 2.0f
                        AnnotationTool.ERASER -> strokeWidth * 3.2f
                        else -> strokeWidth
                    },
                    alpha = when (activeTool) {
                        AnnotationTool.HIGHLIGHTER -> 0.34f * opacity
                        AnnotationTool.MARKER -> 0.72f * opacity
                        else -> opacity
                    },
                    points = if (isFreehand) listOf(pt) else emptyList(),
                    start = pt,
                    end = pt,
                )
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                val cur = activeElement ?: return
                activeElement = if (isFreehand) {
                    cur.copy(points = cur.points + pt)
                } else {
                    cur.copy(end = pt)
                }
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                activeElement?.let { el ->
                    pushUndoSnapshot()
                    redoStack.clear()
                    elements.add(el)
                    notifyHistory()
                }
                activeElement = null
                invalidate()
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        elements.forEach { drawElement(canvas, it) }
        activeElement?.let { drawElement(canvas, it) }

        // Selection bounding box & resize handle
        selectedId?.let { id ->
            elements.firstOrNull { it.id == id }?.let { el ->
                val b = el.bounds()
                canvas.drawRoundRect(b, 12f, 12f, selectionPaint)
                if (el.points.isEmpty()) {
                    paint.style = Paint.Style.FILL
                    paint.color = Color.parseColor("#10B981")
                    paint.alpha = 255
                    canvas.drawCircle(b.right, b.bottom, 16f, paint)
                }
            }
        }

        // Laser pointer
        if (activeTool == AnnotationTool.LASER && laserTrail.isNotEmpty()) {
            for (i in 1 until laserTrail.size) {
                val frac = i.toFloat() / laserTrail.size
                paint.style = Paint.Style.STROKE
                paint.color = Color.parseColor("#EF4444")
                paint.alpha = (frac * 230).toInt()
                paint.strokeWidth = 6f + frac * 10f
                val p0 = laserTrail[i - 1]
                val p1 = laserTrail[i]
                canvas.drawLine(p0.x, p0.y, p1.x, p1.y, paint)
            }
            laserTrail.lastOrNull()?.let { tip ->
                paint.style = Paint.Style.FILL
                paint.color = Color.parseColor("#EF4444")
                paint.alpha = 110
                canvas.drawCircle(tip.x, tip.y, 26f, paint)
                paint.color = Color.WHITE
                paint.alpha = 255
                canvas.drawCircle(tip.x, tip.y, 9f, paint)
            }
        }

        // Touch highlight ring
        if (activeTool == AnnotationTool.TOUCH_HIGHLIGHT && isPointerDown) {
            pointerPos?.let { p ->
                paint.style = Paint.Style.FILL
                paint.color = activeColor
                paint.alpha = 70
                canvas.drawCircle(p.x, p.y, 44f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 5f
                paint.alpha = 220
                canvas.drawCircle(p.x, p.y, 44f, paint)
            }
        }

        // Spotlight dim cutout
        if (activeTool == AnnotationTool.SPOTLIGHT && isPointerDown) {
            pointerPos?.let { p ->
                val layer = canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
                canvas.drawColor(Color.argb(165, 0, 0, 0))
                val hole = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                }
                canvas.drawCircle(p.x, p.y, 130f, hole)
                canvas.restoreToCount(layer)
                paint.style = Paint.Style.STROKE
                paint.color = Color.parseColor("#10B981")
                paint.strokeWidth = 4f
                paint.alpha = 220
                canvas.drawCircle(p.x, p.y, 130f, paint)
            }
        }
    }

    private fun drawElement(canvas: Canvas, el: AnnotationElement) {
        if (el.tool == AnnotationTool.ERASER) {
            val path = buildSmoothPath(el.points)
            clearPaint.strokeWidth = el.strokeWidth
            canvas.drawPath(path, clearPaint)
            return
        }

        paint.color = el.color
        paint.alpha = (el.alpha.coerceIn(0.05f, 1f) * 255).toInt()
        paint.strokeWidth = el.strokeWidth
        paint.style = Paint.Style.STROKE
        paint.strokeCap = if (el.tool == AnnotationTool.MARKER) Paint.Cap.SQUARE else Paint.Cap.ROUND

        when (el.tool) {
            AnnotationTool.PEN, AnnotationTool.HIGHLIGHTER, AnnotationTool.MARKER -> {
                if (el.points.size == 1) {
                    paint.style = Paint.Style.FILL
                    canvas.drawCircle(el.points[0].x, el.points[0].y, el.strokeWidth / 2f, paint)
                } else {
                    canvas.drawPath(buildSmoothPath(el.points), paint)
                }
            }
            AnnotationTool.RECTANGLE -> {
                canvas.drawRect(rectFrom(el.start, el.end), paint)
            }
            AnnotationTool.ROUNDED_RECT -> {
                canvas.drawRoundRect(rectFrom(el.start, el.end), 24f, 24f, paint)
            }
            AnnotationTool.CIRCLE -> {
                val r = hypot(el.end.x - el.start.x, el.end.y - el.start.y)
                canvas.drawCircle(el.start.x, el.start.y, r, paint)
            }
            AnnotationTool.ELLIPSE -> {
                canvas.drawOval(rectFrom(el.start, el.end), paint)
            }
            AnnotationTool.LINE -> {
                canvas.drawLine(el.start.x, el.start.y, el.end.x, el.end.y, paint)
            }
            AnnotationTool.ARROW -> {
                drawArrow(canvas, el.start, el.end, doubleEnded = false, el.strokeWidth)
            }
            AnnotationTool.DOUBLE_ARROW -> {
                drawArrow(canvas, el.start, el.end, doubleEnded = true, el.strokeWidth)
            }
            AnnotationTool.CHECKMARK -> {
                val r = rectFrom(el.start, el.end)
                val path = Path().apply {
                    moveTo(r.left + r.width() * 0.12f, r.top + r.height() * 0.54f)
                    lineTo(r.left + r.width() * 0.42f, r.bottom - r.height() * 0.15f)
                    lineTo(r.right - r.width() * 0.10f, r.top + r.height() * 0.18f)
                }
                canvas.drawPath(path, paint)
            }
            AnnotationTool.CROSS_MARK -> {
                val r = rectFrom(el.start, el.end)
                canvas.drawLine(r.left, r.top, r.right, r.bottom, paint)
                canvas.drawLine(r.right, r.top, r.left, r.bottom, paint)
            }
            AnnotationTool.NUMBERED_MARKER -> {
                val radius = maxOf(26f, el.strokeWidth * 2.8f)
                paint.style = Paint.Style.FILL
                canvas.drawCircle(el.start.x, el.start.y, radius, paint)
                paint.color = if (el.color == Color.WHITE) Color.BLACK else Color.WHITE
                paint.textSize = radius * 1.15f
                paint.textAlign = Paint.Align.CENTER
                paint.isFakeBoldText = true
                val yOffset = -(paint.descent() + paint.ascent()) / 2f
                canvas.drawText(el.number.toString(), el.start.x, el.start.y + yOffset, paint)
            }
            AnnotationTool.TEXT -> {
                paint.style = Paint.Style.FILL
                paint.textSize = maxOf(34f, el.strokeWidth * 4.2f)
                paint.isFakeBoldText = true
                paint.textAlign = Paint.Align.LEFT
                canvas.drawText(el.text, el.start.x, el.start.y, paint)
            }
            else -> Unit
        }
    }

    private fun drawArrow(canvas: Canvas, start: PointF, end: PointF, doubleEnded: Boolean, width: Float) {
        canvas.drawLine(start.x, start.y, end.x, end.y, paint)
        val angle = atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble())
        val headLen = maxOf(24f, width * 3.4f)
        drawHead(canvas, end, angle, headLen)
        if (doubleEnded) {
            drawHead(canvas, start, angle + Math.PI, headLen)
        }
    }

    private fun drawHead(canvas: Canvas, tip: PointF, angle: Double, length: Float) {
        val spread = Math.toRadians(28.0)
        val x1 = (tip.x - length * cos(angle - spread)).toFloat()
        val y1 = (tip.y - length * sin(angle - spread)).toFloat()
        val x2 = (tip.x - length * cos(angle + spread)).toFloat()
        val y2 = (tip.y - length * sin(angle + spread)).toFloat()
        canvas.drawLine(tip.x, tip.y, x1, y1, paint)
        canvas.drawLine(tip.x, tip.y, x2, y2, paint)
    }

    private fun buildSmoothPath(points: List<PointF>): Path {
        val path = Path()
        if (points.isEmpty()) return path
        path.moveTo(points[0].x, points[0].y)
        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val cur = points[i]
            val midX = (prev.x + cur.x) / 2f
            val midY = (prev.y + cur.y) / 2f
            path.quadTo(prev.x, prev.y, midX, midY)
        }
        return path
    }

    private fun rectFrom(a: PointF, b: PointF): RectF = RectF(
        minOf(a.x, b.x),
        minOf(a.y, b.y),
        maxOf(a.x, b.x),
        maxOf(a.y, b.y),
    )
}
