package com.shilapi.xcertplay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.view.View
import androidx.core.content.ContextCompat
import com.shilapi.xcertplay.host.R
import com.shilapi.xcertplay.hud.ClusterTurnGuidance
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The GWM H7 cluster layer over the live CarPlay map, in a quiet "glass" style:
 * - navigation card (turn, distance, road; arrival, time and distance left), top centre or top left;
 * - now-playing card on the right while the iPhone reports a track;
 * - a slim lower row: fuel and range, speed, outside temperature and odometer.
 *
 * The cards imitate iOS glass with layered translucency, a top sheen, a hairline edge and a soft
 * shadow. Android 9 on the H7 cannot blur the separate map video layer beneath, so there is no
 * backdrop blur. Vehicle values come from [GwmVehicleData]; missing or stale values are left out.
 * The car's own lamps (READY, gear, drive mode, warnings) draw above this layer.
 */
internal class GwmClusterHudView(context: Context) : View(context) {
    private val fuelMarker = if (H7FuelDoorSide.leftForBuild()) FuelDoorMarker() else null
    private var snapshot: GwmVehicleData.Snapshot? = null
    private var guidance: ClusterTurnGuidance? = null
    private var music = ClusterMusicState.Snapshot()
    private var musicReceivedAt = 0L
    private var stopMusic: (() -> Unit)? = null

    private val light = Typeface.create("sans-serif-light", Typeface.NORMAL)
    private val regular = Typeface.create("sans-serif", Typeface.NORMAL)
    private val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val secondary = Color.argb(178, 235, 240, 248)
    private val label = Color.argb(140, 235, 240, 248)
    /** The one accent, used sparingly: turn arrow, fuel level and music progress. */
    private val accent = Color.rgb(143, 211, 255)

