package com.example.notivib.presentation.components.vib

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.graphics.PathParser

/**
 * Renders the colored Vib mascot ([VibMood]) onto a crisp square [Bitmap] for Android notification
 * `setLargeIcon(...)`, matching the Figma notification shade spec.
 */
object VibNotificationBitmap {

    private const val SIZE_PX = 192
    private const val COLOR_VIOLET = 0xFF7B4DFF.toInt()
    private const val COLOR_INK = 0xFF141118.toInt()
    private const val COLOR_DANGER = 0xFFFF5043.toInt()
    private const val COLOR_CREAM = 0xFFF5F0E8.toInt()

    private val cache = mutableMapOf<Triple<VibMood, Boolean, Int>, Bitmap>()

    fun render(context: Context, mood: VibMood, sizePx: Int = SIZE_PX): Bitmap {
        val isNight = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val key = Triple(mood, isNight, sizePx)
        synchronized(cache) {
            cache[key]?.let { return it }
        }

        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val scale = sizePx / 240f
        canvas.scale(scale, scale)

        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        fun drawFill(data: String, color: Int) {
            fill.color = color
            canvas.drawPath(PathParser.createPathFromPathData(data), fill)
        }

        fun drawStroke(data: String, color: Int, width: Float) {
            stroke.color = color
            stroke.strokeWidth = width
            canvas.drawPath(PathParser.createPathFromPathData(data), stroke)
        }

        when (mood) {
            VibMood.CALM -> {
                drawFill(VibPathData.CALM_LEFT_FOOT, COLOR_VIOLET)
                drawFill(VibPathData.CALM_RIGHT_FOOT, COLOR_VIOLET)
                drawFill(VibPathData.CALM_TUFT, COLOR_VIOLET)
                drawStroke(VibPathData.CALM_TUFT, COLOR_VIOLET, 12f)
                drawFill(VibPathData.CALM_BODY, COLOR_VIOLET)
                drawFill(VibPathData.CALM_LEFT_EYE_WHITE, Color.WHITE)
                drawFill(VibPathData.CALM_RIGHT_EYE_WHITE, Color.WHITE)
                drawFill(VibPathData.CALM_LEFT_PUPIL, COLOR_INK)
                drawFill(VibPathData.CALM_LEFT_GLINT, Color.WHITE)
                drawFill(VibPathData.CALM_RIGHT_PUPIL, COLOR_INK)
                drawFill(VibPathData.CALM_RIGHT_GLINT, Color.WHITE)
                drawStroke(VibPathData.CALM_LEFT_BROW, COLOR_INK, 10f)
                drawStroke(VibPathData.CALM_RIGHT_BROW, COLOR_INK, 10f)
                drawStroke(VibPathData.CALM_MOUTH, COLOR_INK, 7f)
            }

            VibMood.ALERT -> {
                val shakeColor = if (isNight) COLOR_CREAM else COLOR_INK
                drawStroke(VibPathData.ALERT_SHAKE_MARKS, shakeColor, 8f)
                drawFill(VibPathData.CALM_LEFT_FOOT, COLOR_VIOLET)
                drawFill(VibPathData.CALM_RIGHT_FOOT, COLOR_VIOLET)
                drawFill(VibPathData.ALERT_TUFT, COLOR_VIOLET)
                drawStroke(VibPathData.ALERT_TUFT, COLOR_VIOLET, 12f)
                drawFill(VibPathData.ALERT_BODY, COLOR_VIOLET)
                drawFill(VibPathData.ALERT_LEFT_EYE_WHITE, Color.WHITE)
                drawFill(VibPathData.ALERT_RIGHT_EYE_WHITE, Color.WHITE)
                drawFill(VibPathData.ALERT_LEFT_PUPIL, COLOR_INK)
                drawFill(VibPathData.ALERT_LEFT_GLINT, Color.WHITE)
                drawFill(VibPathData.ALERT_RIGHT_PUPIL, COLOR_INK)
                drawFill(VibPathData.ALERT_RIGHT_GLINT, Color.WHITE)
                drawStroke(VibPathData.ALERT_LEFT_BROW, COLOR_INK, 12f)
                drawStroke(VibPathData.ALERT_RIGHT_BROW, COLOR_INK, 12f)
                drawFill(VibPathData.ALERT_MOUTH, COLOR_INK)
                drawFill(VibPathData.ALERT_TONGUE, COLOR_DANGER)
            }

            VibMood.DOUBT -> {
                drawFill(VibPathData.CALM_LEFT_FOOT, COLOR_VIOLET)
                drawFill(VibPathData.CALM_RIGHT_FOOT, COLOR_VIOLET)
                drawFill(VibPathData.DOUBT_TUFT, COLOR_VIOLET)
                drawStroke(VibPathData.DOUBT_TUFT, COLOR_VIOLET, 12f)
                drawFill(VibPathData.DOUBT_BODY, COLOR_VIOLET)
                drawFill(VibPathData.DOUBT_LEFT_EYE_WHITE, Color.WHITE)
                drawFill(VibPathData.DOUBT_RIGHT_EYE_WHITE, Color.WHITE)
                drawFill(VibPathData.DOUBT_LEFT_PUPIL, COLOR_INK)
                drawFill(VibPathData.DOUBT_RIGHT_PUPIL, COLOR_INK)
                drawFill(VibPathData.DOUBT_RIGHT_GLINT, Color.WHITE)
                drawStroke(VibPathData.DOUBT_LEFT_BROW, COLOR_INK, 11f)
                drawStroke(VibPathData.DOUBT_RIGHT_BROW, COLOR_INK, 11f)
                drawStroke(VibPathData.DOUBT_MOUTH, COLOR_INK, 7f)
            }

            VibMood.HAPPY -> {
                drawFill(VibPathData.CALM_LEFT_FOOT, COLOR_VIOLET)
                drawFill(VibPathData.CALM_RIGHT_FOOT, COLOR_VIOLET)
                drawFill(VibPathData.HAPPY_TUFT, COLOR_VIOLET)
                drawStroke(VibPathData.HAPPY_TUFT, COLOR_VIOLET, 12f)
                drawFill(VibPathData.HAPPY_BODY, COLOR_VIOLET)
                drawStroke(VibPathData.HAPPY_LEFT_EYE, COLOR_INK, 13f)
                drawStroke(VibPathData.HAPPY_RIGHT_EYE, COLOR_INK, 13f)
                drawFill(VibPathData.HAPPY_MOUTH, COLOR_INK)
                drawStroke(VibPathData.HAPPY_MOUTH, COLOR_INK, 6f)
                drawFill(VibPathData.HAPPY_TONGUE, COLOR_DANGER)
            }

            VibMood.SLEEP -> {
                drawFill(VibPathData.SLEEP_TUFT, COLOR_VIOLET)
                drawStroke(VibPathData.SLEEP_TUFT, COLOR_VIOLET, 12f)
                drawFill(VibPathData.SLEEP_BODY, COLOR_VIOLET)
                drawStroke(VibPathData.SLEEP_LEFT_LID, COLOR_INK, 11f)
                drawStroke(VibPathData.SLEEP_RIGHT_LID, COLOR_INK, 11f)
                drawFill(VibPathData.SLEEP_MOUTH, COLOR_INK)
                drawStroke(VibPathData.SLEEP_ZZ, if (isNight) COLOR_CREAM else COLOR_INK, 7f)
            }
        }

        synchronized(cache) {
            cache[key] = bitmap
        }
        return bitmap
    }
}
