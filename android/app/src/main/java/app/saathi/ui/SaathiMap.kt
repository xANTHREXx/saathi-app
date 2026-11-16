package app.saathi.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import app.saathi.ui.theme.Saathi
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polygon

/*
 * One map look for every map in the app. Tiles are recoloured into the indigo ramp so streets
 * read as quiet structure; the only strong colours on a map are her own (indigo) and the
 * community's (madder). Trip map and community map both build on this.
 */

/** Tiles, tint and chrome shared by every map. No stock zoom buttons: pinch and double-tap do it. */
internal fun MapView.saathiStyle(dark: Boolean) {
    setTileSource(TileSourceFactory.MAPNIK)
    zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
    overlayManager.tilesOverlay.setColorFilter(if (dark) indigoNight() else indigoDay())
}

/**
 * Map tiles recoloured into the palette: luminance only, inverted for night, mapped onto the
 * indigo ramp, so streets read as quiet structure under her line instead of a coloured map.
 */
private fun indigoRamp(lo: FloatArray, hi: FloatArray, invert: Boolean): ColorMatrixColorFilter {
    val (wr, wg, wb) = Triple(0.30f, 0.59f, 0.11f)
    val sign = if (invert) -1f else 1f
    fun row(i: Int): FloatArray {
        val span = (hi[i] - lo[i]) / 255f
        val base = if (invert) hi[i] else lo[i]
        return floatArrayOf(sign * wr * span, sign * wg * span, sign * wb * span, 0f, base)
    }
    return ColorMatrixColorFilter(ColorMatrix(row(0) + row(1) + row(2) + floatArrayOf(0f, 0f, 0f, 1f, 0f)))
}

private fun indigoNight() = indigoRamp(floatArrayOf(10f, 14f, 30f), floatArrayOf(52f, 64f, 110f), invert = true)
private fun indigoDay() = indigoRamp(floatArrayOf(190f, 196f, 214f), floatArrayOf(250f, 251f, 253f), invert = false)

/** Where she is: a soft halo and a dot with a white ring. */
internal fun MapView.addYouMarker(p: GeoPoint, color: Int) {
    overlays += Polygon(this).apply {
        points = Polygon.pointsAsCircle(p, 140.0)
        fillPaint.color = (color and 0x00FFFFFF) or 0x33000000
        outlinePaint.color = android.graphics.Color.TRANSPARENT
    }
    overlays += Polygon(this).apply {
        points = Polygon.pointsAsCircle(p, 45.0)
        fillPaint.color = color
        outlinePaint.apply { this.color = android.graphics.Color.WHITE; strokeWidth = 6f }
    }
}

/**
 * Community reports as banded cloth. Each report adds a cone of warmth that fades to nothing at
 * [radiusM]; where they overlap the sum climbs, and the sum is cut into three stepped bands with a
 * crisp contour at each step. The bands stay light enough that the streets under them still read,
 * so a warm patch can be placed ("that junction"), and nothing on the map is a single report.
 */
