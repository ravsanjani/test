package com.rsudkwaingga.timestampcamera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

/** Membuat potongan peta (OpenStreetMap) dengan pin di titik lokasi. Butuh internet; null bila gagal. */
object MapTiles {
    private const val Z = 17

    suspend fun fetch(lat: Double, lon: Double): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val n = (1 shl Z).toDouble()
            val xf = (lon + 180.0) / 360.0 * n
            val latRad = Math.toRadians(lat)
            val yf = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n
            val tx = floor(xf).toInt()
            val ty = floor(yf).toInt()
            val px = ((xf - tx) * 256).toInt()
            val py = ((yf - ty) * 256).toInt()

            val out = Bitmap.createBitmap(768, 768, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            c.drawColor(Color.LTGRAY)

            val tiles = coroutineScope {
                (-1..1).flatMap { dy ->
                    (-1..1).map { dx -> async { Triple(dx, dy, download(tx + dx, ty + dy)) } }
                }.awaitAll()
            }
            var ok = 0
            for ((dx, dy, b) in tiles) {
                if (b != null) {
                    c.drawBitmap(b, (dx + 1) * 256f, (dy + 1) * 256f, null)
                    ok++
                }
            }
            if (ok == 0) return@withContext null

            val cx = 256 + px
            val cy = 256 + py
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.RED }
            val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 6f
            }
            c.drawCircle(cx.toFloat(), cy.toFloat(), 18f, fill)
            c.drawCircle(cx.toFloat(), cy.toFloat(), 18f, ring)

            Bitmap.createBitmap(out, cx - 256, cy - 256, 512, 512)
        } catch (e: Exception) {
            null
        }
    }

    private fun download(x: Int, y: Int): Bitmap? = try {
        val conn = URL("https://tile.openstreetmap.org/$Z/$x/$y.png").openConnection() as HttpURLConnection
        conn.connectTimeout = 5000
        conn.readTimeout = 5000
        conn.setRequestProperty("User-Agent", "TimestampCamera/1.0 (RSUD Kwaingga)")
        conn.inputStream.use { BitmapFactory.decodeStream(it) }
    } catch (e: Exception) {
        null
    }
}