    private val body = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hairline = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(46, 255, 255, 255) }
    private val fade = Paint()
    private val bandSheen = Paint()
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(64, 255, 255, 255) }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(235, 255, 255, 255) }
    private val accentFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
    private val low = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 159, 10) }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(220, 255, 255, 255)
        strokeCap = Paint.Cap.ROUND
    }
    private val art = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rect = RectF()
    private val glassRect = RectF()
    private val clip = Path()
    private var glyph: Drawable? = null
    private var glyphRes = 0
    private val tick = Runnable { invalidate() }

    fun setSnapshot(next: GwmVehicleData.Snapshot?) {
        val valid = next.withValidOdometer()
        if (valid == snapshot) return
        snapshot = valid
        invalidate()
    }

    fun setGuidance(next: ClusterTurnGuidance?) {
        if (next == guidance) return
        guidance = next
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // Frosted dark band: mutes the map quickly so the lower row reads clearly.
        fade.shader = LinearGradient(0f, h * FADE_TOP, 0f, h.toFloat(),
            intArrayOf(Color.argb(0, 6, 10, 18), Color.argb(170, 6, 10, 18), Color.argb(212, 6, 10, 18), Color.argb(228, 6, 10, 18)),
            floatArrayOf(0f, 0.28f, 0.55f, 1f), Shader.TileMode.CLAMP)
        bandSheen.shader = LinearGradient(0f, h * (FADE_TOP + 0.03f), 0f, h * (FADE_TOP + 0.09f),
            Color.argb(26, 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        stopMusic = ClusterMusicState.observe {
            music = it
            musicReceivedAt = SystemClock.elapsedRealtime()
            invalidate()
        }
    }

    override fun onDetachedFromWindow() {
        stopMusic?.invoke()
        stopMusic = null
        removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        drawLowerRow(canvas, w, h)
        guidance?.takeIf { it.icon != 0 }?.let { drawNavigation(canvas, it, w, h) }
        if (AirPlayPersistence.loadGwmMusicCard(context)) drawMusic(canvas, w, h)
    }

    // ---- glass ----------------------------------------------------------------------------

    /** Frosted card: soft shadow, translucent body, top sheen, hairline edge and top highlight. */
    private fun drawGlass(canvas: Canvas, box: RectF, radius: Float) {
        // Soft shadow from a few widening, fading outlines (no blur filter on hardware layers).
        for (step in 3 downTo 1) {
            val grow = radius * 0.10f * step
            glassRect.set(box.left - grow, box.top - grow * 0.4f, box.right + grow, box.bottom + grow * 1.4f)
            shade.color = Color.argb(14 * (4 - step), 0, 0, 0)
            canvas.drawRoundRect(glassRect, radius + grow, radius + grow, shade)
        }
        body.shader = LinearGradient(0f, box.top, 0f, box.bottom,
            Color.argb(150, 44, 52, 66), Color.argb(178, 16, 20, 28), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(box, radius, radius, body)
        sheen.shader = LinearGradient(0f, box.top, 0f, box.top + box.height() * 0.6f,
            Color.argb(44, 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(box, radius, radius, sheen)
        edge.strokeWidth = maxOf(1.5f, box.height() * 0.008f)
        edge.shader = LinearGradient(0f, box.top, 0f, box.bottom,
            Color.argb(120, 255, 255, 255), Color.argb(22, 255, 255, 255), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(box, radius, radius, edge)
    }

    /** Small spaced capitals for labels (OUTSIDE, ODO, KM/H). */
    private fun labelPaint(size: Float) {
        text.typeface = medium
        text.textSize = size
        text.letterSpacing = 0.14f
        text.color = ClusterThemeStore.projectedTextColor(context, label)
    }

    private fun valuePaint(size: Float, face: Typeface = regular) {
        text.typeface = face
        text.textSize = size
        text.letterSpacing = 0f
        text.color = ClusterThemeStore.projectedTextColor(context, Color.WHITE)
    }

    // ---- lower row ------------------------------------------------------------------------

    /**
     * Slim lower row laid out around the H7 stock theme with its lamps along the bottom: the car's
     * EV, speed-limit and lane icons in the left fifth, READY under the centre, ECO near 79 %.
     */
    private fun drawLowerRow(canvas: Canvas, w: Float, h: Float) {
        val data = snapshot ?: return
        canvas.drawRect(0f, h * FADE_TOP, w, h, fade)
        canvas.drawRect(0f, h * (FADE_TOP + 0.03f), w, h * (FADE_TOP + 0.09f), bandSheen)
        val baseline = h * 0.875f
        val cx = w / 2f
        val labelSize = h * 0.024f
        val valueSize = h * 0.038f

        data.speedKph?.let { speed ->
            val number = speed.roundToInt().toString()
            valuePaint(h * 0.105f, light)
            text.textAlign = Paint.Align.CENTER
            ProjectedTextFinish.draw(context, false, canvas, number, cx, baseline, text)
            val half = text.measureText(number) / 2f
            labelPaint(labelSize)
            text.textAlign = Paint.Align.LEFT
            ProjectedTextFinish.draw(context, false, canvas, "KM/H", cx + half + h * 0.018f, baseline, text)
        }

        // Fuel and range between the car's lane icon (about 18 %) and the speed.
        // Keep the H7 marker beyond the stock sign zone (through x=233 at 960 wide).
        val fuelLeft = w * (if (fuelMarker != null) 0.26f else 0.24f)
        val icon = h * 0.042f
        data.fuelPercent?.takeIf { it in 0f..100f }?.let { fuel ->
            fuelMarker?.let {
                canvas.save()
                canvas.translate(fuelLeft, baseline - icon * 0.45f)
                val scale = h / 360f
                canvas.scale(scale, scale)
                it.drawLeftOfPump(canvas, 0f, 0f, 6f, fill.color)
                canvas.restore()
            }
            drawPump(canvas, fuelLeft, baseline - icon * 0.95f, icon)
            val barLeft = fuelLeft + icon * 1.25f
            val barW = w * 0.07f
            val barH = h * 0.008f
            val barY = baseline - icon * 0.45f
            rect.set(barLeft, barY - barH / 2f, barLeft + barW, barY + barH / 2f)
            canvas.drawRoundRect(rect, barH, barH, track)
            rect.right = barLeft + barW * (fuel / 100f).coerceIn(0.03f, 1f)
            canvas.drawRoundRect(rect, barH, barH, if (fuel < 15f) low else accentFill)
        }
        data.rangeKm?.let { range ->
            valuePaint(valueSize)
            text.textAlign = Paint.Align.LEFT
            val x = fuelLeft + icon * 1.25f + w * 0.07f + w * 0.012f
            val value = String.format(Locale.getDefault(), "%d", range.roundToInt())
            ProjectedTextFinish.draw(context, false, canvas, value, x, baseline, text)
            val valueWidth = text.measureText(value)
            labelPaint(labelSize)
            ProjectedTextFinish.draw(context, false, canvas, " KM", x + valueWidth, baseline, text)
        }

        // Outside temperature between the speed and the car's ECO lamp.
        data.outsideTempC?.let { temp ->
            val x = w * 0.585f
            labelPaint(labelSize)
            text.textAlign = Paint.Align.LEFT
            ProjectedTextFinish.draw(context, false, canvas, "OUTSIDE", x, baseline, text)
            val labelWidth = text.measureText("OUTSIDE  ")
            valuePaint(valueSize)
            ProjectedTextFinish.draw(context, false, canvas, String.format(Locale.getDefault(), "%d°C", temp.roundToInt()), x + labelWidth, baseline, text)
        }

        // Odometer right of ECO.
        data.odometerKm?.let { odo ->
            val right = w - w * 0.022f
            valuePaint(valueSize)
            text.textAlign = Paint.Align.RIGHT
            val value = NumberFormat.getIntegerInstance().format(odo.roundToInt())
            labelPaint(labelSize)
            val unitWidth = text.measureText(" KM")
            ProjectedTextFinish.draw(context, false, canvas, " KM", right, baseline, text)
            valuePaint(valueSize)
            text.textAlign = Paint.Align.RIGHT
            ProjectedTextFinish.draw(context, false, canvas, value, right - unitWidth, baseline, text)
            val valueWidth = text.measureText(value)
            labelPaint(labelSize)
            text.textAlign = Paint.Align.RIGHT
            ProjectedTextFinish.draw(context, false, canvas, "ODO  ", right - unitWidth - valueWidth, baseline, text)
        }
        text.letterSpacing = 0f
    }

    // ---- navigation card ------------------------------------------------------------------

    private fun drawNavigation(canvas: Canvas, next: ClusterTurnGuidance, w: Float, h: Float) {
        val cw = w * 0.24f
        val ch = h * 0.205f
        val topLeft = AirPlayPersistence.loadGwmCardAnchor(context) == 1
        val left = if (topLeft) w * 0.06f else (w - cw) / 2f
        val top = if (topLeft) h * 0.13f else h * 0.105f
        rect.set(left, top, left + cw, top + ch)
        val box = RectF(rect)
        drawGlass(canvas, box, ch * 0.22f)

        val res = clusterTurnGlyphRes(next.icon)
        if (res != glyphRes) {
            glyph = ContextCompat.getDrawable(context, res)?.mutate()?.apply { setTint(accent) }
            glyphRes = res
        }
        val side = ch * 0.40f
        val gx = left + ch * 0.13f
        val gy = top + ch * 0.11f
        glyph?.setBounds(gx.toInt(), gy.toInt(), (gx + side).toInt(), (gy + side).toInt())
        glyph?.draw(canvas)

        val textLeft = left + ch * 0.68f
        val textWidth = left + cw - ch * 0.12f - textLeft
        text.textAlign = Paint.Align.LEFT
        valuePaint(ch * 0.205f, medium)
        ProjectedTextFinish.draw(context, false, canvas, fit(distanceLabel(next.distanceMeters), textWidth), textLeft, top + ch * 0.31f, text)
        valuePaint(ch * 0.15f, light)
        val road = if (next.roundaboutExit in 1..9) context.getString(R.string.turn_card_exit, next.roundaboutExit) else next.road
        if (road.isNotEmpty()) ProjectedTextFinish.draw(context, false, canvas, fit(road, textWidth), textLeft, top + ch * 0.53f, text)

        canvas.drawRect(left + ch * 0.13f, top + ch * 0.655f, left + cw - ch * 0.13f, top + ch * 0.655f + 1.2f, hairline)
        val info = infoParts(next).joinToString("   ·   ")
        if (info.isNotEmpty()) {
            valuePaint(ch * 0.128f)
            text.color = ClusterThemeStore.projectedTextColor(context, secondary)
            ProjectedTextFinish.draw(context, false, canvas, fit(info, left + cw - ch * 0.13f - (left + ch * 0.13f)), left + ch * 0.13f, top + ch * 0.86f, text)
            text.color = ClusterThemeStore.projectedTextColor(context, Color.WHITE)
        }
    }

    // ---- now playing ----------------------------------------------------------------------

    private fun drawMusic(canvas: Canvas, w: Float, h: Float) {
        val info = music.info
        val title = info.title?.takeIf { it.isNotBlank() } ?: return
        val mw = w * 0.175f
        val mh = h * 0.19f
        val left = w - mw - w * 0.016f
        val top = h * 0.29f // below the car's top-right warning lamps
        val box = RectF(left, top, left + mw, top + mh)
        drawGlass(canvas, box, mh * 0.22f)

        val side = mh * 0.72f
        val ax = left + mh * 0.14f
        val ay = top + (mh - side) / 2f
        music.artwork?.takeUnless(Bitmap::isRecycled)?.let { bitmap ->
            rect.set(ax, ay, ax + side, ay + side)
            canvas.save()
            clip.reset()
            clip.addRoundRect(rect, side * 0.14f, side * 0.14f, Path.Direction.CW)
            canvas.clipPath(clip)
            canvas.drawBitmap(bitmap, null, rect, art)
            canvas.restore()
        }
        val textLeft = ax + side + mh * 0.13f
        val textWidth = left + mw - mh * 0.12f - textLeft
        if (textWidth <= 0f) return
        text.textAlign = Paint.Align.LEFT
        valuePaint(mh * 0.155f, medium)
        ProjectedTextFinish.draw(context, false, canvas, fit(title, textWidth), textLeft, top + mh * 0.36f, text)
        info.artist?.takeIf { it.isNotBlank() }?.let { artist ->
            valuePaint(mh * 0.13f, light)
            text.color = ClusterThemeStore.projectedTextColor(context, secondary)
            ProjectedTextFinish.draw(context, false, canvas, fit(artist, textWidth), textLeft, top + mh * 0.57f, text)
            text.color = ClusterThemeStore.projectedTextColor(context, Color.WHITE)
        }
        val duration = info.durationMillis?.takeIf { it > 0 } ?: return
        var elapsed = info.elapsedMillis ?: return
        if (info.playing) {
            elapsed += SystemClock.elapsedRealtime() - musicReceivedAt
            removeCallbacks(tick)
            postDelayed(tick, 1_000L)
        }
        val barH = mh * 0.028f
        val barTop = top + mh * 0.76f
        rect.set(textLeft, barTop, textLeft + textWidth, barTop + barH)
        canvas.drawRoundRect(rect, barH, barH, track)
        rect.right = textLeft + textWidth * (elapsed.toFloat() / duration).coerceIn(0f, 1f)
        canvas.drawRoundRect(rect, barH, barH, accentFill)
    }

    // ---- helpers --------------------------------------------------------------------------

    private fun infoParts(next: ClusterTurnGuidance): List<String> {
        val parts = mutableListOf<String>()
        next.arrivalEpochSeconds?.takeIf { it > 0 }?.let { epoch ->
            // Always 12-hour, whatever the phone or car is set to.
            parts += context.getString(R.string.turn_card_info_arrival,
                SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(epoch * 1000L)))
        }
        next.remainingSeconds?.takeIf { it > 0 }?.let { total ->
            val hours = (total / 3600).toInt()
            val minutes = ((total % 3600) / 60).toInt()
            parts += if (hours > 0) context.getString(R.string.turn_card_info_duration_hm, hours, minutes)
            else context.getString(R.string.turn_card_info_duration_m, minutes)
        }
        next.remainingMeters?.takeIf { it > 0 }?.let { meters ->
            parts += context.getString(R.string.turn_card_info_km, meters / 1000.0)
        }
        return parts
    }

    private fun distanceLabel(meters: Int): String = when {
        meters <= 20 -> context.getString(R.string.turn_card_now)
        meters < 1000 -> context.getString(R.string.turn_card_distance_m, (meters / 10) * 10)
        else -> context.getString(R.string.turn_card_distance_km, meters / 100 / 10f)
    }

    private fun fit(value: String, maxWidth: Float): String {
        if (text.measureText(value) <= maxWidth) return value
        var end = value.length
        while (end > 0 && text.measureText(value.take(end) + "…") > maxWidth) end--
        return value.take(end) + "…"
    }

    /** A thin fuel-pump outline: body, window and nozzle hose. */
    private fun drawPump(canvas: Canvas, left: Float, top: Float, size: Float) {
        stroke.strokeWidth = size * 0.09f
        rect.set(left, top, left + size * 0.62f, top + size)
        canvas.drawRoundRect(rect, size * 0.10f, size * 0.10f, stroke)
        rect.set(left + size * 0.15f, top + size * 0.17f, left + size * 0.47f, top + size * 0.38f)
        canvas.drawRoundRect(rect, size * 0.04f, size * 0.04f, fill)
        canvas.drawLine(left + size * 0.62f, top + size * 0.30f, left + size * 0.86f, top + size * 0.46f, stroke)
        canvas.drawLine(left + size * 0.86f, top + size * 0.46f, left + size * 0.86f, top + size * 0.86f, stroke)
    }

    private companion object {
        /** Where the lower fade starts, as a fraction of the panel height. */
        const val FADE_TOP = 0.74f
    }
}