internal class BandHeatOverlay(
    private val pts: List<GeoPoint>,
    color: Int,
    private val radiusM: Float = 220f,
) : Overlay() {
    private val rgb = color and 0x00FFFFFF
    private val levels = floatArrayOf(0.3f, 0.75f, 1.25f)
    private val fills = intArrayOf(0x2E, 0x52, 0x7A)
    private val lineAlphas = intArrayOf(0x8C, 0xC0, 0xF0)
    private val lineWidthsDp = floatArrayOf(1f, 1.4f, 1.8f)
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val path = Path()
    private var field = FloatArray(0)
    private var bmp: Bitmap? = null

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow || pts.isEmpty()) return
        val proj = mapView.projection
        val r = proj.metersToPixels(radiusM).coerceIn(24f, 260f)
        val g = (r / 10f).coerceIn(4f, 12f)
        val nx = (canvas.width / g).toInt() + 2
        val ny = (canvas.height / g).toInt() + 2
        if (field.size != nx * ny) field = FloatArray(nx * ny) else field.fill(0f)
        val reach = (r / g).toInt() + 1
        for (p in pts) {
            val px = proj.toPixels(p, null)
            val x = (px.x / g).toInt(); val y = (px.y / g).toInt()
            if (x < -reach || y < -reach || x > nx + reach || y > ny + reach) continue
            for (j in maxOf(0, y - reach)..minOf(ny - 1, y + reach)) for (i in maxOf(0, x - reach)..minOf(nx - 1, x + reach)) {
                val d = kotlin.math.hypot(i * g - px.x, j * g - px.y)
                if (d < r) field[j * nx + i] += 1f - d / r
            }
        }
        // Stepped fills, one pixel per cell, drawn scaled up with filtering so band edges are soft by a cell, no more.
        val b = bmp?.takeIf { it.width == nx && it.height == ny } ?: Bitmap.createBitmap(nx, ny, Bitmap.Config.ARGB_8888).also { bmp = it }
        val px = IntArray(nx * ny)
        for (n in px.indices) {
            val v = field[n]
            var a = 0
            for (k in levels.indices) if (v >= levels[k]) a = fills[k]
            px[n] = (a shl 24) or rgb
        }
        b.setPixels(px, 0, nx, 0, 0, nx, ny)
        canvas.drawBitmap(b, null, RectF(-g / 2, -g / 2, nx * g - g / 2, ny * g - g / 2), bmpPaint)
        // A crisp contour at each step (marching squares on the same grid).
        val dp = mapView.context.resources.displayMetrics.density
        for (k in levels.indices) {
            contour(levels[k], nx, ny, g)
            line.color = (lineAlphas[k] shl 24) or rgb
            line.strokeWidth = lineWidthsDp[k] * dp
            canvas.drawPath(path, line)
        }
    }

    private fun contour(level: Float, nx: Int, ny: Int, g: Float) {
        path.reset()
        fun v(i: Int, j: Int) = field[j * nx + i]
        for (j in 0 until ny - 1) for (i in 0 until nx - 1) {
            val a = v(i, j); val b = v(i + 1, j); val c = v(i + 1, j + 1); val d = v(i, j + 1)
            val k = (if (a >= level) 8 else 0) or (if (b >= level) 4 else 0) or (if (c >= level) 2 else 0) or (if (d >= level) 1 else 0)
            if (k == 0 || k == 15) continue
            val x = i * g; val y = j * g
            fun t(p: Float, q: Float) = (level - p) / (q - p)
            // Edge points: 0 top, 1 right, 2 bottom, 3 left.
            fun ex(e: Int) = when (e) { 0 -> x + g * t(a, b); 1 -> x + g; 2 -> x + g * t(d, c); else -> x }
            fun ey(e: Int) = when (e) { 0 -> y; 1 -> y + g * t(b, c); 2 -> y + g; else -> y + g * t(a, d) }
            fun seg(e1: Int, e2: Int) { path.moveTo(ex(e1), ey(e1)); path.lineTo(ex(e2), ey(e2)) }
            when (k) {
                1, 14 -> seg(3, 2); 2, 13 -> seg(2, 1); 3, 12 -> seg(3, 1); 4, 11 -> seg(0, 1)
                5 -> { seg(3, 0); seg(2, 1) }; 6, 9 -> seg(0, 2); 7, 8 -> seg(3, 0)
                10 -> { seg(0, 1); seg(3, 2) }
            }
        }
    }
}

/** Where an alert was raised on her trip: an ajrakh star with a white edge, the only stars on any map. */
internal class AlertStars(private val pts: List<GeoPoint>, color: Int) : Overlay() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = android.graphics.Color.WHITE }
    private val sq = Path()

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow || pts.isEmpty()) return
        val dp = mapView.context.resources.displayMetrics.density
        for (p in pts) {
            val px = mapView.projection.toPixels(p, null)
            star(canvas, px.x.toFloat(), px.y.toFloat(), 10.5f * dp, edge)
            star(canvas, px.x.toFloat(), px.y.toFloat(), 8.5f * dp, fill)
        }
    }

    private fun star(c: Canvas, x: Float, y: Float, r: Float, paint: Paint) {
        val s = r * 0.72f
        sq.reset(); sq.addRect(x - s, y - s, x + s, y + s, Path.Direction.CW)
        c.drawPath(sq, paint)
        c.save(); c.rotate(45f, x, y); c.drawPath(sq, paint); c.restore()
    }
}

/** A floating panel over a map, in the same family as the map chip: tonal ground, hairline, big corners. */
@Composable
internal fun MapPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.97f))
            .border(1.dp, Saathi.colors.hair, shape),
        content = content,
    )
}
