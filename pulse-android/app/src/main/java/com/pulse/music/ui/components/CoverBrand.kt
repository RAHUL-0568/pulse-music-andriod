package com.pulse.music.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.sin

/** A spot where the music server's covers carry a round teal logo: centre and radius as parts of the width. */
data class LogoSpot(val x: Float, val y: Float, val r: Float)

private val spots = listOf(LogoSpot(0.087f, 0.087f, 0.040f), LogoSpot(0.150f, 0.150f, 0.064f), LogoSpot(0.913f, 0.087f, 0.040f))

private fun teal(c: Int): Boolean {
    val r = c shr 16 and 0xFF
    val g = c shr 8 and 0xFF
    val b = c and 0xFF
    return r < 110 && g > 140 && b > 130 && kotlin.math.abs(g - b) < 60
}

/** The spot holding the logo, or null: most of a ring just inside it must be teal. [pixel] reads one point. */
fun logoSpot(width: Int, height: Int, pixel: (Int, Int) -> Int): LogoSpot? = spots.firstOrNull { s ->
    (0 until 16).count {
        val a = it * Math.PI / 8
        val x = ((s.x + 0.82f * s.r * cos(a)) * width).toInt().coerceIn(0, width - 1)
        val y = ((s.y + 0.82f * s.r * sin(a)) * height).toInt().coerceIn(0, height - 1)
        teal(pixel(x, y))
    } >= 11
}

/** Paints Pulse's own mark over the server's logo on cover pictures. */
class CoverBrand(private val url: String) : coil.transform.Transformation {
    override val cacheKey = "pulse-cover-1"

    override suspend fun transform(input: Bitmap, size: coil.size.Size): Bitmap {
        val spot = logoSpot(input.width, input.height) { x, y -> input.getPixel(x, y) }
        // one cover has a "saavn" word at the bottom instead of the round logo
        val word = "EmergingArtists" in url
        if (spot == null && !word) return input
        val out = input.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val w = out.width.toFloat()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (word) {
            paint.color = Color.BLACK
            canvas.drawRoundRect(RectF(0.03f * w, 0.87f * w, 0.30f * w, 0.97f * w), 0.02f * w, 0.02f * w, paint)
        }
        if (spot != null) {
            val x = spot.x * w
            val y = spot.y * out.height
            val r = spot.r * w * 1.25f
            paint.color = 0xFFFF3B4E.toInt()
            canvas.drawCircle(x, y, r, paint)
            paint.color = Color.WHITE
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = r * 0.16f
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeJoin = Paint.Join.ROUND
            // the Pulse heartbeat line
            canvas.drawPath(Path().apply {
                moveTo(x - 0.65f * r, y)
                lineTo(x - 0.28f * r, y)
                lineTo(x - 0.08f * r, y - 0.45f * r)
                lineTo(x + 0.18f * r, y + 0.45f * r)
                lineTo(x + 0.36f * r, y)
                lineTo(x + 0.65f * r, y)
            }, paint)
        }
        return out
    }
}
