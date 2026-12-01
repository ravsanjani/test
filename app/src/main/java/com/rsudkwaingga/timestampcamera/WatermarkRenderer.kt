package com.rsudkwaingga.timestampcamera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.location.Location
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

data class WatermarkData(
    val name: String,
    val takenAt: Date,
    val address: String?,
    val location: Location?,
    val map: Bitmap?
)

object WatermarkRenderer {

    fun render(src: Bitmap, d: WatermarkData): Bitmap {
        val bmp = if (src.isMutable && src.config == Bitmap.Config.ARGB_8888) src
        else src.copy(Bitmap.Config.ARGB_8888, true)
        val w = bmp.width.toFloat()
        val h = bmp.height.toFloat()
        val u = min(w, h) / 1080f
        val pad = 28f * u
        val mapSize = min(w, h) * 0.28f
        val textW = (w - mapSize - pad * 3).toInt()
        val canvas = Canvas(bmp)

        val bold = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 46f * u; typeface = Typeface.DEFAULT_BOLD
        }
        val normal = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 34f * u
        }

        val time = SimpleDateFormat("dd/MM/yyyy - HH:mm:ss", Locale.US).format(d.takenAt)
        val loc = d.location
        val coord = if (loc == null) {
            "Koordinat: tidak tersedia"
        } else {
            buildString {
                append(String.format(Locale.US, "Lat: %.6f  Lon: %.6f", loc.latitude, loc.longitude))
                if (loc.hasAltitude()) append(String.format(Locale.US, "  Alt: %.1f m", loc.altitude))
                if (loc.hasAccuracy()) append(String.format(Locale.US, "  (±%.0f m)", loc.accuracy))
            }
        }
        val layouts = listOf(
            layout(d.name.ifBlank { "-" }, bold, textW),
            layout(time, normal, textW),
            layout(d.address ?: "Alamat tidak tersedia", normal, textW),
            layout(coord, normal, textW)
        )
        val gap = 8f * u
        val textH = layouts.sumOf { it.height.toDouble() }.toFloat() + gap * (layouts.size - 1)
        val panelH = max(textH, mapSize) + pad * 2
        val top = h - panelH

        canvas.drawRect(0f, top, w, h, Paint().apply { color = 0xAA000000.toInt() })

        var y = top + pad + (panelH - pad * 2 - textH) / 2f
        for (l in layouts) {
            canvas.save()
            canvas.translate(pad, y)
            l.draw(canvas)
            canvas.restore()
            y += l.height + gap
        }

        val mapRect = RectF(w - pad - mapSize, top + (panelH - mapSize) / 2f, w - pad, top + (panelH + mapSize) / 2f)
        if (d.map != null) {
            canvas.drawBitmap(d.map, null, mapRect, Paint(Paint.FILTER_BITMAP_FLAG))
            val attr = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 16f * u }
            canvas.drawText("© OpenStreetMap", mapRect.left + 6f * u, mapRect.bottom - 6f * u, attr)
        } else {
            canvas.drawRect(mapRect, Paint().apply { color = Color.DKGRAY })
            val t = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE; textSize = 24f * u; textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Peta tidak tersedia", mapRect.centerX(), mapRect.centerY(), t)
        }
        canvas.drawRect(mapRect, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 3f * u
        })
        return bmp
    }

    private fun layout(text: String, paint: TextPaint, width: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, max(width, 1))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .build()
}
