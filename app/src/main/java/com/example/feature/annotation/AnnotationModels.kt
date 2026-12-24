package com.example.feature.annotation

import android.graphics.Color
import android.graphics.PointF
import android.graphics.RectF

enum class AnnotationTool(val label: String, val group: ToolGroup) {
    PEN("Pen", ToolGroup.FREEHAND),
    HIGHLIGHTER("Highlight", ToolGroup.FREEHAND),
    MARKER("Marker", ToolGroup.FREEHAND),
    ERASER("Eraser", ToolGroup.FREEHAND),

    RECTANGLE("Rect", ToolGroup.SHAPE),
    ROUNDED_RECT("Round Rect", ToolGroup.SHAPE),
    CIRCLE("Circle", ToolGroup.SHAPE),
    ELLIPSE("Ellipse", ToolGroup.SHAPE),
    LINE("Line", ToolGroup.SHAPE),
    ARROW("Arrow", ToolGroup.SHAPE),
    DOUBLE_ARROW("2× Arrow", ToolGroup.SHAPE),
    CHECKMARK("Check", ToolGroup.SHAPE),
    CROSS_MARK("Cross", ToolGroup.SHAPE),
    NUMBERED_MARKER("Number", ToolGroup.SHAPE),
    TEXT("Text", ToolGroup.SHAPE),

    SELECT_MOVE("Move", ToolGroup.INTERACT),
    LASER("Laser", ToolGroup.POINTER),
    TOUCH_HIGHLIGHT("Touch", ToolGroup.POINTER),
    SPOTLIGHT("Spotlight", ToolGroup.POINTER),
}

enum class ToolGroup(val displayName: String) {
    FREEHAND("Draw"),
    SHAPE("Shapes"),
    INTERACT("Edit"),
    POINTER("Focus"),
}

data class AnnotationElement(
    val id: Long,
    val tool: AnnotationTool,
    val color: Int,
    val strokeWidth: Float,
    val alpha: Float,
    val points: List<PointF> = emptyList(),
    val start: PointF = PointF(),
    val end: PointF = PointF(),
    val text: String = "",
    val number: Int = 1,
) {
    fun bounds(): RectF {
        return if (points.isNotEmpty()) {
            var minX = Float.MAX_VALUE
            var minY = Float.MAX_VALUE
            var maxX = Float.MIN_VALUE
            var maxY = Float.MIN_VALUE
            points.forEach {
                if (it.x < minX) minX = it.x
                if (it.y < minY) minY = it.y
                if (it.x > maxX) maxX = it.x
                if (it.y > maxY) maxY = it.y
            }
            RectF(minX - 18f, minY - 18f, maxX + 18f, maxY + 18f)
        } else {
            val pad = maxOf(strokeWidth * 2f, 28f)
            RectF(
                minOf(start.x, end.x) - pad,
                minOf(start.y, end.y) - pad,
                maxOf(start.x, end.x) + pad,
                maxOf(start.y, end.y) + pad,
            )
        }
    }

    fun translated(dx: Float, dy: Float): AnnotationElement = copy(
        points = points.map { PointF(it.x + dx, it.y + dy) },
        start = PointF(start.x + dx, start.y + dy),
        end = PointF(end.x + dx, end.y + dy),
    )

    fun resized(newEnd: PointF): AnnotationElement = copy(end = newEnd)
}

object AnnotationPalette {
    val colors = listOf(
        Color.parseColor("#10B981"), // CodeSun Emerald
        Color.parseColor("#FFFFFF"), // Crisp White
        Color.parseColor("#EF4444"), // Studio Red
        Color.parseColor("#F59E0B"), // Amber
        Color.parseColor("#06B6D4"), // Cyan
        Color.parseColor("#8B5CF6"), // Violet
        Color.parseColor("#000000"), // Ink Black
    )
}
