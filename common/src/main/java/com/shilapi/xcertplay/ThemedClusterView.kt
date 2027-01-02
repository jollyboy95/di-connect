package com.shilapi.xcertplay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.andrerinas.openheadunit.DiConnectViews
import com.shilapi.xcertplay.host.R
import com.shilapi.xcertplay.hud.ClusterTurnGuidance
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Draws any [ClusterTheme] on the instrument cluster, for Android Auto or CarPlay.
 *
 * Positions follow the cluster's classic slots: header pill centred on the car's gear letter,
 * speed and battery flow on the left, fuel and odometer on the bottom row, music top right. On
 * CarPlay the theme also draws the directions card, where Google's card sits in Android Auto.
 * The car's own warning lights are drawn above this layer, so nothing here can hide them.
 */
internal class ThemedClusterView(
    context: Context,
    val theme: ClusterTheme,
    private val connection: ClusterConnection,
    private val preview: Boolean = false,
    private val h7FuelDoorLeft: Boolean = H7FuelDoorSide.leftForBuild(),
    private val showApertureRecess: Boolean = true,
    private val luxuryWallClockMillis: () -> Long = System::currentTimeMillis,
) : View(context) {
    private var attachedMapWindow = DiConnectViews.MapWindow.FULL

    fun setMapWindow(window: DiConnectViews.MapWindow) {
        if (attachedMapWindow == window) return
        attachedMapWindow = window
        invalidate()
    }

    private var snapshot: GwmVehicleData.Snapshot? = null
    private var guidance: ClusterTurnGuidance? = null
    private var music = ClusterMusicState.Snapshot()
    private var musicReceivedAt = 0L
    private var stopMusic: (() -> Unit)? = null
    private var stopTextColor: (() -> Unit)? = null

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG)
    private val art = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rect = RectF()
    private val path = Path()
    private val roundabout = HudRoundaboutGlyph(theme.accent)
    private var glyph: Drawable? = null
    private var glyphRes = 0
    private val tick = Runnable { invalidate() }
    private val clockTick = object : Runnable {
        override fun run() {
            invalidate()
            postDelayed(this, 60_000L - System.currentTimeMillis() % 60_000L)
        }
    }

    fun setSnapshot(next: GwmVehicleData.Snapshot?) {
        val valid = next.withValidOdometer()
        if (valid == snapshot) return
        snapshot = valid
        smoothAt = SystemClock.uptimeMillis()
        invalidate()
    }

    fun setGuidance(next: ClusterTurnGuidance?) {
        if (next == guidance) return
        guidance = next
        invalidate()
    }

    private var turnImage: Bitmap? = null

    /** Google's arrow for the next turn, drawn in the directions card instead of our own when present. */
    fun setTurnImage(next: Bitmap?) {
        if (next === turnImage) return
        turnImage = next
        invalidate()
    }

    /** Sample music for gallery previews, which are never attached to a window. */
    fun setPreviewMusic(next: ClusterMusicState.Snapshot) {
        music = next
        musicReceivedAt = SystemClock.elapsedRealtime()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (preview) return
        stopTextColor = ClusterThemeStore.observe(context) { post { invalidate() } }
        post(clockTick)
        stopMusic = ClusterMusicState.observe {
            music = it
            musicReceivedAt = SystemClock.elapsedRealtime()
            invalidate()
        }
    }

    override fun onDetachedFromWindow() {
        stopTextColor?.invoke()
        stopTextColor = null
        stopMusic?.invoke()
        stopMusic = null
        removeCallbacks(tick)
        removeCallbacks(clockTick)
        removeCallbacks(smoothTick)
        bavBase?.recycle(); bavBase = null
        atelierBase?.recycle(); atelierBase = null
        super.onDetachedFromWindow()
    }

    // ---- frame ----------------------------------------------------------------------------

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        // Music cards drawn last frame and this one, so directions can keep clear of them
        // whichever is drawn first.
        musicLast.clear(); musicLast.addAll(musicNow); musicNow.clear()
        advanceSmoothing()
        if (theme.dim > 0) canvas.drawColor(Color.argb(theme.dim, 0, 0, 0))
        val showMusic = preview || AirPlayPersistence.loadGwmMusicCard(context)
        if (theme.id == ClusterThemes.CO_PILOT || atelierPet) {
            drawPetStage(canvas, w, h, showMusic)
            return
        }
        when (theme.layout) {
            ClusterTheme.Layout.WIDE_STAGE -> {
                drawWideStage(canvas, showMusic, preview || NavDemo.active || ClusterThemeStore.directionsCard(context))
                return
            }
            ClusterTheme.Layout.SKYLINE -> {
                drawSkyline(canvas, showMusic, preview || NavDemo.active || ClusterThemeStore.directionsCard(context))
                return
            }
            ClusterTheme.Layout.FORGED_TOURING -> {
                drawForgedTouring(canvas, w, h, showMusic, preview || NavDemo.active || ClusterThemeStore.directionsCard(context))
                return
            }
            ClusterTheme.Layout.JUNCTION_LENS -> {
                drawJunctionLens(canvas,w,h,showMusic,preview || NavDemo.active || ClusterThemeStore.directionsCard(context))
                return
            }
            ClusterTheme.Layout.TOURING_DIAL -> {
                val showTurn = guidance?.icon?.let { it != 0 } == true && (connection == ClusterConnection.CARPLAY ||
                    preview || NavDemo.active || ClusterThemeStore.directionsCard(context))
                val custom = showTurn && ClusterThemeStore.guidanceOffset(context, theme.id) != (0 to 0)
                drawLuxuryInspired(canvas, w, h, showMusic, showTurn && !custom)
                if (custom) guidance?.let { drawCard(canvas, w, h, it) }
                return
            }
            ClusterTheme.Layout.SADDLE_HORIZON, ClusterTheme.Layout.SCARLET_FOIL,
            ClusterTheme.Layout.CHAMPAGNE_NOIR, ClusterTheme.Layout.PLATINUM_HORIZON,
            ClusterTheme.Layout.NOIR_HORIZON, ClusterTheme.Layout.DESIGNER_COLLECTION, ClusterTheme.Layout.OPTICAL_GLASS -> {
                drawLuxuryInspired(canvas,w,h,showMusic,preview || NavDemo.active ||
                    ClusterThemeStore.directionsCard(context))
                return
            }
            ClusterTheme.Layout.JADE_CANOPY -> {
                drawJadeCanopy(canvas,w,h,showMusic,preview || NavDemo.active || ClusterThemeStore.directionsCard(context))
                return
            }
            ClusterTheme.Layout.PANORAMIC_HORIZON -> {
                drawPanoramicHorizon(canvas, w, h, showMusic, preview || NavDemo.active ||
                    ClusterThemeStore.directionsCard(context))
                return
            }
            ClusterTheme.Layout.PANORAMA_GT -> {
                drawPanoramaGt(canvas, w, h, showMusic, preview || NavDemo.active ||
                    ClusterThemeStore.directionsCard(context))
                return
            }
            ClusterTheme.Layout.RALLY_WORKS -> {
                drawRallyWorks(canvas, w, h, showMusic, preview || NavDemo.active ||
                    ClusterThemeStore.directionsCard(context))
                return
            }
            ClusterTheme.Layout.OPAL_TOURER -> {
                drawOpalTourer(canvas,w,h,showMusic,preview || NavDemo.active || ClusterThemeStore.directionsCard(context))
                return
            }
            ClusterTheme.Layout.MATERIAL_MOTION -> {
                drawMaterialMotion(canvas,w,h,showMusic,preview || NavDemo.active ||
                    ClusterThemeStore.directionsCard(context))
                return
            }
            ClusterTheme.Layout.ROADBOOK -> {
                drawRoadbook(canvas, w, h, showMusic, preview || NavDemo.active ||
                    ClusterThemeStore.directionsCard(context))
                return
            }
            ClusterTheme.Layout.SILVERGLASS -> {
                drawSilverglass(canvas, w, h, showMusic, preview || NavDemo.active ||
                    ClusterThemeStore.directionsCard(context))
                return
            }
            ClusterTheme.Layout.ONE_DRIVE -> {
                drawOneDrive(canvas, w, h, showMusic, preview || NavDemo.active ||
                    ClusterThemeStore.directionsCard(context))
                return
            }
            ClusterTheme.Layout.MONO_LINE -> if (theme.id == "mono-line" && monoPlate != null) {
                drawMonoShelf(canvas, w, h, showMusic)
                if (connection == ClusterConnection.CARPLAY || preview || NavDemo.active || ClusterThemeStore.directionsCard(context)) {
                    guidance?.takeIf { it.icon != 0 }?.let {
                        if (ClusterThemeStore.guidanceOffset(context, theme.id) == (0 to 0)) drawMonoTurn(canvas, w, h, it)
                        else if (connection == ClusterConnection.CARPLAY) drawCard(canvas, w, h, it)
                        else drawDirections(canvas, w, h, it)
                    }
                }
                return
            } else drawMonoLine(canvas, w, h, showMusic)
            ClusterTheme.Layout.TWIN_DIALS -> drawTwinDials(canvas, w, h, showMusic)
            ClusterTheme.Layout.SIDEBAR -> drawSidebar(canvas, w, h, showMusic)
            ClusterTheme.Layout.DECK -> drawDeck(canvas, w, h, showMusic)
            ClusterTheme.Layout.RIBBONS -> if (usesApprovedRibbons) drawApprovedRibbons(canvas, w, h, showMusic)
                else drawRibbons(canvas, w, h, showMusic)
            ClusterTheme.Layout.ORBIT -> drawOrbit(canvas, w, h, showMusic)
            ClusterTheme.Layout.ARCS -> if (usesApprovedArcs) drawApprovedArcs(canvas,w,h,showMusic)
                else drawArcs(canvas,w,h,showMusic)
            ClusterTheme.Layout.PERFORMANCE -> drawPerformance(canvas, w, h, showMusic)
            ClusterTheme.Layout.SPLIT -> drawSplit(canvas, w, h, showMusic)
            ClusterTheme.Layout.CENTRE -> drawCentre(canvas, w, h, showMusic)
            ClusterTheme.Layout.HYBRID_SPORT -> drawHybridSport(canvas, w, h, showMusic)
            ClusterTheme.Layout.VAPORWAVE_STEREO -> drawVaporwaveStereo(canvas, w, h, showMusic)
            ClusterTheme.Layout.MUSIC_LOUNGE -> drawMusicLounge(canvas, w, h, showMusic)
            ClusterTheme.Layout.TURBINE_LUXURY -> drawTurbineLuxury(canvas, w, h)
            ClusterTheme.Layout.PERFORMANCE_COCKPIT -> drawPerformanceCockpit(canvas, w, h)
            ClusterTheme.Layout.MUSIC_PANORAMA -> drawMusicPanorama(canvas, w, h)
            ClusterTheme.Layout.DAYLIGHT_FUTURE -> drawDaylightFuture(canvas, w, h)
            ClusterTheme.Layout.AURORA_OPEN -> drawAuroraOpen(canvas,w,h)
            ClusterTheme.Layout.AURORA_PLUS, ClusterTheme.Layout.ZEN, ClusterTheme.Layout.SPORT_ARC, ClusterTheme.Layout.HORIZON_BAR,
            ClusterTheme.Layout.FLOAT_CARDS, ClusterTheme.Layout.INDUSTRIAL, ClusterTheme.Layout.VERTICAL_STACK,
            ClusterTheme.Layout.SPLIT_BAR, ClusterTheme.Layout.STEALTH -> drawNine(canvas, w, h, showMusic)
            ClusterTheme.Layout.ECLIPSE, ClusterTheme.Layout.FLOAT_GLASS, ClusterTheme.Layout.HORIZON_PLUS,
            ClusterTheme.Layout.PRISM -> drawGlassSet(canvas, w, h, showMusic)
            ClusterTheme.Layout.OVAL_FRAME, ClusterTheme.Layout.DUAL_DIAL, ClusterTheme.Layout.WIDE_HORIZON,
            ClusterTheme.Layout.ELONGATED -> drawCockpitSet(canvas, w, h, showMusic)
            ClusterTheme.Layout.SIG_AURORA_EVO, ClusterTheme.Layout.SIG_ONYX, ClusterTheme.Layout.SIG_HORIZON, ClusterTheme.Layout.SIG_NEXUS, ClusterTheme.Layout.SIG_LUXE, ClusterTheme.Layout.SIG_TERRAIN, ClusterTheme.Layout.SIG_METRO, ClusterTheme.Layout.SIG_VELOCITY, ClusterTheme.Layout.SIG_SERENITY, ClusterTheme.Layout.SIG_NEBULA, ClusterTheme.Layout.SIG_CLASSIC, ClusterTheme.Layout.SIG_CRYSTAL, ClusterTheme.Layout.MAP_FOCUS, ClusterTheme.Layout.MAP_PANORAMIC, ClusterTheme.Layout.MAP_GLASS, ClusterTheme.Layout.MAP_TRIPLE_DIAL, ClusterTheme.Layout.MAP_COCKPIT, ClusterTheme.Layout.MAP_AURORA, ClusterTheme.Layout.SIG_FLOW, ClusterTheme.Layout.SIG_GALAXY, ClusterTheme.Layout.SIG_OPEN_ROAD, ClusterTheme.Layout.SIG_HYPERDRIVE, ClusterTheme.Layout.SIG_PLAY, ClusterTheme.Layout.SIG_ELITE, ClusterTheme.Layout.SIG_VISION, ClusterTheme.Layout.SIG_AERO, ClusterTheme.Layout.SIG_FACET -> drawSignature(canvas, w, h, showMusic)
            ClusterTheme.Layout.HORIZON_RIBBON -> drawHorizonRibbon(canvas,w,h)
            ClusterTheme.Layout.ORBIT_GLASS -> drawOrbitGlass(canvas,w,h)
            ClusterTheme.Layout.NIGHTFALL_AUDIO -> drawNightfallAudio(canvas,w,h)
            ClusterTheme.Layout.SMOKED_GLASS -> drawSmokedGlass(canvas, w, h)
            ClusterTheme.Layout.AURUM_TOUR -> drawAurumTour(canvas, w, h)
            ClusterTheme.Layout.WOODLAND_RETREAT -> drawWoodlandRetreat(canvas, w, h)
            ClusterTheme.Layout.BAVARIAN -> drawBavarian(canvas, w, h, showMusic)
            ClusterTheme.Layout.CLASSIC -> {
            drawHeader(canvas, w, h)
            snapshot?.let { data ->
                drawSpeed(canvas, w, h, data.speedKph)
                drawFlow(canvas, w, h, smoothAmps)
                drawBottomRow(canvas, w, h, data)
            } ?: drawFlow(canvas, w, h, null)
            if (showMusic) drawMusic(canvas, w, h)
            }
        }
        // The nine concept layouts place their own directions.
        if (isNine()) Unit
        else if (connection == ClusterConnection.CARPLAY) guidance?.takeIf { it.icon != 0 }?.let {
            // Isar's shared map-side slot leaves its power and odometer unobscured.
            if (usesApprovedRibbonsDirections()) drawApprovedRibbonsDirections(canvas,w,h,it)
            else if (usesApprovedArcsDirections()) drawApprovedArcsDirections(canvas,w,h,it)
            else if (isConceptLayout() || theme.layout == ClusterTheme.Layout.BAVARIAN) drawDirections(canvas,w,h,it)
            else drawCard(canvas,w,h,it)
        }
        // Android Auto: Di-Connect's own directions card, when switched on or while the preview runs.
        else if (preview || NavDemo.active || ClusterThemeStore.directionsCard(context))
            guidance?.takeIf { it.icon != 0 }?.let {
                if (usesApprovedRibbonsDirections()) drawApprovedRibbonsDirections(canvas,w,h,it)
                else if (usesApprovedArcsDirections()) drawApprovedArcsDirections(canvas,w,h,it)
                else drawDirections(canvas,w,h,it)
            }
    }

    // ---- type and panels ------------------------------------------------------------------

    private fun face(weight: Int): Typeface = when (theme.face) {
        ClusterTheme.Face.SERIF -> Typeface.create(Typeface.SERIF, if (weight >= 600) Typeface.BOLD else Typeface.NORMAL)
        ClusterTheme.Face.MONO -> Typeface.create(Typeface.MONOSPACE, if (weight >= 600) Typeface.BOLD else Typeface.NORMAL)
        ClusterTheme.Face.SANS -> when {
            weight <= 200 -> Typeface.create("sans-serif-thin", Typeface.NORMAL)
            weight <= 300 -> Typeface.create("sans-serif-light", Typeface.NORMAL)
            weight <= 400 -> Typeface.create("sans-serif", Typeface.NORMAL)
            weight <= 500 -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
            weight <= 800 -> Typeface.create("sans-serif", Typeface.BOLD)
            else -> Typeface.create("sans-serif-black", Typeface.NORMAL)
        }
    }

    private fun type(size: Float, color: Int, weight: Int = 400, align: Paint.Align = Paint.Align.LEFT, spacing: Float = 0f) {
        text.typeface = face(weight)
        text.textSize = size
        val fixedConcept = theme.category == ThemeCategory.CONCEPT && theme.requiresAttachedMap
        text.color = if (!fixedConcept && (color == theme.text || color == theme.secondary))
            ClusterThemeStore.projectedTextColor(context, color) else color
        text.textAlign = align
        text.letterSpacing = spacing
        text.textSkewX = 0f
        text.textScaleX = 1f
        text.shader = null
    }

    // Every shaded draw first sets an opaque colour: a Paint's alpha scales its shader, so a gradient
    // drawn after a translucent colour came out see-through on the car (but not in the first preview).

    private fun panel(canvas: Canvas, box: RectF, radius: Float) {
        val s = height / 720f
        fill.shader = null
        line.shader = null
        when (theme.panel) {
            ClusterTheme.Panel.NONE -> Unit
            ClusterTheme.Panel.PILL -> { fill.color = theme.surface; canvas.drawRoundRect(box, radius, radius, fill) }
            ClusterTheme.Panel.GOLD_LINE -> {
                fill.color = theme.surface; canvas.drawRoundRect(box, radius, radius, fill)
                line.color = theme.edge; line.strokeWidth = 1.5f * s; canvas.drawRoundRect(box, radius, radius, line)
            }
            ClusterTheme.Panel.CARD -> { fill.color = theme.surface; canvas.drawRoundRect(box, radius * 1.4f, radius * 1.4f, fill) }
            ClusterTheme.Panel.CAPSULE -> {
                fill.color = theme.surface; val r = minOf(box.height(), box.width()) / 2f; canvas.drawRoundRect(box, r, r, fill)
            }
            ClusterTheme.Panel.WIDGET -> {
                val r = radius * 1.6f
                fill.color = theme.surface; canvas.drawRoundRect(box, r, r, fill)
                line.color = Color.BLACK; line.shader = LinearGradient(0f, box.top, 0f, box.bottom,
                    intArrayOf(Color.argb(140, 255, 255, 255), Color.argb(20, 255, 255, 255), Color.argb(46, 255, 255, 255)),
                    floatArrayOf(0f, .25f, 1f), Shader.TileMode.CLAMP)
                line.strokeWidth = 1.5f * s; canvas.drawRoundRect(box, r, r, line); line.shader = null
            }
            ClusterTheme.Panel.AURORA -> {
                fill.color = theme.surface; canvas.drawRoundRect(box, radius, radius, fill)
                line.color = Color.BLACK; line.shader = LinearGradient(box.left, 0f, box.right, 0f,
                    intArrayOf(Color.rgb(62, 242, 200), Color.rgb(123, 108, 255), Color.rgb(255, 95, 200)), null, Shader.TileMode.CLAMP)
                line.strokeWidth = 2f * s; canvas.drawRoundRect(box, radius, radius, line); line.shader = null
            }
            ClusterTheme.Panel.CARBON -> {
                val k = box.height() * .18f
                path.reset(); path.moveTo(box.left + k, box.top); path.lineTo(box.right + k, box.top)
                path.lineTo(box.right - k, box.bottom); path.lineTo(box.left - k, box.bottom); path.close()
                fill.color = theme.surface; canvas.drawPath(path, fill)
                canvas.save(); canvas.clipPath(path)
                line.color = Color.argb(16, 255, 255, 255); line.strokeWidth = 2f * s
                var x = box.left - box.height()
                while (x < box.right + box.height()) { canvas.drawLine(x, box.bottom, x + box.height(), box.top, line); x += 9f * s }
                fill.color = theme.accent; canvas.drawRect(box.left - k, box.bottom - 5f * s, box.right + k, box.bottom, fill)
                canvas.restore()
            }
            ClusterTheme.Panel.BRACKET -> {
                fill.color = theme.surface; canvas.drawRect(box, fill)
                val arm = 14f * s
                line.color = theme.edge; line.strokeWidth = 2.5f * s
                for ((x, dir) in listOf(box.left to 1f, box.right to -1f)) {
                    canvas.drawLine(x, box.top, x + dir * arm, box.top, line); canvas.drawLine(x, box.top, x, box.bottom, line)
                    canvas.drawLine(x, box.bottom, x + dir * arm, box.bottom, line)
                }
            }
            ClusterTheme.Panel.DOT_GRID -> {
                fill.color = theme.surface; canvas.drawRoundRect(box, radius, radius, fill)
                canvas.save(); canvas.clipRect(box)
                fill.color = Color.argb(16, 255, 255, 255)
                var y = box.top + 6f * s
                while (y < box.bottom) { var x = box.left + 6f * s; while (x < box.right) { canvas.drawCircle(x, y, 1.3f * s, fill); x += 12f * s }; y += 12f * s }
                canvas.restore()
                line.color = theme.edge; line.strokeWidth = 1f * s; canvas.drawRoundRect(box, radius, radius, line)
            }
            ClusterTheme.Panel.FROST -> {
                fill.color = theme.surface; canvas.drawRoundRect(box, radius, radius, fill)
                line.color = Color.BLACK; line.shader = LinearGradient(0f, box.top, 0f, box.bottom, Color.argb(120, 255, 255, 255), Color.argb(24, 255, 255, 255), Shader.TileMode.CLAMP)
                line.strokeWidth = 1.4f * s; canvas.drawRoundRect(box, radius, radius, line); line.shader = null
            }
            ClusterTheme.Panel.LCD -> {
                val r = radius * .5f
                fill.color = theme.surface; canvas.drawRoundRect(box, r, r, fill)
                line.color = theme.edge; line.strokeWidth = 3f * s; canvas.drawRoundRect(box, r, r, line)
            }
            ClusterTheme.Panel.BONE -> {
                bone(canvas, box.left - 2f * s, box.top - 2f * s, box.right + 2f * s, box.bottom + 2f * s, theme.edge)
                bone(canvas, box.left, box.top, box.right, box.bottom, theme.surface)
            }
        }
    }

    /** Some styles keep their panel even when a theme otherwise draws none (the directions card). */
    private fun cardPanel(canvas: Canvas, box: RectF, radius: Float) {
        when (theme.panel) {
            ClusterTheme.Panel.NONE, ClusterTheme.Panel.BONE -> {
                fill.shader = null; fill.color = Color.argb(205, 0, 0, 0); canvas.drawRoundRect(box, radius, radius, fill)
            }
            // A full capsule on a tall card would cut its corners away; keep Ember's black, softly rounded.
            ClusterTheme.Panel.CAPSULE -> {
                fill.shader = null; fill.color = theme.surface; canvas.drawRoundRect(box, radius * 1.6f, radius * 1.6f, fill)
            }
            else -> panel(canvas, box, radius)
        }
    }

    private fun bone(canvas: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, color: Int) {
        val h = y1 - y0
        val r = h * .3f
        path.reset()
        path.addRoundRect(x0 + r * .9f, y0 + h * .18f, x1 - r * .9f, y0 + h * .82f, h * .18f, h * .18f, Path.Direction.CW)
        for ((x, y) in listOf(x0 + r to y0 + r, x0 + r to y1 - r, x1 - r to y0 + r, x1 - r to y1 - r)) path.addCircle(x, y, r, Path.Direction.CW)
        fill.shader = null; fill.color = color; canvas.drawPath(path, fill)
    }

    // ---- header ---------------------------------------------------------------------------

    private fun drawHeader(canvas: Canvas, w: Float, h: Float) {
        val temp = snapshot?.outsideTempC?.let { "${it.roundToInt()}°C" } ?: ""
        val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
        val gear = GEAR_X * w
        val gap = .052f * w
        type(.031f * h, theme.text, if (theme.face == ClusterTheme.Face.SANS) 500 else 600)
        val half = maxOf(text.measureText(temp), text.measureText(time)) + gap + .018f * w
        rect.set(gear - half, .012f * h, gear + half, .104f * h)
        panel(canvas, rect, rect.height() / 2f)
        val baseline = .058f * h - (text.descent() + text.ascent()) / 2f
        text.textAlign = Paint.Align.RIGHT; ProjectedTextFinish.draw(context, false, canvas, temp, gear - gap, baseline, text)
        text.textAlign = Paint.Align.LEFT; ProjectedTextFinish.draw(context, false, canvas, time, gear + gap, baseline, text)
    }

    // ---- speed ----------------------------------------------------------------------------

    /**
     * Android Auto prints a small "Google Maps" label low on the left of its cluster video, about
     * 70-76 % down. A panel that ended inside it cut the words in half, so on Android Auto panels
     * that reach that far run on to [AA_LABEL_COVER] and hide it completely.
     */
    private fun coverBottom(normal: Float) =
        if (connection == ClusterConnection.ANDROID_AUTO) maxOf(normal, AA_LABEL_COVER) else normal

    private val speedCard get() = theme.speed == ClusterTheme.Speed.HEADED || theme.speed == ClusterTheme.Speed.DOTS ||
        theme.speed == ClusterTheme.Speed.SEGMENT

    private fun drawSpeed(canvas: Canvas, w: Float, h: Float, speedKph: Float?) {
        val s = h / 720f
        val cx = SPEED_X * w
        val value = speedKph?.roundToInt()?.toString() ?: "—"
        val unit = if (theme.face == ClusterTheme.Face.MONO || theme.speed == ClusterTheme.Speed.ITALIC) "KM/H" else "km/h"
        when (theme.speed) {
            ClusterTheme.Speed.PLAIN -> {
                type(.22f * h, theme.text, if (theme.dim > 0) 200 else 500, Paint.Align.CENTER)
                ProjectedTextFinish.draw(context, false, canvas, value, cx, .53f * h, text)
                type(.032f * h, theme.secondary, 400, Paint.Align.CENTER); ProjectedTextFinish.draw(context, false, canvas, unit, cx, .59f * h, text)
            }
            ClusterTheme.Speed.DIAL -> {
                val cy = .385f * h
                val r = .205f * h
                fill.shader = null; fill.color = theme.surface; canvas.drawCircle(cx, cy, r, fill)
                line.shader = null; line.color = theme.edge; line.strokeWidth = 1.5f * s; canvas.drawCircle(cx, cy, r, line)
                val a0 = Math.PI * .75
                val a1 = Math.PI * 2.25
                val shown = speedKph ?: 0f
                for (v in 0..180 step 5) {
                    val a = a0 + (a1 - a0) * v / 180.0
                    val major = v % 20 == 0
                    line.color = if (v <= shown) theme.accent else Color.argb(90, 244, 236, 220)
                    line.strokeWidth = (if (major) 2.4f else 1.2f) * s
                    val inner = r - (if (major) 32f else 24f) * s
                    canvas.drawLine(cx + cos(a).toFloat() * (r - 16f * s), cy + sin(a).toFloat() * (r - 16f * s),
                        cx + cos(a).toFloat() * inner, cy + sin(a).toFloat() * inner, line)
                    if (major && v % 40 == 0) {
                        type(.018f * h, theme.secondary, 500, Paint.Align.CENTER)
                        ProjectedTextFinish.draw(context, false, canvas, v.toString(), cx + cos(a).toFloat() * (r - 48f * s), cy + sin(a).toFloat() * (r - 48f * s) + .006f * h, text)
                    }
                }
                val an = a0 + (a1 - a0) * shown.coerceIn(0f, 180f) / 180.0
                line.color = theme.accent; line.strokeWidth = 3f * s
                canvas.drawLine(cx + cos(an).toFloat() * (r - 58f * s), cy + sin(an).toFloat() * (r - 58f * s),
                    cx + cos(an).toFloat() * (r - 14f * s), cy + sin(an).toFloat() * (r - 14f * s), line)
                type(.16f * h, theme.text, 300, Paint.Align.CENTER); ProjectedTextFinish.draw(context, false, canvas, value, cx, cy + .055f * h, text)
                type(.024f * h, theme.accent, 500, Paint.Align.CENTER, .2f); ProjectedTextFinish.draw(context, false, canvas, "KM/H", cx, cy + .11f * h, text)
            }
            ClusterTheme.Speed.ITALIC -> {
                rect.set(.07f * w, .255f * h, .255f * w, coverBottom(.715f) * h)
                panel(canvas, rect, 0f)
                type(.25f * h, theme.text, 900, Paint.Align.CENTER); text.textSkewX = -.2f
                ProjectedTextFinish.draw(context, false, canvas, value, cx, .53f * h, text)
                type(.026f * h, theme.accent, 800, Paint.Align.CENTER); text.textSkewX = -.2f
                ProjectedTextFinish.draw(context, false, canvas, unit, cx + .06f * w, .585f * h, text)
            }
            ClusterTheme.Speed.TAPE -> drawTape(canvas, w, h, speedKph, value)
            ClusterTheme.Speed.GLOW -> {
                darkGlow(canvas, cx, .44f * h, .16f * h, 1.25f, .8f, Color.rgb(10, 14, 40))
                type(.24f * h, theme.text, 300, Paint.Align.CENTER)
                if (ClusterThemeStore.textColor(context, hud = false) == null) text.shader = LinearGradient(0f, .3f * h, 0f, .55f * h, Color.WHITE, Color.rgb(185, 198, 255), Shader.TileMode.CLAMP)
                ProjectedTextFinish.draw(context, false, canvas, value, cx, .53f * h, text)
                type(.03f * h, theme.secondary, 400, Paint.Align.CENTER); ProjectedTextFinish.draw(context, false, canvas, unit, cx, .59f * h, text)
            }
            ClusterTheme.Speed.HEADED -> {
                rect.set(.05f * w, .2f * h, .25f * w, coverBottom(.72f) * h)
                panel(canvas, rect, .03f * h)
                type(.022f * h, theme.secondary, 600); ProjectedTextFinish.draw(context, false, canvas, context.getString(R.string.di_connect_theme_speed), rect.left + 26f * s, rect.top + 38f * s, text)
                type(.19f * h, theme.text, 800); ProjectedTextFinish.draw(context, false, canvas, value, rect.left + 24f * s, .5f * h, text)
                val dw = text.measureText(value)
                type(.03f * h, theme.secondary, 600); ProjectedTextFinish.draw(context, false, canvas, unit, rect.left + 32f * s + dw, .5f * h, text)
            }
            ClusterTheme.Speed.CONDENSED -> {
                darkGlow(canvas, cx, .44f * h, .15f * h, 1.3f, .75f, Color.BLACK)
                type(.26f * h, theme.text, 900, Paint.Align.CENTER); text.textScaleX = .82f
                ProjectedTextFinish.draw(context, false, canvas, value, cx - .012f * w, .53f * h, text)
                rect.set(cx + .055f * w, .5f * h, cx + .105f * w, .545f * h)
                fill.shader = null; fill.color = theme.surface; canvas.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, fill)
                type(.022f * h, theme.accent, 800, Paint.Align.CENTER)
                ProjectedTextFinish.draw(context, false, canvas, "KM/H", rect.centerX(), rect.centerY() - (text.descent() + text.ascent()) / 2f, text)
            }
            ClusterTheme.Speed.DOTS -> {
                rect.set(.05f * w, .2f * h, .25f * w, coverBottom(.72f) * h)
                panel(canvas, rect, .03f * h)
                line.color = Color.WHITE; line.strokeWidth = 3f * s
                canvas.drawLine(rect.left + 22f * s, rect.top + 60f * s, rect.left + 22f * s, rect.top + 22f * s, line)
                canvas.drawLine(rect.left + 22f * s, rect.top + 22f * s, rect.left + 60f * s, rect.top + 22f * s, line)
                fill.color = theme.charge; canvas.drawCircle(rect.right - 30f * s, rect.top + 30f * s, 6f * s, fill)
                val p = .024f * h
                dotDigits(canvas, value, cx - (value.length * 6 - 1) * p / 2f, .27f * h, p, ClusterThemeStore.projectedTextColor(context, theme.text))
                type(.024f * h, theme.secondary, 400, Paint.Align.CENTER); ProjectedTextFinish.draw(context, false, canvas, "KM/H", cx, .5f * h, text)
            }
            ClusterTheme.Speed.SEGMENT -> {
                rect.set(.05f * w, .2f * h, .25f * w, coverBottom(.72f) * h)
                panel(canvas, rect, .03f * h)
                segmentDigits(canvas, value.replace('—', '-'), cx, .25f * h, .2f * h)
                type(.024f * h, theme.secondary, 700, Paint.Align.CENTER, .2f); ProjectedTextFinish.draw(context, false, canvas, "KM/H", cx, .51f * h, text)
            }
            ClusterTheme.Speed.DOG_TAG -> {
                val ty = .43f * h
                val tr = .15f * h
                fill.color = Color.BLACK; fill.shader = RadialGradient(cx - tr * .3f, ty - tr * .4f, tr, theme.accent, Color.rgb(123, 63, 208), Shader.TileMode.CLAMP)
                canvas.drawCircle(cx, ty, tr, fill); fill.shader = null
                line.color = Color.rgb(216, 216, 222); line.strokeWidth = 6f * s; canvas.drawCircle(cx, ty, tr - 3f * s, line)
                val pr = .075f * h
                val py = ty - tr - .02f * h
                val photo = if (preview) null else ClusterThemeStore.coPilot(context)
                if (photo != null) {
                    canvas.save(); path.reset(); path.addCircle(cx, py, pr, Path.Direction.CW); canvas.clipPath(path)
                    rect.set(cx - pr, py - pr, cx + pr, py + pr); canvas.drawBitmap(photo, null, rect, art); canvas.restore()
                    line.color = theme.edge; line.strokeWidth = 4f * s; canvas.drawCircle(cx, py, pr, line)
                } else pugFace(canvas, cx, py, .16f * h)
                type(.14f * h, theme.text, 900, Paint.Align.CENTER); ProjectedTextFinish.draw(context, false, canvas, value, cx, ty + .05f * h, text)
                type(.022f * h, theme.text, 700, Paint.Align.CENTER); ProjectedTextFinish.draw(context, false, canvas, unit, cx, ty + .095f * h, text)
            }
        }
    }

    private fun drawTape(canvas: Canvas, w: Float, h: Float, speedKph: Float?, value: String) {
        val s = h / 720f
        val tx = .085f * w
        val top = .2f * h
        val bottom = .58f * h
        val cy = .43f * h
        val perKm = 7.5f * s
        val shown = speedKph ?: 0f
        fill.shader = null; fill.color = theme.surface; canvas.drawRect(tx - 6f * s, top, tx + .05f * w, bottom, fill)
        canvas.save(); canvas.clipRect(tx - 6f * s, top, tx + .06f * w, bottom)
        line.shader = null; line.color = theme.accent; line.strokeWidth = 2f * s
        type(.022f * h, theme.accent, 400)
        for (v in 0..200 step 2) {
            val y = cy - (v - shown) * perKm
            if (y < top - 10f * s || y > bottom + 10f * s) continue
            val major = v % 10 == 0
            canvas.drawLine(tx + .05f * w, y, tx + .05f * w - (if (major) 22f else 11f) * s, y, line)
            if (major) ProjectedTextFinish.draw(context, false, canvas, v.toString(), tx, y - (text.descent() + text.ascent()) / 2f, text)
        }
        canvas.restore()
        canvas.drawLine(tx - 6f * s, top, tx - 6f * s, bottom, line)
        val bx = .14f * w
        val bw = .115f * w
        val bh = .15f * h
        path.reset(); path.moveTo(bx - 18f * s, cy); path.lineTo(bx, cy - bh / 2f); path.lineTo(bx + bw, cy - bh / 2f)
        path.lineTo(bx + bw, cy + bh / 2f); path.lineTo(bx, cy + bh / 2f); path.close()
        fill.color = Color.argb(217, 2, 14, 8); canvas.drawPath(path, fill); canvas.drawPath(path, line)
        type(.13f * h, theme.text, 700, Paint.Align.CENTER)
        ProjectedTextFinish.draw(context, false, canvas, value, bx + bw / 2f, cy - (text.descent() + text.ascent()) / 2f, text)
        type(.022f * h, theme.secondary, 400, Paint.Align.CENTER); ProjectedTextFinish.draw(context, false, canvas, "KM/H", bx + bw / 2f, cy + bh / 2f + .03f * h, text)
    }

    private fun darkGlow(canvas: Canvas, cx: Float, cy: Float, r: Float, sx: Float, sy: Float, color: Int) {
        canvas.save(); canvas.translate(cx, cy); canvas.scale(sx, sy)
        fill.color = Color.BLACK; fill.shader = RadialGradient(0f, 0f, r,
            intArrayOf(Color.argb(216, Color.red(color), Color.green(color), Color.blue(color)),
                Color.argb(110, Color.red(color), Color.green(color), Color.blue(color)), Color.argb(0, 0, 0, 0)),
            floatArrayOf(0f, .6f, 1f), Shader.TileMode.CLAMP)
        canvas.drawCircle(0f, 0f, r, fill); fill.shader = null
        canvas.restore()
    }

    private fun dotDigits(canvas: Canvas, value: String, x0: Float, y0: Float, p: Float, color: Int) {
        fill.shader = null; fill.color = color
        var x = x0
        for (ch in value) {
            DIGITS[ch]?.forEachIndexed { row, bits ->
                bits.forEachIndexed { col, bit -> if (bit == '1') canvas.drawCircle(x + col * p + p / 2f, y0 + row * p + p / 2f, p * .4f, fill) }
            }
            x += 6 * p
        }
    }

    private fun pugFace(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        val fawn = Color.rgb(233, 203, 160)
        val black = Color.rgb(28, 25, 24)
        fill.shader = null
        fill.color = black
        for (k in listOf(-1f, 1f)) {
            path.reset(); path.moveTo(cx + k * s * .28f, cy - s * .36f)
            path.quadTo(cx + k * s * .62f, cy - s * .46f, cx + k * s * .56f, cy - s * .08f)
            path.quadTo(cx + k * s * .44f, cy - s * .2f, cx + k * s * .28f, cy - s * .36f)
            canvas.drawPath(path, fill)
        }
        fill.color = fawn; rect.set(cx - s * .46f, cy - s * .4f, cx + s * .46f, cy + s * .4f); canvas.drawOval(rect, fill)
        fill.color = black; rect.set(cx - s * .27f, cy - s * .08f, cx + s * .27f, cy + s * .34f); canvas.drawOval(rect, fill)
        for (k in listOf(-1f, 1f)) {
            fill.color = black; canvas.drawCircle(cx + k * s * .2f, cy - s * .06f, s * .12f, fill)
            fill.color = Color.rgb(74, 42, 24); canvas.drawCircle(cx + k * s * .2f, cy - s * .06f, s * .085f, fill)
            fill.color = Color.WHITE; canvas.drawCircle(cx + k * s * .2f - s * .03f, cy - s * .09f, s * .03f, fill)
        }
        fill.color = Color.BLACK; rect.set(cx - s * .09f, cy - s * .01f, cx + s * .09f, cy + s * .11f); canvas.drawOval(rect, fill)
        fill.color = Color.rgb(245, 143, 176); rect.set(cx - s * .05f, cy + s * .17f, cx + s * .11f, cy + s * .37f)
        canvas.drawArc(rect, 0f, 180f, true, fill)
    }

    // ---- battery flow ---------------------------------------------------------------------

    private fun drawFlow(canvas: Canvas, w: Float, h: Float, currentA: Float?) {
        val s = h / 720f
        val l = BAR_LEFT * w
        val r = BAR_RIGHT * w
        val mid = (l + r) / 2f
        val y = .634f * h
        val kw = currentA?.let { GwmAndroidAutoClusterView.batteryKw(it) }
        val f = ((kw ?: 0f) / GwmAndroidAutoClusterView.BATTERY_FULL_SCALE_KW).coerceIn(-1f, 1f)
        val fx = mid + f * (r - l) / 2f
        val label = kw?.let { GwmAndroidAutoClusterView.formatKw(it) } ?: "—"
        val kwY = if (speedCard) .6f * h else .689f * h
        var left = "CHARGE"
        var right = "POWER"
        fill.shader = null; line.shader = null
        when (theme.flow) {
            ClusterTheme.Flow.BAR -> {
                if (!speedCard) { rect.set(l - .014f * h, y - .021f * h, r + .014f * h, y + .021f * h); panel(canvas, rect, .021f * h) }
                rect.set(l, y - 5f * s, r, y + 5f * s); fill.color = Color.argb(60, 255, 255, 255); canvas.drawRoundRect(rect, 5f * s, 5f * s, fill)
                if (kw != null) { rect.set(minOf(mid, fx), y - 5f * s, maxOf(mid, fx), y + 5f * s); fill.color = if (f >= 0) theme.accent else theme.charge; canvas.drawRoundRect(rect, 5f * s, 5f * s, fill) }
                fill.color = theme.text; canvas.drawRect(mid - 1f * s, y - 9f * s, mid + 1f * s, y + 9f * s, fill)
            }
            ClusterTheme.Flow.HAIRLINE -> {
                line.color = theme.edge; line.strokeWidth = 1.2f * s; canvas.drawLine(l, y, r, y, line)
                for (i in -6..6) { val x = mid + (r - l) / 2f * i / 6f; val k = (if (i % 3 == 0) 7f else 3f) * s; canvas.drawLine(x, y - k, x, y + k, line) }
                if (kw != null) {
                    line.color = if (f >= 0) theme.accent else theme.charge; line.strokeWidth = 4f * s; canvas.drawLine(mid, y, fx, y, line)
                    fill.color = theme.text; canvas.drawCircle(fx, y, 6f * s, fill)
                }
            }
            ClusterTheme.Flow.LED -> {
                val n = 20
                val seg = (r - l) / n
                val lit = (f * n / 2f).roundToInt()
                for (i in 0 until n) {
                    val off = i - n / 2
                    fill.color = when {
                        kw != null && lit > 0 && off in 0 until lit -> when { off < n / 4 -> Color.rgb(56, 240, 122); off < n * 2 / 5 -> Color.rgb(255, 210, 58); else -> theme.accent }
                        kw != null && lit < 0 && off in lit until 0 -> theme.charge
                        else -> Color.argb(26, 255, 255, 255)
                    }
                    val x = l + i * seg
                    path.reset(); path.moveTo(x + 2f * s + 2f * s, y - 9f * s); path.lineTo(x + seg - 2f * s + 2f * s, y - 9f * s)
                    path.lineTo(x + seg - 2f * s - 2f * s, y + 9f * s); path.lineTo(x + 2f * s - 2f * s, y + 9f * s); path.close()
                    canvas.drawPath(path, fill)
                }
                fill.color = theme.text; canvas.drawRect(mid - 1f * s, y - 15f * s, mid + 1f * s, y + 15f * s, fill)
                left = "REGEN"; right = "BOOST"
            }
            ClusterTheme.Flow.LADDER -> {
                fill.color = theme.surface; canvas.drawRect(l - 10f * s, y - 30f * s, r + 10f * s, y + .07f * h, fill)
                line.color = theme.accent; line.strokeWidth = 2f * s; canvas.drawLine(l, y, r, y, line)
                for (i in -6..6) { val x = mid + (r - l) / 2f * i / 6f; val k = (if (i == 0) 14f else if (i % 3 == 0) 9f else 5f) * s; canvas.drawLine(x, y - k, x, y, line) }
                if (kw != null) {
                    line.strokeWidth = 5f * s; canvas.drawLine(mid, y, fx, y, line)
                    path.reset(); path.moveTo(fx, y + 3f * s); path.lineTo(fx - 8f * s, y + 16f * s); path.lineTo(fx + 8f * s, y + 16f * s); path.close()
                    fill.color = theme.accent; canvas.drawPath(path, fill)
                }
                left = "CHG"; right = "PWR"
            }
            ClusterTheme.Flow.ORB -> {
                rect.set(l - .014f * h, y - .021f * h, r + .014f * h, y + .021f * h); panel(canvas, rect, .021f * h)
                rect.set(l, y - 5f * s, r, y + 5f * s); fill.color = Color.argb(30, 255, 255, 255); canvas.drawRoundRect(rect, 5f * s, 5f * s, fill)
                if (kw != null) {
                    val tip = if (f >= 0) theme.accent else theme.charge
                    fill.color = Color.BLACK; fill.shader = LinearGradient(mid, 0f, fx, 0f, Color.argb(100, 123, 108, 255), tip, Shader.TileMode.CLAMP)
                    rect.set(minOf(mid, fx), y - 5f * s, maxOf(mid, fx), y + 5f * s); canvas.drawRoundRect(rect, 5f * s, 5f * s, fill); fill.shader = null
                    fill.color = Color.argb(90, Color.red(tip), Color.green(tip), Color.blue(tip)); canvas.drawCircle(fx, y, 13f * s, fill)
                    fill.color = Color.WHITE; canvas.drawCircle(fx, y, 7f * s, fill)
                }
            }
            ClusterTheme.Flow.DOTS -> {
                val n = 25
                val lit = (f * 12).roundToInt()
                for (i in 0 until n) {
                    val off = i - 12
                    fill.color = when {
                        off == 0 -> theme.charge
                        kw != null && lit > 0 && off in 1..lit -> theme.text
                        kw != null && lit < 0 && off in lit..-1 -> theme.charge
                        else -> Color.argb(46, 255, 255, 255)
                    }
                    canvas.drawCircle(l + i * (r - l) / (n - 1), y, (if (off == 0) 5f else 4f) * s, fill)
                }
                left = "CHG"; right = "PWR"
            }
            ClusterTheme.Flow.SEGMENT -> {
                val n = 16
                val seg = (r - l) / n
                val lit = (f * n / 2f).roundToInt()
                val ghost = Color.argb(30, Color.red(theme.text), Color.green(theme.text), Color.blue(theme.text))
                for (i in 0 until n) {
                    val off = i - n / 2
                    val on = kw != null && ((lit > 0 && off in 0 until lit) || (lit < 0 && off in lit until 0))
                    fill.color = if (on) theme.text else ghost
                    canvas.drawRect(l + i * seg + 2f * s, y - 10f * s, l + (i + 1) * seg - 2f * s, y + 10f * s, fill)
                }
                fill.color = theme.text; canvas.drawRect(mid - 1.5f * s, y - 16f * s, mid + 1.5f * s, y + 16f * s, fill)
                left = "CHG"; right = "PWR"
            }
            ClusterTheme.Flow.PAWS -> {
                rect.set(l - 30f * s, y - 30f * s, r + 30f * s, coverBottom(y / h + .09f) * h)
                fill.color = theme.surface; canvas.drawRoundRect(rect, 24f * s, 24f * s, fill)
                line.color = theme.edge; line.strokeWidth = 2f * s; canvas.drawRoundRect(rect, 24f * s, 24f * s, line)
                val lit = (f * 4).roundToInt()
                for (i in 0 until 9) {
                    val off = i - 4
                    val x = l + i * (r - l) / 8f
                    if (off == 0) { bone(canvas, x - 16f * s, y - 9f * s, x + 16f * s, y + 9f * s, Color.rgb(255, 246, 232)); continue }
                    val color = when {
                        kw != null && lit > 0 && off in 1..lit -> theme.accent
                        kw != null && lit < 0 && off in lit..-1 -> theme.charge
                        else -> Color.argb(70, 255, 246, 232)
                    }
                    paw(canvas, x, y, 30f * s, color)
                }
            }
        }
        val labelY = if (theme.flow == ClusterTheme.Flow.LADDER) y - 12f * s
            else if (theme.flow == ClusterTheme.Flow.PAWS) y + .055f * h else .684f * h
        type(.017f * h, theme.secondary, 600, Paint.Align.LEFT, .12f)
        if (theme.flow == ClusterTheme.Flow.PAWS) text.color = theme.charge
        ProjectedTextFinish.draw(context, false, canvas, left, if (theme.flow == ClusterTheme.Flow.PAWS) l - 12f * s else l, labelY, text)
        text.textAlign = Paint.Align.RIGHT
        if (theme.flow == ClusterTheme.Flow.PAWS) text.color = theme.accent
        ProjectedTextFinish.draw(context, false, canvas, right, if (theme.flow == ClusterTheme.Flow.PAWS) r + 12f * s else r, labelY, text)
        type(.024f * h, when { kw == null -> theme.secondary; f >= 0 -> theme.accent; else -> theme.charge }, 700, Paint.Align.CENTER)
        if (theme.flow == ClusterTheme.Flow.LED) text.textSkewX = -.2f
        if (theme.flow == ClusterTheme.Flow.PAWS) text.color = ClusterThemeStore.projectedTextColor(context, theme.text)
        ProjectedTextFinish.draw(context, false, canvas, label, mid, if (theme.flow == ClusterTheme.Flow.LADDER) .693f * h else if (theme.flow == ClusterTheme.Flow.PAWS) y + .06f * h else kwY, text)
    }

    private fun paw(canvas: Canvas, x: Float, y: Float, s: Float, color: Int) {
        fill.shader = null; fill.color = color
        rect.set(x - s * .32f, y + s * .18f - s * .26f, x + s * .32f, y + s * .18f + s * .26f); canvas.drawOval(rect, fill)
        for ((dx, dy) in listOf(-.32f to -.12f, -.12f to -.34f, .12f to -.34f, .32f to -.12f)) {
            rect.set(x + dx * s - s * .11f, y + dy * s - s * .14f, x + dx * s + s * .11f, y + dy * s + s * .14f); canvas.drawOval(rect, fill)
        }
    }

    // ---- bottom row -----------------------------------------------------------------------

    private fun drawBottomRow(canvas: Canvas, w: Float, h: Float, data: GwmVehicleData.Snapshot, showFuel: Boolean = true, showOdometer: Boolean = true) {
        val s = h / 720f
        val top = BOTTOM_TOP * h
        val bottom = BOTTOM_BOTTOM * h
        val mid = (top + bottom) / 2f
        type(.034f * h, theme.text, 500)
        val baseline = mid - (text.descent() + text.ascent()) / 2f
        if (showFuel) {
            rect.set(.045f * w, top, .255f * w, bottom)
            val fuelRight = rect.right
            panel(canvas, rect, rect.height() / 2f)
            val icon = .034f * h
            val pumpX = rect.left + .047f * h
            drawPump(canvas, pumpX, mid - icon / 2f, icon)
            val barLeft = pumpX + icon * 1.25f
            val barW = .05f * w
            val fuel = data.fuelPercent
            rect.set(barLeft, mid - 4f * s, barLeft + barW, mid + 4f * s); fill.shader = null; fill.color = Color.argb(50, 255, 255, 255)
            canvas.drawRoundRect(rect, 4f * s, 4f * s, fill)
            if (fuel != null) {
                rect.right = barLeft + barW * (fuel / 100f).coerceIn(.03f, 1f)
                fill.color = if (fuel < 15f) Color.rgb(255, 159, 10) else theme.charge; canvas.drawRoundRect(rect, 4f * s, 4f * s, fill)
            }
            type(.034f * h, theme.text, 500)
            ProjectedTextFinish.draw(context, false, canvas, fuel?.let { "${it.roundToInt()}%" } ?: "—", barLeft + barW + .01f * w, baseline, text)
            data.rangeKm?.let {
                text.textAlign = Paint.Align.RIGHT
                ProjectedTextFinish.draw(context, false, canvas, "${it.roundToInt()} km", fuelRight - (if (theme.panel == ClusterTheme.Panel.BONE) .045f else .024f) * h, baseline, text)
            }
        }
        if(showOdometer) data.odometerKm?.let { odo ->
            val value = NumberFormat.getIntegerInstance().format(odo.roundToInt()) + " km"
            type(.034f * h, theme.text, 500)
            val valueWidth = text.measureText(value)
            type(.02f * h, theme.secondary, 600, Paint.Align.LEFT, .15f)
            val labelWidth = text.measureText("ODO")
            val inset = if (theme.panel == ClusterTheme.Panel.BONE) .04f * h else .024f * h
            rect.set(ODO_LEFT * w, top, ODO_LEFT * w + inset * 2f + labelWidth + .012f * w + valueWidth, bottom)
            panel(canvas, rect, rect.height() / 2f)
            type(.02f * h, theme.secondary, 600, Paint.Align.LEFT, .15f)
            ProjectedTextFinish.draw(context, false, canvas, "ODO", rect.left + inset, baseline, text)
            type(.034f * h, theme.text, 500)
            ProjectedTextFinish.draw(context, false, canvas, value, rect.left + inset + labelWidth + .012f * w, baseline, text)
        }
    }

    private fun drawPump(canvas: Canvas, left: Float, top: Float, size: Float) {
        line.shader = null; line.color = theme.text; line.strokeWidth = size * .09f
        rect.set(left, top, left + size * .62f, top + size); canvas.drawRoundRect(rect, size * .1f, size * .1f, line)
        fill.shader = null; fill.color = theme.text
        canvas.drawRect(left + size * .15f, top + size * .17f, left + size * .47f, top + size * .38f, fill)
        canvas.drawLine(left + size * .62f, top + size * .3f, left + size * .86f, top + size * .46f, line)
        canvas.drawLine(left + size * .86f, top + size * .46f, left + size * .86f, top + size * .86f, line)
        if (!showFuelDoor()) return
        // The H7's filler is on the left; keep the direction visible in every pump style.
        val arrow = Path().apply {
            moveTo(left - size * .55f, top + size * .5f)
            lineTo(left - size * .2f, top + size * .25f)
            lineTo(left - size * .2f, top + size * .75f)
            close()
        }
        canvas.drawPath(arrow, fill)
    }

    // ---- music ----------------------------------------------------------------------------

    private fun progress(): Float? {
        val info = music.info
        val duration = info.durationMillis?.takeIf { it > 0 } ?: return null
        var elapsed = info.elapsedMillis ?: return null
        if (info.playing && !preview) {
            elapsed += SystemClock.elapsedRealtime() - musicReceivedAt
            removeCallbacks(tick); postDelayed(tick, 1_000L)
        }
        return (elapsed.toFloat() / duration).coerceIn(0f, 1f)
    }

    private fun drawMusic(canvas: Canvas, w: Float, h: Float) {
        val s = h / 720f
        val title = music.info.title?.takeIf { it.isNotBlank() } ?: return
        rect.set(MUSIC_LEFT * w, MUSIC_TOP * h, MUSIC_RIGHT * w, MUSIC_BOTTOM * h)
        val box = RectF(rect)
        noteMusic(box)
        if (theme.panel == ClusterTheme.Panel.BONE) {
            fill.shader = null; fill.color = theme.surface; canvas.drawRoundRect(box, 26f * s, 26f * s, fill)
            line.color = theme.edge; line.strokeWidth = 2f * s; canvas.drawRoundRect(box, 26f * s, 26f * s, line)
        } else cardPanel(canvas, box, 22f * s)
        val side = .11f * h
        val ax = box.centerX() - side / 2f
        val ay = box.top + 16f * s
        rect.set(ax, ay, ax + side, ay + side)
        val cover = music.artwork?.takeUnless(Bitmap::isRecycled)
        canvas.save(); path.reset(); path.addRoundRect(rect, 12f * s, 12f * s, Path.Direction.CW); canvas.clipPath(path)
        if (cover != null) canvas.drawBitmap(cover, null, rect, art)
        else { fill.shader = null; fill.color = Color.argb(60, 255, 255, 255); canvas.drawRect(rect, fill) }
        canvas.restore()
        progress()?.let { done ->
            wavyProgress(canvas, ax, ax + side, ay + side + 10f * s, done)
        }
        type(.03f * h, theme.text, 700, Paint.Align.CENTER)
        ProjectedTextFinish.draw(context, false, canvas, fit(title, box.width() - 24f * s), box.centerX(), ay + side + 42f * s, text)
        music.info.artist?.takeIf { it.isNotBlank() }?.let { artist ->
            type(.018f * h, theme.secondary, 500, Paint.Align.CENTER)
            ProjectedTextFinish.draw(context, false, canvas, fit(artist, box.width() - 24f * s), box.centerX(), ay + side + 64f * s, text)
        }
    }

    // ---- one-line layout ------------------------------------------------------------------

    // Imported MONO_LINE combinations retain their own original renderer and card.
    private val monoPlate by lazy {
        android.graphics.BitmapFactory.decodeResource(resources, R.drawable.mono_line_plate)
    }
    private val monoStage by lazy { ArtworkThemeStage(960f, 360f) }
    private val monoTrim by lazy {
        // Lower just the far left end of the silver lip below the map credit.
        FloatArray(49 * 4).also { vertices ->
            for (column in 0..48) {
                val x = column * 20f
                val t = ((220f - x) / 140f).coerceIn(0f, 1f)
                val drop = 19f * t * t * (3f - 2f * t)
                for (row in 0..1) {
                    val i = (49 * row + column) * 2
                    vertices[i] = x
                    vertices[i + 1] = 50f + row * 310f + drop
                }
            }
        }
    }
    private val monoShelf by lazy {
        // Continuous open edge beside the right credit and warning lamps.
        Path().apply {
            moveTo(0f, 246f); lineTo(960f, 246f); lineTo(960f, 267f)
            lineTo(903f, 267f)
            cubicTo(895f, 267f, 898f, 280f, 896f, 296f)
            cubicTo(895f, 304f, 892f, 311f, 882f, 312f)
            cubicTo(862f, 314f, 832f, 310f, 816f, 330f)
            cubicTo(803f, 346f, 798f, 360f, 768f, 360f)
            lineTo(0f, 360f); close()
        }
    }

    private fun monoLabel(c: Canvas, value: String, x: Float, y: Float, size: Float, width: Float,
                          align: Paint.Align = Paint.Align.LEFT, secondary: Boolean = false,
                          truncate: Boolean = false) {
        val custom = ClusterThemeStore.textColor(context, false)
        type(size, custom ?: if (secondary) 0xffc9c6c1.toInt() else Color.WHITE, 400, align)
        val label = if (truncate) fit(value, width) else value
        val measured = text.measureText(label)
        if (measured > width) text.textSize *= width / measured
        // Dark custom ink needs separation from the black brushed metal, even with edging off.
        if (custom != null && ProjectedTextFinish.edge(custom, false) == Color.WHITE &&
            ClusterThemeStore.textOutline(context, false) == 0) {
            val length = text.measureText(label)
            val left = when (align) {
                Paint.Align.CENTER -> x - length / 2f
                Paint.Align.RIGHT -> x - length
                else -> x
            }
            fill.shader = null
            fill.color = Color.WHITE
            val bounds = android.graphics.Rect()
            text.getTextBounds(label, 0, label.length, bounds)
            c.drawRoundRect(left - 1f, y + bounds.top - 1f, left + length + 1f, y + bounds.bottom + 1f, 2f, 2f, fill)
        }
        ProjectedTextFinish.draw(context, false, c, label, x, y, text)
    }

    private fun drawMonoShelf(c: Canvas, w: Float, h: Float, showMusic: Boolean) {
        monoStage.draw(c, w, h, decorate = {
            val saved = c.save()
            c.clipPath(monoShelf)
            c.drawBitmapMesh(requireNotNull(monoPlate), 48, 1, monoTrim, 0, null, 0, art)
            c.restoreToCount(saved)
        }, live = { _, _ ->
            val data = snapshot
            val centre = Paint.Align.CENTER
            line.shader = null
            val fuel = data?.fuelPercent?.takeIf { it in 0f..100f }
            val range = data?.rangeKm?.takeIf { it in 0f..3000f }
            val total = StandardClusterVehicleReadouts.formatOdometer(data?.odometerKm)
            if (fuel != null) {
                drawPump(c, 260f, 273f, 14f)
                monoLabel(c, "${fuel.roundToInt()}%", 281f, 285f, 14f, 39f)
            }
            range?.let { monoLabel(c, "${it.roundToInt()} km", 325f, 285f, 12f, 48f, secondary = true) }
            total?.let { monoLabel(c, it, 308f, 313f, 13f, 126f, centre) }
            data?.speedKph?.takeIf { it in 0f..400f }?.let {
                monoLabel(c, it.roundToInt().toString(), 500f, 303f, 65f, 111f, Paint.Align.RIGHT)
                monoLabel(c, "km/h", 509f, 299f, 18f, 60f, secondary = true)
            }
            if (data?.batteryCurrentA?.let { it in -1000f..1000f } == true) {
                kwNow()?.takeIf(Float::isFinite)?.let {
                    monoLabel(c, GwmAndroidAutoClusterView.formatKw(it), 536f, 314f, 10f, 61f, centre, true)
                }
            }
            val clock = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(luxuryWallClockMillis()))
            monoLabel(c, clock, 629f, 298f, 15f, 78f, centre)
            data?.outsideTempC?.takeIf { it in -60f..80f }?.let {
                monoLabel(c, "${it.roundToInt()}°C", 706f, 298f, 15f, 54f, centre)
            }
            if (showMusic) drawMonoMusic(c)
        })
    }

    private fun drawMonoMusic(c: Canvas) {
        val title = music.info.title?.takeIf(String::isNotBlank)
        val artist = music.info.artist?.takeIf(String::isNotBlank)
        val first = title ?: artist ?: return
        val cover = music.artwork?.takeUnless { it.isRecycled }
        if (cover != null) c.drawBitmap(cover, null, RectF(748f, 269f, 791f, 312f), art)
        val x = if (cover == null) 748f else 799f
        val second = artist?.takeIf { title != null }
        monoLabel(c, first, x, if (second == null) 294f else 283f, 14f, 890f - x, truncate = true)
        second?.let { monoLabel(c, it, x, 300f, 12f, 890f - x, secondary = true, truncate = true) }
        if ((music.info.elapsedMillis ?: -1L) >= 0L) progress()?.let {
            line.shader = null
            line.strokeWidth = 2f
            line.color = 0x55ffffff
            c.drawLine(x, 308f, 887f, 308f, line)
            line.color = Color.WHITE
            if (it > 0f) c.drawLine(x, 308f, x + (887f - x) * it, 308f, line)
        }
    }

    private fun drawMonoTurn(c: Canvas, w: Float, h: Float, next: ClusterTurnGuidance) {
        val parts = journeyParts(next).toMutableList()
        if ((next.arrivalEpochSeconds ?: 0L) <= 0L) next.arrivalText?.takeIf(String::isNotBlank)?.let { parts.add(it) }
        monoStage.draw(c, w, h, decorate = {
            fill.shader = null
            fill.color = 0xed0b0b0c.toInt()
            c.drawRoundRect(562f, 16f, 842f, if (parts.isEmpty()) 55f else 74f, 10f, 10f, fill)
        }, live = { _, _ ->
            val glyph = RectF(570f, 20f, 600f, 50f)
            val image = turnImage?.takeUnless { it.isRecycled || NavDemo.active }
            if (image != null) c.drawBitmap(image, null, glyph, art) else nineArrow(c, next, glyph, Color.WHITE)
            line.shader = null
            line.color = 0x66ffffff
            line.strokeWidth = .7f
            c.drawLine(606f, 24f, 606f, 46f, line)
            val distance = next.distanceMeters.takeIf { it >= 0 }?.let(::distanceLabel)
            distance?.let { monoLabel(c, it, 616f, 41f, 18f, 68f) }
            val x = if (distance == null) 616f else 693f
            monoLabel(c, nineRoad(next), x, 40f, 14f, 831f - x, secondary = true, truncate = true)
            parts.forEachIndexed { index, part ->
                val span = 266f / parts.size
                monoLabel(c, part, 569f + (index + .5f) * span, 65f, 11f, span - 5f, Paint.Align.CENTER)
            }
        })
    }

    private fun drawMonoLine(canvas: Canvas, w: Float, h: Float, showMusic: Boolean) {
        val s = h / 720f
        fill.color = Color.BLACK; fill.shader = LinearGradient(0f, .78f * h, 0f, h, intArrayOf(Color.argb(0, 0, 0, 0), Color.argb(200, 0, 0, 0), Color.argb(230, 0, 0, 0)),
            floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, .78f * h, w, h, fill); fill.shader = null
        val y = .86f * h
        val data = snapshot
        type(.07f * h, theme.text, 700)
        val speed = data?.speedKph?.roundToInt()?.toString() ?: "—"
        ProjectedTextFinish.draw(context, false, canvas, speed, .2f * w, y, text)
        val sw = text.measureText(speed)
        type(.022f * h, theme.secondary, 500); ProjectedTextFinish.draw(context, false, canvas, "km/h", .2f * w + sw + 8f * s, y, text)
        val kw = kwNow()
        type(.026f * h, theme.accent, 500); ProjectedTextFinish.draw(context, false, canvas, kw?.let { GwmAndroidAutoClusterView.formatKw(it) } ?: "—", .29f * w, y, text)
        val fuel = listOfNotNull(data?.fuelPercent?.takeIf { it in 0f..100f }?.let { "${it.roundToInt()}%" }, data?.rangeKm?.let { "${it.roundToInt()} km" }).joinToString(" · ")
        studioFuel(canvas, fuel, .36f * w, y, .026f * h, theme.secondary)
        if (showMusic) music.info.title?.takeIf { it.isNotBlank() }?.let { title ->
            type(.026f * h, theme.text, 500)
            ProjectedTextFinish.draw(context, false, canvas, fit(listOfNotNull(title, music.info.artist).joinToString(" — "), .2f * w), .58f * w, y, text)
        }
        type(.026f * h, theme.secondary, 500)
        ProjectedTextFinish.draw(context, false, canvas, SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date()), .83f * w, y, text)
        data?.outsideTempC?.let { ProjectedTextFinish.draw(context, false, canvas, "${it.roundToInt()}°C", .9f * w, y, text) }
        val l = .2f * w
        val r = .74f * w
        val mid = (l + r) / 2f
        fill.color = Color.argb(46, 255, 255, 255); canvas.drawRect(l, y + 18f * s, r, y + 20f * s, fill)
        if (kw != null) {
            val fx = mid + (r - l) / 2f * (kw / GwmAndroidAutoClusterView.BATTERY_FULL_SCALE_KW).coerceIn(-1f, 1f)
            fill.color = if (kw >= 0) theme.accent else theme.charge; canvas.drawRect(minOf(mid, fx), y + 17f * s, maxOf(mid, fx), y + 21f * s, fill)
        }
        fill.color = theme.text; canvas.drawRect(mid - 1f * s, y + 12f * s, mid + 1f * s, y + 26f * s, fill)
        data?.odometerKm?.let {
            type(.02f * h, theme.secondary, 500, Paint.Align.RIGHT)
            ProjectedTextFinish.draw(context, false, canvas, "ODO " + NumberFormat.getIntegerInstance().format(it.roundToInt()) + " km", .97f * w, .97f * h, text)
        }
    }

    // ---- twin dials ------------------------------------------------------------------------

    /** Two round instruments on the left, a speedometer and a charge/power meter, like a classic cluster. */
    private fun drawTwinDials(canvas: Canvas, w: Float, h: Float, showMusic: Boolean) {
        val s = h / 720f
        drawHeader(canvas, w, h)
        val data = snapshot
        // Speedometer: 0-200 over 240 degrees.
        val scx = .125f * w
        val scy = .41f * h
        val sr = .24f * h
        dialFace(canvas, scx, scy, sr)
        val speed = data?.speedKph
        val a0 = Math.toRadians(150.0)
        val sweep = Math.toRadians(240.0)
        for (v in 0..200 step 10) {
            val a = a0 + sweep * v / 200.0
            val major = v % 20 == 0
            line.shader = null; line.color = if (speed != null && v <= speed) theme.accent else theme.secondary
            line.strokeWidth = (if (major) 3f else 1.5f) * s
            val outer = sr - 12f * s
            val inner = outer - (if (major) 22f else 12f) * s
            canvas.drawLine(scx + cos(a).toFloat() * outer, scy + sin(a).toFloat() * outer,
                scx + cos(a).toFloat() * inner, scy + sin(a).toFloat() * inner, line)
            if (major && v % 40 == 0) {
                type(.026f * h, theme.secondary, 500, Paint.Align.CENTER)
                val tr = inner - 22f * s
                ProjectedTextFinish.draw(context, false, canvas, v.toString(), scx + cos(a).toFloat() * tr, scy + sin(a).toFloat() * tr + .009f * h, text)
            }
        }
        needle(canvas, scx, scy, sr - 20f * s, a0 + sweep * ((speed ?: 0f).coerceIn(0f, 200f) / 200f))
        type(.075f * h, theme.text, 700, Paint.Align.CENTER)
        ProjectedTextFinish.draw(context, false, canvas, speed?.roundToInt()?.toString() ?: "—", scx, scy + .14f * h, text)
        type(.02f * h, theme.secondary, 600, Paint.Align.CENTER, .15f)
        ProjectedTextFinish.draw(context, false, canvas, "KM/H", scx, scy + .175f * h, text)

        // Charge / power meter: needle up at zero, left for charge, right for power.
        val pcx = .29f * w
        val pcy = .47f * h
        val pr = .155f * h
        dialFace(canvas, pcx, pcy, pr)
        val kw = kwNow()
        val f = ((kw ?: 0f) / GwmAndroidAutoClusterView.BATTERY_FULL_SCALE_KW).coerceIn(-1f, 1f)
        val up = Math.toRadians(270.0)
        val half = Math.toRadians(110.0)
        line.shader = null; line.strokeWidth = 7f * s; line.strokeCap = Paint.Cap.BUTT
        val arc = RectF(pcx - pr + 18f * s, pcy - pr + 18f * s, pcx + pr - 18f * s, pcy + pr - 18f * s)
        line.color = Color.argb(60, Color.red(theme.charge), Color.green(theme.charge), Color.blue(theme.charge))
        canvas.drawArc(arc, 160f, 110f, false, line)
        line.color = Color.argb(60, Color.red(theme.accent), Color.green(theme.accent), Color.blue(theme.accent))
        canvas.drawArc(arc, 270f, 110f, false, line)
        if (kw != null && f != 0f) {
            line.color = if (f > 0) theme.accent else theme.charge
            canvas.drawArc(arc, 270f, (110f * f), false, line)
        }
        line.strokeCap = Paint.Cap.ROUND
        needle(canvas, pcx, pcy, pr - 26f * s, up + half * f)
        type(.017f * h, theme.charge, 700, Paint.Align.LEFT, .12f)
        ProjectedTextFinish.draw(context, false, canvas, "CHG", pcx - pr + 26f * s, pcy + .07f * h, text)
        type(.017f * h, theme.accent, 700, Paint.Align.RIGHT, .12f)
        ProjectedTextFinish.draw(context, false, canvas, "PWR", pcx + pr - 26f * s, pcy + .07f * h, text)
        type(.03f * h, theme.text, 700, Paint.Align.CENTER)
        ProjectedTextFinish.draw(context, false, canvas, kw?.let { GwmAndroidAutoClusterView.formatKw(it) } ?: "—", pcx, pcy + .1f * h, text)
        data?.let { drawBottomRow(canvas, w, h, it) }
        if (showMusic) drawMusic(canvas, w, h)
    }

    private fun dialFace(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        val s = height / 720f
        fill.color = Color.BLACK; fill.shader = RadialGradient(cx, cy - r * .3f, r * 1.2f, theme.surface,
            Color.argb(Color.alpha(theme.surface), 0, 0, 0), Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, r, fill); fill.shader = null
        line.shader = null; line.color = theme.edge; line.strokeWidth = 3f * s; canvas.drawCircle(cx, cy, r, line)
        line.strokeWidth = 1f * s; canvas.drawCircle(cx, cy, r - 7f * s, line)
    }

    private fun needle(canvas: Canvas, cx: Float, cy: Float, length: Float, angle: Double) {
        val s = height / 720f
        val tx = cx + cos(angle).toFloat() * length
        val ty = cy + sin(angle).toFloat() * length
        line.shader = null
        line.color = Color.argb(70, Color.red(theme.accent), Color.green(theme.accent), Color.blue(theme.accent))
        line.strokeWidth = 10f * s; canvas.drawLine(cx, cy, tx, ty, line)
        line.color = theme.accent; line.strokeWidth = 4f * s; canvas.drawLine(cx, cy, tx, ty, line)
        fill.shader = null; fill.color = theme.text; canvas.drawCircle(cx, cy, 9f * s, fill)
        fill.color = theme.surface; canvas.drawCircle(cx, cy, 4f * s, fill)
    }

    // ---- sidebar ---------------------------------------------------------------------------

    /** One solid column down the left edge holds everything; the rest of the screen is map. */
    private fun drawSidebar(canvas: Canvas, w: Float, h: Float, showMusic: Boolean) {
        val s = h / 720f
        val right = SIDEBAR_RIGHT * w
        fill.color = Color.BLACK; fill.shader = LinearGradient(0f, 0f, right, 0f, theme.surface,
            Color.argb(Color.alpha(theme.surface), Color.red(theme.surface) * 3 / 4, Color.green(theme.surface) * 3 / 4,
                Color.blue(theme.surface) * 3 / 4), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, right, h, fill); fill.shader = null
        fill.color = Color.BLACK; fill.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(Color.TRANSPARENT, theme.accent, Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
        canvas.drawRect(right - 3f * s, 0f, right, h, fill); fill.shader = null
        val left = .02f * w
        val inner = right - .02f * w
        val data = snapshot
        // Time and temperature.
        type(.05f * h, theme.text, 600); ProjectedTextFinish.draw(context, false, canvas, SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date()), left, .09f * h, text)
        data?.outsideTempC?.let { type(.032f * h, theme.secondary, 500, Paint.Align.RIGHT); ProjectedTextFinish.draw(context, false, canvas, "${it.roundToInt()}°C", inner, .09f * h, text) }
        divider(canvas, left, inner, .125f * h)
        // Speed.
        sideLabel(canvas, context.getString(R.string.di_connect_theme_speed), left, .175f * h)
        type(.17f * h, theme.text, 800)
        val speed = data?.speedKph?.roundToInt()?.toString() ?: "—"
        ProjectedTextFinish.draw(context, false, canvas, speed, left - 4f * s, .335f * h, text)
        val sw = text.measureText(speed)
        type(.03f * h, theme.secondary, 600); ProjectedTextFinish.draw(context, false, canvas, "km/h", left + sw + 6f * s, .335f * h, text)
        divider(canvas, left, inner, .375f * h)
        // Power.
        val kw = kwNow()
        sideLabel(canvas, "POWER", left, .425f * h)
        type(.036f * h, when { kw == null -> theme.secondary; kw >= 0 -> theme.accent; else -> theme.charge }, 700, Paint.Align.RIGHT)
        ProjectedTextFinish.draw(context, false, canvas, kw?.let { GwmAndroidAutoClusterView.formatKw(it) } ?: "—", inner, .43f * h, text)
        val mid = (left + inner) / 2f
        rect.set(left, .465f * h, inner, .465f * h + 10f * s); fill.color = Color.argb(46, 255, 255, 255)
        canvas.drawRoundRect(rect, 5f * s, 5f * s, fill)
        if (kw != null) {
            val fx = mid + (inner - left) / 2f * (kw / GwmAndroidAutoClusterView.BATTERY_FULL_SCALE_KW).coerceIn(-1f, 1f)
            rect.set(minOf(mid, fx), .465f * h, maxOf(mid, fx), .465f * h + 10f * s)
            fill.color = if (kw >= 0) theme.accent else theme.charge; canvas.drawRoundRect(rect, 5f * s, 5f * s, fill)
        }
        fill.color = theme.text; canvas.drawRect(mid - 1.5f * s, .455f * h, mid + 1.5f * s, .465f * h + 20f * s, fill)
        divider(canvas, left, inner, .53f * h)
        // Fuel and range.
        sideLabel(canvas, "FUEL", left, .58f * h)
        val fuel = data?.fuelPercent?.takeIf { it in 0f..100f }
        studioFuel(canvas, listOfNotNull(fuel?.let { "${it.roundToInt()}%" }, data?.rangeKm?.let { "${it.roundToInt()} km" })
            .joinToString("  ").ifEmpty { "—" }, inner, .585f * h, .036f * h, weight = 700, align = Paint.Align.RIGHT)
        rect.set(left, .62f * h, inner, .62f * h + 10f * s); fill.color = Color.argb(46, 255, 255, 255)
        canvas.drawRoundRect(rect, 5f * s, 5f * s, fill)
        if (fuel != null) {
            rect.right = left + (inner - left) * (fuel / 100f).coerceIn(.03f, 1f)
            fill.color = if (fuel < 15f) Color.rgb(255, 159, 10) else theme.charge; canvas.drawRoundRect(rect, 5f * s, 5f * s, fill)
        }
        data?.odometerKm?.let {
            type(.024f * h, theme.secondary, 500)
            ProjectedTextFinish.draw(context, false, canvas, "ODO  " + NumberFormat.getIntegerInstance().format(it.roundToInt()) + " km", left, .69f * h, text)
        }
        divider(canvas, left, inner, .735f * h)
        // Now playing.
        if (showMusic) music.info.title?.takeIf { it.isNotBlank() }?.let { title ->
            val side = .15f * h
            rect.set(left, .77f * h, left + side, .77f * h + side)
            val cover = music.artwork?.takeUnless(Bitmap::isRecycled)
            canvas.save(); path.reset(); path.addRoundRect(rect, 10f * s, 10f * s, Path.Direction.CW); canvas.clipPath(path)
            if (cover != null) canvas.drawBitmap(cover, null, rect, art) else { fill.color = Color.argb(60, 255, 255, 255); canvas.drawRect(rect, fill) }
            canvas.restore()
            val tx = left + side + .012f * w
            val tw = inner - tx
            type(.03f * h, theme.text, 700); ProjectedTextFinish.draw(context, false, canvas, fit(title, tw), tx, .82f * h, text)
            music.info.artist?.takeIf { it.isNotBlank() }?.let { type(.024f * h, theme.secondary, 500); ProjectedTextFinish.draw(context, false, canvas, fit(it, tw), tx, .865f * h, text) }
            progress()?.let { done ->
                wavyProgress(canvas, tx, inner, .895f * h + 2f * s, done)
            }
        }
    }

    private fun divider(canvas: Canvas, left: Float, right: Float, y: Float) {
        fill.shader = null; fill.color = theme.edge; canvas.drawRect(left, y, right, y + height / 720f, fill)
    }

    private fun sideLabel(canvas: Canvas, label: String, x: Float, y: Float) {
        type(.019f * height, theme.secondary, 700, Paint.Align.LEFT, .18f); ProjectedTextFinish.draw(context, false, canvas, label.uppercase(), x, y, text)
    }

    /**
     * Wide Stage draws over the unchanged Android Auto map; the current music and
     * directions switches decide which cards appear. No projection or input handling.
     */
    internal fun drawWideStage(canvas: Canvas, musicEnabled: Boolean, guidanceEnabled: Boolean) {
        if (connection != ClusterConnection.ANDROID_AUTO) return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0 || h <= 0) return
        val saved = canvas.save()
        val open = Path().apply {
            fillType = Path.FillType.EVEN_ODD
            addRect(0f, 0f, w, h, Path.Direction.CW)
            addRect(.05f*w, .80f*h, .20f*w, h, Path.Direction.CW) // lane, EV, speed signs
            addRect(.44f*w, .92f*h, .585f*w, h, Path.Direction.CW) // READY and stock gear
            addRect(.75f*w, .40f*h, .995f*w, .75f*h, Path.Direction.CW) // Google
            addRect(.745f*w, .92f*h, .84f*w, h, Path.Direction.CW) // drive mode
            addRect(.89f*w, .17f*h, .995f*w, .40f*h, Path.Direction.CW) // warnings
        }
        canvas.clipPath(open)
        val white = Color.rgb(242, 248, 254)
        val muted = Color.rgb(196, 211, 228)
        val cyan = Color.rgb(117, 219, 240)
        val dark = Color.rgb(12, 23, 38)
        // Deliberately taper the top lip before the reserved warnings. Do not draw a
        // closed rectangle and leave apparent breaks where the factory overlays cut it.
        val lip = Color.rgb(104, 138, 174)
        line.strokeWidth = .004f*h
        line.color = lip
        line.shader = LinearGradient(0f, .048f*h, 0f, .165f*h, lip,
            Color.TRANSPARENT, Shader.TileMode.CLAMP)
        val brow = Path().apply {
            moveTo(.028f*w, .164f*h)
            lineTo(.028f*w, .105f*h)
            quadTo(.028f*w, .048f*h, .061f*w, .048f*h)
            lineTo(.939f*w, .048f*h)
            quadTo(.972f*w, .048f*h, .972f*w, .105f*h)
            lineTo(.972f*w, .164f*h)
        }
        canvas.drawPath(brow, line)
        line.shader = LinearGradient(.205f*w, 0f, .98f*w, 0f,
            intArrayOf(Color.TRANSPARENT, lip, lip, Color.TRANSPARENT),
            floatArrayOf(0f, .20f, .76f, 1f), Shader.TileMode.CLAMP)
        val crease = .82f*h
        canvas.drawLine(.205f*w, crease, .98f*w, crease, line)
        line.shader = null

        fill.shader = null
        fill.color = dark
        canvas.drawRoundRect(RectF(.431f*w, .828f*h, .582f*w, .916f*h), .026f*h, .026f*h, fill)
        val speed = snapshot?.speedKph?.takeIf(Float::isFinite)?.roundToInt()?.toString() ?: "—"
        studioText(canvas, speed, .524f*w, .903f*h, .098f*h, white, 700, .088f*w, Paint.Align.RIGHT)
        studioText(canvas, "km/h", .530f*w, .900f*h, .027f*h, muted, width = .052f*w)

        val turn = guidance?.takeIf { guidanceEnabled && it.icon != 0 }
        if (turn != null) {
            fill.color = dark
            val box = RectF(.08f*w, .14f*h, .31f*w, .29f*h)
            canvas.drawRoundRect(box, .022f*h, .022f*h, fill)
            nineArrow(canvas, turn, RectF(box.left+.018f*h,box.top+.025f*h,box.left+.12f*h,box.bottom-.025f*h), cyan)
            val tx = box.left + .15f*h
            val tw = box.right - tx - .02f*h
            studioText(canvas, distanceLabel(turn.distanceMeters), tx, box.top+.063f*h, .043f*h, white, 700, tw)
            studioText(canvas, nineRoad(turn), tx, box.top+.114f*h, .028f*h, muted, width = tw)
        }

        val info = music.info
        val title = info.title?.takeIf { it.isNotBlank() }
        val artist = info.artist?.takeIf { it.isNotBlank() }
        if (musicEnabled && (title != null || artist != null)) {
            val box = RectF(.038f*w, .49f*h, .331f*w, .765f*h)
            fill.color = Color.rgb(24, 39, 58)
            canvas.drawRoundRect(box, .025f*h, .025f*h, fill)
            line.color = Color.rgb(121, 151, 179)
            line.strokeWidth = .002f*h
            canvas.drawRoundRect(box, .025f*h, .025f*h, line)
            val pad = .024f*h
            val side = .165f*h
            studioAlbum(canvas, RectF(box.left+pad, box.top+pad, box.left+pad+side, box.top+pad+side), .016f*h)
            val tx = box.left + pad*2 + side
            val available = box.right - tx - pad
            studioText(canvas, "NOW PLAYING", tx, box.top+.058f*h, .022f*h, muted, 700, available)
            studioText(canvas, title ?: artist.orEmpty(), tx, box.top+.119f*h, .046f*h, white, 700, available)
            if (title != null && artist != null)
                studioText(canvas, artist, tx, box.top+.169f*h, .033f*h, muted, width = available)
            val fraction = progress()
            if (fraction != null) {
                val y = box.bottom - .033f*h
                line.strokeWidth = .005f*h
                line.color = Color.rgb(79, 106, 132)
                canvas.drawLine(box.left+pad, y, box.right-pad, y, line)
                if (fraction > 0) {
                    line.color = cyan
                    canvas.drawLine(box.left+pad, y, box.left+pad+(box.width()-2*pad)*fraction, y, line)
                }
            }
        }
        StandardClusterVehicleReadouts.from(snapshot).odometer?.let { label ->
            // Leave space for the contrast edge beyond the stock signs (through x233 at 960).
            val x = .248f * w
            val y = .889f * h
            val scale = h / 360f
            val custom = ClusterThemeStore.textColor(context, false)
            type(.028f * h, custom ?: muted, 500)
            val width = text.measureText(label)
            if (width > .134f * w) text.textSize *= .134f * w / width
            if (custom == null) {
                val edge = Paint(text).apply {
                    style = Paint.Style.STROKE
                    strokeJoin = Paint.Join.ROUND
                    strokeWidth = 2f * scale
                    color = Color.BLACK
                }
                canvas.drawText(label, x, y, edge)
            } else if (ClusterThemeStore.textOutline(context, false) == 0) {
                fill.color = ProjectedTextFinish.edge(custom, hud = false)
                canvas.drawRoundRect(x - 3f * scale, .855f * h,
                    x + text.measureText(label) + 3f * scale, .895f * h,
                    3f * scale, 3f * scale, fill)
            }
            ProjectedTextFinish.draw(context, false, canvas, label, x, y, text)
        }
        canvas.restoreToCount(saved)
    }

    /** Skyline keeps the full map and honours the same switches as Wide Stage. */
    internal fun drawSkyline(canvas: Canvas, musicEnabled: Boolean, guidanceEnabled: Boolean) {
        if (connection != ClusterConnection.ANDROID_AUTO) return
        SkylinePanelStudy.draw(
            canvas, width.toFloat(), height.toFloat(), snapshot?.speedKph,
            if (musicEnabled) music else ClusterMusicState.Snapshot(),
            guidance.takeIf { guidanceEnabled },
            if (musicEnabled && (music.info.elapsedMillis ?: -1L) >= 0L) progress() else null,
            ::nineArrow,
        )
        drawImportedOdo(canvas,width.toFloat(),height.toFloat(),.220f,.889f,.145f,
            Color.rgb(211,225,237))
    }

    /** Design B uses an independent left wing, not a box floating over the route. Test only. */
    internal fun drawMediaWingStudy(canvas: Canvas, musicEnabled: Boolean, guidanceEnabled: Boolean) {
        check(preview && connection == ClusterConnection.ANDROID_AUTO)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0 || h <= 0) return
        val saved = canvas.save()
        // In this study the map surface starts at .305w. This never negotiates a map window.
        canvas.clipRect(0f, .07f*h, .294f*w, .786f*h)
        fill.shader = null
        val paper = Color.rgb(224, 237, 248)
        val muted = Color.rgb(168, 191, 212)
        fill.color = Color.rgb(13, 24, 38)
        val chrome = RectF(.018f*w, .078f*h, .291f*w, .782f*h)
        canvas.drawRoundRect(chrome, .04f*h, .04f*h, fill)
        line.shader = null
        line.color = Color.rgb(70, 99, 125)
        line.strokeWidth = .003f*h
        canvas.drawRoundRect(chrome, .04f*h, .04f*h, line)
        val speed = snapshot?.speedKph?.takeIf(Float::isFinite)?.roundToInt()?.toString() ?: "—"
        val sx = .045f*w
        studioText(canvas, speed, sx, .257f*h, .127f*h, paper, 700, .133f*w)
        studioText(canvas, "km/h", .181f*w, .25f*h, .032f*h, muted)
        snapshot?.rangeKm?.takeIf { it.isFinite() && it >= 0f }?.let {
            studioText(canvas, "${it.roundToInt()} km range", sx, .33f*h, .037f*h, muted, width = .22f*w)
        }
        canvas.drawLine(sx, .36f*h, .266f*w, .36f*h, line)
        val info = music.info
        val title = info.title?.takeIf { it.isNotBlank() }
        val artist = info.artist?.takeIf { it.isNotBlank() }
        if (musicEnabled && (title != null || artist != null)) {
            val card = RectF(sx,.402f*h,.267f*w,.603f*h)
            fill.color = Color.rgb(27,42,60)
            canvas.drawRoundRect(card, .024f*h, .024f*h, fill)
            val inset = .020f*h
            val side = .118f*h
            studioAlbum(canvas, RectF(card.left+inset, card.top+inset,
                card.left+inset+side, card.top+inset+side), .012f*h)
            val tx = card.left+2f*inset+side
            val tw = card.right-tx-inset
            studioText(canvas, title ?: artist.orEmpty(), tx, card.top+.063f*h, .038f*h, paper, 700, tw)
            if (title != null && artist != null)
                studioText(canvas, artist, tx, card.top+.110f*h, .027f*h, muted, width = tw)
            progress()?.let { played ->
                val y = card.bottom-.032f*h
                line.color = Color.rgb(100,130,151)
                canvas.drawLine(card.left+inset, y, card.right-inset, y, line)
                if (played > 0) {
                    line.color = Color.rgb(116,216,235)
                    canvas.drawLine(card.left+inset, y, card.left+inset+(card.width()-2*inset)*played, y, line)
                }
            }
        }
        guidance?.takeIf { guidanceEnabled && it.icon != 0 }?.let { next ->
            val top = .649f*h
            nineArrow(canvas, next, RectF(sx,top,sx+.062f*h,top+.063f*h), paper)
            studioText(canvas, distanceLabel(next.distanceMeters), sx+.082f*h,top+.044f*h,.031f*h,paper,700,.10f*w)
            studioText(canvas, nineRoad(next), sx, top+.093f*h, .024f*h, muted, width = .22f*w)
        }
        canvas.restoreToCount(saved)
    }

    // ---- bottom deck -----------------------------------------------------------------------

    /** A console along the bottom edge with a raised centre for the speed; the top stays map. */
    private fun drawDeck(canvas: Canvas, w: Float, h: Float, showMusic: Boolean) {
        val s = h / 720f
        val top = DECK_TOP * h
        val hump = DECK_HUMP * h
        path.reset()
        path.moveTo(0f, top); path.lineTo(.33f * w, top)
        path.cubicTo(.36f * w, top, .36f * w, hump, .39f * w, hump)
        path.lineTo(.61f * w, hump)
        path.cubicTo(.64f * w, hump, .64f * w, top, .67f * w, top)
        path.lineTo(w, top); path.lineTo(w, h); path.lineTo(0f, h); path.close()
        fill.color = Color.BLACK; fill.shader = LinearGradient(0f, hump, 0f, h, theme.surface,
            Color.argb(Color.alpha(theme.surface), Color.red(theme.surface) / 2, Color.green(theme.surface) / 2, Color.blue(theme.surface) / 2),
            Shader.TileMode.CLAMP)
        canvas.drawPath(path, fill); fill.shader = null
        line.color = Color.BLACK; line.shader = LinearGradient(0f, 0f, w, 0f, intArrayOf(Color.TRANSPARENT, theme.accent, theme.accent, Color.TRANSPARENT),
            floatArrayOf(0f, .3f, .7f, 1f), Shader.TileMode.CLAMP)
        line.strokeWidth = 2.5f * s; canvas.drawPath(path, line); line.shader = null
        val data = snapshot
        // Speed in the raised centre.
        // The car draws its own indicators over this strip: EV, the speed-limit sign and lane
        // assist low on the left (about 3-20 % across, 83-91 % down), READY under the middle
        // (46-58 % across, below 91 %) and the drive mode at 75-79 % across on the bottom line.
        // Everything here keeps out of those spots.
        val value = data?.speedKph?.roundToInt()?.toString() ?: "—"
        type(.13f * h, theme.text, 800, Paint.Align.CENTER)
        ProjectedTextFinish.draw(context, false, canvas, value, .5f * w, .875f * h, text)
        val half = text.measureText(value) / 2f
        type(.022f * h, theme.secondary, 600, Paint.Align.LEFT, .2f); ProjectedTextFinish.draw(context, false, canvas, "KM/H", .5f * w + half + .006f * w, .875f * h, text)
        // Left wing, all on the bottom line under the car's indicators: fuel, then power.
        val row = .962f * h
        val kw = kwNow()
        val fl = .03f * w
        drawPump(canvas, fl, row - .03f * h, .03f * h)
        type(.03f * h, theme.text, 600)
        val fuelText = listOfNotNull(data?.fuelPercent?.let { "${it.roundToInt()}%" }, data?.rangeKm?.let { "${it.roundToInt()} km" })
            .joinToString("  ·  ").ifEmpty { "—" }
        ProjectedTextFinish.draw(context, false, canvas, fuelText, fl + .03f * h, row, text)
        val l = maxOf(fl + .03f * h + text.measureText(fuelText) + .025f * w, .17f * w)
        val r = l + .11f * w
        val mid = (l + r) / 2f
        val by = row - .012f * h
        rect.set(l, by - 4f * s, r, by + 4f * s); fill.shader = null; fill.color = Color.argb(46, 255, 255, 255); canvas.drawRoundRect(rect, 4f * s, 4f * s, fill)
        if (kw != null) {
            val fx = mid + (r - l) / 2f * (kw / GwmAndroidAutoClusterView.BATTERY_FULL_SCALE_KW).coerceIn(-1f, 1f)
            rect.set(minOf(mid, fx), by - 4f * s, maxOf(mid, fx), by + 4f * s)
            fill.color = if (kw >= 0) theme.accent else theme.charge; canvas.drawRoundRect(rect, 4f * s, 4f * s, fill)
        }
        fill.color = theme.text; canvas.drawRect(mid - 1f * s, by - 10f * s, mid + 1f * s, by + 10f * s, fill)
        type(.028f * h, when { kw == null -> theme.secondary; kw >= 0 -> theme.accent; else -> theme.charge }, 700)
        ProjectedTextFinish.draw(context, false, canvas, kw?.let { GwmAndroidAutoClusterView.formatKw(it) } ?: "—", r + .01f * w, row, text)
        // Right wing, right-aligned so it ends clear of the drive-mode label: music, then the rest.
        val rr = .97f * w
        val room = rr - .8f * w
        if (showMusic) music.info.title?.takeIf { it.isNotBlank() }?.let { title ->
            type(.03f * h, theme.text, 700, Paint.Align.RIGHT)
            ProjectedTextFinish.draw(context, false, canvas, fit(listOfNotNull(title, music.info.artist?.takeIf { it.isNotBlank() }).joinToString(" — "), rr - .66f * w), rr, .9f * h, text)
        }
        type(.026f * h, theme.secondary, 500, Paint.Align.RIGHT)
        val info = listOfNotNull(SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date()),
            data?.outsideTempC?.let { "${it.roundToInt()}°C" },
            data?.odometerKm?.let { NumberFormat.getIntegerInstance().format(it.roundToInt()) + " km" }).joinToString("   ")
        ProjectedTextFinish.draw(context, false, canvas, fit(info, room), rr, row, text)
    }

    // ---- segment display -------------------------------------------------------------------

    /** Seven-segment digits with faint unlit segments behind them, like an old LCD or VFD. */
    private fun segmentDigits(canvas: Canvas, value: String, cx: Float, top: Float, digitH: Float) {
        val dw = digitH * .52f
        val gap = digitH * .14f
        val t = digitH * .11f
        val total = value.length * dw + (value.length - 1) * gap
        var x = cx - total / 2f
        val ghost = Color.argb(30, Color.red(theme.text), Color.green(theme.text), Color.blue(theme.text))
        for (c in value) {
            val lit = SEGMENTS[c] ?: ""
            for (seg in "abcdefg") segment(canvas, seg, x, top, dw, digitH, t, if (seg in lit) ClusterThemeStore.projectedTextColor(context, theme.text) else ghost)
            x += dw + gap
        }
    }

    private fun segment(canvas: Canvas, seg: Char, x: Float, y: Float, w: Float, h: Float, t: Float, color: Int) {
        val half = h / 2f
        val skew = h * .06f
        fun sx(px: Float, py: Float) = px + skew * (1f - (py - y) / h)
        val (x0, y0, x1, y1) = when (seg) {
            'a' -> listOf(x + t, y, x + w - t, y + t)
            'b' -> listOf(x + w - t, y + t * .6f, x + w, y + half - t * .4f)
            'c' -> listOf(x + w - t, y + half + t * .4f, x + w, y + h - t * .6f)
            'd' -> listOf(x + t, y + h - t, x + w - t, y + h)
            'e' -> listOf(x, y + half + t * .4f, x + t, y + h - t * .6f)
            'f' -> listOf(x, y + t * .6f, x + t, y + half - t * .4f)
            else -> listOf(x + t, y + half - t / 2f, x + w - t, y + half + t / 2f)
        }
        path.reset()
        path.moveTo(sx(x0, y0), y0); path.lineTo(sx(x1, y0), y0); path.lineTo(sx(x1, y1), y1); path.lineTo(sx(x0, y1), y1); path.close()
        fill.shader = null; fill.color = color; canvas.drawPath(path, fill)
    }

    // ---- shared pieces for the expressive layouts ------------------------------------------

    private fun withAlpha(color: Int, alpha: Int) = Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))

    /** A stroke with a soft halo: a wide faint pass under a thin bright one. */
    private fun glowStroke(canvas: Canvas, p: Path, color: Int, width: Float, shader: Shader? = null) {
        line.strokeCap = Paint.Cap.ROUND
        line.color = Color.BLACK; line.shader = shader
        line.color = withAlpha(color, 46); line.strokeWidth = width * 4f; if (shader == null) canvas.drawPath(p, line)
        line.color = withAlpha(color, 90); line.strokeWidth = width * 2f; if (shader == null) canvas.drawPath(p, line)
        line.color = color; line.strokeWidth = width; canvas.drawPath(p, line)
        line.shader = null
    }

    /** Darkens the left of the screen so a large instrument reads over a bright map. */
    private fun leftShade(canvas: Canvas, w: Float, h: Float, until: Float, alpha: Int) {
        fill.color = Color.BLACK; fill.shader = LinearGradient(0f, 0f, until * w, 0f, intArrayOf(Color.argb(alpha, 0, 0, 0), Color.argb(alpha * 2 / 3, 0, 0, 0), Color.TRANSPARENT),
            floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, until * w, h, fill); fill.shader = null
    }

    private fun kwNow(): Float? = smoothAmps?.let { GwmAndroidAutoClusterView.batteryKw(it) }

    // ---- smooth power readings ---------------------------------------------------------------
    // The car reports battery current in steps about once a second. Drawing each step as it
    // arrives made power bars jump, so the shown value glides towards each new reading.

    /** Battery current as drawn: eased towards the latest reading. */
    private var smoothAmps: Float? = null
    private var smoothAt = 0L
    private val smoothTick = Runnable { invalidate() }

    private fun advanceSmoothing() {
        val target = snapshot?.batteryCurrentA
        val current = smoothAmps
        val now = SystemClock.uptimeMillis()
        if (target == null || current == null || preview) { smoothAmps = target; smoothAt = now; return }
        val dt = (now - smoothAt).coerceIn(0L, 400L)
        smoothAt = now
        val next = current + (target - current) * (1f - kotlin.math.exp(-dt / SMOOTH_MS).toFloat())
        val settled = kotlin.math.abs(target - next) < SMOOTH_SETTLE_AMPS
        smoothAmps = if (settled) target else next
        // About 12 frames a second while gliding, then nothing until the next reading. Kept low so a
        // busy theme never competes with the car's audio for the processor.
        if (!settled) { removeCallbacks(smoothTick); postDelayed(smoothTick, 80L) }
    }

    // ---- wavy music progress -----------------------------------------------------------------

    private val wavePath = Path()

    /**
     * Music progress the way Android Auto now draws it (Material 3 Expressive): the played part is
     * a gentle wave, the rest a straight track, with a small gap at the playhead.
     */
    private fun wavyProgress(canvas: Canvas, left: Float, right: Float, centreY: Float, done: Float,
                             played: Int = theme.accent, track: Int = withAlpha(theme.text, 55)) {
        if (right <= left) return
        val h = height.toFloat()
        val stroke = maxOf(.0055f * h, 2f)
        val amp = .0042f * h
        val wave = .032f * h
        val head = left + (right - left) * done.coerceIn(0f, 1f)
        val gap = stroke * 1.5f
        line.shader = null; line.strokeCap = Paint.Cap.ROUND; line.strokeWidth = stroke
        if (right - (head + gap) > stroke) {
            line.color = track
            canvas.drawLine(head + gap, centreY, right, centreY, line)
        }
        if (head - left > stroke) {
            wavePath.rewind()
            wavePath.moveTo(left, centreY)
            val step = maxOf(1.5f, wave / 18f)
            var x = left
            while (x < head) {
                x = minOf(head, x + step)
                // The wave eases in at the start and out into the playhead.
                val ease = ((x - left) / (wave / 2f)).coerceIn(0f, 1f) * ((head - x) / (wave / 2f)).coerceIn(0f, 1f)
                wavePath.lineTo(x, centreY + amp * ease * sin(2.0 * Math.PI * (x - left) / wave).toFloat())
            }
            line.color = played
            canvas.drawPath(wavePath, line)
        }
    }

    private fun kwColor(kw: Float?) = when { kw == null -> theme.secondary; kw >= 0 -> theme.accent; else -> theme.charge }

    /** Now playing as one line of spaced capitals over a waveform, with no card behind it. */
    private fun drawMusicLine(canvas: Canvas, w: Float, h: Float) {
        val s = h / 720f
        val title = music.info.title?.takeIf { it.isNotBlank() } ?: return
        val right = .96f * w
        type(.026f * h, theme.text, 600, Paint.Align.RIGHT, .14f)
        ProjectedTextFinish.draw(context, false, canvas, fit(title.uppercase(), .2f * w), right, .1f * h, text)
        music.info.artist?.takeIf { it.isNotBlank() }?.let {
            type(.019f * h, theme.secondary, 500, Paint.Align.RIGHT, .1f); ProjectedTextFinish.draw(context, false, canvas, fit(it, .2f * w), right, .14f * h, text)
        }
        val bars = 34
        val width = .13f * w
        val step = width / bars
        val done = progress() ?: 0f
        var seed = title.hashCode()
        for (i in 0 until bars) {
            seed = seed * 1103515245 + 12345
            val shape = sin(Math.PI * i / (bars - 1)).toFloat()
            val k = (.25f + .75f * ((seed ushr 16) and 255) / 255f) * (.35f + .65f * shape)
            val x = right - width + i * step + step / 2f
            val half = k * .028f * h
            line.shader = null; line.strokeCap = Paint.Cap.ROUND; line.strokeWidth = 2.2f * s
            line.color = if (i.toFloat() / bars <= done) theme.accent else withAlpha(theme.text, 90)
            canvas.drawLine(x, .19f * h - half, x, .19f * h + half, line)
        }
    }

    // ---- ribbons ----------------------------------------------------------------------------

    /**
     * Light ribbons sweep down the left edge around the speed and trail off along the bottom.
     * The outer ribbons glow in the power colour as the car pulls, the inner ones in the charge
     * colour while it regenerates.
     */
    private fun drawRibbons(canvas: Canvas, w: Float, h: Float, showMusic: Boolean) {
        val s = h / 720f
        val data = snapshot
        val cx = .165f * w
        val cy = .45f * h
        darkGlow(canvas, cx, cy, .19f * h, 1.25f, 1.05f, Color.rgb(3, 6, 16))
        val kw = kwNow()
        val f = ((kw ?: 0f) / GwmAndroidAutoClusterView.BATTERY_FULL_SCALE_KW).coerceIn(-1f, 1f)
        val measure = android.graphics.PathMeasure()
        val piece = Path()
        for (i in 0 until 7) {
            val r = (.25f + i * .034f) * h
            val warm = i >= 3
            val color = if (warm) theme.accent else theme.charge
            // The arc: from the top, anticlockwise down the left side to just past the bottom.
            path.reset()
            rect.set(cx - r, cy - r, cx + r, cy + r)
            path.arcTo(rect, 292f, -192f, true)
            val shade = LinearGradient(0f, cy - r, 0f, cy + r, intArrayOf(Color.TRANSPARENT, withAlpha(color, 200), color),
                floatArrayOf(0f, .3f, 1f), Shader.TileMode.CLAMP)
            val width = (if (i == 3) 3.4f else 2f) * s
            line.color = withAlpha(color, 40); line.strokeWidth = width * 5f; line.shader = null; canvas.drawPath(path, line)
            glowStroke(canvas, path, color, width, shade)
            // The tail: leaves the bottom heading right and fades out under the map.
            val a = Math.toRadians(100.0)
            val ex = cx + r * cos(a).toFloat()
            val ey = cy + r * sin(a).toFloat()
            val endX = (.42f + i * .018f) * w
            val endY = minOf(ey + .05f * h, .985f * h)
            piece.reset(); piece.moveTo(ex, ey)
            piece.cubicTo(ex + .08f * w, ey + .03f * h, endX - .1f * w, endY, endX, endY)
            val tail = LinearGradient(ex, 0f, endX, 0f, color, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            line.strokeWidth = width; line.color = Color.BLACK; line.shader = tail; line.color = color; canvas.drawPath(piece, line); line.shader = null
            // Live energy: a brighter run along the ribbons in use, as long as the flow is strong.
            if (kw != null && ((warm && f > 0f) || (!warm && f < 0f))) {
                measure.setPath(path, false)
                val len = measure.length * kotlin.math.abs(f)
                piece.reset(); measure.getSegment(measure.length - len, measure.length, piece, true)
                line.color = Color.WHITE; line.strokeWidth = width * 1.2f; canvas.drawPath(piece, line)
            }
        }
        // Speed scale on the inside of the innermost ribbon, 0 at the bottom to 200 at the top.
        val speed = data?.speedKph
        val sr = .21f * h
        for (v in 0..200 step 10) {
            val a = Math.toRadians(112.0 + 136.0 * v / 200.0)
            val major = v % 50 == 0
            line.shader = null; line.strokeWidth = (if (major) 2.4f else 1.2f) * s
            line.color = if (speed != null && v <= speed) theme.accent else withAlpha(theme.text, 70)
            val k = (if (major) 16f else 9f) * s
            canvas.drawLine(cx + cos(a).toFloat() * sr, cy + sin(a).toFloat() * sr,
                cx + cos(a).toFloat() * (sr - k), cy + sin(a).toFloat() * (sr - k), line)
            if (major) {
                type(.018f * h, theme.secondary, 500, Paint.Align.CENTER)
                ProjectedTextFinish.draw(context, false, canvas, v.toString(), cx + cos(a).toFloat() * (sr - 32f * s), cy + sin(a).toFloat() * (sr - 32f * s) + .006f * h, text)
            }
        }
        type(.2f * h, theme.text, 300, Paint.Align.CENTER)
        ProjectedTextFinish.draw(context, false, canvas, speed?.roundToInt()?.toString() ?: "—", cx + .02f * w, cy + .07f * h, text)
        type(.026f * h, theme.secondary, 500, Paint.Align.CENTER, .1f)
        ProjectedTextFinish.draw(context, false, canvas, "km/h", cx + .02f * w, cy + .115f * h, text)
        type(.024f * h, kwColor(kw), 700, Paint.Align.CENTER)
        ProjectedTextFinish.draw(context, false, canvas, kw?.let { GwmAndroidAutoClusterView.formatKw(it) } ?: "—", cx + .02f * w, cy + .16f * h, text)
        drawHeader(canvas, w, h)
        data?.let { drawBottomRow(canvas, w, h, it) }
        if (showMusic) drawMusicLine(canvas, w, h)
    }

    // The new artwork replaces only the two existing built-in IDs. Imported
    // RIBBONS themes continue through the original renderer.
    private val usesApprovedRibbons get() = theme.layout == ClusterTheme.Layout.RIBBONS &&
        (theme.id == "ribbon" || theme.id == "neon-ribbon")
    private val ribbonStage = ArtworkThemeStage(960f, 360f)
    private val ribbonPlate by lazy {
        ArtworkThemeOverlay(resources, if (theme.id == "ribbon") R.drawable.ribbon_approved_plate
            else R.drawable.neon_ribbon_approved_plate, RectF(0f, 0f, 960f, 360f))
    }
    // Follow the instrument and the lower sweep into the map at the edges.
    // Keep the entire credit and sensor margins open, including on bright maps.
    private val ribbonContour by lazy {
        Path().apply {
            val top = if (theme.id == "ribbon") 265f else 255f
            moveTo(0f, 0f); lineTo(960f, 0f); lineTo(960f, 80f)
            lineTo(860f, 80f); lineTo(860f, top)
            cubicTo(888f, top, 898f, top + 5f, 898f, 289f)
            cubicTo(898f, 305f, 896f, 313f, 880f, 313f)
            cubicTo(778f, 313f, 838f, 360f, 724f, 360f)
            lineTo(0f, 360f); lineTo(0f, 302f)
            cubicTo(42f, 296f, 82f, 292f, 82f, 269f)
            cubicTo(82f, 245f, 28f, 254f, 0f, 200f)
            close()
            // Exclude even residual translucent pixels in the clear central route.
            addOval(RectF(320f, 65f, 640f, 255f), Path.Direction.CCW)
        }
    }

    private fun drawApprovedRibbons(canvas: Canvas, w: Float, h: Float, showMusic: Boolean) {
        if (!ribbonPlate.available) { drawRibbons(canvas,w,h,showMusic); return }
        val data = snapshot
        val neon = theme.id == "neon-ribbon"
        val cx = if (neon) 156f else 151f
        val cy = if (neon) 163f else 173f
        val speed = data?.speedKph?.takeIf { it.isFinite() && it >= 0f }
        val kw = kwNow()?.takeIf { it.isFinite() }
        val f = ((kw ?: 0f) / GwmAndroidAutoClusterView.BATTERY_FULL_SCALE_KW).coerceIn(-1f,1f)
        val fuel = data?.fuelPercent?.takeIf { it.isFinite() && it in 0f..100f }
        val range = data?.rangeKm?.takeIf { it.isFinite() && it >= 0f }
        val title = music.info.title?.takeIf { showMusic && it.isNotBlank() }
        val artist = music.info.artist?.takeIf { showMusic && it.isNotBlank() }
        val cover = if (title != null || artist != null) music.artwork?.takeUnless { it.isRecycled } else null
        if (title != null || artist != null)
            noteMusic(RectF(699f*w/960f,264f*h/360f,914f*w/960f,329f*h/360f))
        ribbonStage.draw(canvas,w,h,decorate={
            val saved = canvas.save()
            canvas.clipPath(ribbonContour)
            ribbonPlate.draw(canvas)
            canvas.restoreToCount(saved)
        },live={ sx,sy ->
            val centre=Paint.Align.CENTER
            canvas.withUniformInstrumentScale(sx,sy,cx,cy) {
                // Seven live bands: propulsion on the outer four, regeneration on
                // the inner three. Missing or zero current never illuminates a band.
                line.shader=null; line.strokeCap=Paint.Cap.ROUND
                for (i in 0 until 7) {
                    val radius=70f+i*3.1f
                    val warm=i>=3
                    val colour=if (warm) theme.accent else theme.charge
                    val oval=RectF(cx-radius,cy-radius,cx+radius,cy+radius)
                    line.strokeWidth=1f; line.color=withAlpha(colour,36)
                    canvas.drawArc(oval,292f,-192f,false,line)
                    if ((warm && f>0f) || (!warm && f<0f)) {
                        line.strokeWidth=1.7f; line.color=colour
                        canvas.drawArc(oval,100f+192f*kotlin.math.abs(f),-192f*kotlin.math.abs(f),false,line)
                    }
                }
                // Real speed ticks, separately from the artwork and energy.
                val radius=94f
                for (v in 0..200 step 10) {
                    val angle=Math.toRadians(112.0+136.0*v/200.0)
                    val a=cos(angle).toFloat(); val b=sin(angle).toFloat()
                    val major=v%50==0
                    line.strokeWidth=if(major) 2.5f else 1.5f
                    line.color=if(speed!=null && v<=speed) (if(neon) theme.charge else theme.accent)
                        else withAlpha(theme.text,62)
                    val tick=if(major) 6f else 4f
                    canvas.drawLine(cx+a*radius,cy+b*radius,cx+a*(radius-tick),cy+b*(radius-tick),line)
                }
                studioText(canvas,speed?.roundToInt()?.toString() ?: "—",cx,cy+9f,55f,
                    weight=600,width=112f,align=centre)
                studioText(canvas,"km/h",cx,cy+29f,12f,theme.secondary,width=70f,align=centre)
                kw?.let { studioText(canvas,GwmAndroidAutoClusterView.formatKw(it),cx,cy+47f,11f,
                    kwColor(it),width=100f,align=centre) }
            }
            // The factory gear remains in its own layer at the top centre.
            val clock=SimpleDateFormat("h:mm a",Locale.getDefault()).format(Date())
            // Neon has no dark top band. Leave explicit user finishes to ProjectedTextFinish.
            val edge = neon && ClusterThemeStore.textColor(context, false) == null
            fun header(value: String, right: Float, width: Float) {
                type(12f, theme.text, 500, Paint.Align.RIGHT)
                val label = fit(value, width)
                if (edge) {
                    val oldWidth = text.strokeWidth
                    text.style = Paint.Style.STROKE
                    text.strokeWidth = 2f
                    text.color = Color.BLACK
                    canvas.drawText(label, right, 24f, text)
                    text.style = Paint.Style.FILL
                    text.strokeWidth = oldWidth
                    text.color = theme.text
                }
                ProjectedTextFinish.draw(context, false, canvas, label, right, 24f, text)
            }
            header(clock, 865f, 89f)
            data?.outsideTempC?.takeIf { it.isFinite() }?.let {
                header("${it.roundToInt()}°C", 934f, 58f)
            }
            if(fuel!=null || range!=null) {
                drawPump(canvas,34f,329f,15f)
                if(fuel!=null) {
                    fill.shader=null; fill.color=withAlpha(theme.text,55)
                    canvas.drawRoundRect(RectF(57f,333f,112f,340f),3f,3f,fill)
                    fill.color=if(fuel<15f) Color.rgb(255,159,10) else if(neon) theme.charge else theme.accent
                    if(fuel>0f) canvas.drawRoundRect(RectF(57f,333f,57f+55f*fuel/100f,340f),3f,3f,fill)
                    studioText(canvas,"${fuel.roundToInt()}%",122f,342f,11f,width=39f)
                }
                range?.let { studioText(canvas,"${it.roundToInt()} km",167f,342f,12f,width=74f) }
            }
            data?.odometerKm?.takeIf { it.isFinite() && it>=0f }?.let {
                studioText(canvas,"ODO  ${NumberFormat.getIntegerInstance().format(it.roundToInt())} km",
                    252f,342f,12f,width=162f)
            }
            if(title!=null || artist!=null) {
                val x=if(cover!=null) 763f else 717f
                cover?.let {
                    val bounds=RectF(711f,275f,750f,314f)
                    val saved=canvas.save()
                    val rounded=Path().apply { addRoundRect(bounds,5f,5f,Path.Direction.CW) }
                    canvas.clipPath(rounded); canvas.drawBitmap(it,null,bounds,art); canvas.restoreToCount(saved)
                }
                studioText(canvas,title ?: artist.orEmpty(),x,287f,12f,width=886f-x)
                if(title!=null && artist!=null) studioText(canvas,artist,x,302f,10f,theme.secondary,width=886f-x)
                progress()?.let { done ->
                    line.shader=null; line.strokeWidth=3f; line.strokeCap=Paint.Cap.ROUND
                    line.color=withAlpha(theme.text,65); canvas.drawLine(x,311f,886f,311f,line)
                    line.color=if(neon) theme.accent else Color.rgb(255,200,110)
                    canvas.drawLine(x,311f,x+(886f-x)*done,311f,line)
                }
            }
        })
    }

    private fun usesApprovedRibbonsDirections() = usesApprovedRibbons && ribbonPlate.available &&
        ClusterThemeStore.guidanceOffset(context,theme.id)==(0 to 0)

    /** Shared connection-specific gate already accepted this turn. Keep the factory D free. */
    private fun drawApprovedRibbonsDirections(canvas: Canvas,w: Float,h: Float,next: ClusterTurnGuidance) {
        ribbonStage.draw(canvas,w,h,decorate={
            fill.shader=null; fill.color=Color.argb(178,6,11,18)
            canvas.drawRoundRect(RectF(300f,4f,431f,33f),7f,7f,fill)
            canvas.drawRoundRect(RectF(525f,4f,765f,33f),7f,7f,fill)
        },live={ _,_ ->
            val glyphBounds=RectF(308f,8f,330f,29f)
            val bitmap=turnImage?.takeUnless { it.isRecycled || NavDemo.active }
            if(bitmap!=null) canvas.drawBitmap(bitmap,null,glyphBounds,art)
            else nineArrow(canvas,next,glyphBounds,theme.accent)
            next.distanceMeters.takeIf { it>=0 }?.let {
                studioText(canvas,distanceLabel(it),338f,24f,13f,width=88f)
            }
            nineRoad(next).takeIf { it.isNotBlank() }?.let {
                studioText(canvas,it,536f,23f,13f,width=219f)
            }
            val parts=journeyParts(next)
            if(parts.isNotEmpty()) {
                val box=RectF(525f,38f,765f,56f)
                fill.shader=null; fill.color=Color.argb(170,6,11,18)
                canvas.drawRoundRect(box,5f,5f,fill)
                studioText(canvas,parts.joinToString("  ·  "),box.centerX(),51f,10f,width=228f,align=Paint.Align.CENTER)
            }
        })
    }

    // ---- orbit ------------------------------------------------------------------------------

    /** A tilted glowing ring around a large thin speed; power runs round the ring as a comet. */
    private fun drawOrbit(canvas: Canvas, w: Float, h: Float, showMusic: Boolean) {
        val s = h / 720f
        val data = snapshot
        val cx = .15f * w
        val cy = .46f * h
        darkGlow(canvas, cx, cy, .17f * h, 1.3f, 1f, Color.rgb(4, 7, 14))
        // A faint upright dial behind the ring.
        val dr = .2f * h
        line.shader = null; line.color = withAlpha(theme.text, 60); line.strokeWidth = 1f * s
        canvas.drawCircle(cx, cy, dr, line)
        for (i in 0 until 60) {
            val a = Math.toRadians(i * 6.0)
            val k = (if (i % 5 == 0) 12f else 5f) * s
            line.strokeWidth = (if (i % 5 == 0) 1.6f else 1f) * s
            canvas.drawLine(cx + cos(a).toFloat() * dr, cy + sin(a).toFloat() * dr,
                cx + cos(a).toFloat() * (dr - k), cy + sin(a).toFloat() * (dr - k), line)
        }
        // The ring itself, tilted.
        canvas.save()
        canvas.rotate(-14f, cx, cy)
        val oval = RectF(cx - .125f * w, cy - .085f * h, cx + .125f * w, cy + .085f * h)
        val ring = android.graphics.SweepGradient(cx, cy, intArrayOf(theme.charge, Color.WHITE, theme.accent, withAlpha(theme.charge, 60), theme.charge), null)
        path.reset(); path.addOval(oval, Path.Direction.CW)
        line.color = withAlpha(theme.charge, 50); line.strokeWidth = 12f * s; canvas.drawPath(path, line)
        glowStroke(canvas, path, theme.charge, 2.6f * s, ring)
        val kw = kwNow()
        if (kw != null) {
            val f = (kw / GwmAndroidAutoClusterView.BATTERY_FULL_SCALE_KW).coerceIn(-1f, 1f)
            if (f != 0f) {
                line.shader = null; line.strokeCap = Paint.Cap.ROUND
                line.color = withAlpha(kwColor(kw), 90); line.strokeWidth = 14f * s; canvas.drawArc(oval, 90f, 150f * f, false, line)
                line.color = kwColor(kw); line.strokeWidth = 5f * s; canvas.drawArc(oval, 90f, 150f * f, false, line)
            }
        }
        canvas.restore()
        type(.21f * h, theme.text, 200, Paint.Align.CENTER)
        ProjectedTextFinish.draw(context, false, canvas, data?.speedKph?.roundToInt()?.toString() ?: "—", cx, cy + .075f * h, text)
        type(.02f * h, theme.secondary, 500, Paint.Align.CENTER, .3f)
        ProjectedTextFinish.draw(context, false, canvas, "KM/H", cx, cy - .11f * h, text)
        type(.024f * h, kwColor(kw), 600, Paint.Align.CENTER)
        ProjectedTextFinish.draw(context, false, canvas, kw?.let { GwmAndroidAutoClusterView.formatKw(it) } ?: "—", cx, cy + .15f * h, text)
        drawHeader(canvas, w, h)
        data?.let { drawBottomRow(canvas, w, h, it) }
        if (showMusic) drawMusicLine(canvas, w, h)
    }

    // ---- arcs -------------------------------------------------------------------------------

    /** A speed ring with brackets of light beside it: power on the inner arc, fuel on the outer. */

    private val usesApprovedArcs get() = theme.layout == ClusterTheme.Layout.ARCS &&
        (theme.id == "vector" || theme.id == "solar")
    private val approvedArcsStage = ArtworkThemeStage(960f, 360f)
    private val approvedArcsPlate by lazy {
        val id = if (theme.id == "vector") R.drawable.vector_approved_plate else R.drawable.solar_approved_plate
        ArtworkThemeOverlay(resources, id, RectF(0f, 0f, 960f, 360f))
    }

    /** The real full map is below this stage. Sample maps and readouts never enter the art. */
    private fun drawApprovedArcs(canvas: Canvas, w: Float, h: Float, showMusic: Boolean) {
        if (!approvedArcsPlate.available) { drawArcs(canvas,w,h,showMusic); return }
        val data = snapshot
        val power = kwNow()?.takeIf { it.isFinite() }
        val fuel = data?.fuelPercent?.takeIf { it.isFinite() && it in 0f..100f }
        val range = data?.rangeKm?.takeIf { it.isFinite() && it >= 0f }
        val title = music.info.title?.takeIf { showMusic && it.isNotBlank() }
        val artist = music.info.artist?.takeIf { showMusic && it.isNotBlank() }
        val cover = if (title != null || artist != null) music.artwork?.takeUnless { it.isRecycled } else null
        if (title != null || artist != null)
            noteMusic(RectF(726f*w/960f,44f*h/360f,851f*w/960f,139f*h/360f))
        approvedArcsStage.draw(canvas,w,h,decorate = {
            arcArtwork(canvas,0f,0f,601f,276f)
            if (title != null || artist != null) arcArtwork(canvas,723f,42f,853f,140f)
        }, live = { _, _ ->
            val centre = Paint.Align.CENTER
            val clock = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
            studioText(canvas, clock, 572f, 26f, 12f, width=76f, align=Paint.Align.RIGHT)
            data?.outsideTempC?.takeIf { it.isFinite() }?.let {
                studioText(canvas,"${it.roundToInt()}°C",409f,26f,12f,width=60f)
            }
            val speed = data?.speedKph?.takeIf { it.isFinite() && it >= 0f }
            studioText(canvas,speed?.roundToInt()?.toString() ?: "—",114.5f,193f,56f,
                weight=300,width=120f,align=centre)
            studioText(canvas,"km/h",114.5f,209f,10f,theme.secondary,width=70f,align=centre)
            power?.let {
                studioText(canvas,GwmAndroidAutoClusterView.formatKw(it),114.5f,142f,10f,
                    kwColor(it),width=99f,align=centre)
                val frac=(it/GwmAndroidAutoClusterView.BATTERY_FULL_SCALE_KW).coerceIn(-1f,1f)
                line.shader=null; line.strokeWidth=3.5f; line.strokeCap=Paint.Cap.ROUND; line.color=kwColor(it)
                canvas.drawArc(15f,74f,213f,272f,0f,-49f*frac,false,line)
            }
            fuel?.let {
                line.shader=null; line.strokeWidth=3.5f; line.strokeCap=Paint.Cap.ROUND
                line.color=if(it<15f) Color.rgb(255,159,10) else FUEL_GOLD
                canvas.drawArc(-2f,56f,230f,288f,48f,-96f*it/100f,false,line)
            }
            val fuelLabel=listOfNotNull(fuel?.let { "${it.roundToInt()}%" },range?.let { "${it.roundToInt()} km" })
            if (fuelLabel.isNotEmpty()) {
                drawPump(canvas,177f,261f,13f)
                val saved=canvas.save()
                canvas.rotate(-90f,271f,172f)
                studioText(canvas,fuelLabel.joinToString("  ·  "),271f,176f,12f,width=100f,align=centre)
                canvas.restoreToCount(saved)
            }
            // Outside the provider-credit band and the factory centre/right indicators.
            data?.odometerKm?.takeIf { it.isFinite() && it >= 0f }?.let {
                val total = NumberFormat.getIntegerInstance().format(it.roundToInt())
                // Clear the lower-left stock signs, staying left of READY.
                val right = 380f
                type(13f, theme.text, 500, Paint.Align.RIGHT)
                val label = "ODO  $total km"
                val width = text.measureText(label)
                if (width > 135f) text.textSize *= 135f / width
                if (ClusterThemeStore.textColor(context, false) == null) {
                    val previousWidth = text.strokeWidth
                    text.style = Paint.Style.STROKE
                    text.strokeWidth = 2f
                    text.color = Color.BLACK
                    canvas.drawText(label, right, 321f, text)
                    text.style = Paint.Style.FILL
                    text.strokeWidth = previousWidth
                    text.color = theme.text
                } else if (ClusterThemeStore.textOutline(context, false) == 0) {
                    // Respect the no-outline choice even when the map matches the custom ink.
                    val ink = text.color
                    text.color = ProjectedTextFinish.edge(ink, hud = false)
                    canvas.drawRoundRect(right - text.measureText(label) - 5f, 307f,
                        right + 5f, 325f, 5f, 5f, text)
                    text.color = ink
                }
                ProjectedTextFinish.draw(context, false, canvas, label, right, 321f, text)
            }
            if (title != null || artist != null) {
                cover?.let { canvas.drawBitmap(it,null,RectF(769f,54f,808f,93f),art) }
                val primaryY = if (cover != null) 114f else 85f
                studioText(canvas,title ?: artist.orEmpty(),789f,primaryY,12f,width=112f,align=centre)
                if (title != null && artist != null)
                    studioText(canvas,artist,789f,primaryY+13f,10f,theme.secondary,width=108f,align=centre)
            }
        })
        if (title != null || artist != null) {
            progress()?.let {
                // The helper uses physical display height to size the live waveform.
                val y = (if (cover != null) 99f else 112f) * h / 360f
                wavyProgress(canvas, 766f*w/960f, 812f*w/960f, y, it)
            }
        }
    }

    private fun arcArtwork(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float) {
        val saved = canvas.save()
        try { canvas.clipRect(left,top,right,bottom); approvedArcsPlate.draw(canvas) }
        finally { canvas.restoreToCount(saved) }
    }

    // A manually positioned card keeps its existing generic slot and offset semantics.
    private fun usesApprovedArcsDirections() = usesApprovedArcs && approvedArcsPlate.available &&
        ClusterThemeStore.guidanceOffset(context, theme.id) == (0 to 0)

    /** Invoked only after the shared connection-specific directions gate has accepted the turn. */
    private fun drawApprovedArcsDirections(canvas: Canvas, w: Float, h: Float, next: ClusterTurnGuidance) {
        val parts = journeyParts(next)
        approvedArcsStage.draw(canvas,w,h,decorate={
            arcArtwork(canvas,668f,147f,935f,226f)
            if (parts.isNotEmpty()) arcArtwork(canvas,668f,228f,935f,261f)
        },live={ _, _ ->
            val glyphBounds=RectF(692f,170f,716f,194f)
            val bitmap=turnImage?.takeUnless { it.isRecycled || NavDemo.active }
            if (bitmap != null) canvas.drawBitmap(bitmap,null,glyphBounds,art)
            else nineArrow(canvas,next,glyphBounds,theme.accent)
            val distance=next.distanceMeters.takeIf { it >= 0 }?.let(::distanceLabel)
            if (distance != null) studioText(canvas,distance,729f,183f,20f,weight=600,width=186f)
            val road=nineRoad(next)
            if (road.isNotBlank())
                studioText(canvas,road,729f,if (distance != null) 201f else 187f,13f,width=190f)
            parts.forEachIndexed { i, value ->
                val bw=244f/parts.size
                studioText(canvas,value,679f+bw*(i+.5f),249f,11f,width=bw-8f,align=Paint.Align.CENTER)
            }
        })
    }

    private fun drawArcs(canvas: Canvas, w: Float, h: Float, showMusic: Boolean) {
        val s = h / 720f
        val data = snapshot
        leftShade(canvas, w, h, .36f, 190)
        val cx = .12f * w
        val cy = .48f * h
        val r = .19f * h
        fill.color = Color.BLACK; fill.shader = RadialGradient(cx, cy, r, Color.argb(235, 6, 10, 22), Color.argb(235, 12, 22, 44), Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, r, fill); fill.shader = null
        path.reset(); path.addCircle(cx, cy, r, Path.Direction.CW)
        glowStroke(canvas, path, theme.accent, 2.5f * s)
        // Chevrons either side of the ring.
        for (dir in listOf(-1f, 1f)) {
            val x = cx + dir * (r + 14f * s)
            path.reset(); path.moveTo(x, cy - 10f * s); path.lineTo(x + dir * 10f * s, cy); path.lineTo(x, cy + 10f * s)
            line.shader = null; line.color = theme.accent; line.strokeWidth = 3f * s; canvas.drawPath(path, line)
        }
        type(.16f * h, theme.text, 300, Paint.Align.CENTER)
        ProjectedTextFinish.draw(context, false, canvas, data?.speedKph?.roundToInt()?.toString() ?: "—", cx, cy + .055f * h, text)
        type(.024f * h, theme.secondary, 500, Paint.Align.CENTER); ProjectedTextFinish.draw(context, false, canvas, "km/h", cx, cy + .1f * h, text)
        val kw = kwNow()
        type(.022f * h, kwColor(kw), 700, Paint.Align.CENTER)
        ProjectedTextFinish.draw(context, false, canvas, kw?.let { GwmAndroidAutoClusterView.formatKw(it) } ?: "—", cx, cy - .085f * h, text)
        // Power: up from the middle for power, down for charge.
        line.strokeCap = Paint.Cap.ROUND
        val inner = RectF(cx - .27f * h, cy - .27f * h, cx + .27f * h, cy + .27f * h)
        line.shader = null; line.color = withAlpha(theme.text, 40); line.strokeWidth = 8f * s; canvas.drawArc(inner, -48f, 96f, false, line)
        if (kw != null) {
            val f = (kw / GwmAndroidAutoClusterView.BATTERY_FULL_SCALE_KW).coerceIn(-1f, 1f)
            line.color = withAlpha(kwColor(kw), 80); line.strokeWidth = 16f * s; canvas.drawArc(inner, 0f, -48f * f, false, line)
            line.color = kwColor(kw); line.strokeWidth = 8f * s; canvas.drawArc(inner, 0f, -48f * f, false, line)
        }
        line.color = theme.text; line.strokeWidth = 2f * s
        canvas.drawLine(cx + .255f * h, cy, cx + .285f * h, cy, line)
        // Fuel: fills upward from the bottom.
        val outer = RectF(cx - .32f * h, cy - .32f * h, cx + .32f * h, cy + .32f * h)
        line.color = withAlpha(theme.text, 40); line.strokeWidth = 8f * s; canvas.drawArc(outer, 48f, -96f, false, line)
        data?.fuelPercent?.let { fuel ->
            line.color = if (fuel < 15f) Color.rgb(255, 159, 10) else FUEL_GOLD
            canvas.drawArc(outer, 48f, -96f * (fuel / 100f).coerceIn(.02f, 1f), false, line)
        }
        drawPump(canvas, cx + .32f * h * cos(Math.toRadians(52.0)).toFloat() - .012f * h,
            cy + .32f * h * sin(Math.toRadians(52.0)).toFloat(), .028f * h)
        // A thin outer ring of ticks.
        line.color = withAlpha(theme.accent, 120); line.strokeWidth = 1.2f * s
        for (i in -8..8) {
            val a = Math.toRadians(i * 6.0)
            canvas.drawLine(cx + cos(a).toFloat() * .36f * h, cy + sin(a).toFloat() * .36f * h,
                cx + cos(a).toFloat() * (.36f * h + (if (i % 4 == 0) 12f else 6f) * s), cy + sin(a).toFloat() * (.36f * h + (if (i % 4 == 0) 12f else 6f) * s), line)
        }
        // Fuel and range written up the side.
        val reading = listOfNotNull(data?.fuelPercent?.let { "${it.roundToInt()}%" }, data?.rangeKm?.let { "${it.roundToInt()} km" }).joinToString("  •  ")
        if (reading.isNotEmpty()) {
            canvas.save(); canvas.rotate(-90f, cx + .43f * h, cy)
            type(.03f * h, theme.text, 600, Paint.Align.CENTER, .06f); ProjectedTextFinish.draw(context, false, canvas, reading, cx + .43f * h, cy + .01f * h, text)
            canvas.restore()
        }
        drawHeader(canvas, w, h)
        data?.let { drawBottomRow(canvas, w, h, it, showFuel = false) }
        if (showMusic) drawMusic(canvas, w, h)
    }

    // ---- performance ------------------------------------------------------------------------

    /** A big segmented arc gauge that heats from green to red as speed climbs. */
    private fun drawPerformance(canvas: Canvas, w: Float, h: Float, showMusic: Boolean) {
        val s = h / 720f
        val data = snapshot
        leftShade(canvas, w, h, .34f, 200)
        val cx = .15f * w
        val cy = .5f * h
        val r = .29f * h
        val speed = data?.speedKph ?: 0f
        val segments = 40
        val start = 150f
        val sweep = 240f
        val each = sweep / segments
        val band = RectF(cx - r, cy - r, cx + r, cy + r)
        line.shader = null; line.strokeCap = Paint.Cap.BUTT; line.strokeWidth = .055f * h
        for (i in 0 until segments) {
            val t = i / (segments - 1f)
            val hue = 120f * (1f - t)
            val color = Color.HSVToColor(floatArrayOf(hue, .95f, 1f))
            val lit = data?.speedKph != null && t <= speed / 200f
            line.color = if (lit) color else withAlpha(color, 34)
            canvas.drawArc(band, start + i * each + .8f, each - 1.6f, false, line)
        }
        line.strokeCap = Paint.Cap.ROUND
        // Hairline rim and the scale inside it.
        line.color = withAlpha(theme.text, 110); line.strokeWidth = 1.5f * s
        val rim = RectF(cx - r - .04f * h, cy - r - .04f * h, cx + r + .04f * h, cy + r + .04f * h)
        canvas.drawArc(rim, start, sweep, false, line)
        for (v in 0..200 step 20) {
            val a = Math.toRadians((start + sweep * v / 200f).toDouble())
            type(.022f * h, theme.secondary, 600, Paint.Align.CENTER)
            val tr = r - .07f * h
            ProjectedTextFinish.draw(context, false, canvas, v.toString(), cx + cos(a).toFloat() * tr, cy + sin(a).toFloat() * tr + .008f * h, text)
        }
        type(.17f * h, theme.text, 800, Paint.Align.CENTER); text.textSkewX = -.08f
        ProjectedTextFinish.draw(context, false, canvas, data?.speedKph?.roundToInt()?.toString() ?: "—", cx, cy + .05f * h, text)
        type(.024f * h, theme.accent, 700, Paint.Align.CENTER, .2f); ProjectedTextFinish.draw(context, false, canvas, "KM/H", cx, cy + .095f * h, text)
        // Power in the gap at the bottom of the gauge.
        val kw = kwNow()
        val l = cx - .1f * w * .55f
        val rr = cx + .1f * w * .55f
        val y = cy + .17f * h
        val mid = (l + rr) / 2f
        rect.set(l, y - 4f * s, rr, y + 4f * s); fill.shader = null; fill.color = withAlpha(theme.text, 46); canvas.drawRoundRect(rect, 4f * s, 4f * s, fill)
        if (kw != null) {
            val fx = mid + (rr - l) / 2f * (kw / GwmAndroidAutoClusterView.BATTERY_FULL_SCALE_KW).coerceIn(-1f, 1f)
            rect.set(minOf(mid, fx), y - 4f * s, maxOf(mid, fx), y + 4f * s); fill.color = kwColor(kw); canvas.drawRoundRect(rect, 4f * s, 4f * s, fill)
        }
        fill.color = theme.text; canvas.drawRect(mid - 1f * s, y - 9f * s, mid + 1f * s, y + 9f * s, fill)
        type(.024f * h, kwColor(kw), 700, Paint.Align.CENTER)
        ProjectedTextFinish.draw(context, false, canvas, kw?.let { GwmAndroidAutoClusterView.formatKw(it) } ?: "—", cx, y - .025f * h, text)
        drawHeader(canvas, w, h)
        data?.let { drawBottomRow(canvas, w, h, it) }
        if (showMusic) drawMusic(canvas, w, h)
    }

    // ---- split ------------------------------------------------------------------------------

    /**
     * The instruments fill the left half and the map the right half (Android Auto draws the map for
     * that window). Keeps out of the car's own icons low on the left (3-22 % across, 82-92 % down).
     */
    private fun drawSplit(canvas: Canvas, w: Float, h: Float, showMusic: Boolean) {
        val s = h / 720f
        val edge = (ClusterTheme.SPLIT_MAP.first) * w
        fill.color = Color.BLACK; fill.shader = LinearGradient(0f, 0f, edge, h, theme.surface,
            Color.argb(Color.alpha(theme.surface), Color.red(theme.surface) * 2 / 3, Color.green(theme.surface) * 2 / 3,
                Color.blue(theme.surface) * 2 / 3), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, edge, h, fill); fill.shader = null
        fill.color = Color.BLACK; fill.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(Color.TRANSPARENT, theme.accent, Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
        canvas.drawRect(edge - 2f * s, 0f, edge, h, fill); fill.shader = null
        val data = snapshot
        val left = .035f * w
        val right = edge - .03f * w
        // Clock and temperature.
        type(.045f * h, theme.text, 600)
        ProjectedTextFinish.draw(context, false, canvas, SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date()), left, .1f * h, text)
        data?.outsideTempC?.let { type(.04f * h, theme.secondary, 500, Paint.Align.RIGHT); ProjectedTextFinish.draw(context, false, canvas, "${it.roundToInt()}°C", right, .1f * h, text) }
        // Speed, large, on the left of the panel.
        val speedX = .14f * w
        type(.3f * h, theme.text, 700, Paint.Align.CENTER)
        ProjectedTextFinish.draw(context, false, canvas, data?.speedKph?.roundToInt()?.toString() ?: "—", speedX, .5f * h, text)
        type(.03f * h, theme.secondary, 600, Paint.Align.CENTER, .2f); ProjectedTextFinish.draw(context, false, canvas, "KM/H", speedX, .57f * h, text)
        // Power and fuel on the right of the panel.
        val col = .29f * w
        val kw = kwNow()
        sideLabel(canvas, "POWER", col, .25f * h)
        type(.05f * h, kwColor(kw), 700); ProjectedTextFinish.draw(context, false, canvas, kw?.let { GwmAndroidAutoClusterView.formatKw(it) } ?: "—", col, .32f * h, text)
        val mid = (col + right) / 2f
        rect.set(col, .355f * h, right, .355f * h + 10f * s); fill.color = withAlpha(theme.text, 46); canvas.drawRoundRect(rect, 5f * s, 5f * s, fill)
        if (kw != null) {
            val fx = mid + (right - col) / 2f * (kw / GwmAndroidAutoClusterView.BATTERY_FULL_SCALE_KW).coerceIn(-1f, 1f)
            rect.set(minOf(mid, fx), .355f * h, maxOf(mid, fx), .355f * h + 10f * s); fill.color = kwColor(kw); canvas.drawRoundRect(rect, 5f * s, 5f * s, fill)
        }
        fill.color = theme.text; canvas.drawRect(mid - 1.5f * s, .345f * h, mid + 1.5f * s, .355f * h + 20f * s, fill)
        sideLabel(canvas, "FUEL", col, .46f * h)
        val fuel = data?.fuelPercent?.takeIf { it in 0f..100f }
        studioFuel(canvas, fuel?.let { "${it.roundToInt()}%" } ?: "—", col, .53f * h, .05f * h, weight = 700)
        data?.rangeKm?.let { type(.032f * h, theme.secondary, 500, Paint.Align.RIGHT); ProjectedTextFinish.draw(context, false, canvas, "${it.roundToInt()} km", right, .53f * h, text) }
        rect.set(col, .565f * h, right, .565f * h + 10f * s); fill.color = withAlpha(theme.text, 46); canvas.drawRoundRect(rect, 5f * s, 5f * s, fill)
        if (fuel != null) {
            rect.right = col + (right - col) * (fuel / 100f).coerceIn(.03f, 1f)
            fill.color = if (fuel < 15f) Color.rgb(255, 159, 10) else theme.charge; canvas.drawRoundRect(rect, 5f * s, 5f * s, fill)
        }
        divider(canvas, left, right, .64f * h)
        // Now playing, across the panel above the car's icons.
        if (showMusic) music.info.title?.takeIf { it.isNotBlank() }?.let { title ->
            val side = .12f * h
            val top = .67f * h
            rect.set(left, top, left + side, top + side)
            val cover = music.artwork?.takeUnless(Bitmap::isRecycled)
            canvas.save(); path.reset(); path.addRoundRect(rect, 10f * s, 10f * s, Path.Direction.CW); canvas.clipPath(path)
            if (cover != null) canvas.drawBitmap(cover, null, rect, art) else { fill.color = withAlpha(theme.text, 50); canvas.drawRect(rect, fill) }
            canvas.restore()
            val tx = left + side + .015f * w
            type(.034f * h, theme.text, 700); ProjectedTextFinish.draw(context, false, canvas, fit(title, right - tx), tx, top + .05f * h, text)
            music.info.artist?.takeIf { it.isNotBlank() }?.let { type(.026f * h, theme.secondary, 500); ProjectedTextFinish.draw(context, false, canvas, fit(it, right - tx), tx, top + .095f * h, text) }
            progress()?.let { done ->
                wavyProgress(canvas, tx, right, top + .112f * h + 2f * s, done)
            }
        }
        // Odometer bottom right of the panel, clear of the car's icons on the left.
        data?.odometerKm?.let {
            type(.028f * h, theme.secondary, 500, Paint.Align.RIGHT)
            // READY sits from 46 % across on the bottom line, so end well before it.
            ProjectedTextFinish.draw(context, false, canvas, "ODO  " + NumberFormat.getIntegerInstance().format(it.roundToInt()) + " km", .43f * w, .955f * h, text)
        }
    }

    // ---- centre stage -----------------------------------------------------------------------

    /**
     * Like the car's own cluster: a speedometer on the left, a power dial on the right and the map
     * through the middle (Android Auto draws it for that window), with soft fades at its edges.
     */
    private fun drawCentre(canvas: Canvas, w: Float, h: Float, showMusic: Boolean) {
        val s = h / 720f
        val (from, to) = ClusterTheme.CENTRE_MAP
        val l = from * w
        val r = to * w
        val shade = Color.argb(255, Color.red(theme.surface), Color.green(theme.surface), Color.blue(theme.surface))
        fill.color = shade; fill.shader = null
        canvas.drawRect(0f, 0f, l, h, fill)
        canvas.drawRect(r, 0f, w, h, fill)
        val fade = .045f * w
        fill.color = Color.BLACK; fill.shader = LinearGradient(l, 0f, l + fade, 0f, shade, Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawRect(l, 0f, l + fade, h, fill)
        fill.color = Color.BLACK; fill.shader = LinearGradient(r - fade, 0f, r, 0f, Color.TRANSPARENT, shade, Shader.TileMode.CLAMP)
        canvas.drawRect(r - fade, 0f, r, h, fill); fill.shader = null
        val data = snapshot
        // Speedometer: 0-220 over 240 degrees.
        val sx = .125f * w
        val cy = .5f * h
        val dr = .3f * h
        val speed = data?.speedKph
        val a0 = Math.toRadians(150.0)
        val sweep = Math.toRadians(240.0)
        for (v in 0..220 step 10) {
            val a = a0 + sweep * v / 220.0
            val major = v % 20 == 0
            line.shader = null; line.strokeCap = Paint.Cap.ROUND
            line.color = if (speed != null && v <= speed) theme.accent else withAlpha(theme.text, if (major) 230 else 120)
            line.strokeWidth = (if (major) 5f else 2f) * s
            val outer = dr
            val inner = dr - (if (major) 30f else 16f) * s
            canvas.drawLine(sx + cos(a).toFloat() * outer, cy + sin(a).toFloat() * outer, sx + cos(a).toFloat() * inner, cy + sin(a).toFloat() * inner, line)
            if (major) {
                type(.026f * h, theme.text, 600, Paint.Align.CENTER)
                val tr = dr - 54f * s
                ProjectedTextFinish.draw(context, false, canvas, v.toString(), sx + cos(a).toFloat() * tr, cy + sin(a).toFloat() * tr + .009f * h, text)
            }
        }
        // A sweep of colour along the rim up to the current speed.
        val rim = RectF(sx - dr - 10f * s, cy - dr - 10f * s, sx + dr + 10f * s, cy + dr + 10f * s)
        line.color = withAlpha(theme.accent, 70); line.strokeWidth = 6f * s; line.strokeCap = Paint.Cap.BUTT
        canvas.drawArc(rim, 150f, 240f, false, line)
        if (speed != null) { line.color = theme.accent; canvas.drawArc(rim, 150f, 240f * (speed / 220f).coerceIn(0f, 1f), false, line) }
        line.strokeCap = Paint.Cap.ROUND
        needle(canvas, sx, cy, dr - 34f * s, a0 + sweep * ((speed ?: 0f).coerceIn(0f, 220f) / 220f))
        type(.11f * h, theme.text, 700, Paint.Align.CENTER)
        ProjectedTextFinish.draw(context, false, canvas, speed?.roundToInt()?.toString() ?: "—", sx, cy + .2f * h, text)
        type(.022f * h, theme.secondary, 600, Paint.Align.CENTER, .2f); ProjectedTextFinish.draw(context, false, canvas, "KM/H", sx, cy + .245f * h, text)

        // Power dial: needle up at zero, left for charge, right for power.
        val px = .875f * w
        val kw = kwNow()
        val f = ((kw ?: 0f) / GwmAndroidAutoClusterView.BATTERY_FULL_SCALE_KW).coerceIn(-1f, 1f)
        val photo = if (theme.speed == ClusterTheme.Speed.DOG_TAG && !preview) ClusterThemeStore.coPilot(context) else null
        if (theme.speed == ClusterTheme.Speed.DOG_TAG) {
            val pr = dr * .62f
            if (photo != null) {
                canvas.save(); path.reset(); path.addCircle(px, cy, pr, Path.Direction.CW); canvas.clipPath(path)
                rect.set(px - pr, cy - pr, px + pr, cy + pr); canvas.drawBitmap(photo, null, rect, art); canvas.restore()
            } else pugFace(canvas, px, cy, pr * 2f)
            line.shader = null; line.color = theme.edge; line.strokeWidth = 4f * s; canvas.drawCircle(px, cy, pr, line)
        }
        for (i in -10..10) {
            val a = Math.toRadians(270.0 + 11.0 * i)
            val major = i % 5 == 0
            line.color = when {
                kw != null && i > 0 && i <= f * 10 -> theme.accent
                kw != null && i < 0 && i >= f * 10 -> theme.charge
                else -> withAlpha(theme.text, if (major) 230 else 120)
            }
            line.strokeWidth = (if (major) 5f else 2.5f) * s
            val inner = dr - (if (major) 30f else 18f) * s
            canvas.drawLine(px + cos(a).toFloat() * dr, cy + sin(a).toFloat() * dr, px + cos(a).toFloat() * inner, cy + sin(a).toFloat() * inner, line)
        }
        needle(canvas, px, cy, dr - 30f * s, Math.toRadians(270.0 + 110.0 * f))
        type(.02f * h, theme.charge, 700, Paint.Align.CENTER, .12f)
        ProjectedTextFinish.draw(context, false, canvas, "CHG", px + cos(Math.toRadians(150.0)).toFloat() * (dr - 46f * s), cy + sin(Math.toRadians(150.0)).toFloat() * (dr - 46f * s), text)
        type(.02f * h, theme.accent, 700, Paint.Align.CENTER, .12f)
        ProjectedTextFinish.draw(context, false, canvas, "PWR", px + cos(Math.toRadians(30.0)).toFloat() * (dr - 46f * s), cy + sin(Math.toRadians(30.0)).toFloat() * (dr - 46f * s), text)
        type(.034f * h, kwColor(kw), 700, Paint.Align.CENTER)
        ProjectedTextFinish.draw(context, false, canvas, kw?.let { GwmAndroidAutoClusterView.formatKw(it) } ?: "—", px, cy + .23f * h, text)

        // Fuel under the speedometer and odometer under the power dial, on the bottom line below
        // the car's own icons.
        val row = .962f * h
        drawPump(canvas, .025f * w, row - .03f * h, .03f * h)
        val bl = .025f * w + .045f * h
        val bw = .07f * w
        rect.set(bl, row - .018f * h, bl + bw, row - .006f * h); fill.shader = null; fill.color = withAlpha(theme.text, 46)
        canvas.drawRoundRect(rect, 4f * s, 4f * s, fill)
        data?.fuelPercent?.let { fuel ->
            rect.right = bl + bw * (fuel / 100f).coerceIn(.03f, 1f)
            fill.color = if (fuel < 15f) Color.rgb(255, 159, 10) else theme.charge; canvas.drawRoundRect(rect, 4f * s, 4f * s, fill)
        }
        type(.03f * h, theme.text, 600)
        ProjectedTextFinish.draw(context, false, canvas, listOfNotNull(data?.fuelPercent?.let { "${it.roundToInt()}%" }, data?.rangeKm?.let { "${it.roundToInt()} km" })
            .joinToString("  ").ifEmpty { "—" }, bl + bw + .01f * w, row, text)
        data?.odometerKm?.let {
            type(.028f * h, theme.secondary, 500, Paint.Align.RIGHT)
            ProjectedTextFinish.draw(context, false, canvas, "ODO  " + NumberFormat.getIntegerInstance().format(it.roundToInt()) + " km", .975f * w, row, text)
        }
        drawHeader(canvas, w, h)
        if (showMusic) studioMusic(canvas, RectF(.78f * w, .77f * h, .97f * w, .84f * h), false)
    }

    private fun currentRoadSpeed(): String =
        snapshot?.speedKph?.takeIf { it.isFinite() && it >= 0f }?.roundToInt()?.toString() ?: "—"

    private val fuelMarker = FuelDoorMarker()

    private fun showFuelDoor() = h7FuelDoorLeft &&
        snapshot?.fuelPercent?.let { it in 0f..100f } == true

    // These text-only fuel readouts have no pump. Anchor to the fitted text,
    // leaving the fuel, range and surrounding live content at their original positions.
    private fun studioFuel(canvas: Canvas, value: String, x: Float, y: Float, size: Float,
        color: Int = theme.text, weight: Int = 500, width: Float = Float.MAX_VALUE,
        align: Paint.Align = Paint.Align.LEFT) {
        type(size, color, weight, align)
        val label = fit(value, width)
        if (showFuelDoor()) {
            val left = when (align) {
                Paint.Align.LEFT -> x
                Paint.Align.CENTER -> x - text.measureText(label) / 2f
                Paint.Align.RIGHT -> x - text.measureText(label)
            }
            val scale = size / 13f
            canvas.save()
            canvas.translate(left, y - size * .36f)
            canvas.scale(scale, scale)
            fuelMarker.drawLeftOfPump(canvas, 0f, 0f, 6f, text.color)
            canvas.restore()
        }
        ProjectedTextFinish.draw(context, false, canvas, label, x, y, text)
    }

    private fun tripStatus(): String = listOfNotNull(
        snapshot?.fuelPercent?.takeIf { it.isFinite() && it in 0f..100f }?.let { "${it.roundToInt()}% fuel" },
        snapshot?.rangeKm?.takeIf { it.isFinite() && it >= 0f }?.let { "${it.roundToInt()} km" },
    ).joinToString("  ·  ")

    private val saddleHorizonDashboard by lazy { SaddleHorizonDashboard(context,fuelDoorLeft=h7FuelDoorLeft) }
    private val touringDashboard by lazy { TouringDialDashboard(context, theme) }
    private val glassDashboard by lazy { OpticalGlassDashboard(context, theme) }
    private val designerCollectionDashboard by lazy { DesignerCollectionDashboard(context, theme) }
    private val coutureDashboard by lazy { CoutureClusterDashboard(context, theme.layout == ClusterTheme.Layout.SCARLET_FOIL,h7FuelDoorLeft) }
    private val metalLeatherHorizonDashboard by lazy {
        MetalLeatherHorizonDashboard(theme.layout == ClusterTheme.Layout.NOIR_HORIZON,
            if (theme.id == ClusterThemes.CHROMATIC_NOIR) NoirHorizonMaterial.Finish.CHROMATIC
            else NoirHorizonMaterial.Finish.RESTRAINED,h7FuelDoorLeft,
            noirCalfskin = if (theme.layout == ClusterTheme.Layout.NOIR_HORIZON)
                android.graphics.BitmapFactory.decodeResource(resources, R.drawable.noir_calfskin) else null,
            exactChromaticArt = if (theme.id == ClusterThemes.CHROMATIC_NOIR)
                android.graphics.BitmapFactory.decodeResource(resources, R.drawable.private_chromatic_art) else null,
            chromaticRoseInlay = if (theme.id == ClusterThemes.CHROMATIC_NOIR)
                android.graphics.BitmapFactory.decodeResource(resources, R.drawable.chromatic_rose_inlay) else null,
            exactQuietArt = when (theme.id) {
                ClusterThemes.PLATINUM_HORIZON -> ArtworkThemeOverlay(resources,R.drawable.private_quiet_platinum_art,
                    RectF(0f,0f,960f,360f))
                ClusterThemes.NOIR_HORIZON -> ArtworkThemeOverlay(resources,R.drawable.private_quiet_noir_art,
                    RectF(0f,0f,960f,360f))
                else -> null
            })
    }

    private val mapApertureRecess by lazy { MapApertureRecess() }

    private fun drawLuxuryInspired(canvas:Canvas,w:Float,h:Float,showMusic:Boolean,showGuidance:Boolean) {
        if (!preview && attachedMapWindow != theme.projectionWindow) return
        val next = guidance?.takeIf { showGuidance }
        val supplied = if (next != null) turnImage?.takeUnless { it.isRecycled || NavDemo.active } else null
        val title = music.info.title?.takeIf { showMusic && it.isNotBlank() }
        val artist = music.info.artist?.takeIf { showMusic && it.isNotBlank() }
        val style = theme.layout
        if (showApertureRecess && theme.id != ClusterThemes.CHROMATIC_NOIR && theme.id != ClusterThemes.NOIR_HORIZON &&
            ((style == ClusterTheme.Layout.CHAMPAGNE_NOIR && theme.projectionWindow.safeContent == null) ||
                style == ClusterTheme.Layout.NOIR_HORIZON)) {
            mapApertureRecess.draw(canvas,w.toInt(),h.toInt(),theme.projectionWindow,
                noir = style == ClusterTheme.Layout.NOIR_HORIZON)
        }
        val metal = style == ClusterTheme.Layout.PLATINUM_HORIZON || style == ClusterTheme.Layout.NOIR_HORIZON
        val media = if (title != null || artist != null) {
            val bounds = if (metal) metalLeatherHorizonDashboard.mediaBox.at(w,h).let { RectF(it.left,it.top,it.right,it.bottom) }
            else (when (style) {
                ClusterTheme.Layout.SADDLE_HORIZON -> SaddleHorizonLayout.media
                ClusterTheme.Layout.TOURING_DIAL -> touringDashboard.mediaBox
                ClusterTheme.Layout.OPTICAL_GLASS -> glassDashboard.mediaBox
                ClusterTheme.Layout.DESIGNER_COLLECTION -> designerCollectionDashboard.mediaBox
                else -> coutureDashboard.media
            }).scale(w,h).let { RectF(it.left,it.top,it.right,it.bottom) }
            noteMusic(bounds)
            PanoramicHorizonDashboard.Media(title,artist,music.artwork,progress())
        } else null
        val route = next?.let {
            val (_,_,clock) = nineJourney(it)
            PanoramicHorizonDashboard.Guidance(it.distanceMeters.takeIf { metres -> metres >= 0 }?.let(::distanceLabel),
                nineRoad(it).takeIf(String::isNotBlank),clock?.let { value -> "$value ETA" })
        }
        val arrow: ((Canvas,RectF)->Unit)? = if (next != null && (supplied != null || next.icon != 0)) {
            { target,box ->
                if (supplied != null) target.drawBitmap(supplied,null,box,art)
                else nineArrow(target,next,box,theme.accent)
            }
        } else null
        val data = snapshot
        val frame = PanoramicHorizonDashboard.Frame(speedKph=data?.speedKph,fuelPercent=data?.fuelPercent,
            rangeKm=data?.rangeKm,odometerKm=data?.odometerKm,outsideTempC=data?.outsideTempC,guidance=route,media=media,
            fuelDoorLeft=h7FuelDoorLeft)
        // Render the same live wall time by default; the injectable clock is
        // useful for deterministic native pixel comparisons across minute boundaries.
        val now = luxuryWallClockMillis()
        if (metal) metalLeatherHorizonDashboard.draw(canvas,w,h,frame,now,arrow)
        else if (style == ClusterTheme.Layout.SADDLE_HORIZON) saddleHorizonDashboard.draw(canvas,w,h,frame,now,arrow)
        else if (style == ClusterTheme.Layout.TOURING_DIAL) touringDashboard.draw(canvas,w,h,frame,now,arrow)
        else if (style == ClusterTheme.Layout.OPTICAL_GLASS) glassDashboard.draw(canvas,w,h,frame,now,arrow)
        else if (style == ClusterTheme.Layout.DESIGNER_COLLECTION) designerCollectionDashboard.draw(canvas,w,h,frame,now,arrow)
        else coutureDashboard.draw(canvas,w,h,frame,now,arrow)
    }

    private val panoramicHorizonDashboard by lazy { PanoramicHorizonDashboard(context) }

    private val jadeCanopyDashboard by lazy { JadeCanopyDashboard(context,h7FuelDoorLeft) }

    private fun drawJadeCanopy(canvas: Canvas, w: Float, h: Float, showMusic: Boolean,
                                    showGuidance: Boolean) {
        if (!preview && attachedMapWindow != theme.projectionWindow) return
        val next = guidance?.takeIf { showGuidance }
        val supplied = if (next != null) turnImage?.takeUnless { it.isRecycled || NavDemo.active } else null
        val title = music.info.title?.takeIf { showMusic && it.isNotBlank() }
        val artist = music.info.artist?.takeIf { showMusic && it.isNotBlank() }
        val media = if (title != null || artist != null) {
            noteMusic(RectF(730f*w/960f,82.5f*h/360f,940f*w/960f,287.5f*h/360f))
            JadeCanopyDashboard.Media(title, artist, music.artwork, progress(), music.info.durationMillis)
        } else null
        val route = next?.let {
            val (duration, distance, clock) = nineJourney(it)
            val trip = listOfNotNull(
                duration, distance, (clock ?: it.arrivalText?.takeIf(String::isNotBlank))?.lowercase(Locale.ENGLISH)
            ).joinToString("  ·  ").takeIf(String::isNotBlank)
            PanoramicHorizonDashboard.Guidance(it.distanceMeters.takeIf { metres -> metres >= 0 }?.let(::distanceLabel),
                nineRoad(it).takeIf(String::isNotBlank), trip)
        }
        val arrow: ((Canvas, RectF) -> Unit)? = if (next != null && (supplied != null || next.icon != 0)) {
            { target, box ->
                if (supplied != null) target.drawBitmap(supplied, null, box, art)
                else nineArrow(target, next, box, theme.accent)
            }
        } else null
        val data = snapshot
        jadeCanopyDashboard.draw(canvas, w, h, PanoramicHorizonDashboard.Frame(
            speedKph = data?.speedKph, fuelPercent = data?.fuelPercent, rangeKm = data?.rangeKm,
            odometerKm = data?.odometerKm, outsideTempC = data?.outsideTempC, guidance = route), media, System.currentTimeMillis(), arrow = arrow)
    }

    private fun drawPanoramicHorizon(canvas: Canvas, w: Float, h: Float, showMusic: Boolean,
                                    showGuidance: Boolean) {
        if (!preview && attachedMapWindow != theme.projectionWindow) return
        val next = guidance?.takeIf { showGuidance }
        val supplied = if (next != null) turnImage?.takeUnless { it.isRecycled || NavDemo.active } else null
        val title = music.info.title?.takeIf { showMusic && it.isNotBlank() }
        val artist = music.info.artist?.takeIf { showMusic && it.isNotBlank() }
        val media = if (title != null || artist != null) {
            noteMusic(RectF(743f*w/960f,235f*h/360f,932f*w/960f,302f*h/360f))
            PanoramicHorizonDashboard.Media(title, artist, music.artwork, progress())
        } else null
        val route = next?.let {
            val (duration, distance, clock) = nineJourney(it)
            val trip = listOfNotNull(
                (clock ?: it.arrivalText?.takeIf(String::isNotBlank))?.let { value -> "$value ETA" },
                duration, distance
            ).joinToString("  ·  ").takeIf(String::isNotBlank)
            PanoramicHorizonDashboard.Guidance(it.distanceMeters.takeIf { metres -> metres >= 0 }?.let(::distanceLabel),
                nineRoad(it).takeIf(String::isNotBlank), trip)
        }
        val arrow: ((Canvas, RectF) -> Unit)? = if (next != null && (supplied != null || next.icon != 0)) {
            { target, box ->
                if (supplied != null) target.drawBitmap(supplied, null, box, art)
                else nineArrow(target, next, box, theme.accent)
            }
        } else null
        val data = snapshot
        panoramicHorizonDashboard.draw(canvas, w, h, PanoramicHorizonDashboard.Frame(
            speedKph = data?.speedKph, fuelPercent = data?.fuelPercent, rangeKm = data?.rangeKm,
            odometerKm = data?.odometerKm, outsideTempC = data?.outsideTempC,
            guidance = route, media = media, fuelDoorLeft = h7FuelDoorLeft), System.currentTimeMillis(), arrow = arrow)
    }

    /** Keep the complete total inside the instrument bay, even with local digit grouping. */
    private fun instrumentOdometer(canvas: Canvas, x: Float, baseline: Float, h: Float) {
        val label = StandardClusterVehicleReadouts.formatOdometer(snapshot?.odometerKm) ?: return
        type(.034f * h, theme.text, 500, Paint.Align.CENTER)
        val maxWidth = .35f * h
        val measured = text.measureText(label)
        if (measured > maxWidth) text.textSize *= maxWidth / measured
        ProjectedTextFinish.draw(context, false, canvas, label, x, baseline, text)
    }

    private fun drawPanoramaGt(canvas: Canvas, w: Float, h: Float, showMusic: Boolean, showGuidance: Boolean) {
        val map = theme.projectionWindow
        if (!preview && attachedMapWindow != map) return
        val bounds = map.pixels(width,height)
        val start = bounds.bottom.toFloat()
        val top = bounds.top.toFloat()
        // The shared album paint can leave a translucent alpha on the next frame.
        fill.alpha = 255
        fill.shader = LinearGradient(0f,0f,0f,top,0xff1c2028.toInt(),0xff090f16.toInt(),Shader.TileMode.CLAMP)
        canvas.drawRect(0f,0f,w,top,fill)
        fill.shader = LinearGradient(0f,start,0f,h,0xff2b2e34.toInt(),0xff0e1015.toInt(),Shader.TileMode.CLAMP)
        canvas.drawRect(0f,start,w,h,fill)
        fill.shader = null
        line.shader = null
        line.color = 0xff425868.toInt(); line.strokeWidth = .002f*h
        canvas.drawLine(0f,top - line.strokeWidth,w,top - line.strokeWidth,line)
        val deck = Path().apply {
            moveTo(.36f*w,start+.004f*h); lineTo(.714f*w,start+.004f*h)
            cubicTo(.655f*w,.704f*h,.63f*w,.904f*h,.595f*w,.922f*h)
            lineTo(.413f*w,.922f*h)
            cubicTo(.393f*w,.912f*h,.396f*w,.732f*h,.36f*w,start+.004f*h); close()
        }
        fill.shader = LinearGradient(0f,start,0f,.923f*h,0xff24282f.toInt(),0xff0d1017.toInt(),Shader.TileMode.CLAMP)
        canvas.drawPath(deck,fill)
        fill.shader = null
        line.color = 0xff806d55.toInt()
        canvas.drawPath(deck,line)
        // Text remains above the lower central READY mark; neutral material can sit underneath it.
        studioText(canvas,currentRoadSpeed(),.503f*w,.821f*h,.156f*h,weight=700,width=.17f*w,align=Paint.Align.CENTER)
        studioText(canvas,"km/h",.503f*w,.866f*h,.033f*h,theme.secondary,width=.13f*w,align=Paint.Align.CENTER)
        instrumentOdometer(canvas, .302f * w, .937f * h, h)
        val next = guidance?.takeIf { showGuidance && it.icon != 0 && it.distanceMeters >= 0 }
        if (next != null) {
            val left = .742f*w
            val size = .055f*h
            val y = .708f*h
            nineArrow(canvas,next,RectF(left,y,left+size,y+size),theme.accent)
            val cue = listOf(distanceLabel(next.distanceMeters),nineRoad(next))
                .filter { it.isNotBlank() }.joinToString("  ·  ")
            studioText(canvas,cue,left+size+.008f*w,.75f*h,.035f*h,weight=700,width=.177f*w)
        }
        val trip = tripStatus()
        if (trip.isNotEmpty()) {
            studioFuel(canvas,trip,.954f*w,.816f*h,.036f*h,width=.25f*w,align=Paint.Align.RIGHT)
            line.color = 0xff806d55.toInt()
            canvas.drawLine(.738f*w,.848f*h,.955f*w,.848f*h,line)
        }
        // The OEM EV / speed sign / lane marks are in the lower left, so keep pixels quiet there.
        if (showMusic && (!music.info.title.isNullOrBlank() || !music.info.artist.isNullOrBlank())) {
            studioMusic(canvas,RectF(.233f*w,.716f*h,.347f*w,.858f*h),large=false,wave=false)
        }
    }

    private fun drawRallyWorks(canvas: Canvas, w: Float, h: Float, showMusic: Boolean, showGuidance: Boolean) {
        val map = theme.projectionWindow
        if (!preview && attachedMapWindow != map) return
        val start = map.pixels(width,height).right.toFloat()
        fill.alpha = 255
        fill.shader = LinearGradient(start,0f,w,h,0xff222829.toInt(),0xff0b1115.toInt(),Shader.TileMode.CLAMP)
        canvas.drawRect(start,0f,w,h,fill)
        val shoulder = Path().apply {
            moveTo(.753f*w,.176f*h); lineTo(.988f*w,.176f*h)
            lineTo(.988f*w,.791f*h); lineTo(.663f*w,.791f*h); close()
        }
        fill.shader = LinearGradient(.67f*w,.20f*h,.99f*w,.80f*h,0xff41413b.toInt(),0xff0e1519.toInt(),Shader.TileMode.CLAMP)
        canvas.drawPath(shoulder,fill)
        fill.shader = null
        line.shader = null; line.color=0xffa39172.toInt(); line.strokeWidth=.003f*h
        canvas.drawPath(shoulder,line)
        repeat(3) { i ->
            val left=(.84f+i*.034f)*w
            fill.color=when(i) { 0 -> 0xffbc543b.toInt(); 1 -> 0xff9b643c.toInt(); else -> 0xffbdae89.toInt() }
            val marking = Path().apply {
                moveTo(left,.09f*h);lineTo(left+.027f*w,.09f*h)
                lineTo(left+.012f*w,.157f*h);lineTo(left-.015f*w,.157f*h);close()
            }
            canvas.drawPath(marking,fill)
        }
        studioText(canvas,currentRoadSpeed(),.822f*w,.476f*h,.216f*h,weight=800,width=.18f*w,align=Paint.Align.CENTER)
        studioText(canvas,"km/h",.822f*w,.511f*h,.038f*h,theme.secondary,width=.13f*w,align=Paint.Align.CENTER)
        instrumentOdometer(canvas, .863f * w, .246f * h, h)
        kwNow()?.takeIf { it.isFinite() }?.let { power ->
            val magnitude=(kotlin.math.abs(power)/GwmAndroidAutoClusterView.BATTERY_FULL_SCALE_KW).coerceIn(0f,1f)
            repeat(8) { i ->
                fill.color=if ((i+.5f)/8f<=magnitude)
                    (if(power<0f) 0xff86c9b3.toInt() else theme.accent) else 0xff4a4c45.toInt()
                val y=(.50f-i*.031f)*h
                canvas.drawRoundRect(.935f*w,y,.971f*w,y+.02f*h,.005f*h,.005f*h,fill)
            }
            studioText(canvas,GwmAndroidAutoClusterView.formatKw(power),.713f*w,.594f*h,
                .045f*h,theme.secondary,width=.105f*w)
        }
        val next=guidance?.takeIf { showGuidance && it.icon != 0 && it.distanceMeters >= 0 }
        if (next != null) {
            val left=.828f*w
            val y=.552f*h
            val size=.053f*h
            nineArrow(canvas,next,RectF(left,y,left+size,y+size),theme.accent)
            studioText(canvas,distanceLabel(next.distanceMeters),left+size+.009f*w,.591f*h,.036f*h,
                width=.115f*w,weight=700)
        }
        if (showMusic && (!music.info.title.isNullOrBlank() || !music.info.artist.isNullOrBlank())) {
            studioMusic(canvas,RectF(.724f*w,.64f*h,.97f*w,.755f*h),large=false,wave=false)
        }
        tripStatus().takeIf { it.isNotEmpty() }?.let {
            studioFuel(canvas,it,.972f*w,.876f*h,.034f*h,theme.secondary,width=.29f*w,align=Paint.Align.RIGHT)
        }
    }

    private val opalPlate by lazy { BitmapFactory.decodeResource(resources, R.drawable.opal_tourer) }
    private val opalDial by lazy { Path().apply {
        // Follow the clear wedges between the dial and the two rails.
        moveTo(0f, 18f); lineTo(218f, 18f); lineTo(335f, 91f)
        lineTo(335f, 294f); lineTo(226f, 333f); lineTo(0f, 337f); close()
    } }
    private val opalHeaderFade by lazy {
        Paint().apply {
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
            shader = LinearGradient(237f, 0f, 277f, 0f, Color.TRANSPARENT, Color.BLACK, Shader.TileMode.CLAMP)
        }
    }
    private val opalFuel by lazy {
        // Fixed unmarked slice of the dial interior. Only the level moves, never the grain.
        val texture = android.graphics.BitmapShader(requireNotNull(opalPlate), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        texture.setLocalMatrix(android.graphics.Matrix().apply {
            setRectToRect(RectF(145f, 245f, 233f, 565f), RectF(888f, 92f, 929f, 242f),
                android.graphics.Matrix.ScaleToFit.FILL)
        })
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { shader = texture }
    }
    private val opalFade by lazy {
        Paint().apply {
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
            shader = LinearGradient(0f, 282f, 0f, 304f, Color.BLACK, Color.TRANSPARENT, Shader.TileMode.CLAMP)
        }
    }
    private val opalRailFade by lazy {
        Paint().apply {
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
            shader = LinearGradient(260f, 0f, 720f, 0f,
                intArrayOf(0, Color.BLACK, Color.BLACK, 0), floatArrayOf(0f, .1f, .86f, 1f), Shader.TileMode.CLAMP)
        }
    }
    private val opalCover by lazy { Path().apply {
        addRoundRect(RectF(741f, 84f, 814f, 152f), 9f, 9f, Path.Direction.CW)
    } }

    // Source coordinates are normalized to 960 x 360. Sample the original components
    // independently so the dial clears the left lamps and the trip rail sits above READY.
    private fun drawOpalGlass(c: Canvas, w: Float, h: Float, showMusic: Boolean, showGuidance: Boolean) {
        val saved = c.save()
        c.scale(w / 960f, h / 360f)
        val data = snapshot
        val next = guidance?.takeIf { showGuidance }
        val trip = next?.let { journeyParts(it).toMutableList().apply {
            if ((it.arrivalEpochSeconds ?: 0L) <= 0L) it.arrivalText?.takeIf(String::isNotBlank)?.let(::add)
        } }.orEmpty()
        val hasTurn = next != null && (next.distanceMeters >= 0 || nineRoad(next).isNotBlank())
        val bounds = RectF(0f, 0f, 960f, 360f)
        fun plate() = c.drawBitmap(requireNotNull(opalPlate), null, bounds, art)
        val dial = c.save()
        c.translate(66f, 0f)
        c.scale(.80f, .80f)
        c.clipPath(opalDial)
        plate()
        c.restoreToCount(dial)
        val header = c.save()
        c.clipRect(237f, 0f, 640f, 49f)
        c.saveLayer(237f, 0f, 640f, 49f, null)
        plate()
        c.drawRect(237f, 0f, 277f, 49f, opalHeaderFade)
        c.restoreToCount(header)
        // Feather only the plate, never the projected map below it.
        val media = c.save()
        c.scale(1f, .88f)
        c.clipRect(640f, 0f, 960f, 304f)
        c.saveLayer(640f, 0f, 960f, 304f, null)
        plate()
        c.drawRect(640f, 281f, 960f, 304f, opalFade)
        c.restoreToCount(media)
        if (hasTurn) {
            val turn = c.save()
            c.translate(0f, 7f)
            c.clipRect(357f, 50f, 630f, 110f)
            plate()
            c.restoreToCount(turn)
        }
        if (trip.isNotEmpty()) {
            val rail = c.save()
            c.translate(0f, -34f)
            c.clipRect(260f, 308f, 720f, 351f)
            c.saveLayer(260f, 308f, 720f, 351f, null)
            plate()
            c.drawRect(260f, 308f, 720f, 351f, opalRailFade)
            c.restoreToCount(rail)
        }

        val ink = ClusterThemeStore.textColor(context, false) ?: 0xfffffaf0.toInt()
        val edge = ProjectedTextFinish.edge(ink, false)
        fun label(value: String, x: Float, y: Float, size: Float, span: Float, shorten: Boolean = false) {
            type(size, ink, 500, Paint.Align.CENTER)
            val shown = if (shorten) fit(value, span) else value
            val measured = text.measureText(shown)
            if (measured > span) text.textSize *= span / measured
            text.style = Paint.Style.STROKE
            text.strokeWidth = if (size > 30f) 3f else 1.8f
            text.color = edge
            c.drawText(shown, x, y, text)
            text.style = Paint.Style.FILL
            text.color = ink
            ProjectedTextFinish.draw(context, false, c, shown, x, y, text)
        }
        label(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(luxuryWallClockMillis())), 594f, 30f, 16f, 66f)
        data?.outsideTempC?.takeIf { it in -60f..80f }?.let {
            label("${it.roundToInt()}°C", 387f, 30f, 16f, 56f)
        }
        line.shader = null
        val speed = data?.speedKph?.takeIf { it in 0f..400f }
        // Keep the pointer on the rim, away from the numeric speed. Above the
        // graduated scale show the true digital value without pinning a false tick.
        fun tick(angle: Float, radius: Float, length: Float, width: Float, color: Int) {
            val a = Math.toRadians(angle.toDouble())
            val dx = cos(a).toFloat()
            val dy = sin(a).toFloat()
            line.strokeWidth = width
            line.color = color
            c.drawLine(201f + dx * radius, 152f + dy * radius,
                201f + dx * (radius - length), 152f + dy * (radius - length), line)
        }
        for (i in 0..24) {
            val angle = 146f + i * 248f / 24f
            val major = i % 2 == 0
            tick(angle, 108f, if (major) 9f else 5f, 1.3f, Color.WHITE)
            if (major) {
                val radians = Math.toRadians(angle.toDouble())
                label((i * 10).toString(), 201f + cos(radians).toFloat() * 83f,
                    156f + sin(radians).toFloat() * 83f, 13f, 29f)
            }
        }
        speed?.let {
            if (it <= 240f) {
                val angle = 146f + it * 248f / 240f
                tick(angle, 111f, 18f, 6f, 0xff482e21.toInt())
                tick(angle, 111f, 18f, 3f, 0xffffd6ab.toInt())
            }
            label(it.roundToInt().toString(), 201f, 164f, 55f, 108f)
            label("km/h", 201f, 185f, 15f, 64f)
        }
        StandardClusterVehicleReadouts.formatOdometer(data?.odometerKm)?.let {
            label(it, 196f, 232f, 14f, 142f)
        }

        fill.shader = null
        data?.fuelPercent?.takeIf { it in 0f..100f }?.let { fuel ->
            drawPump(c, 906f, 50f, 14f)
            label("${fuel.roundToInt()}%", 909f, 83f, 14f, 41f)
            if (fuel > 0f) {
                val save = c.save()
                c.clipRect(887f, 242f - fuel * 1.50f, 930f, 242f)
                c.drawRoundRect(888f, 92f, 929f, 242f, 20f, 20f, opalFuel)
                c.restoreToCount(save)
            }
        }
        data?.rangeKm?.takeIf { it in 0f..3000f }?.let {
            label("${it.roundToInt()} km", 862f, 285f, 15f, 68f)
        }
        val coverSave = c.save()
        c.clipPath(opalCover)
        c.drawColor(0xff10262d.toInt())
        if (showMusic) music.artwork?.takeUnless { it.isRecycled }?.let {
            c.drawBitmap(it, null, RectF(741f, 84f, 814f, 152f), art)
        }
        c.restoreToCount(coverSave)
        if (showMusic) {
            music.info.title?.let { label(it, 778f, 182f, 16f, 177f, true) }
            music.info.artist?.let { label(it, 778f, 202f, 13f, 177f, true) }
            if ((music.info.elapsedMillis ?: -1L) >= 0) progress()?.let {
                line.strokeWidth = 2.5f
                line.color = 0x66ffffff
                c.drawLine(710f, 221f, 846f, 221f, line)
                line.color = Color.WHITE
                if (it > 0f) c.drawLine(710f, 221f, 710f + 136f * it, 221f, line)
                fill.color = Color.WHITE
                c.drawCircle(710f + 136f * it, 221f, 3.5f, fill)
            }
        }
        if (next != null && hasTurn) {
            val glyph = RectF(393f, 70f, 425f, 102f)
            val image = turnImage?.takeUnless { it.isRecycled || NavDemo.active }
            if (image != null) c.drawBitmap(image, null, glyph, art) else nineArrow(c, next, glyph, Color.WHITE)
            if (next.distanceMeters >= 0) label(distanceLabel(next.distanceMeters), 514f, 83f, 18f, 152f)
            label(nineRoad(next), 514f, 100f, 13f, 152f, true)
        }
        trip.forEachIndexed { index, part ->
            val span = 308f / trip.size
            label(part, 337f + (index + .5f) * span, 300f, 14f, span - 6f)
        }
        c.restoreToCount(saved)
    }

    private fun drawOpalTourer(canvas: Canvas, w: Float, h: Float, showMusic: Boolean, showGuidance: Boolean) {
        val map = theme.projectionWindow
        if (!preview && attachedMapWindow != map) return
        if (theme.id == ClusterThemes.OPAL_TOURER) {
            drawOpalGlass(canvas, w, h, showMusic, showGuidance)
            return
        }
        val bounds = map.pixels(width,height)
        fill.alpha = 255
        fill.shader = LinearGradient(0f,0f,0f,h,
            intArrayOf(0xff34312d.toInt(),0xff141617.toInt(),0xff0b1012.toInt()),
            floatArrayOf(0f,.49f,1f),Shader.TileMode.CLAMP)
        canvas.drawRect(0f,0f,bounds.left.toFloat(),h,fill)
        canvas.drawRect(bounds.right.toFloat(),0f,w,h,fill)
        fill.shader = null

        val left = .124f*w
        val right = .876f*w
        val y = .475f*h
        val radius = minOf(.112f*w,.307f*h)
        fun metalRing(x: Float) {
            fill.shader = LinearGradient(x-radius,y-radius,x+radius,y+radius,
                intArrayOf(0xff998777.toInt(),0xff2b2623.toInt(),0xffbbb094.toInt(),0xff594b3e.toInt(),0xffb4a486.toInt()),
                floatArrayOf(0f,.25f,.48f,.75f,1f),Shader.TileMode.CLAMP)
            canvas.drawCircle(x,y,radius,fill)
            fill.shader = LinearGradient(x,y-radius,x,y+radius,0xff232b32.toInt(),0xff0a0e11.toInt(),Shader.TileMode.CLAMP)
            canvas.drawCircle(x,y,radius*.894f,fill)
            fill.shader = null
            line.shader = null; line.strokeWidth = .003f*h; line.color = 0xffd3c2a3.toInt()
            canvas.drawCircle(x,y,radius*.903f,line)
            line.color = 0xff565048.toInt()
            canvas.drawCircle(x,y,radius*.952f,line)
        }
        metalRing(left)
        metalRing(right)
        val arcStart = 140f
        val sweep = 260f
        fun xx(degrees: Float, ratio: Float) = cos(Math.toRadians(degrees.toDouble())).toFloat()*radius*ratio
        fun yy(degrees: Float, ratio: Float) = sin(Math.toRadians(degrees.toDouble())).toFloat()*radius*ratio
        for (i in 0..36) {
            val angle = arcStart + sweep * i / 36f
            val main = i % 6 == 0
            val inner = if (main) .71f else .782f
            line.color = if (main) theme.secondary else 0xff7f7667.toInt()
            line.strokeWidth = (if (main) .003f else .0015f)*h
            canvas.drawLine(left+xx(angle,.83f),y+yy(angle,.83f),left+xx(angle,inner),y+yy(angle,inner),line)
            if (main) {
                studioText(canvas,(i*5).toString(),left+xx(angle,.61f),y+yy(angle,.61f)+.008f*h,
                    .028f*h,theme.secondary,align=Paint.Align.CENTER,width=.038f*w)
            }
        }
        snapshot?.speedKph?.takeIf { it.isFinite() && it >= 0f }?.let { speed ->
            val angle = arcStart + sweep * (speed/180f).coerceAtMost(1f)
            line.color = theme.accent; line.strokeWidth = .006f*h
            canvas.drawLine(left+xx(angle,.50f),y+yy(angle,.50f),left+xx(angle,.89f),y+yy(angle,.89f),line)
        }
        studioText(canvas,currentRoadSpeed(),left,.516f*h,.155f*h,weight=700,width=.177f*w,align=Paint.Align.CENTER)
        studioText(canvas,"km/h",left,.561f*h,.036f*h,theme.secondary,width=.13f*w,align=Paint.Align.CENTER)
        instrumentOdometer(canvas, .124f * w, .653f * h, h)

        snapshot?.fuelPercent?.takeIf { it.isFinite() && it in 0f..100f }?.let { fuel ->
            val r = radius*.739f
            line.color = 0xff465048.toInt(); line.strokeWidth = .010f*h
            canvas.drawArc(right-r,y-r,right+r,y+r,195f,150f,false,line)
            if (fuel > 0f) {
                line.color = theme.charge
                canvas.drawArc(right-r,y-r,right+r,y+r,195f,150f*fuel/100f,false,line)
            }
            studioFuel(canvas,"${fuel.roundToInt()}% fuel",right,.458f*h,.046f*h,
                theme.text,weight=700,width=.14f*w,align=Paint.Align.CENTER)
        }
        snapshot?.rangeKm?.takeIf { it.isFinite() && it >= 0f }?.let { range ->
            studioText(canvas,"${range.roundToInt()} km",right,.55f*h,.039f*h,
                theme.secondary,width=.15f*w,align=Paint.Align.CENTER)
        }
        guidance?.takeIf { showGuidance && it.icon != 0 && it.distanceMeters >= 0 }?.let { next ->
            val x = .818f*w
            val a = .042f*h
            nineArrow(canvas,next,RectF(x,.595f*h,x+a,.595f*h+a),theme.accent)
            studioText(canvas,distanceLabel(next.distanceMeters),x+a+.009f*w,.634f*h,.03f*h,
                weight=700,width=.102f*w)
        }
        if (showMusic && (!music.info.title.isNullOrBlank() || !music.info.artist.isNullOrBlank())) {
            studioMusic(canvas,RectF(.777f*w,.786f*h,.972f*w,.913f*h),large=false,wave=false)
        }
    }

    private fun drawMotionPlate(c: Canvas, w: Float, h: Float, showMusic: Boolean, showGuidance: Boolean) {
        val save = c.save()
        c.scale(w / 960f, h / 360f)
        val trim = c.save()
        c.clipPath(wingTrim)
        c.drawBitmap(wingPlate, null, RectF(0f, 0f, 960f, 360f), art)
        c.restoreToCount(trim)
        val ink = ClusterThemeStore.textColor(context, false) ?: Color.WHITE
        val teal = 0xff50f5de.toInt()
        val data = snapshot
        fun label(value: String, x: Float, y: Float, size: Float, span: Float, shorten: Boolean = false) {
            type(size, ink, 500, Paint.Align.CENTER)
            val shown = if (shorten) fit(value, span) else value
            val measured = text.measureText(shown)
            if (measured > span) text.textSize *= span / measured
            text.style = Paint.Style.STROKE
            text.strokeWidth = if (size > 40f) 3f else 2f
            text.color = ProjectedTextFinish.edge(ink, false)
            c.drawText(shown, x, y, text)
            text.style = Paint.Style.FILL
            text.color = ink
            ProjectedTextFinish.draw(context, false, c, shown, x, y, text)
        }
        fill.shader = null
        label(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(luxuryWallClockMillis())), 367f, 24f, 17f, 82f)
        data?.outsideTempC?.takeIf { it in -60f..80f }?.let {
            label("${it.roundToInt()}°C", 619f, 24f, 17f, 72f)
        }
        data?.speedKph?.takeIf { it in 0f..400f }?.let {
            label(it.roundToInt().toString(), 134f, 196f, 90f, 140f)
            label("km/h", 243f, 193f, 18f, 58f)
        }
        // Keep fuel above the stock warning row. The segments indicate fuel only.
        data?.fuelPercent?.takeIf { it in 0f..100f }?.let { fuel ->
            drawPump(c, 86f, 212f, 16f)
            label("${fuel.roundToInt()}%", 134f, 227f, 16f, 52f)
            val bar = c.save()
            c.translate(78f, 237f)
            c.skew(-.75f, 0f)
            repeat(9) { i ->
                fill.color = 0x55ffffff
                val x = 24f * i
                c.drawRect(x, 0f, x + 21f, 7f, fill)
                fill.color = teal
                val portion = (fuel * .09f - i).coerceIn(0f, 1f)
                if (portion > 0f) c.drawRect(x, 0f, x + portion * 21f, 7f, fill)
            }
            c.restoreToCount(bar)
        }
        data?.rangeKm?.takeIf { it in 0f..3000f }?.let {
            label("${it.roundToInt()} km", 230f, 227f, 16f, 90f)
        }
        StandardClusterVehicleReadouts.formatOdometer(data?.odometerKm)?.let {
            label(it, 311f, 343f, 15f, 138f)
        }
        if (showMusic && (!music.info.title.isNullOrBlank() || !music.info.artist.isNullOrBlank())) {
            val cover = music.artwork?.takeUnless { it.isRecycled }
            if (cover != null) {
                val album = c.save()
                rect.set(776f, 93f, 840f, 157f)
                c.clipPath(Path().apply { addRoundRect(rect, 7f, 7f, Path.Direction.CW) })
                c.drawBitmap(cover, null, rect, art)
                c.restoreToCount(album)
            }
            val left = if (cover == null) 776f else 849f
            val centre = (left + 949f) / 2f
            music.info.title?.let { label(it, centre, 116f, 17f, 949f - left, true) }
            music.info.artist?.let { label(it, centre, 140f, 14f, 949f - left, true) }
            val elapsed = music.info.elapsedMillis
            val duration = music.info.durationMillis
            if (elapsed != null && duration != null && elapsed in 0L..duration) progress()?.let {
                fill.color = 0x55ffffff
                c.drawRoundRect(772f, 171f, 946f, 175f, 2f, 2f, fill)
                fill.color = teal
                if (it > 0f) c.drawRoundRect(772f, 171f, 772f + 174f * it, 175f, 2f, 2f, fill)
                fun stamp(ms: Long) = String.format(Locale.ROOT, "%d:%02d", ms / 60000, ms / 1000 % 60)
                label(stamp((duration * it.toDouble() + .5).toLong()), 795f, 191f, 12f, 52f)
                label(stamp(duration), 922f, 191f, 12f, 52f)
            }
        }
        guidance?.takeIf { showGuidance && it.icon != 0 }?.let { next ->
            val glyph = RectF(750f, 216f, 779f, 245f)
            val image = turnImage?.takeUnless { it.isRecycled || NavDemo.active }
            if (image != null) c.drawBitmap(image, null, glyph, art) else nineArrow(c, next, glyph, teal)
            if (next.distanceMeters >= 0) label(distanceLabel(next.distanceMeters), 818f, 230f, 17f, 67f)
            label(nineRoad(next), 818f, 248f, 13f, 76f, true)
            val trip = journeyParts(next).toMutableList()
            if ((next.arrivalEpochSeconds ?: 0L) <= 0L) next.arrivalText?.takeIf(String::isNotBlank)?.let(trip::add)
            trip.takeLast(2).reversed().forEachIndexed { i, part ->
                label(part, 905f, 221f + 18f * i, 13f, 88f)
            }
        }
        c.restoreToCount(save)
    }

    private fun drawMaterialMotion(canvas: Canvas, w: Float, h: Float, showMusic: Boolean, showGuidance: Boolean) {
        val map = theme.projectionWindow
        if (!preview && attachedMapWindow != map) return
        if (theme.id == ClusterThemes.MATERIAL_MOTION) {
            drawMotionPlate(canvas, w, h, showMusic, showGuidance)
            return
        }
        val px = map.pixels(width,height)
        val edge = px.right.toFloat()
        val top = px.top.toFloat()
        val bottom = px.bottom.toFloat()
        fill.alpha = 255
        fill.shader = LinearGradient(0f,0f,0f,h,0xff263831.toInt(),0xff0d1716.toInt(),Shader.TileMode.CLAMP)
        canvas.drawRect(0f,0f,w,top,fill)
        canvas.drawRect(0f,bottom,w,h,fill)
        canvas.drawRect(edge,top,w,bottom,fill)
        fill.shader = null

        val rightBay = Path().apply {
            moveTo(.791f*w,.14f*h)
            quadTo(.809f*w,.112f*h,.874f*w,.112f*h)
            lineTo(.966f*w,.112f*h)
            quadTo(.989f*w,.119f*h,.989f*w,.184f*h)
            lineTo(.989f*w,.817f*h)
            quadTo(.989f*w,.884f*h,.965f*w,.899f*h)
            lineTo(.693f*w,.899f*h)
            cubicTo(.735f*w,.818f*h,.697f*w,.415f*h,.791f*w,.14f*h)
            close()
        }
        val clip = canvas.save()
        canvas.clipRect(edge,0f,w,h)
        fill.shader = LinearGradient(.75f*w,.16f*h,.97f*w,.9f*h,
            intArrayOf(0xff365548.toInt(),0xff142a23.toInt(),0xff10211e.toInt()),
            floatArrayOf(0f,.48f,1f),Shader.TileMode.CLAMP)
        canvas.drawPath(rightBay,fill)
        fill.shader = null
        line.shader = null
        line.color = 0xff587769.toInt()
        line.strokeWidth = .0027f*h
        canvas.drawPath(rightBay,line)
        studioText(canvas,currentRoadSpeed(),.865f*w,.43f*h,.215f*h,
            weight=800,width=.177f*w,align=Paint.Align.CENTER)
        studioText(canvas,"km/h",.865f*w,.475f*h,.039f*h,
            theme.secondary,width=.13f*w,align=Paint.Align.CENTER)
        instrumentOdometer(canvas, .865f * w, .216f * h, h)

        val next = guidance?.takeIf { showGuidance && it.icon != 0 && it.distanceMeters >= 0 }
        if (next != null) {
            val card = RectF(.752f*w,.514f*h,.973f*w,.697f*h)
            fill.shader = LinearGradient(card.left,card.top,card.right,card.bottom,
                0xff426256.toInt(),0xff263c33.toInt(),Shader.TileMode.CLAMP)
            canvas.drawRoundRect(card,.051f*h,.051f*h,fill)
            fill.shader = null
            val sx=.765f*w
            val sy=.548f*h
            val arrow=.075f*h
            nineArrow(canvas,next,RectF(sx,sy,sx+arrow,sy+arrow),theme.accent)
            val tx=sx+arrow+.011f*w
            val room=.963f*w-tx
            studioText(canvas,distanceLabel(next.distanceMeters),tx,.607f*h,.062f*h,
                weight=700,width=room)
            val road=nineRoad(next)
            if (road.isNotBlank()) studioText(canvas,road,tx,.659f*h,.032f*h,
                theme.secondary,width=room)
            journeyLine(next)?.let { summary ->
                studioText(canvas,summary,.865f*w,.766f*h,.031f*h,theme.secondary,width=.202f*w,
                    align=Paint.Align.CENTER)
            }
        }
        canvas.restoreToCount(clip)

        // Separate media surface below the map, clear of the stock low-left and centred READY.
        if (showMusic && (!music.info.title.isNullOrBlank() || !music.info.artist.isNullOrBlank())) {
            val box = RectF(.227f*w,.794f*h,.436f*w,.938f*h)
            fill.color = 0xff23342e.toInt()
            canvas.drawRoundRect(box,.036f*h,.036f*h,fill)
            studioMusic(canvas,RectF(.238f*w,.81f*h,.424f*w,.918f*h),large=false,wave=false)
        }
    }

    private val roadbookShell by lazy {
        RoadbookDashboard(RoadbookDashboard.DESIGN_WIDTH,RoadbookDashboard.DESIGN_HEIGHT)
    }
    private val roadbookTrim by lazy {
        ArtworkThemeOverlay(resources,R.drawable.roadbook_reference_trim,RectF(11f,4f,1097f,292f))
    }

    /** Stretch the finished reference as one piece. The live provider uses its own window. */
    private fun drawRoadbook(canvas: Canvas, w: Float, h: Float, showMusic: Boolean, showGuidance: Boolean) {
        if (!preview && attachedMapWindow != theme.projectionWindow) return
        val stage = RoadbookDashboard.STAGE
        stage.draw(canvas,w,h,
            decorate = { roadbookShell.draw(canvas,roadbookTrim) },
            live = { sx, sy ->
                drawRoadbookReadings(canvas,stage.width,stage.height,sx,sy,showMusic,showGuidance)
            })
    }

    // Theme-owned typeface and settings leave other themes and their overrides unchanged.
    private val roadbookTypeface by lazy {
        runCatching { ResourcesCompat.getFont(context,R.font.roadbook_inter_display_regular) }
            .getOrNull() ?: Typeface.create("sans-serif",Typeface.NORMAL)
    }

    private fun roadbookType(size: Float, color: Int, align: Paint.Align = Paint.Align.LEFT,
        tabular: Boolean = false) {
        type(size,color,400,align)
        text.typeface = roadbookTypeface
        text.fontFeatureSettings = if (tabular) "'tnum'" else null
    }

    private fun roadbookText(canvas: Canvas, value: String, x: Float, y: Float, size: Float,
        color: Int = theme.text, width: Float, align: Paint.Align = Paint.Align.LEFT,
        tabular: Boolean = false) {
        roadbookType(size,color,align,tabular)
        canvas.drawText(fit(value,width),x,y,text)
        text.fontFeatureSettings = null
    }

    private fun roadbookMetric(canvas: Canvas, value: String, x: Float, y: Float,
        size: Float, width: Float) {
        roadbookType(size,theme.secondary,tabular = true)
        // Preserve the whole measured duration/distance for longer real readings.
        val ratio = (width / text.measureText(value).coerceAtLeast(1f)).coerceIn(.74f,1f)
        roadbookText(canvas,value,x,y,size * ratio,theme.secondary,width,tabular = true)
    }

    private fun roadbookJourney(next: ClusterTurnGuidance): Triple<String?,String?,String?> {
        val (duration,distance,estimatedClock) = nineJourney(next)
        val clock = estimatedClock ?: next.arrivalText
        val locale = Locale.getDefault()
        if (locale.language != "en") return Triple(duration,distance,clock)
        val remaining = next.remainingMeters?.takeIf { it > 0 }?.let {
            val format = NumberFormat.getNumberInstance(locale).apply {
                maximumFractionDigits = if (it < 10_000L) 1 else 0
            }
            format.format(it / 1000.0) + " km left"
        }
        val time = next.remainingSeconds?.takeIf { it > 0 }?.let {
            val minutes = it / 60
            when {
                minutes == 0L -> "<1 min"
                minutes < 60L -> "$minutes min"
                else -> "${minutes / 60} h ${minutes % 60} min"
            }
        }
        return Triple(time,remaining,clock)
    }

    private fun drawRoadbookReadings(canvas: Canvas, w: Float, h: Float, sx: Float, sy: Float,
        showMusic: Boolean, showGuidance: Boolean) {
        val speed = currentRoadSpeed()
        // Keep the live reading in the concept's lower-left recess, beneath the fixed H7
        // indicator row seen in the parked photograph. This does not move factory content.
        roadbookText(canvas, speed, .126f * w, .924f * h, .126f * h,
            width = .103f * w, align = Paint.Align.RIGHT, tabular = true)
        roadbookText(canvas, "km/h", .137f * w, .905f * h, .050f * h, theme.secondary,
            width = .059f * w)

        val x = .747f * w
        val right = .972f * w
        val next = guidance?.takeIf { showGuidance }
        if (next != null) {
            val (duration, distance, clock) = roadbookJourney(next)
            val headline = clock ?: duration ?: distance
            val remaining = listOfNotNull(distance, duration).filter { it != headline }
            if (headline != null) {
                if (clock != null) {
                    val eta = if (Locale.getDefault().language == "en") "ETA"
                        else context.getString(R.string.settings_gwm_hud_arrival)
                    roadbookText(canvas, eta, x, .139f * h, .048f * h, theme.secondary, width = right - x)
                }
                // Only split an actual meridiem suffix. Keep an unusual provider label together.
                val split = if (clock != null && (headline.endsWith(" am",ignoreCase=true) ||
                    headline.endsWith(" pm",ignoreCase=true))) headline.lastIndexOf(' ') else -1
                val digits = if (split > 0) headline.substring(0, split) else headline
                val period = if (split > 0) headline.substring(split + 1).lowercase(Locale.getDefault()) else ""
                val mainSize = if (clock != null) .164f * h else .116f * h
                val periodSize = .083f * h
                val gap = if (period.isEmpty()) 0f else .026f * h
                roadbookType(periodSize,theme.text, tabular = true)
                val suffixWidth = text.measureText(period)
                roadbookType(mainSize,theme.text, tabular = true)
                val mainWidth = text.measureText(digits)
                val ratio = ((right - x) / (mainWidth + gap + suffixWidth).coerceAtLeast(1f))
                    .coerceAtMost(1f)
                roadbookText(canvas, digits, x, .302f * h, mainSize * ratio,
                    width = right - x, tabular = true)
                if (period.isNotEmpty()) roadbookText(canvas, period, x + (mainWidth + gap) * ratio,
                    .296f * h, periodSize * ratio, width = suffixWidth * ratio + 1f, tabular = true)
                if (remaining.isNotEmpty()) {
                    // Keep the two metrics above the fixed right-side indicator row.
                    // Their horizontal positions and the authored frame stay unchanged.
                    line.color = 0xff6b5c51.toInt()
                    line.strokeWidth = .0023f * h
                    canvas.drawLine(.721f * w, .317f * h, right, .317f * h, line)
                    val splitX = x + (right - x) * .59f
                    roadbookMetric(canvas, remaining.first(), x, .368f * h, .061f * h,
                        width = if (remaining.size == 1) right - x else splitX - x - .015f * h)
                    remaining.getOrNull(1)?.let {
                        canvas.drawLine(splitX, .329f * h, splitX, .370f * h, line)
                        val start = splitX + .032f * h
                        roadbookMetric(canvas, it, start, .368f * h, .061f * h,
                            width = right - start)
                    }
                }
            }
            // A missing distance never means "Now". Draw available details independently while
            // preserving the reference's fixed icon and text positions.
            val icon = .075f * h
            val iconBox = RectF(x, .491f * h, x + icon, .491f * h + icon)
            val phoneSymbol = turnImage?.takeUnless { it.isRecycled || NavDemo.active }
            if (phoneSymbol != null) canvas.drawBitmap(phoneSymbol,null,iconBox,art)
            else if (next.icon != 0) nineArrow(canvas,next,iconBox,theme.accent)
            val distanceToTurn = next.distanceMeters.takeIf { it >= 0 }?.let(::distanceLabel)
            val road = nineRoad(next).takeIf { it.isNotBlank() }
            val detail = listOfNotNull(distanceToTurn,road).joinToString(" · ")
            if (detail.isNotEmpty()) {
                val detailX = x + icon + .004f * w
                // Leave the H7 status indicator's screen-space area free of app turn text.
                val detailRight = .890f * w
                val available = detailRight - detailX
                val detailSize = .046f * h
                roadbookType(detailSize,theme.text)
                // Ordinary street names stay whole; very long names still use the established ellipsis.
                val fitScale = (available / text.measureText(detail).coerceAtLeast(1f))
                    .coerceIn(.90f,1f)
                roadbookText(canvas, detail, detailX, .545f * h, detailSize * fitScale,
                    width = available)
            }
        }
        if (showMusic && (!music.info.title.isNullOrBlank() || !music.info.artist.isNullOrBlank())) {
            line.shader = null
            line.color = 0xff786758.toInt()
            line.strokeWidth = .003f * h
            canvas.drawLine(.708f * w, .565f * h, right, .565f * h, line)
            val media = RectF(.687f * w, .583f * h, right, .930f * h)
            noteMusic(RectF(media.left*sx,media.top*sy,media.right*sx,media.bottom*sy))
            val art = minOf(.29f * h, .082f * w)
            studioAlbum(canvas, RectF(media.left, media.top, media.left + art, media.top + art), .026f * h)
            val start = media.left + art + .017f * w
            music.info.title?.takeIf { it.isNotBlank() }?.let {
                roadbookText(canvas, it, start, .673f * h, .068f * h, width = right - start)
            }
            music.info.artist?.takeIf { it.isNotBlank() }?.let {
                roadbookText(canvas, it, start, .735f * h, .052f * h, theme.secondary, width = right - start)
            }
            progress()?.let { played ->
                val y = .825f * h
                val timeSize = .043f * h
                val duration = music.info.durationMillis
                val timing = duration?.takeIf { it > 0L }?.let {
                    fun clock(millis: Long): String {
                        val seconds = millis / 1000L
                        return "%d:%02d".format(Locale.getDefault(), seconds / 60L, seconds % 60L)
                    }
                    "${clock((played.toDouble() * it).toLong())} / ${clock(it)}"
                }
                roadbookType(timeSize,theme.secondary, tabular = true)
                val timeWidth = timing?.let { text.measureText(it) + .022f * h } ?: 0f
                val showTiming = timing != null && right - start - timeWidth >= .098f * h
                val trackRight = if (showTiming) right - timeWidth else right
                line.strokeWidth = .008f * h
                val end = start + (trackRight - start) * played
                val savedCap = line.strokeCap
                line.strokeCap = Paint.Cap.ROUND
                line.color = withAlpha(theme.text,67)
                canvas.drawLine(start,y,trackRight,y,line)
                line.color = theme.accent
                canvas.drawLine(start,y,end,y,line)
                line.strokeCap = savedCap
                fill.color = theme.text
                canvas.drawCircle(end, y, .014f * h, fill)
                if (showTiming && timing != null) roadbookText(canvas, timing, right, y + .009f * h,
                    timeSize, theme.secondary, width = timeWidth, align = Paint.Align.RIGHT, tabular = true)
            }
        }
        // Below media on the solid console, beyond the development map's right edge.
        StandardClusterVehicleReadouts.formatOdometer(snapshot?.odometerKm)?.let { odo ->
            roadbookText(canvas, odo, .758f*w, .911f*h, .031f*h, theme.secondary,
                width = .118f*w, tabular = true)
        }
    }

    /** Sculpted glass on the left; the rectangular map surface is never treated as a mask. */
    private fun drawSilverglass(canvas: Canvas, w: Float, h: Float, showMusic: Boolean, showGuidance: Boolean) {
        val aperture = theme.projectionWindow
        if (!preview && attachedMapWindow != aperture) return
        val px = aperture.pixels(width, height)
        val edge = px.left.toFloat()
        val top = px.top.toFloat()
        val bottom = px.bottom.toFloat()
        fill.alpha = 255
        fill.shader = LinearGradient(0f, 0f, .42f * w, h, 0xff141f2b.toInt(), 0xff060d17.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, top, fill)
        canvas.drawRect(0f, bottom, w, h, fill)
        canvas.drawRect(0f, top, edge, bottom, fill)
        fill.shader = null

        val saved = canvas.save()
        canvas.clipRect(0f, 0f, edge, h)
        val lens = Path().apply {
            moveTo(.338f * w, .17f * h)
            cubicTo(.393f * w, .138f * h, edge, .23f * h, .364f * w, .302f * h)
            cubicTo(.343f * w, .405f * h, .344f * w, .674f * h, edge, .79f * h)
            cubicTo(.372f * w, .866f * h, .277f * w, .88f * h, .22f * w, .77f * h)
            cubicTo(.123f * w, .536f * h, .242f * w, .214f * h, .338f * w, .17f * h)
            close()
        }
        fill.shader = RadialGradient(.278f * w, .50f * h, .41f * h,
            intArrayOf(0xff0c1727.toInt(), 0xff142941.toInt(), 0xff214266.toInt(), 0xff78a6d1.toInt()),
            floatArrayOf(0f, .51f, .85f, 1f), Shader.TileMode.CLAMP)
        canvas.drawPath(lens, fill)
        fill.shader = null
        line.shader = LinearGradient(0f, .15f * h, 0f, .86f * h,
            intArrayOf(0xffa7dbfe.toInt(), 0xff416789.toInt(), 0xff85d7fc.toInt()),
            floatArrayOf(0f, .58f, 1f), Shader.TileMode.CLAMP)
        line.strokeWidth = .0035f * h
        canvas.drawPath(lens, line)
        line.shader = null
        canvas.restoreToCount(saved)
        val speedX = .276f * w
        studioText(canvas, currentRoadSpeed(), speedX, .57f * h, .205f * h,
            weight = 730, width = .141f * w, align = Paint.Align.CENTER)
        studioText(canvas, "km/h", speedX, .646f * h, .047f * h, theme.secondary,
            width = .095f * w, align = Paint.Align.CENTER)
        instrumentOdometer(canvas, .276f * w, .738f * h, h)

        // The isolated media column starts to the right of the stock mid-left warning position.
        if (showMusic && (!music.info.title.isNullOrBlank() || !music.info.artist.isNullOrBlank())) {
            val centre = .114f * w
            val side = minOf(.175f * h, .088f * w)
            val album = RectF(centre - side / 2, .345f * h, centre + side / 2, .345f * h + side)
            if (music.artwork != null) studioAlbum(canvas, album, .022f * h)
            val baseline = if (music.artwork != null) .589f * h else .488f * h
            music.info.title?.takeIf { it.isNotBlank() }?.let {
                studioText(canvas, it, centre, baseline, .041f * h, weight = 680,
                    width = .10f * w, align = Paint.Align.CENTER)
            }
            music.info.artist?.takeIf { it.isNotBlank() }?.let {
                studioText(canvas, it, centre, baseline + .053f * h, .032f * h,
                    theme.secondary, width = .10f * w, align = Paint.Align.CENTER)
            }
            progress()?.let {
                val x0 = .07f * w
                val x1 = .158f * w
                val y = baseline + .095f * h
                line.strokeWidth = .0035f * h
                line.color = withAlpha(theme.text, 65)
                canvas.drawLine(x0, y, x1, y, line)
                line.color = theme.accent
                canvas.drawLine(x0, y, x0 + (x1 - x0) * it, y, line)
            }
        }
        val next = guidance?.takeIf { showGuidance && it.icon != 0 && it.distanceMeters >= 0 } ?: return
        val card = RectF(.619f * w, .053f * h, .958f * w, .174f * h)
        fill.shader = LinearGradient(0f, card.top, 0f, card.bottom,
            0xff304f72.toInt(), 0xff17283c.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(card, .044f * h, .044f * h, fill)
        fill.shader = null
        val icon = .070f * h
        val start = card.left + .013f * w
        nineArrow(canvas, next, RectF(start, .075f * h, start + icon, .075f * h + icon), theme.accent)
        val x = start + icon + .011f * w
        val room = card.right - x - .014f * w
        studioText(canvas, distanceLabel(next.distanceMeters), x, .113f * h, .046f * h, weight = 730, width = room)
        studioText(canvas, nineRoad(next), x, .151f * h, .031f * h, theme.secondary, width = room)
        journeyLine(next)?.let {
            studioText(canvas, it, .808f * w, .867f * h, .038f * h, theme.secondary,
                width = .30f * w, align = Paint.Align.CENTER)
        }
    }

    /** Three distinct bays: live map, a slim turn blade, and the layered violet instrument/media wing. */
    private fun drawOneDrive(canvas: Canvas, w: Float, h: Float, showMusic: Boolean, showGuidance: Boolean) {
        val aperture = theme.projectionWindow
        if (!preview && attachedMapWindow != aperture) return
        val px = aperture.pixels(width, height)
        val edge = px.right.toFloat()
        val top = px.top.toFloat()
        val bottom = px.bottom.toFloat()
        fill.alpha = 255
        fill.shader = LinearGradient(0f, 0f, w, h, 0xff17192c.toInt(), 0xff100e20.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, top, fill)
        canvas.drawRect(0f, bottom, w, h, fill)
        canvas.drawRect(edge, top, w, bottom, fill)
        fill.shader = null

        val clipped = canvas.save()
        canvas.clipRect(edge, 0f, w, h)
        val blade = Path().apply {
            moveTo(.558f * w, .172f * h)
            quadTo(.568f * w, .156f * h, .595f * w, .156f * h)
            lineTo(.671f * w, .156f * h)
            quadTo(.694f * w, .16f * h, .687f * w, .243f * h)
            lineTo(.633f * w, .791f * h)
            quadTo(.627f * w, .839f * h, .606f * w, .839f * h)
            lineTo(.499f * w, .839f * h)
            quadTo(.481f * w, .833f * h, .49f * w, .771f * h)
            close()
        }
        fill.shader = LinearGradient(.53f * w, .16f * h, .65f * w, .81f * h,
            0xff34305b.toInt(), 0xff181830.toInt(), Shader.TileMode.CLAMP)
        canvas.drawPath(blade, fill)
        fill.shader = null
        line.shader = null
        line.strokeWidth = .003f * h
        line.color = 0xff5b518a.toInt()
        canvas.drawPath(blade, line)
        val violet = Path().apply {
            moveTo(.733f * w, .181f * h)
            quadTo(.752f * w, .126f * h, .806f * w, .126f * h)
            lineTo(.967f * w, .126f * h)
            quadTo(.985f * w, .129f * h, .985f * w, .212f * h)
            lineTo(.985f * w, .578f * h)
            lineTo(.738f * w, .578f * h)
            quadTo(.697f * w, .584f * h, .677f * w, .767f * h)
            lineTo(.648f * w, .827f * h)
            close()
        }
        fill.shader = LinearGradient(.73f * w, .19f * h, .95f * w, .61f * h,
            intArrayOf(0xff855acb.toInt(), 0xff3d266d.toInt(), 0xff20183a.toInt()),
            floatArrayOf(0f, .42f, 1f), Shader.TileMode.CLAMP)
        canvas.drawPath(violet, fill)
        fill.shader = null
        val fold = Path().apply {
            moveTo(.653f * w, .817f * h)
            cubicTo(.696f * w, .771f * h, .682f * w, .578f * h, .747f * w, .578f * h)
            lineTo(.985f * w, .578f * h)
        }
        line.shader = LinearGradient(.67f * w, .69f * h, .985f * w, .58f * h,
            intArrayOf(0xff6644a5.toInt(), 0xffa478ee.toInt(), 0xff52357e.toInt()),
            floatArrayOf(0f, .30f, 1f), Shader.TileMode.CLAMP)
        line.strokeWidth = .005f * h
        canvas.drawPath(fold, line)
        line.shader = null
        studioText(canvas, currentRoadSpeed(), .85f * w, .43f * h, .203f * h,
            weight = 740, width = .186f * w, align = Paint.Align.CENTER)
        studioText(canvas, "km/h", .85f * w, .51f * h, .046f * h, theme.secondary,
            width = .11f * w, align = Paint.Align.CENTER)
        instrumentOdometer(canvas, .850f * w, .237f * h, h)

        val next = guidance?.takeIf { showGuidance }
        if (next != null) {
            if (next.icon != 0 && next.distanceMeters >= 0) {
                nineArrow(canvas, next, RectF(.571f * w, .222f * h, .571f * w + .094f * h, .316f * h))
                studioText(canvas, distanceLabel(next.distanceMeters), .551f * w, .408f * h,
                    .066f * h, weight = 740, width = .097f * w)
                studioText(canvas, nineRoad(next), .538f * w, .476f * h, .033f * h,
                    theme.secondary, width = .11f * w)
            }
            val (duration, distance, clock) = nineJourney(next)
            if (clock != null) {
                studioText(canvas, context.getString(R.string.settings_gwm_hud_arrival),
                    .525f * w, .582f * h, .031f * h, theme.secondary, width = .105f * w)
                studioText(canvas, clock, .522f * w, .666f * h, .053f * h, theme.accent,
                    weight = 680, width = .107f * w)
            }
            val rest = listOfNotNull(duration, distance).joinToString("  ·  ")
            if (rest.isNotEmpty()) studioText(canvas, rest, .515f * w, .739f * h, .032f * h,
                theme.secondary, width = .106f * w)
        }
        if (showMusic && (!music.info.title.isNullOrBlank() || !music.info.artist.isNullOrBlank())) {
            studioMusic(canvas, RectF(.728f * w, .632f * h, .964f * w, .815f * h), large = true, wave = false)
        }
        canvas.restoreToCount(clipped)
    }

    /** A dark machined perimeter and inset lenses. Only the supplied turning cue changes emphasis. */
    private val junctionBezel by lazy {
        android.graphics.BitmapFactory.decodeResource(resources, R.drawable.junction_approved_bezel)
    }
    private val junctionFont by lazy {
        runCatching { ResourcesCompat.getFont(context, R.font.junction_manrope) }.getOrNull()
    }
    private val junctionFaces = mutableMapOf<Int, Typeface>()

    private fun junctionText(canvas: Canvas, value: String, x: Float, y: Float, size: Float,
        color: Int = theme.text, weight: Int = 500, width: Float,
        align: Paint.Align = Paint.Align.LEFT, metallic: Boolean = false) {
        type(size, color, weight, align)
        junctionFont?.let { font ->
            text.typeface = junctionFaces.getOrPut(weight) {
                if (android.os.Build.VERSION.SDK_INT >= 28) Typeface.create(font, weight, false)
                else Typeface.create(font, if (weight >= 650) Typeface.BOLD else Typeface.NORMAL)
            }
        }
        if (metallic && ClusterThemeStore.textColor(context, false) == null) {
            text.shader = LinearGradient(0f, y + text.ascent(), 0f, y,
                0xfff7fbff.toInt(), 0xff96acc1.toInt(), Shader.TileMode.CLAMP)
            text.style = Paint.Style.FILL_AND_STROKE
            text.strokeWidth = size * .018f
        }
        // Measurements must use the actual face; preserve the complete string when it fits.
        ProjectedTextFinish.draw(context, false, canvas, fit(value, width), x, y, text)
        text.shader = null
        text.style = Paint.Style.FILL
    }

    private fun drawJunctionLens(canvas: Canvas, w: Float, h: Float, showMusic: Boolean, showGuidance: Boolean) {
        val aperture = theme.projectionWindow
        if (!preview && attachedMapWindow != aperture) return
        val outline = JunctionLensArtboard.mapOpening(aperture, width, height)
        val next = guidance?.takeIf { showGuidance }
        val near = next != null && next.icon != 0 && next.distanceMeters in 0..150

        val clip = canvas.save()
        canvas.clipPath(Path().apply {
            fillType = Path.FillType.EVEN_ODD
            addRect(0f, 0f, w, h, Path.Direction.CW)
            addPath(outline)
        })
        fill.alpha = 255
        fill.shader = LinearGradient(0f, 0f, 0f, h, 0xff121b29.toInt(), 0xff060d15.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, fill)
        fill.shader = null
        line.shader = LinearGradient(0f, .067f * h, 0f, .935f * h,
            intArrayOf(0xff425971.toInt(), 0xff1a2b3e.toInt(), 0xff4b6d86.toInt()),
            floatArrayOf(0f, .47f, 1f), Shader.TileMode.CLAMP)
        line.strokeWidth = .007f * h
        canvas.drawPath(outline, line)
        line.shader = null

        if (junctionBezel == null) {
            val surround = RectF(.012f * w, .027f * h, .988f * w, .968f * h)
        line.shader = LinearGradient(0f, surround.top, 0f, surround.bottom,
            intArrayOf(0xff526780.toInt(), 0xff151f2c.toInt(), 0xff425a73.toInt()),
            floatArrayOf(0f, .43f, 1f), Shader.TileMode.CLAMP)
        line.strokeWidth = .0055f * h
        canvas.drawRoundRect(surround, .118f * h, .118f * h, line)
        val inner = RectF(surround).apply { inset(.011f * h, .011f * h) }
        line.strokeWidth = .0018f * h
        canvas.drawRoundRect(inner, .106f * h, .106f * h, line)
        line.shader = null

        }

        val speedLens = Path().apply {
            moveTo(.029f * w, .108f * h)
            lineTo(.151f * w, .108f * h)
            cubicTo(.187f * w, .12f * h, .228f * w, .33f * h, .244f * w, .49f * h)
            cubicTo(.241f * w, .63f * h, .208f * w, .818f * h, .170f * w, .886f * h)
            lineTo(.031f * w, .886f * h)
            quadTo(.019f * w, .867f * h, .019f * w, .804f * h)
            lineTo(.019f * w, .19f * h)
            quadTo(.019f * w, .126f * h, .029f * w, .108f * h)
            close()
        }
        val cueLens = Path().apply {
            moveTo(.798f * w, .106f * h)
            lineTo(.965f * w, .106f * h)
            quadTo(.981f * w, .114f * h, .981f * w, .19f * h)
            lineTo(.981f * w, .796f * h)
            quadTo(.980f * w, .875f * h, .963f * w, .893f * h)
            lineTo(.688f * w, .893f * h)
            quadTo(.679f * w, .885f * h, .696f * w, .815f * h)
            cubicTo(.725f * w, .615f * h, .772f * w, .249f * h, .798f * w, .106f * h)
            close()
        }
        fun lens(shape: Path, x: Float, y: Float, glow: Boolean, right: Boolean) {
            fill.shader = RadialGradient(x, y, .65f * h,
                intArrayOf(if (glow) 0xff143649.toInt() else 0xff080f18.toInt(),
                    0xff09121e.toInt(), 0xff243c50.toInt(), 0xff1a293a.toInt()),
                floatArrayOf(0f, .52f, .88f, 1f), Shader.TileMode.CLAMP)
            canvas.drawPath(shape, fill)
            fill.shader = null
            val save = canvas.save()
            canvas.clipPath(shape)
            val upperReveal = Path().apply {
                if (right) {
                    moveTo(.802f * w, .25f * h)
                    cubicTo(.853f * w, .193f * h, .937f * w, .217f * h, .989f * w, .207f * h)
                    lineTo(.987f * w, .154f * h)
                    cubicTo(.9f * w, .162f * h, .84f * w, .169f * h, .8f * w, .227f * h)
                } else {
                    moveTo(.015f * w, .19f * h)
                    cubicTo(.092f * w, .207f * h, .159f * w, .219f * h, .19f * w, .287f * h)
                    lineTo(.191f * w, .238f * h)
                    cubicTo(.154f * w, .19f * h, .095f * w, .163f * h, .015f * w, .148f * h)
                }
                close()
            }
            fill.shader = LinearGradient(0f, .148f * h, 0f, .287f * h,
                0xff111c29.toInt(), 0xff35556c.toInt(), Shader.TileMode.CLAMP)
            canvas.drawPath(upperReveal, fill)
            fill.shader = null
            canvas.restoreToCount(save)
            line.shader = LinearGradient(0f, .105f * h, 0f, .895f * h,
                intArrayOf(0xff5a7894.toInt(), 0xff283d52.toInt(),
                    if (glow) 0xff56d8f7.toInt() else 0xff456e88.toInt(), 0xff19313e.toInt()),
                floatArrayOf(0f, .38f, .76f, 1f), Shader.TileMode.CLAMP)
            line.strokeWidth = if (glow) .005f * h else .0031f * h
            canvas.drawPath(shape, line)
            line.shader = null
        }
        lens(speedLens, .096f * w, .453f * h, false, false)
        lens(cueLens, .89f * w, .547f * h, near, true)
        junctionBezel?.let {
            fill.shader = null
            fill.color = Color.WHITE
            canvas.drawBitmap(it, null, RectF(.012f * w,.027f * h,.988f * w,.968f * h), fill)
        }
        canvas.restoreToCount(clip)

        junctionText(canvas, currentRoadSpeed(), .104f * w, .57f * h, .208f * h,
            weight = 790, width = .153f * w, align = Paint.Align.CENTER, metallic = true)
        junctionText(canvas, "km/h", .104f * w, .64f * h, .047f * h,
            theme.secondary, width = .107f * w, align = Paint.Align.CENTER)
        instrumentOdometer(canvas, .104f * w, .735f * h, h)
        if (next != null) {
            val x = if (near) .839f * w else .808f * w
            val y = if (near) .334f * h else .366f * h
            val size = (if (near) .193f else .120f) * h
            if (next.icon != 0) {
                nineArrow(canvas, next, RectF(x, y, x + size, y + size), if (near) theme.accent else theme.text)
            }
            val tx = if (near) .884f * w else if (next.icon != 0) x + size + .010f * w else x
            if (next.distanceMeters >= 0) {
                junctionText(canvas, distanceLabel(next.distanceMeters), tx, (if (near) .601f else .449f) * h,
                    (if (near) .105f else .080f) * h, weight = 710,
                    width = if (near) .157f * w else .947f * w - tx,
                    align = if (near) Paint.Align.CENTER else Paint.Align.LEFT)
            }
            val road = nineRoad(next)
            if (road.isNotBlank()) junctionText(canvas, road, .802f * w, (if (near) .684f else .539f) * h,
                .041f * h, theme.secondary, width = .146f * w)
            if (!near) {
                val (_, _, clock) = nineJourney(next)
                if (clock != null) {
                    line.color = 0xff425267.toInt()
                    line.strokeWidth = .002f * h
                    canvas.drawLine(.8f * w, .578f * h, .947f * w, .578f * h, line)
                    junctionText(canvas, context.getString(R.string.turn_card_info_arrival, clock),
                        .883f * w, .661f * h, .042f * h, theme.secondary,
                        width = .166f * w, align = Paint.Align.CENTER)
                }
            }
        }
        // Optional real playback sits below the photographed cue; no permanent dummy controls.
        if (showMusic && (!music.info.title.isNullOrBlank() || !music.info.artist.isNullOrBlank())) {
            studioMusic(canvas, RectF(.803f * w, .755f * h, .924f * w, .863f * h), large = false, wave = false)
        }
    }

    /** Forged Touring: real map surface at centre, integrated vehicle and journey wings. */
    // These approved plates share a 960 x 360 coordinate system. Roll the bottom
    // corners into the map, leaving the original provider and sensor areas clear.
    private fun Path.wingRightEdge() = cubicTo(877f, 258f, 847f, 300f, 807f, 360f)
    private val wingFoot get() = if (theme.id == ClusterThemes.MATERIAL_MOTION) 178f else 108f
    private fun Path.wingLeftEdge() {
        if (theme.id == ClusterThemes.MATERIAL_MOTION) cubicTo(93f, 324f, 142f, 246f, 0f, 234f)
        else cubicTo(73f, 317f, 135f, 246f, 0f, 234f)
    }

    private val wingTrim by lazy { Path().apply {
        moveTo(0f, 0f)
        lineTo(960f, 0f)
        lineTo(960f, 252f)
        wingRightEdge()
        lineTo(wingFoot, 360f)
        wingLeftEdge()
        close()
        addOval(RectF(365f, 88f, 607f, 286f), Path.Direction.CCW)
    } }
    private val atelierPet get() = theme.id == ClusterThemes.CO_PILOT_STAGE
    private val wingPlate by lazy {
        val id = when (theme.id) {
            ClusterThemes.MATERIAL_MOTION -> R.drawable.material_motion
            ClusterThemes.CO_PILOT_STAGE -> R.drawable.co_pilot_atelier
            else -> R.drawable.pawstudio
        }
        val options = BitmapFactory.Options().apply { inMutable = true }
        requireNotNull(BitmapFactory.decodeResource(resources, id, options)).also { bitmap ->
            val c = Canvas(bitmap)
            c.scale(bitmap.width / 960f, bitmap.height / 360f)
            val fade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 19f
                maskFilter = android.graphics.BlurMaskFilter(7f, android.graphics.BlurMaskFilter.Blur.NORMAL)
                xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT)
            }
            // Feather only the inner side of the curved edges, never the map.
            c.clipRect(-20f, 216f, 980f, 382f)
            c.drawPath(Path().apply {
                moveTo(960f, 252f)
                wingRightEdge()
                moveTo(wingFoot, 360f)
                wingLeftEdge()
            }, fade)
        }
    }
    private val portraitOpening by lazy { Path().apply {
        if (atelierPet) {
            // Leave the raised paw at the bottom of the bezel in front of the photograph.
            addCircle(845f, 132f, 75f, Path.Direction.CW)
            op(Path().apply {
                moveTo(765f, 192f)
                cubicTo(816f, 207f, 826f, 187f, 848f, 187f)
                cubicTo(870f, 187f, 885f, 206f, 925f, 188f)
                lineTo(925f, 220f)
                lineTo(765f, 220f)
                close()
            }, Path.Op.DIFFERENCE)
        } else {
            moveTo(733f, 250f)
            cubicTo(759f, 169f, 791f, 78f, 817f, 51f)
            cubicTo(841f, 22f, 892f, 23f, 933f, 24f)
            cubicTo(954f, 25f, 955f, 32f, 954f, 121f)
            cubicTo(953f, 196f, 957f, 221f, 829f, 230f)
            cubicTo(771f, 235f, 762f, 229f, 733f, 250f)
            close()
        }
    } }

    private fun drawPetStage(c: Canvas, w: Float, h: Float, showMusic: Boolean) {
        if (!preview && attachedMapWindow != theme.projectionWindow) return
        val save = c.save()
        c.scale(w / 960f, h / 360f)
        val gold = atelierPet
        val data = snapshot
        val trim = c.save()
        c.clipPath(wingTrim)
        c.drawBitmap(wingPlate, null, RectF(0f, 0f, 960f, 360f), art)
        c.restoreToCount(trim)
        // Keep private photos out of cached gallery pictures. The plate itself is the fallback.
        if (!preview) ClusterThemeStore.coPilot(context)?.let { photo ->
            val saved = c.save()
            c.clipPath(portraitOpening)
            val box = if (gold) RectF(770f, 57f, 920f, 207f) else RectF(730f, 22f, 958f, 250f)
            c.drawBitmap(photo, null, box, art)
            c.restoreToCount(saved)
        }
        val accent = if (gold) 0xffffd699.toInt() else 0xffb6adff.toInt()
        val ink = ClusterThemeStore.textColor(context, false) ?: if (gold) 0xffffebcd.toInt() else Color.WHITE
        fun label(value: String, x: Float, y: Float, size: Float, span: Float, shorten: Boolean = false) {
            type(size, ink, 500, Paint.Align.CENTER)
            if (gold) text.typeface = Typeface.SERIF else if (size > 40f) text.textSkewX = -.16f
            val shown = if (shorten) fit(value, span) else value
            val measured = text.measureText(shown)
            if (measured > span) text.textSize *= span / measured
            text.style = Paint.Style.STROKE
            text.strokeWidth = if (size > 40f) 3f else 2f
            text.color = ProjectedTextFinish.edge(ink, false)
            c.drawText(shown, x, y, text)
            text.style = Paint.Style.FILL
            text.color = ink
            ProjectedTextFinish.draw(context, false, c, shown, x, y, text)
        }
        fill.shader = null
        label(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(luxuryWallClockMillis())),
            if (gold) 167f else 283f, 26f, 19f, 79f)
        data?.outsideTempC?.takeIf { it in -60f..80f }?.let {
            label("${it.roundToInt()}°C", if (gold) 287f else 370f, 26f, 17f, 62f)
        }
        data?.speedKph?.takeIf { it in 0f..400f }?.let {
            label(it.roundToInt().toString(), if (gold) 137f else 103f, if (gold) 184f else 139f,
                if (gold) 94f else 78f, if (gold) 149f else 126f)
            label("km/h", if (gold) 137f else 100f, if (gold) 212f else 167f, 15f, 65f)
        }
        data?.fuelPercent?.takeIf { it in 0f..100f }?.let { fuel ->
            val x = if (gold) 246f else 69f
            val y = if (gold) 318f else 207f
            drawPump(c, x, y - 15f, 15f)
            label("${fuel.roundToInt()}%", x + 43f, y, 17f, 49f)
            fill.color = 0x66ffffff
            c.drawRoundRect(x, y + 6f, x + 72f, y + 10f, 2f, 2f, fill)
            fill.color = accent
            if (fuel > 0f) c.drawRoundRect(x, y + 6f, x + .72f * fuel, y + 10f, 2f, 2f, fill)
        }
        data?.rangeKm?.takeIf { it in 0f..3000f }?.let {
            label("${it.roundToInt()} km", if (gold) 353f else 105f, if (gold) 320f else 241f, 15f, 64f)
        }
        StandardClusterVehicleReadouts.formatOdometer(data?.odometerKm)?.let {
            label(it, if (gold) 686f else 310f, if (gold) 326f else 346f, 15f, 136f)
        }
        if (showMusic) {
            val y = if (gold) 228f else 243f
            val cover = music.artwork?.takeUnless { it.isRecycled }
            val left = if (gold) 705f else 740f
            val side = if (gold) 41f else 35f
            if (cover != null) c.drawBitmap(cover, null, RectF(left, y, left + side, y + side), art)
            val start = if (cover != null) left + side + 6f else left
            val end = if (gold) 871f else 865f
            val centre = (start + end) / 2f
            music.info.title?.let { label(it, centre, y + 14f, 15f, end - start, true) }
            music.info.artist?.let { label(it, centre, y + 31f, 13f, end - start, true) }
            if ((music.info.elapsedMillis ?: -1L) >= 0L) progress()?.let {
                val barEnd = if (gold) end else 851f
                fill.color = 0x66ffffff
                c.drawRect(start, y + 38f, barEnd, y + 41f, fill)
                fill.color = accent
                c.drawRect(start, y + 38f, start + (barEnd - start) * it, y + 41f, fill)
            }
        }
        val showTurn = connection == ClusterConnection.CARPLAY || preview || NavDemo.active || ClusterThemeStore.directionsCard(context)
        guidance?.takeIf { showTurn && it.icon != 0 }?.let { next ->
            fun panel(left: Float, top: Float, right: Float, bottom: Float) {
                fill.color = accent
                c.drawRoundRect(left, top, right, bottom, 10f, 10f, fill)
                fill.color = if (gold) 0xff1f160f.toInt() else 0xff252956.toInt()
                c.drawRoundRect(left + 1f, top + 1f, right - 1f, bottom - 1f, 9f, 9f, fill)
            }
            val (dx, dy) = ClusterThemeStore.guidanceOffset(context, theme.id)
            val turn = c.save()
            c.translate((9.6f * dx).coerceIn(-104f, 80f), (3.6f * dy).coerceIn(-2f, 20f))
            panel(355f, 62f, 605f, 106f)
            val glyph = RectF(368f, 69f, 398f, 99f)
            val image = turnImage?.takeUnless { it.isRecycled || NavDemo.active }
            if (image != null) c.drawBitmap(image, null, glyph, art) else nineArrow(c, next, glyph, ink)
            if (next.distanceMeters >= 0) label(distanceLabel(next.distanceMeters), 442f, 90f, 18f, 74f)
            label(nineRoad(next), 539f, 89f, 14f, 109f, true)
            c.restoreToCount(turn)
            val trip = journeyParts(next).toMutableList()
            if ((next.arrivalEpochSeconds ?: 0L) <= 0L) next.arrivalText?.takeIf(String::isNotBlank)?.let(trip::add)
            if (trip.isNotEmpty()) {
                panel(312f, 257f, 648f, 288f)
                val span = 324f / trip.size
                trip.forEachIndexed { i, part -> label(part, 318f + (i + .5f) * span, 278f, 14f, span - 6f) }
            }
        }
        c.restoreToCount(save)
    }

    private val forgedPlate by lazy {
        val options = BitmapFactory.Options().apply { inMutable = true }
        requireNotNull(BitmapFactory.decodeResource(resources, R.drawable.forged_tourer, options)).also { plate ->
            // Feather only the two outside curves, once on the private bitmap. The
            // original clip still enforces exact zero coverage beyond each curve.
            val canvas = Canvas(plate)
            canvas.scale(plate.width / 960f, plate.height / 360f)
            val fade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 22f
                strokeCap = Paint.Cap.ROUND
                maskFilter = android.graphics.BlurMaskFilter(8f, android.graphics.BlurMaskFilter.Blur.NORMAL)
                xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT)
            }
            canvas.drawPath(Path().apply {
                moveTo(960f, 247f)
                forgedRightCorner()
                moveTo(186f, 360f)
                forgedLeftCorner()
            }, fade)
        }
    }

    private fun Path.forgedRightCorner() = cubicTo(824f, 258f, 848f, 312f, 762f, 360f)
    private fun Path.forgedLeftCorner() = cubicTo(80f, 329f, 119f, 234f, 0f, 230f)

    private val forgedTrim by lazy { Path().apply {
        // Roll the lower corners away from provider credits and the sensor strip.
        moveTo(0f, 0f)
        lineTo(960f, 0f)
        lineTo(960f, 247f)
        forgedRightCorner()
        lineTo(186f, 360f)
        forgedLeftCorner()
        close()
        // Exclude even residual translucent pixels in the clear centre of the plate.
        addOval(RectF(370f, 89f, 616f, 292f), Path.Direction.CCW)
    } }

    private val forgedEdge by lazy {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.1f
            shader = LinearGradient(315f, 0f, 650f, 0f,
                intArrayOf(0xff827b70.toInt(), 0xffece4d7.toInt(), 0xff716e66.toInt(),
                    0xffbccd61.toInt(), 0xffeee4d2.toInt(), 0xff79756d.toInt()), null, Shader.TileMode.MIRROR)
        }
    }
    private val forgedCover by lazy { Path().apply {
        addRoundRect(RectF(772f, 117f, 832f, 177f), 4f, 4f, Path.Direction.CW)
    } }

    private fun forgedPanel(c: Canvas, left: Float, top: Float, right: Float, bottom: Float) {
        fill.color = 0xee090b0a.toInt()
        c.drawRoundRect(left, top, right, bottom, 10f, 10f, fill)
        c.drawRoundRect(left, top, right, bottom, 10f, 10f, forgedEdge)
    }

    private fun drawForgedCarbon(c: Canvas, w: Float, h: Float, showMusic: Boolean, showGuidance: Boolean) {
        val saved = c.save()
        c.scale(w / 960f, h / 360f)
        val trim = c.save()
        c.clipPath(forgedTrim)
        c.drawBitmap(forgedPlate, null, RectF(0f, 0f, 960f, 360f), art)
        c.restoreToCount(trim)
        val data = snapshot
        val lime = 0xffd5fc18.toInt()
        val ink = ClusterThemeStore.textColor(context, false) ?: theme.text
        fun label(value: String, x: Float, y: Float, size: Float, span: Float, shorten: Boolean = false) {
            type(size, ink, if (size > 40f) 700 else 500, Paint.Align.CENTER)
            val shown = if (shorten) fit(value, span) else value
            val measured = text.measureText(shown)
            if (measured > span) text.textSize *= span / measured
            text.style = Paint.Style.STROKE
            text.strokeWidth = if (size > 40f) 3f else 1.8f
            text.color = ProjectedTextFinish.edge(ink, false)
            c.drawText(shown, x, y, text)
            text.style = Paint.Style.FILL
            text.color = ink
            ProjectedTextFinish.draw(context, false, c, shown, x, y, text)
        }
        label(SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(luxuryWallClockMillis())), 214f, 28f, 19f, 110f)
        data?.outsideTempC?.takeIf { it in -60f..80f }?.let {
            label("${it.roundToInt()}°C", 320f, 28f, 18f, 70f)
        }
        data?.speedKph?.takeIf { it in 0f..400f }?.let {
            label(it.roundToInt().toString(), 137f, 149f, 84f, 147f)
            label("km/h", 245f, 141f, 19f, 60f)
        }
        fill.shader = null
        if (data?.batteryCurrentA?.let { it in -1000f..1000f } == true) {
            kwNow()?.takeIf(Float::isFinite)?.let {
                label(GwmAndroidAutoClusterView.formatKw(it), 164f, 181f, 15f, 112f)
                fill.color = lime
                c.drawRect(65f, 175f, 101f, 177f, fill)
                c.drawRect(227f, 175f, 263f, 177f, fill)
            }
        }
        data?.fuelPercent?.takeIf { it in 0f..100f }?.let {
            drawPump(c, 71f, 204f, 15f)
            label("${it.roundToInt()}%", 111f, 218f, 16f, 46f)
            fill.color = 0xff414443.toInt()
            c.drawRoundRect(142f, 210f, 242f, 216f, 3f, 3f, fill)
            fill.color = lime
            if (it > 0f) c.drawRoundRect(142f, 210f, 142f + it, 216f, 3f, 3f, fill)
        }
        data?.rangeKm?.takeIf { it in 0f..3000f }?.let {
            label("${it.roundToInt()} km", 146f, 242f, 16f, 98f)
        }
        StandardClusterVehicleReadouts.formatOdometer(data?.odometerKm)?.let {
            label(it, 152f, 267f, 14f, 129f)
        }
        if (showMusic) {
            val cover = music.artwork?.takeUnless { it.isRecycled }
            if (cover != null) {
                val layer = c.save()
                c.clipPath(forgedCover)
                c.drawBitmap(cover, null, RectF(772f, 117f, 832f, 177f), art)
                c.restoreToCount(layer)
                c.drawPath(forgedCover, forgedEdge)
            }
            val centre = if (cover == null) 858f else 891f
            val span = if (cover == null) 166f else 102f
            music.info.title?.let { label(it, centre, 142f, 17f, span, true) }
            music.info.artist?.let { label(it, centre, 163f, 14f, span, true) }
            if ((music.info.elapsedMillis ?: -1L) >= 0) progress()?.let {
                fill.color = 0xff535353.toInt()
                c.drawRect(758f, 196f, 936f, 199f, fill)
                val thumb = 758f + 178f * it
                fill.color = lime
                c.drawRect(758f, 196f, thumb, 199f, fill)
                fill.color = Color.WHITE
                c.drawCircle(thumb, 197.5f, 3.5f, fill)
                music.info.durationMillis?.takeIf { duration -> duration > 0L }?.let { duration ->
                    fun clock(ms: Long) = "%d:%02d".format(Locale.getDefault(), ms / 60000L, ms / 1000L % 60L)
                    label(clock((it.toDouble() * duration).toLong()), 776f, 218f, 12f, 54f)
                    label(clock(duration), 913f, 218f, 12f, 54f)
                }
            }
        }
        guidance?.takeIf { showGuidance }?.let { next ->
            if (next.distanceMeters >= 0 || nineRoad(next).isNotBlank()) {
                forgedPanel(c, 390f, 62f, 650f, 104f)
                val glyph = RectF(405f, 69f, 433f, 97f)
                val image = turnImage?.takeUnless { it.isRecycled || NavDemo.active }
                if (image != null) c.drawBitmap(image, null, glyph, art) else nineArrow(c, next, glyph, lime)
                if (next.distanceMeters >= 0) label(distanceLabel(next.distanceMeters), 478f, 89f, 18f, 75f)
                label(nineRoad(next), 579f, 88f, 14f, 113f, true)
            }
            val trip = journeyParts(next).toMutableList()
            if ((next.arrivalEpochSeconds ?: 0L) <= 0L) next.arrivalText?.takeIf(String::isNotBlank)?.let(trip::add)
            if (trip.isNotEmpty()) {
                forgedPanel(c, 315f, 276f, 645f, 309f)
                val span = 308f / trip.size
                trip.forEachIndexed { index, part ->
                    label(part, 326f + (index + .5f) * span, 298f, 14f, span - 6f, true)
                }
            }
        }
        c.restoreToCount(saved)
    }

    private fun drawForgedTouring(canvas: Canvas, w: Float, h: Float, showMusic: Boolean, showGuidance: Boolean) {
        val map = theme.projectionWindow
        val fits = preview || attachedMapWindow == map
        if (theme.id == ClusterThemes.FORGED_TOURING) {
            if (fits) drawForgedCarbon(canvas, w, h, showMusic, showGuidance)
            return
        }
        val bounds = map.pixels(width,height)
        if (fits) {
            fill.shader = LinearGradient(0f,0f,0f,h,0xff323c3f.toInt(),0xff0b1116.toInt(),Shader.TileMode.CLAMP)
            canvas.drawRect(0f,0f,bounds.left.toFloat(),h,fill)
            canvas.drawRect(bounds.left.toFloat(),0f,w,bounds.top.toFloat(),fill)
            canvas.drawRect(bounds.left.toFloat(),bounds.bottom.toFloat(),w,h,fill)
            fill.shader = null
            line.shader = null; line.strokeWidth = .002f*h; line.color = 0xff78858a.toInt()
            canvas.drawLine(bounds.left.toFloat(),bounds.top-line.strokeWidth,w,bounds.top-line.strokeWidth,line)
            canvas.drawLine(bounds.left.toFloat(),bounds.bottom+line.strokeWidth,w,bounds.bottom+line.strokeWidth,line)
        }
        val data = snapshot
        val save = canvas.save()
        // Compress the original machined housing into its left bay without painting into the map.
        canvas.clipRect(0f,0f,bounds.left.toFloat(),h)
        canvas.scale(.925f,1f)
        ForgedTouringInstrument.draw(canvas,width,height,data?.speedKph,data?.rangeKm,kwNow(),
            ClusterThemeStore.projectedTextColor(context, theme.text))
        canvas.restoreToCount(save)
        if (!fits) return
        // Compact real-data row above the lower factory indicators. Unknown readings are absent.
        val footer = listOfNotNull(
            data?.fuelPercent?.takeIf { it.isFinite() && it in 0f..100f }?.let { "${it.roundToInt()}% fuel" },
            data?.odometerKm?.takeIf { it.isFinite() && it >= 0f }?.let {
                "ODO ${NumberFormat.getIntegerInstance().format(it.roundToInt())} km"
            },
        )
        if (footer.isNotEmpty()) {
            val top = .684f * h
            fill.shader = LinearGradient(0f, top, 0f, .743f * h,
                0xff283134.toInt(), 0xff121a1d.toInt(), Shader.TileMode.CLAMP)
            canvas.drawRoundRect(.068f * w, top, .223f * w, .743f * h, .012f * h, .012f * h, fill)
            fill.shader = null
            line.shader = null; line.color = 0xff57646a.toInt(); line.strokeWidth = .002f * h
            canvas.drawLine(.078f * w, top, .212f * w, top, line)
            studioFuel(canvas, footer.joinToString("  ·  "), .146f * w, .723f * h, .026f * h,
                theme.secondary, width = .146f * w, align = Paint.Align.CENTER)
        }
        val next = guidance?.takeIf { showGuidance && it.icon != 0 }
        if (next != null) {
            val bay = RectF(.613f*w,.801f*h,.785f*w,.956f*h)
            val size = .058f*h
            nineArrow(canvas,next,RectF(bay.left,bay.top,bay.left+size,bay.top+size),theme.accent)
            val tx = bay.left+size+.012f*w
            val room = bay.right-tx
            if (next.distanceMeters >= 0) studioText(canvas,distanceLabel(next.distanceMeters),tx,.847f*h,
                .037f*h,weight=700,width=room)
            val road = nineRoad(next)
            if (road.isNotBlank()) studioText(canvas,road,tx,.885f*h,.03f*h,width=room)
            journeyLine(next)?.let { studioText(canvas,it,bay.left,.928f*h,.026f*h,
                theme.secondary,width=bay.width()) }
        }
        if (showMusic && (!music.info.title.isNullOrBlank() || !music.info.artist.isNullOrBlank())) {
            val dock = Path().apply {
                moveTo(.788f*w,.97f*h)
                lineTo(.806f*w,.808f*h)
                quadTo(.81f*w,.796f*h,.822f*w,.796f*h)
                lineTo(.989f*w,.796f*h)
                lineTo(.989f*w,.97f*h)
                close()
            }
            fill.shader = LinearGradient(0f,.795f*h,0f,.97f*h,0xff313b3e.toInt(),0xff11191c.toInt(),Shader.TileMode.CLAMP)
            canvas.drawPath(dock,fill)
            fill.shader = null
            line.shader = null; line.color = 0xff5b686c.toInt(); line.strokeWidth = .0025f*h
            canvas.drawPath(dock,line)
            val mediaBox = RectF(.815f*w,.821f*h,.978f*w,.947f*h)
            studioMusic(canvas,mediaBox,large = false,wave = false)
        }
    }

    // Studio layouts deliberately share only data helpers, not their instrument geometry.
    // All use already-tested negotiated windows; no full-width video is cropped into a split.
    private fun studioPanel(canvas: Canvas, w: Float, h: Float, centre: Boolean = false) {
        fill.shader = null; fill.color = Color.rgb(Color.red(theme.surface), Color.green(theme.surface), Color.blue(theme.surface))
        if (centre) {
            canvas.drawRect(0f, 0f, .25f * w, h, fill)
            canvas.drawRect(.75f * w, 0f, w, h, fill)
        } else canvas.drawRect(0f, 0f, .5f * w, h, fill)
    }

    private fun studioText(canvas: Canvas, value: String, x: Float, y: Float, size: Float,
        color: Int = theme.text, weight: Int = 500, width: Float = Float.MAX_VALUE,
        align: Paint.Align = Paint.Align.LEFT) {
        type(size, color, weight, align)
        ProjectedTextFinish.draw(context, false, canvas, fit(value, width), x, y, text)
    }

    /** Shared real fuel/odometer row below the H7's immovable telltales. */
    private fun studioFooter(canvas: Canvas, w: Float, h: Float, centre: Boolean = false) {
        val data = snapshot
        val readings=listOfNotNull(data?.fuelPercent?.let { "${it.roundToInt()}%" },data?.rangeKm?.let { "${it.roundToInt()} km" })
        if(readings.isNotEmpty()) {
            drawPump(canvas, .024f*w,.935f*h,.028f*h)
            studioText(canvas,readings.joinToString("  "),.046f*w,.962f*h,.027f*h,width=(if(centre) .19f else .21f)*w)
        }
        data?.odometerKm?.let {
            val odo=NumberFormat.getIntegerInstance().format(it.roundToInt())
            studioText(canvas,"ODO  $odo km",(if(centre) .975f else .438f)*w,.962f*h,.024f*h,theme.secondary,width=.18f*w,align=Paint.Align.RIGHT)
        }
    }

    /** Bipolar power: only the side of zero matching the signed battery reading is lit. */
    private fun studioFlow(canvas: Canvas, box: RectF, segments: Boolean) {
        val kw = kwNow()
        val f = kw?.let { (it / GwmAndroidAutoClusterView.BATTERY_FULL_SCALE_KW).coerceIn(-1f, 1f) }
        val mid = box.centerX()
        fill.shader = null
        if (segments) {
            val count = 36
            val step = box.width() / count
            for (i in 0 until count) {
                val position = (i + .5f) / count * 2f - 1f
                val lit = f != null && if (f >= 0f) position > 0f && position <= f else position < 0f && position >= f
                fill.color = if (lit) { if (position < 0f) theme.charge else theme.accent } else withAlpha(theme.text, 35)
                canvas.drawRect(box.left + i * step, box.top, box.left + (i + .72f) * step, box.bottom, fill)
            }
        } else {
            fill.color = withAlpha(theme.text, 35); canvas.drawRoundRect(box, box.height() / 2f, box.height() / 2f, fill)
            f?.let {
                fill.color = kwColor(kw)
                val end = mid + box.width() / 2f * it
                canvas.drawRoundRect(RectF(minOf(mid, end), box.top, maxOf(mid, end), box.bottom), box.height() / 2f, box.height() / 2f, fill)
            }
        }
        fill.color = theme.text
        canvas.drawRect(mid - height / 720f, box.top - 3f * height / 720f, mid + height / 720f, box.bottom + 3f * height / 720f, fill)
    }

    /** Artwork is centre-cropped, never stretched. The empty state has no invented playback data. */
    private fun studioAlbum(canvas: Canvas, box: RectF, radius: Float) {
        val bitmap = music.artwork?.takeUnless(Bitmap::isRecycled)
        canvas.save()
        val clip = Path().apply { addRoundRect(box, radius, radius, Path.Direction.CW) }
        canvas.clipPath(clip)
        fill.shader = null; fill.color = withAlpha(theme.accent, 35); canvas.drawRect(box, fill)
        if (bitmap != null) {
            val scale = maxOf(box.width() / bitmap.width, box.height() / bitmap.height)
            val bw = bitmap.width * scale
            val bh = bitmap.height * scale
            canvas.drawBitmap(bitmap, null, RectF(box.centerX() - bw / 2f, box.centerY() - bh / 2f,
                box.centerX() + bw / 2f, box.centerY() + bh / 2f), art)
        } else {
            studioText(canvas, "♪", box.centerX(), box.centerY() + box.height() * .16f,
                box.height() * .55f, theme.accent, align = Paint.Align.CENTER)
        }
        canvas.restore()
    }

    private fun studioMusic(canvas: Canvas, box: RectF, large: Boolean, wave: Boolean = true) {
        noteMusic(box)
        val h = height.toFloat()
        val side = minOf(box.height(), box.width() * (if (large) .48f else .25f))
        studioAlbum(canvas, RectF(box.left, box.top, box.left + side, box.top + side), .014f * h)
        val x = box.left + side + .025f * h
        val tw = (box.right - x).coerceAtLeast(1f)
        val title = music.info.title?.takeIf { it.isNotBlank() } ?: ""
        studioText(canvas, title, x, box.top + side * .38f, minOf((if (large) .043f else .034f) * h, side * .30f),
            weight = 700, width = tw)
        music.info.artist?.takeIf { it.isNotBlank() }?.let {
            studioText(canvas, it, x, box.top + side * .70f, minOf(.027f * h, side * .23f), theme.secondary, width = tw)
        }
        progress()?.let { done ->
            val y = box.top + side * .88f + .0035f * h
            if (wave) wavyProgress(canvas, x, box.right, y, done)
            else if (box.right > x) {
                line.shader = null; line.strokeWidth = .005f * h
                line.color = withAlpha(theme.text, 58)
                canvas.drawLine(x, y, box.right, y, line)
                line.color = theme.accent
                if (done > 0f) canvas.drawLine(x, y, x + (box.right - x) * done, y, line)
            }
        }
    }

    private fun studioRpm(canvas: Canvas, box: RectF) {
        val rpm = snapshot?.engineRpm
        val h = height.toFloat()
        studioText(canvas, "ENGINE RPM", box.left, box.top, .018f * h, theme.secondary)
        studioText(canvas, rpm?.roundToInt()?.toString() ?: "—", box.right, box.top,
            .024f * h, theme.text, align = Paint.Align.RIGHT)
        val step = box.width() / 30
        fill.shader = null
        for (i in 0 until 30) {
            fill.color = if (rpm != null && (i + .5f) / 30 <= (rpm / 6000f).coerceIn(0f, 1f)) theme.accent else withAlpha(theme.text, 30)
            canvas.drawRect(box.left + i * step, box.top + .016f * h,
                box.left + (i + .76f) * step, box.bottom, fill)
        }
    }

    private fun drawHybridSport(canvas: Canvas, w: Float, h: Float, showMusic: Boolean) {
        studioPanel(canvas, w, h)
        val s = h / 720f
        // A clipped shoulder and vertical speed ladder give this its own silhouette.
        val shoulder = Path().apply {
            moveTo(.025f * w, .15f * h); lineTo(.465f * w, .15f * h)
            lineTo(.435f * w, .60f * h); lineTo(.025f * w, .60f * h); close()
        }
        fill.color = withAlpha(theme.accent, 15); canvas.drawPath(shoulder, fill)
        line.shader = null; line.strokeWidth = 2f * s; line.color = theme.edge; canvas.drawPath(shoulder, line)
        val speed = snapshot?.speedKph
        for (i in 0..10) {
            val y = (.20f + i * .032f) * h
            line.color = if (speed != null && speed >= (10 - i) * 20) theme.accent else withAlpha(theme.text, 45)
            line.strokeWidth = 3f * s; canvas.drawLine(.038f * w, y, .053f * w, y, line)
        }
        studioText(canvas, speed?.roundToInt()?.toString() ?: "—", .078f * w, .475f * h, .28f * h, weight = 800)
        studioText(canvas, "km/h", .335f * w, .475f * h, .032f * h, theme.secondary)
        studioText(canvas, "BATTERY FLOW", .065f * w, .565f * h, .022f * h, theme.secondary)
        val kw = kwNow()
        studioText(canvas, kw?.let { GwmAndroidAutoClusterView.formatKw(it) } ?: "—", .435f * w,
            .565f * h, .032f * h, kwColor(kw), align = Paint.Align.RIGHT)
        studioFlow(canvas, RectF(.065f * w, .61f * h, .435f * w, .635f * h), true)
        studioText(canvas, "CHARGE", .065f * w, .675f * h, .018f * h, theme.charge)
        studioText(canvas, "DRAW", .435f * w, .675f * h, .018f * h, theme.accent, align = Paint.Align.RIGHT)
        if (showMusic) studioMusic(canvas, RectF(.065f * w, .705f * h, .435f * w, .795f * h), false)
        studioRpm(canvas, RectF(.065f * w, .125f * h, .435f * w, .16f * h))
        drawHeader(canvas, w, h)
        studioFooter(canvas, w, h)
    }

    private fun drawVaporwaveStereo(canvas: Canvas, w: Float, h: Float, showMusic: Boolean) {
        studioPanel(canvas, w, h)
        val s = h / 720f
        // Flat LCD cells and a cassette deck, with no analogue gauges or sport geometry.
        studioRpm(canvas, RectF(.035f * w, .135f * h, .465f * w, .17f * h))
        val speedBox = RectF(.035f * w, .19f * h, .255f * w, .49f * h)
        panel(canvas, speedBox, .012f * h)
        segmentDigits(canvas, snapshot?.speedKph?.roundToInt()?.toString() ?: "—", .14f * w, .20f * h, .22f * h)
        studioText(canvas, "km/h", .14f * w, .475f * h, .025f * h, theme.secondary, align = Paint.Align.CENTER)
        studioText(canvas, "BATTERY FLOW", .28f * w, .205f * h, .020f * h, theme.secondary)
        studioText(canvas, kwNow()?.let { GwmAndroidAutoClusterView.formatKw(it) } ?: "—", .28f * w,
            .28f * h, .037f * h, kwColor(kwNow()))
        studioFlow(canvas, RectF(.28f * w, .33f * h, .465f * w, .36f * h), true)
        studioText(canvas, "CHG / DRAW", .28f * w, .415f * h, .019f * h, theme.charge)
        val deck = RectF(.035f * w, .53f * h, .465f * w, .79f * h)
        panel(canvas, deck, .018f * h)
        if (showMusic) studioMusic(canvas, RectF(deck.left + .018f * w, deck.top + .025f * h,
            deck.right - .018f * w, deck.bottom - .025f * h), false)
        line.color = theme.accent; line.strokeWidth = 2f * s; line.shader = null
        canvas.drawLine(.035f * w, .815f * h, .465f * w, .815f * h, line)
        drawHeader(canvas, w, h)
        studioFooter(canvas, w, h)
    }

    private fun drawMusicLounge(canvas: Canvas, w: Float, h: Float, showMusic: Boolean) {
        studioPanel(canvas, w, h)
        // Speed stays prominent while album art is the main lower-panel feature.
        studioText(canvas, snapshot?.speedKph?.roundToInt()?.toString() ?: "—", .035f * w,
            .31f * h, .18f * h, weight = 300)
        studioText(canvas, "km/h", .20f * w, .30f * h, .028f * h, theme.secondary)
        studioText(canvas, kwNow()?.let { GwmAndroidAutoClusterView.formatKw(it) } ?: "—",
            .465f * w, .24f * h, .037f * h, kwColor(kwNow()), align = Paint.Align.RIGHT)
        studioText(canvas, "BATTERY FLOW", .465f * w, .295f * h, .018f * h, theme.secondary, align = Paint.Align.RIGHT)
        if (showMusic) studioMusic(canvas, RectF(.035f * w, .375f * h, .465f * w, .78f * h), true)
        drawHeader(canvas, w, h)
        studioFooter(canvas, w, h)
    }

    private fun isConceptLayout() = isOpenLayout() || theme.layout in setOf(ClusterTheme.Layout.TURBINE_LUXURY,
        ClusterTheme.Layout.PERFORMANCE_COCKPIT, ClusterTheme.Layout.MUSIC_PANORAMA, ClusterTheme.Layout.DAYLIGHT_FUTURE,
        ClusterTheme.Layout.SMOKED_GLASS, ClusterTheme.Layout.AURUM_TOUR, ClusterTheme.Layout.WOODLAND_RETREAT)

    private fun conceptHeader(canvas: Canvas, w: Float, h: Float, tempX: Float = .025f) {
        snapshot?.outsideTempC?.let { studioText(canvas, "${it.roundToInt()}°C", tempX*w,.075f*h,.033f*h,weight=400) }
        studioText(canvas,SimpleDateFormat("h:mm a",Locale.getDefault()).format(Date()),.975f*w,.075f*h,.033f*h,
            weight=400,align=Paint.Align.RIGHT)
    }

    /** Thin concentric metal rings, curved turbine vanes, calibrated ticks and a live needle. */
    private fun conceptDial(canvas: Canvas, cx: Float, cy: Float, r: Float, value: Float?, maximum: Float,
                            turbine: Boolean = false, labelOffset: Float = 0f, thousands: Boolean = false) {
        // A solid bevel with opposing reflections gives the dial an actual metal rim.
        fill.shader=null;fill.color=Color.argb(100,0,0,0)
        canvas.drawCircle(cx,cy+r*.018f,r*1.015f,fill)
        fill.alpha=255;fill.shader=LinearGradient(cx-r,cy-r,cx+r,cy+r,
            intArrayOf(Color.rgb(37,45,52),Color.rgb(227,231,227),Color.rgb(98,107,111),Color.rgb(238,237,225),Color.rgb(44,53,60)),
            floatArrayOf(0f,.23f,.46f,.70f,1f),Shader.TileMode.CLAMP)
        canvas.drawCircle(cx,cy,r,fill)
        fill.alpha=255;fill.shader=LinearGradient(cx-r,cy+r,cx+r,cy-r,
            Color.rgb(22,29,35),Color.rgb(136,145,148),Shader.TileMode.CLAMP)
        canvas.drawCircle(cx,cy,r*.958f,fill)
        fill.alpha=255;fill.shader=RadialGradient(cx,cy-r*.22f,r,
            intArrayOf(Color.rgb(21,29,36),Color.rgb(10,17,23),Color.rgb(3,7,12)),
            floatArrayOf(0f,.76f,1f),Shader.TileMode.CLAMP)
        canvas.drawCircle(cx,cy,r*.939f,fill);fill.shader=null
        line.color=Color.argb(170,224,229,226);line.strokeWidth=r*.003f
        canvas.drawCircle(cx,cy,r*.986f,line)
        line.color=Color.argb(160,3,8,13);canvas.drawCircle(cx,cy,r*.946f,line)
        if(turbine) for(i in 0 until 40) {
            val a=i*Math.PI/20
            fun x(t:Double,f:Float)=cx+(cos(t)*r*f).toFloat()
            fun y(t:Double,f:Float)=cy+(sin(t)*r*f).toFloat()
            val vane=Path().apply {
                moveTo(x(a,.37f),y(a,.37f))
                cubicTo(x(a-.08,.60f),y(a-.08,.60f),x(a+.13,.85f),y(a+.13,.85f),x(a+.22,.94f),y(a+.22,.94f))
                lineTo(x(a+.255,.94f),y(a+.255,.94f))
                cubicTo(x(a+.12,.79f),y(a+.12,.79f),x(a+.02,.56f),y(a+.02,.56f),x(a+.03,.37f),y(a+.03,.37f));close()
            }
            fill.alpha=255;fill.shader=LinearGradient(x(a,.37f),y(a,.37f),x(a+.22,.94f),y(a+.22,.94f),
                Color.rgb(7,12,20),Color.rgb(46,59,73),Shader.TileMode.CLAMP)
            canvas.drawPath(vane,fill);fill.shader=null
        }
        for(i in 0..40) {
            val angle=Math.toRadians(140.0+i*6.5);val major=i%5==0
            line.color=if(thousands && i>=35) Color.rgb(244,70,65) else if(major) theme.text else withAlpha(theme.text,100)
            line.strokeWidth=r*(if(major) .012f else .004f)
            val inside=if(major) .84f else .89f
            canvas.drawLine(cx+(cos(angle)*r*inside).toFloat(),cy+(sin(angle)*r*inside).toFloat(),
                cx+(cos(angle)*r*.935).toFloat(),cy+(sin(angle)*r*.935).toFloat(),line)
            if(major) {
                val n=(maximum*i/40+labelOffset)/(if(thousands) 1000f else 1f)
                studioText(canvas,n.roundToInt().toString(),cx+(cos(angle)*r*.73).toFloat(),
                    cy+(sin(angle)*r*.73).toFloat()+r*.035f,r*.105f,weight=400,align=Paint.Align.CENTER)
            }
        }
        value?.let {
            val angle=Math.toRadians(140.0+(it/maximum).coerceIn(0f,1f)*260)
            line.color=withAlpha(theme.accent,35);line.strokeWidth=r*.055f
            canvas.drawLine(cx,cy,cx+(cos(angle)*r*.82).toFloat(),cy+(sin(angle)*r*.82).toFloat(),line)
            line.color=theme.accent;line.strokeWidth=r*.014f
            canvas.drawLine(cx,cy,cx+(cos(angle)*r*.82).toFloat(),cy+(sin(angle)*r*.82).toFloat(),line)
        }
        fill.alpha=255;fill.shader=RadialGradient(cx-r*.015f,cy-r*.015f,r*.055f,Color.rgb(211,218,224),Color.rgb(34,43,54),Shader.TileMode.CLAMP)
        canvas.drawCircle(cx,cy,r*.055f,fill);fill.shader=null
    }

    private fun drawTurbineLuxury(canvas:Canvas,w:Float,h:Float) {
        fill.alpha=255;fill.shader=LinearGradient(0f,0f,.53f*w,0f,intArrayOf(Color.argb(250,3,12,20),Color.argb(225,3,12,20),Color.TRANSPARENT),floatArrayOf(0f,.70f,1f),Shader.TileMode.CLAMP)
        canvas.drawRect(0f,0f,.53f*w,h,fill);fill.shader=null
        // Smaller turbine sits behind the large speedometer, opening the right-hand map.
        conceptDial(canvas,.355f*w,.47f*h,.285f*h,kwNow()?.let{it+60f},120f,true,-60f)
        studioText(canvas,kwNow()?.let{GwmAndroidAutoClusterView.formatKw(it)} ?: "",.397f*w,.51f*h,.038f*h,align=Paint.Align.CENTER)
        conceptDial(canvas,.175f*w,.46f*h,.425f*h,snapshot?.speedKph,240f)
        fill.alpha=255;fill.shader=RadialGradient(.175f*w,.42f*h,.22f*h,Color.rgb(19,54,73),Color.rgb(2,12,20),Shader.TileMode.CLAMP)
        canvas.drawCircle(.175f*w,.46f*h,.22f*h,fill);fill.shader=null
        line.color=Color.rgb(105,172,195);line.strokeWidth=.004f*h
        canvas.drawCircle(.175f*w,.46f*h,.22f*h,line)
        studioText(canvas,snapshot?.speedKph?.roundToInt()?.toString() ?: "",.175f*w,.51f*h,.16f*h,weight=400,align=Paint.Align.CENTER)
        studioText(canvas,"km/h",.175f*w,.58f*h,.03f*h,theme.secondary,align=Paint.Align.CENTER)
        conceptHeader(canvas,w,h);studioFooter(canvas,w,h,true)
    }

    /** Off-centre tachometer leaves the map car and its upcoming route unobstructed. */
    private fun drawPerformanceCockpit(canvas:Canvas,w:Float,h:Float) {
        val cx=.19f*w;val cy=.43f*h;val r=.31f*h
        fill.alpha=255;fill.shader=RadialGradient(cx,cy,r*1.15f,Color.argb(250,6,9,13),Color.TRANSPARENT,Shader.TileMode.CLAMP)
        canvas.drawCircle(cx,cy,r*1.15f,fill);fill.shader=null
        conceptDial(canvas,cx,cy,r,snapshot?.engineRpm,8000f,thousands=true)
        // The centre displays road speed; the surrounding calibrated scale is engine RPM.
        fill.alpha=255;fill.shader=RadialGradient(cx,cy-r*.15f,r*.51f,Color.rgb(35,37,40),Color.rgb(5,8,12),Shader.TileMode.CLAMP)
        canvas.drawCircle(cx,cy,r*.51f,fill);fill.shader=null
        line.color=withAlpha(theme.accent,190);line.strokeWidth=.003f*h;canvas.drawCircle(cx,cy,r*.51f,line)
        studioText(canvas,snapshot?.speedKph?.roundToInt()?.toString() ?: "",cx,.48f*h,.145f*h,weight=400,align=Paint.Align.CENTER)
        studioText(canvas,"km/h",cx,.54f*h,.03f*h,theme.secondary,align=Paint.Align.CENTER)
        studioText(canvas,"×1000",cx,.305f*h,.023f*h,theme.secondary,align=Paint.Align.CENTER)
        studioText(canvas,kwNow()?.let{GwmAndroidAutoClusterView.formatKw(it)} ?: "",cx,.675f*h,.033f*h,kwColor(kwNow()),align=Paint.Align.CENTER)
        studioFlow(canvas,RectF(.065f*w,.77f*h,.315f*w,.79f*h),true)
        openMusic(canvas,RectF(.69f*w,.27f*h,.975f*w,.445f*h))
        conceptHeader(canvas,w,h);drawOpenFooter(canvas,w,h)
    }

    private val loungeScenery: Bitmap? by lazy {
        runCatching { context.assets.open("cluster-themes/midnight-fjord.png").use { BitmapFactory.decodeStream(it) } }.getOrNull()
    }

    private fun drawMusicPanorama(canvas:Canvas,w:Float,h:Float) {
        fill.alpha=255;fill.shader=LinearGradient(0f,0f,.65f*w,h,Color.rgb(6,26,33),Color.rgb(3,12,19),Shader.TileMode.CLAMP)
        canvas.drawRect(0f,0f,.62f*w,h,fill);fill.shader=null
        loungeScenery?.takeUnless { it.isRecycled }?.let { scenery ->
            canvas.save()
            canvas.clipRect(0f,0f,.62f*w,h)
            val scale=maxOf(.62f*w/scenery.width,h/scenery.height)
            val bw=scenery.width*scale;val bh=scenery.height*scale
            canvas.drawBitmap(scenery,null,RectF(.31f*w-bw/2f,h/2f-bh/2f,.31f*w+bw/2f,h/2f+bh/2f),art)
            fill.alpha=255;fill.shader=LinearGradient(0f,0f,.62f*w,0f,Color.argb(60,2,15,22),Color.argb(185,2,15,22),Shader.TileMode.CLAMP)
            canvas.drawRect(0f,0f,.62f*w,h,fill);fill.shader=null
            canvas.restore()
        }
        fill.alpha=255;fill.shader=RadialGradient(.38f*w,.42f*h,.50f*h,withAlpha(theme.accent,30),Color.TRANSPARENT,Shader.TileMode.CLAMP)
        canvas.drawRect(0f,0f,.62f*w,h,fill);fill.shader=null
        // Album and speed float independently over the landscape, rather than a left sidebar.
        val sx=.42f*w;val sy=.43f*h;val sr=.25f*h
        line.color=Color.argb(45,217,234,238);line.strokeWidth=.005f*h
        canvas.drawArc(RectF(sx-sr,sy-sr,sx+sr,sy+sr),135f,270f,false,line)
        snapshot?.speedKph?.let { speed ->
            line.color=withAlpha(theme.accent,160);line.strokeWidth=.008f*h
            canvas.drawArc(RectF(sx-sr,sy-sr,sx+sr,sy+sr),135f,270f*(speed/240f).coerceIn(0f,1f),false,line)
            studioText(canvas,speed.roundToInt().toString(),sx,.49f*h,.20f*h,weight=300,align=Paint.Align.CENTER)
            studioText(canvas,"km/h",sx,.56f*h,.03f*h,theme.secondary,align=Paint.Align.CENTER)
        }
        if ((preview || AirPlayPersistence.loadGwmMusicCard(context)) && (music.artwork != null || !music.info.title.isNullOrBlank())) {
        val album=RectF(.045f*w,.19f*h,.205f*w,.615f*h)
        materialPanel(canvas,RectF(album.left-.006f*w,album.top-.016f*h,album.right+.006f*w,.82f*h),.025f*h)
        studioAlbum(canvas,album,.018f*h)
        val x=.045f*w;val right=.205f*w
        music.info.title?.takeIf{it.isNotBlank()}?.let{studioText(canvas,it,x,.685f*h,.037f*h,weight=400,width=right-x)}
        music.info.artist?.takeIf{it.isNotBlank()}?.let{studioText(canvas,it,x,.737f*h,.027f*h,theme.secondary,width=right-x)}
        progress()?.let{fraction ->
            wavyProgress(canvas,x,right,.7785f*h,fraction)
        }
        }
        studioFlow(canvas,RectF(.33f*w,.59f*h,.51f*w,.605f*h),false)
        kwNow()?.let{studioText(canvas,GwmAndroidAutoClusterView.formatKw(it),sx,.65f*h,.034f*h,theme.accent,align=Paint.Align.CENTER)}
        conceptHeader(canvas,w,h);drawOpenFooter(canvas,w,h)
    }

    private fun drawDaylightFuture(canvas:Canvas,w:Float,h:Float) {
        val night=theme.id.endsWith("daylight-dusk")
        val pearlHigh=if(night) Color.rgb(66,81,94) else Color.WHITE
        val pearlMid=if(night) Color.rgb(31,45,58) else Color.rgb(243,244,240)
        val pearlLow=if(night) Color.rgb(12,23,34) else Color.rgb(185,193,191)
        // A continuous pearl instrument shell. The right side remains an open live map.
        val shell=Path().apply {
            moveTo(0f,0f);lineTo(.36f*w,0f)
            cubicTo(.46f*w,.06f*h,.44f*w,.18f*h,.40f*w,.26f*h)
            cubicTo(.35f*w,.37f*h,.45f*w,.61f*h,.43f*w,.78f*h)
            cubicTo(.41f*w,.92f*h,.37f*w,h,.32f*w,h)
            lineTo(0f,h);close()
        }
        canvas.save();canvas.translate(.006f*h,.012f*h)
        fill.color=Color.argb(90,22,30,32);canvas.drawPath(shell,fill);canvas.restore()
        fill.alpha=255;fill.shader=LinearGradient(0f,0f,.39f*w,h,intArrayOf(pearlHigh,pearlMid,pearlHigh,pearlLow),null,Shader.TileMode.CLAMP)
        canvas.drawPath(shell,fill);fill.shader=null
        line.color=pearlHigh;line.strokeWidth=.004f*h;canvas.drawPath(shell,line)
        val cx=.215f*w;val cy=.49f*h;val r=.40f*h
        for(i in 0..5) {
            line.alpha=255;line.shader=LinearGradient(cx-r,cy-r,cx+r,cy+r,intArrayOf(pearlHigh,pearlLow,pearlHigh,pearlMid),null,Shader.TileMode.CLAMP)
            line.strokeWidth=.012f*h
            canvas.drawOval(RectF(cx-r+i*.012f*h,cy-r+i*.012f*h,cx+r-i*.012f*h,cy+r-i*.012f*h),line)
        };line.shader=null
        fill.alpha=255;fill.shader=RadialGradient(cx-.08f*h,cy-.13f*h,r*.83f,intArrayOf(pearlHigh,pearlMid,pearlLow),null,Shader.TileMode.CLAMP)
        canvas.drawCircle(cx,cy,r*.81f,fill);fill.shader=null
        line.color=Color.rgb(100,174,167);line.strokeWidth=.014f*h
        canvas.drawArc(RectF(cx-r*.90f,cy-r*.90f,cx+r*.90f,cy+r*.90f),115f,235f,false,line)
        line.color=Color.rgb(215,195,154)
        canvas.drawArc(RectF(cx-r*.90f,cy-r*.90f,cx+r*.90f,cy+r*.90f),-8f,85f,false,line)
        studioText(canvas,snapshot?.speedKph?.roundToInt()?.toString() ?: "",cx,.53f*h,.22f*h,weight=300,align=Paint.Align.CENTER)
        studioText(canvas,"km/h",cx,.60f*h,.034f*h,theme.secondary,align=Paint.Align.CENTER)
        // Pale surrounds keep the clock and odometer legible over a dark phone map.
        val header=Path().apply{moveTo(.36f*w,0f);lineTo(.68f*w,0f);quadTo(.65f*w,.12f*h,.60f*w,.12f*h);lineTo(.44f*w,.12f*h);quadTo(.39f*w,.12f*h,.36f*w,0f);close()}
        fill.alpha=255;fill.shader=LinearGradient(0f,0f,0f,.12f*h,pearlHigh,pearlMid,Shader.TileMode.CLAMP)
        canvas.drawPath(header,fill);fill.shader=null
        line.color=pearlHigh;line.strokeWidth=.003f*h;canvas.drawPath(header,line)
        snapshot?.outsideTempC?.let{studioText(canvas,"${it.roundToInt()}°C",.435f*w,.075f*h,.032f*h,align=Paint.Align.CENTER)}
        studioText(canvas,SimpleDateFormat("h:mm a",Locale.getDefault()).format(Date()),.59f*w,.075f*h,.032f*h,align=Paint.Align.CENTER)
        fill.color=pearlMid;canvas.drawRoundRect(RectF(.79f*w,.918f*h,.99f*w,.985f*h),.025f*h,.025f*h,fill)
        studioFooter(canvas,w,h,true)
    }

    // ---- Open-map collection ---------------------------------------------------------------

    private fun isOpenLayout() = theme.layout in setOf(ClusterTheme.Layout.AURORA_OPEN,
        ClusterTheme.Layout.HORIZON_RIBBON,ClusterTheme.Layout.ORBIT_GLASS,ClusterTheme.Layout.NIGHTFALL_AUDIO)

    private fun openEdge(canvas:Canvas,box:RectF,radius:Float) {
        line.alpha=255;line.shader=LinearGradient(box.left,box.top,box.right,box.bottom,
            if(theme.layout==ClusterTheme.Layout.AURORA_OPEN) intArrayOf(theme.charge,Color.rgb(123,108,255),theme.accent)
            else intArrayOf(withAlpha(theme.text,170),withAlpha(theme.accent,180),withAlpha(theme.text,55)),null,Shader.TileMode.CLAMP)
        line.strokeWidth=.0025f*height;canvas.drawRoundRect(box,radius,radius,line);line.shader=null
    }

    private fun openPlate(canvas:Canvas,box:RectF,radius:Float) {
        fill.alpha=255;fill.shader=LinearGradient(box.left,box.top,box.right,box.bottom,
            Color.argb(248,16,26,43),Color.argb(252,4,10,24),Shader.TileMode.CLAMP)
        canvas.drawRoundRect(box,radius,radius,fill);fill.shader=null
        openEdge(canvas,box,radius)
    }

    /** Always opaque and large enough for the H7; never rely on the phone map for contrast. */
    private fun drawOpenFooter(canvas:Canvas,w:Float,h:Float) {
        val data=snapshot
        val fuel=listOfNotNull(data?.fuelPercent?.let{"${it.roundToInt()}%"},data?.rangeKm?.let{"${it.roundToInt()} km"})
        if(theme.layout==ClusterTheme.Layout.AURORA_OPEN && data!=null)
            drawBottomRow(canvas,w,h,data,showOdometer=false)
        else if(fuel.isNotEmpty()) {
            val box=RectF(.028f*w,.923f*h,.265f*w,.985f*h)
            openPlate(canvas,box,.031f*h)
            drawPump(canvas,.040f*w,.941f*h,.027f*h)
            studioText(canvas,fuel.joinToString("   "),.064f*w,.966f*h,.031f*h,Color.rgb(238,244,252),width=.188f*w)
        }
        data?.odometerKm?.let {
            val box=RectF(.80f*w,.91f*h,.985f*w,.985f*h)
            fill.shader=null;fill.color=Color.rgb(4,10,22);canvas.drawRoundRect(box,.035f*h,.035f*h,fill)
            openEdge(canvas,box,.035f*h)
            studioText(canvas,NumberFormat.getIntegerInstance().format(it.roundToInt())+" km",.968f*w,.962f*h,
                .035f*h,Color.rgb(244,247,255),weight=500,width=.16f*w,align=Paint.Align.RIGHT)
        }
    }

    private fun openMusic(canvas:Canvas,box:RectF,large:Boolean=false,plate:Boolean=true,scale:Float=1f) {
        noteMusic(box)
        if(!(preview || AirPlayPersistence.loadGwmMusicCard(context))) return
        if(music.info.title.isNullOrBlank() && music.artwork==null) return
        if(plate) openPlate(canvas,box,.025f*height)
        val h=height.toFloat();val inset=.018f*h
        val side=minOf(box.height()-2*inset,box.width()*.28f)
        studioAlbum(canvas,RectF(box.left+inset,box.top+inset,box.left+inset+side,box.top+inset+side),.012f*h)
        val x=box.left+side+2*inset;val right=box.right-inset;val available=right-x
        music.info.title?.takeIf{it.isNotBlank()}?.let{studioText(canvas,it,x,box.top+box.height()*.34f,
            (if(large) .047f else .037f)*h*scale,weight=500,width=available)}
        music.info.artist?.takeIf{it.isNotBlank()}?.let{studioText(canvas,it,x,box.top+box.height()*.61f,
            (if(large) .034f else .027f)*h*scale,theme.secondary,width=available)}
        progress()?.let { done ->
            wavyProgress(canvas,x,right,box.top+box.height()*.79f+.003f*h,done)
        }
    }

    private fun drawAuroraOpen(canvas:Canvas,w:Float,h:Float) {
        drawHeader(canvas,w,h)
        snapshot?.speedKph?.let{drawSpeed(canvas,w,h,it)}
        drawFlow(canvas,w,h,smoothAmps)
        // Aurora: the turn card owns the guidance band above the music plate, so the plate fills
        // the column left beneath it and its type scales with the plate rather than the small-card size.
        val musicTop = .29f*h
        val musicHeight = .28f*h
        openMusic(canvas,RectF(.695f*w,musicTop,.975f*w,musicTop+musicHeight),large=true,scale=musicHeight/(.225f*h))
        drawOpenFooter(canvas,w,h)
    }

    private fun drawHorizonRibbon(canvas:Canvas,w:Float,h:Float) {
        // Machined ribbon tapers into transparency; it never becomes a sidebar.
        val blade=Path().apply{moveTo(0f,.17f*h);lineTo(.24f*w,.17f*h);quadTo(.27f*w,.17f*h,.29f*w,.25f*h);lineTo(.36f*w,.33f*h);lineTo(0f,.33f*h);close()}
        fill.alpha=255;fill.shader=LinearGradient(0f,.17f*h,0f,.33f*h,
            intArrayOf(Color.rgb(122,138,149),Color.rgb(27,42,55),Color.rgb(7,18,30),Color.rgb(100,125,140)),null,Shader.TileMode.CLAMP)
        canvas.drawPath(blade,fill);fill.shader=null
        line.color=withAlpha(theme.accent,210);line.strokeWidth=.003f*h;canvas.drawPath(blade,line)
        snapshot?.speedKph?.let{studioText(canvas,it.roundToInt().toString(),.18f*w,.305f*h,.135f*h,weight=300,align=Paint.Align.CENTER)
            studioText(canvas,"km/h",.25f*w,.296f*h,.029f*h,theme.secondary)}
        studioFlow(canvas,RectF(.065f*w,.38f*h,.28f*w,.391f*h),false)
        kwNow()?.let{studioText(canvas,GwmAndroidAutoClusterView.formatKw(it),.28f*w,.435f*h,.030f*h,theme.secondary,align=Paint.Align.RIGHT)}
        openMusic(canvas,RectF(.69f*w,.28f*h,.975f*w,.455f*h),plate=false)
        conceptHeader(canvas,w,h);drawOpenFooter(canvas,w,h)
    }

    private fun drawOrbitGlass(canvas:Canvas,w:Float,h:Float) {
        val cx=.035f*w;val cy=.46f*h;val r=.39f*h
        // Two open edge arcs. The face and the rest of the map stay fully transparent.
        for(i in 0..1) {
            val rr=r-i*.044f*h
            line.alpha=255;line.shader=LinearGradient(0f,cy-r,rr,cy+r,theme.accent,theme.charge,Shader.TileMode.CLAMP)
            line.strokeWidth=(if(i==0) .011f else .004f)*h
            canvas.drawArc(RectF(cx-rr,cy-rr,cx+rr,cy+rr),-88f,230f,false,line);line.shader=null
        }
        for(i in 0..30) {
            val a=Math.toRadians(-88.0+i*230.0/30);val rr=r-.018f*h
            line.color=withAlpha(theme.text,if(i%5==0) 190 else 80);line.strokeWidth=.0015f*h
            canvas.drawLine(cx+(cos(a)*rr).toFloat(),cy+(sin(a)*rr).toFloat(),cx+(cos(a)*(rr-.012f*h)).toFloat(),cy+(sin(a)*(rr-.012f*h)).toFloat(),line)
        }
        val sx=.115f*w
        fill.alpha=255;fill.shader=RadialGradient(sx,.45f*h,.20f*h,Color.argb(220,3,13,22),Color.TRANSPARENT,Shader.TileMode.CLAMP)
        canvas.drawCircle(sx,.45f*h,.20f*h,fill);fill.shader=null
        snapshot?.speedKph?.let {studioText(canvas,it.roundToInt().toString(),sx,.49f*h,.155f*h,weight=300,align=Paint.Align.CENTER)
            studioText(canvas,"km/h",sx,.55f*h,.031f*h,theme.secondary,align=Paint.Align.CENTER)}
        studioFlow(canvas,RectF(.07f*w,.61f*h,.20f*w,.621f*h),false)
        kwNow()?.let{studioText(canvas,GwmAndroidAutoClusterView.formatKw(it),sx,.67f*h,.031f*h,theme.accent,align=Paint.Align.CENTER)}
        openMusic(canvas,RectF(.205f*w,.16f*h,.455f*w,.295f*h))
        conceptHeader(canvas,w,h,tempX=.34f);drawOpenFooter(canvas,w,h)
    }

    private fun drawNightfallAudio(canvas:Canvas,w:Float,h:Float) {
        // Only a narrow sky-coloured wash at the top; the actual map remains the background.
        fill.alpha=255;fill.shader=LinearGradient(0f,0f,0f,.20f*h,Color.argb(125,41,26,58),Color.TRANSPARENT,Shader.TileMode.CLAMP)
        canvas.drawRect(0f,0f,w,.20f*h,fill);fill.shader=null
        openMusic(canvas,RectF(.04f*w,.20f*h,.39f*w,.40f*h),large=true,plate=false)
        val x=.245f*w;val y=.62f*h;val r=.18f*h
        fill.alpha=255;fill.shader=RadialGradient(x,y,r,Color.argb(230,7,10,25),Color.TRANSPARENT,Shader.TileMode.CLAMP)
        canvas.drawCircle(x,y,r,fill);fill.shader=null
        snapshot?.speedKph?.let{studioText(canvas,it.roundToInt().toString(),x,.655f*h,.15f*h,weight=300,align=Paint.Align.CENTER)
            studioText(canvas,"km/h",x+.075f*w,.65f*h,.031f*h,theme.secondary)}
        line.color=withAlpha(theme.text,70);line.strokeWidth=.003f*h
        val arc=RectF(x-r,y-r*.50f,x+r,y+r*.50f)
        canvas.drawArc(arc,20f,140f,false,line)
        kwNow()?.let {
            line.color=if(it<0) theme.charge else theme.accent;line.strokeWidth=.006f*h
            val fraction=(kotlin.math.abs(it)/GwmAndroidAutoClusterView.BATTERY_FULL_SCALE_KW).coerceIn(0f,1f)
            canvas.drawArc(arc,90f,if(it<0) fraction*70f else -fraction*70f,false,line)
            studioText(canvas,GwmAndroidAutoClusterView.formatKw(it),x,.79f*h,.030f*h,theme.secondary,align=Paint.Align.CENTER)
        }
        conceptHeader(canvas,w,h);drawOpenFooter(canvas,w,h)
    }

    private fun drawOpenDirections(canvas:Canvas,w:Float,h:Float,next:ClusterTurnGuidance,box:RectF) {
        val vertical=theme.layout==ClusterTheme.Layout.ORBIT_GLASS
        val ribbon=theme.layout==ClusterTheme.Layout.HORIZON_RIBBON || theme.layout==ClusterTheme.Layout.NIGHTFALL_AUDIO
        val radius=if(vertical) .055f*h else if(ribbon) .045f*h else .025f*h
        openPlate(canvas,box,radius)
        val side=if(vertical) .095f*h else .09f*h
        val ax=if(vertical) box.centerX()-side/2 else box.left+.025f*h
        val ay=box.top+.024f*h
        val icon=if(next.icon in HudRoundaboutGlyph.ICONS){roundabout.exitNumber=next.roundaboutExit;roundabout.setTint(theme.accent);roundabout}
            else ContextCompat.getDrawable(context,clusterTurnGlyphRes(next.icon))?.mutate()?.apply{setTint(theme.accent)}
        icon?.setBounds(ax.toInt(),ay.toInt(),(ax+side).toInt(),(ay+side).toInt());icon?.draw(canvas)
        val tx=if(vertical) box.centerX() else ax+side+.025f*h
        val available=if(vertical) box.width()-.04f*h else box.right-tx-.025f*h
        val alignment=if(vertical) Paint.Align.CENTER else Paint.Align.LEFT
        val baseline=if(vertical) ay+side+.065f*h else ay+.043f*h
        studioText(canvas,distanceLabel(next.distanceMeters),tx,baseline,.052f*h,weight=500,width=available,align=alignment)
        val road=next.road.ifBlank{if(next.roundaboutExit in 1..9) context.getString(R.string.turn_card_exit,next.roundaboutExit) else ""}
        if(road.isNotBlank()) studioText(canvas,road,tx,baseline+.054f*h,.040f*h,width=available,align=alignment)
        journeyLine(next)?.let{journey ->
            if(vertical) journey.split("  ·  ").forEachIndexed{i,part ->
                studioText(canvas,part,box.centerX(),box.bottom-(.105f-i*.039f)*h,.027f*h,theme.secondary,width=box.width()-.04f*h,align=Paint.Align.CENTER)
            } else {
                // A hairline and a little more air separate the journey row from the turn, so the
                // guidance card reads as one hierarchy instead of three loose lines.
                line.color=withAlpha(theme.text,42);line.strokeWidth=maxOf(1f,.0014f*h)
                canvas.drawLine(box.left+.025f*h,box.bottom-.058f*h,box.right-.025f*h,box.bottom-.058f*h,line)
                studioText(canvas,journey,box.left+.025f*h,box.bottom-.020f*h,.027f*h,theme.secondary,width=box.width()-.05f*h)
            }
        }
    }

    // ---- Atelier themes: material-led instruments, each with a distinct navigation surface ----

    private var atelierBase: Bitmap? = null
    private var atelierSize = 0L
    private val forestScenery: Bitmap? by lazy {
        runCatching { context.assets.open("cluster-themes/woodland-dawn.png").use { BitmapFactory.decodeStream(it) } }.getOrNull()
    }

    private val forestAfterglowScenery: Bitmap? by lazy {
        runCatching { context.assets.open("cluster-themes/woodland-afterglow.webp").use { BitmapFactory.decodeStream(it) } }.getOrNull()
    }

    /** Static craftwork is cached; vehicle and guidance updates never repaint the texture. */
    private fun atelierBackdrop(canvas: Canvas, w: Float, h: Float, draw: (Canvas) -> Unit) {
        val key = (w.toLong() shl 32) or h.toLong()
        if (atelierBase == null || atelierSize != key) {
            atelierBase?.recycle()
            atelierBase = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }
            atelierSize = key
        }
        atelierBase?.let { canvas.drawBitmap(it, 0f, 0f, art) }
    }

    private fun materialPanel(canvas: Canvas, box: RectF, radius: Float, light: Boolean = false, gold: Boolean = false) {
        val d = height * .004f
        fill.alpha=255;fill.shader= null; fill.color = Color.argb(85, 0, 0, 0)
        canvas.drawRoundRect(RectF(box.left-d, box.top+d, box.right+d, box.bottom+3*d), radius+d, radius+d, fill)
        fill.alpha=255;fill.shader=LinearGradient(box.left, box.top, box.right, box.bottom,
            if (light) intArrayOf(Color.rgb(255,255,245),Color.rgb(228,230,209),Color.rgb(199,208,186))
            else intArrayOf(Color.argb(245,67,83,94),Color.argb(247,18,27,33),Color.argb(250,4,9,14)),
            null,Shader.TileMode.CLAMP)
        canvas.drawRoundRect(box,radius,radius,fill);fill.shader=null
        line.alpha=255;line.shader=LinearGradient(box.left,box.top,box.right,box.bottom,
            if(gold) intArrayOf(Color.rgb(244,225,164),Color.rgb(105,88,46),Color.rgb(222,199,143))
            else intArrayOf(Color.argb(220,231,246,246),Color.argb(60,117,150,157),Color.argb(160,166,192,194)),null,Shader.TileMode.CLAMP)
        line.strokeWidth=height*.0025f;canvas.drawRoundRect(box,radius,radius,line);line.shader=null
        // An angled reflection, clipped into the surface rather than another floating rectangle.
        canvas.save();val clip=Path().apply{addRoundRect(box,radius,radius,Path.Direction.CW)};canvas.clipPath(clip)
        val gloss=Path().apply{moveTo(box.left,box.top);lineTo(box.left+box.width()*.68f,box.top);lineTo(box.left+box.width()*.42f,box.bottom);lineTo(box.left,box.bottom);close()}
        fill.alpha=255;fill.shader=LinearGradient(0f,box.top,0f,box.bottom,Color.argb(if(light) 100 else 30,255,255,255),Color.TRANSPARENT,Shader.TileMode.CLAMP)
        canvas.drawPath(gloss,fill);fill.shader=null;canvas.restore()
    }

    private fun atelierHeader(canvas: Canvas,w:Float,h:Float) {
        val p=Path().apply{moveTo(.37f*w,0f);lineTo(.63f*w,0f);lineTo(.61f*w,.10f*h);quadTo(.607f*w,.118f*h,.59f*w,.118f*h);lineTo(.41f*w,.118f*h);quadTo(.393f*w,.118f*h,.39f*w,.10f*h);close()}
        fill.alpha=255;fill.shader=LinearGradient(0f,0f,0f,.12f*h,Color.argb(235,96,111,116),Color.argb(245,16,25,31),Shader.TileMode.CLAMP)
        canvas.drawPath(p,fill);fill.shader=null
        line.color=withAlpha(theme.accent,140);line.strokeWidth=.002f*h;canvas.drawPath(p,line)
        // The actual gear letter is the H7's own layer, in the centre of this surround.
        snapshot?.outsideTempC?.let{studioText(canvas,"${it.roundToInt()}°C",.428f*w,.073f*h,.033f*h,Color.rgb(235,240,238),align=Paint.Align.CENTER)}
        studioText(canvas,SimpleDateFormat("h:mm a",Locale.getDefault()).format(Date(luxuryWallClockMillis())),.57f*w,.073f*h,.033f*h,Color.rgb(235,240,238),align=Paint.Align.CENTER)
    }

    private fun atelierMusic(canvas:Canvas,box:RectF) {
        noteMusic(box)
        if (!(preview || AirPlayPersistence.loadGwmMusicCard(context))) return
        if (music.info.title.isNullOrBlank() && music.artwork == null) return
        studioMusic(canvas,box,false)
    }

    private fun drawSmokedGlass(canvas:Canvas,w:Float,h:Float) {
        atelierBackdrop(canvas,w,h) { base ->
            materialPanel(base,RectF(.018f*w,.05f*h,.345f*w,.985f*h),.035f*h)
            // Long swept bezels around a pair of deep, independently lit energy wells.
            for(right in listOf(false,true)) {
                val x=if(right) .292f*w else .070f*w
                val sign=if(right) -1f else 1f
                val well=Path().apply{moveTo(x-sign*.016f*w,.20f*h);lineTo(x+sign*.008f*w,.23f*h);lineTo(x+sign*.018f*w,.54f*h);quadTo(x+sign*.005f*w,.59f*h,x-sign*.005f*w,.57f*h);close()}
                fill.alpha=255;fill.shader=LinearGradient(x,.20f*h,x+sign*.02f*w,.59f*h,Color.rgb(52,66,70),Color.rgb(1,9,14),Shader.TileMode.CLAMP)
                base.drawPath(well,fill);fill.shader=null
                line.color=withAlpha(if(right) theme.charge else theme.accent,120);line.strokeWidth=.002f*h;base.drawPath(well,line)
            }
            materialPanel(base,RectF(.06f*w,.68f*h,.314f*w,.83f*h),.019f*h)
        }
        val power=kwNow()
        for(right in listOf(false,true)) for(i in 0 until 14) {
            val x=if(right) .292f*w else .070f*w
            val sign=if(right) -1f else 1f
            val fraction=power?.let{(if(right) -it else it).coerceAtLeast(0f)/GwmAndroidAutoClusterView.BATTERY_FULL_SCALE_KW}
            val lit=fraction!=null && i/14f<fraction
            val y=.54f*h-i*.021f*h
            val skew=(13-i)*.0006f*w*sign
            fill.alpha=255;fill.shader=LinearGradient(x-.012f*w,y,x+.012f*w,y,if(lit) (if(right) theme.charge else theme.accent) else Color.rgb(36,53,60),if(lit) Color.rgb(241,244,218) else Color.rgb(17,31,38),Shader.TileMode.CLAMP)
            canvas.drawRoundRect(RectF(x-.012f*w+skew,y,x+.012f*w+skew,y+.014f*h),.002f*h,.002f*h,fill);fill.shader=null
        }
        studioText(canvas,snapshot?.speedKph?.roundToInt()?.toString() ?: "",.185f*w,.455f*h,.19f*h,weight=300,align=Paint.Align.CENTER)
        studioText(canvas,"km/h",.185f*w,.525f*h,.032f*h,theme.secondary,align=Paint.Align.CENTER)
        studioText(canvas,power?.let{GwmAndroidAutoClusterView.formatKw(it)} ?: "",.185f*w,.615f*h,.040f*h,theme.accent,align=Paint.Align.CENTER)
        atelierMusic(canvas,RectF(.07f*w,.695f*h,.305f*w,.815f*h))
        atelierHeader(canvas,w,h);studioFooter(canvas,w,h,true)
    }

    private fun drawAurumTour(canvas:Canvas,w:Float,h:Float) {
        val cx=.80f*w;val cy=.455f*h;val r=.43f*h
        atelierBackdrop(canvas,w,h) { base ->
            val shoulder=Path().apply{moveTo(w,0f);lineTo(.65f*w,0f);cubicTo(.62f*w,.25f*h,.61f*w,.70f*h,.67f*w,h);lineTo(w,h);close()}
            fill.alpha=255;fill.shader=LinearGradient(w,0f,.62f*w,h,Color.rgb(36,34,31),Color.rgb(3,5,8),Shader.TileMode.CLAMP)
            base.drawPath(shoulder,fill);fill.shader=null
            for(i in 0..5) {
                line.alpha=255;line.shader=LinearGradient(cx-r,cy-r,cx+r,cy+r,intArrayOf(Color.rgb(87,78,55),Color.rgb(248,231,181),Color.rgb(87,78,55),Color.rgb(209,187,128)),null,Shader.TileMode.CLAMP)
                line.strokeWidth=.007f*h;base.drawCircle(cx,cy,r-i*.008f*h,line)
            };line.shader=null
            fill.alpha=255;fill.shader=RadialGradient(cx,cy,r,Color.rgb(7,10,13),Color.rgb(38,35,29),Shader.TileMode.CLAMP)
            base.drawCircle(cx,cy,r*.88f,fill);fill.shader=null
            for(i in 0..100) {
                val a=Math.toRadians(135.0+i*2.7);val major=i%5==0
                line.color=if(major) theme.accent else withAlpha(theme.accent,100);line.strokeWidth=if(major) .0023f*h else .001f*h
                base.drawLine(cx+(cos(a)*r*.96f).toFloat(),cy+(sin(a)*r*.96f).toFloat(),cx+(cos(a)*r*(if(major) .89f else .93f)).toFloat(),cy+(sin(a)*r*(if(major) .89f else .93f)).toFloat(),line)
            }
            // Six radial satin facets catch the light around a dark floating hub.
            for(i in 0..5) {
                val a=Math.toRadians(i*60.0)
                val facet=Path().apply{moveTo(cx,cy);lineTo(cx+(cos(a)*r*.86).toFloat(),cy+(sin(a)*r*.86).toFloat());lineTo(cx+(cos(a+.45)*r*.86).toFloat(),cy+(sin(a+.45)*r*.86).toFloat());close()}
                fill.alpha=255;fill.shader=LinearGradient(cx,cy,cx+(cos(a)*r).toFloat(),cy+(sin(a)*r).toFloat(),Color.argb(0,235,215,163),Color.argb(40,235,215,163),Shader.TileMode.CLAMP)
                base.drawPath(facet,fill);fill.shader=null
            }
            for(i in 0..3) {
                line.alpha=255;line.shader=LinearGradient(cx-r,cy-r,cx+r,cy+r,Color.rgb(250,232,182),Color.rgb(74,66,46),Shader.TileMode.CLAMP)
                line.strokeWidth=.010f*h;base.drawCircle(cx,cy,r*(.54f-i*.028f),line)
            };line.shader=null
            fill.alpha=255;fill.shader=RadialGradient(cx,cy-r*.20f,r*.44f,Color.rgb(43,43,37),Color.rgb(5,8,11),Shader.TileMode.CLAMP)
            base.drawCircle(cx,cy,r*.43f,fill);fill.shader=null
        }
        // Separate signed arcs represent battery power, never the fuel percentage.
        val kw=kwNow()
        for(regen in listOf(false,true)) {
            val oval=RectF(cx-r*.75f,cy-r*.75f,cx+r*.75f,cy+r*.75f)
            val start=if(regen) 145f else -35f
            line.strokeWidth=.058f*h;line.color=Color.argb(70,131,117,81);canvas.drawArc(oval,start,70f,false,line)
            kw?.let {
                val f=(if(regen) -it else it).coerceAtLeast(0f)/GwmAndroidAutoClusterView.BATTERY_FULL_SCALE_KW
                line.alpha=255;line.shader=LinearGradient(cx-r,cy,cx+r,cy,Color.rgb(133,96,31),Color.rgb(255,221,133),Shader.TileMode.CLAMP)
                canvas.drawArc(oval,start,70f*f.coerceIn(0f,1f),false,line);line.shader=null
            }
        }
        studioText(canvas,snapshot?.speedKph?.roundToInt()?.toString() ?: "",cx,.50f*h,.15f*h,weight=300,align=Paint.Align.CENTER)
        studioText(canvas,"km/h",cx,.56f*h,.029f*h,theme.secondary,align=Paint.Align.CENTER)
        studioText(canvas,kw?.let{GwmAndroidAutoClusterView.formatKw(it)} ?: "",cx,.73f*h,.032f*h,theme.accent,align=Paint.Align.CENTER)
        atelierMusic(canvas,RectF(.06f*w,.71f*h,.30f*w,.82f*h))
        atelierHeader(canvas,w,h);studioFooter(canvas,w,h,true)
    }

    private fun leaf(canvas:Canvas,x:Float,y:Float,size:Float,angle:Float) {
        canvas.save();canvas.rotate(angle,x,y)
        val p=Path().apply{moveTo(x,y);cubicTo(x-size*.8f,y-size*.45f,x-size*.2f,y-size,x,y-size);cubicTo(x+size*.55f,y-size*.5f,x+size*.2f,y-size*.15f,x,y);close()}
        fill.alpha=255;fill.shader=LinearGradient(x-size,y-size,x+size,y,Color.rgb(191,193,106),Color.rgb(40,74,42),Shader.TileMode.CLAMP)
        canvas.drawPath(p,fill);fill.shader=null
        line.color=Color.argb(130,231,220,149);line.strokeWidth=size*.025f;canvas.drawLine(x,y,x,y-size*.84f,line);canvas.restore()
    }

    private fun legacyOdometerLabel(): String? =
        snapshot?.odometerKm?.takeIf { it.isFinite() && it >= 0f }
            ?.let { "ODO ${NumberFormat.getIntegerInstance().format(it.roundToInt())} km" }

    private fun drawWoodlandRetreat(canvas:Canvas,w:Float,h:Float) {
        val dusk=theme.id.endsWith("woodland-afterglow")
        atelierBackdrop(canvas,w,h) { base ->
            // Scenic left side; the phone owns the separate, correctly sized map on the right.
            fill.color=Color.rgb(22,47,32);base.drawRect(0f,0f,.54f*w,h,fill)
            (if (dusk) forestAfterglowScenery ?: forestScenery else forestScenery)?.let { scenery ->
                base.save();base.clipRect(0f,0f,.56f*w,h)
                val scale=maxOf(.56f*w/scenery.width,h/scenery.height);val bw=scenery.width*scale;val bh=scenery.height*scale
                base.drawBitmap(scenery,null,RectF(.28f*w-bw/2,h/2-bh/2,.28f*w+bw/2,h/2+bh/2),art);base.restore()
            }
            if(dusk && forestAfterglowScenery == null) {fill.shader=null;fill.color=Color.argb(135,2,10,5);base.drawRect(0f,0f,.56f*w,h,fill)}
            fill.alpha=255;fill.shader=LinearGradient(0f,.73f*h,0f,h,Color.TRANSPARENT,Color.argb(230,5,16,10),Shader.TileMode.CLAMP)
            base.drawRect(0f,.73f*h,.56f*w,h,fill);fill.shader=null
            val shell=Path().apply{moveTo(.065f*w,.59f*h);cubicTo(.035f*w,.32f*h,.10f*w,.12f*h,.21f*w,.14f*h);cubicTo(.30f*w,.11f*h,.40f*w,.22f*h,.39f*w,.40f*h);lineTo(.37f*w,.65f*h);lineTo(.10f*w,.68f*h);close()}
            base.save();base.translate(0f,.012f*h);fill.color=Color.argb(100,0,0,0);base.drawPath(shell,fill);base.restore()
            fill.alpha=255;fill.shader=LinearGradient(0f,.15f*h,0f,.68f*h,if(dusk) intArrayOf(Color.rgb(43,55,49),Color.rgb(24,36,32),Color.rgb(11,21,17)) else intArrayOf(Color.rgb(248,244,231),Color.rgb(231,227,211),Color.rgb(192,191,171)),null,Shader.TileMode.CLAMP)
            base.drawPath(shell,fill);fill.shader=null
            line.alpha=255;line.shader=LinearGradient(0f,.14f*h,0f,.68f*h,if(dusk) Color.rgb(205,179,132) else Color.rgb(222,198,151),Color.rgb(101,86,69),Shader.TileMode.CLAMP)
            line.strokeWidth=.0035f*h;base.drawPath(shell,line);line.shader=null
            for(right in listOf(false,true)) {
                val x=if(right) .35f*w else .09f*w
                fill.alpha=255;fill.shader=RadialGradient(x,.43f*h,.13f*h,Color.rgb(57,77,58),Color.rgb(19,35,29),Shader.TileMode.CLAMP)
                base.drawOval(RectF(x-.035f*w,.32f*h,x+.035f*w,.57f*h),fill);fill.shader=null
                leaf(base,x-.01f*w,.57f*h,.043f*h,if(right) 20f else -35f)
                leaf(base,x+.01f*w,.56f*h,.035f*h,if(right) -25f else 35f)
            }
            val timber=RectF(.085f*w,.64f*h,.405f*w,.855f*h)
            materialPanel(base,timber,.028f*h,!dusk,true)
            // Long flowing grain, always static, with enough contrast for live media text.
            base.save();val clip=Path().apply{addRoundRect(timber,.028f*h,.028f*h,Path.Direction.CW)};base.clipPath(clip)
            fill.alpha=255;fill.shader=LinearGradient(timber.left,timber.top,timber.right,timber.bottom,
                if(dusk) intArrayOf(Color.rgb(64,50,39),Color.rgb(43,33,27),Color.rgb(70,54,44)) else intArrayOf(Color.rgb(225,211,184),Color.rgb(209,191,155),Color.rgb(231,217,191)),null,Shader.TileMode.CLAMP)
            base.drawRect(RectF(timber.left+.003f*h,timber.top+.003f*h,timber.right-.003f*h,timber.bottom-.003f*h),fill);fill.shader=null
            for(i in 0..30) {
                val yy=timber.top+i*timber.height()/30
                val grain=Path().apply{moveTo(timber.left,yy);cubicTo(timber.left+timber.width()*.35f,yy-.01f*h,timber.left+timber.width()*.6f,yy+.012f*h,timber.right,yy)}
                line.color=Color.argb(if(i%3==0) 28 else 10,116,93,68);line.strokeWidth=if(i%3==0) .0013f*h else .0008f*h;base.drawPath(grain,line)
            };base.restore()
            leaf(base,.388f*w,.825f*h,.045f*h,40f)
        }
        studioText(canvas,snapshot?.speedKph?.roundToInt()?.toString() ?: "",.22f*w,.49f*h,.20f*h,weight=300,align=Paint.Align.CENTER)
        studioText(canvas,"km/h",.22f*w,.555f*h,.032f*h,theme.secondary,align=Paint.Align.CENTER)
        studioText(canvas,kwNow()?.let{GwmAndroidAutoClusterView.formatKw(it)} ?: "",.09f*w,.45f*h,.032f*h,Color.rgb(237,223,165),align=Paint.Align.CENTER)
        studioText(canvas,snapshot?.rangeKm?.roundToInt()?.toString() ?: "",.35f*w,.44f*h,.041f*h,Color.rgb(237,223,165),align=Paint.Align.CENTER)
        studioText(canvas,"km",.35f*w,.48f*h,.025f*h,Color.rgb(224,220,179),align=Paint.Align.CENTER)
        atelierMusic(canvas,RectF(.10f*w,.665f*h,.37f*w,.83f*h))
        atelierHeader(canvas,w,h)
        // Footer text has a dark forest floor behind it, independent of the pearl palette.
        val light=Color.rgb(228,236,215)
        snapshot?.fuelPercent?.let{studioText(canvas,"${it.roundToInt()}%",.045f*w,.965f*h,.027f*h,light)}
        // The phone owns the right-hand surface, including its trip card and credits.
        legacyOdometerLabel()?.let {
            studioText(canvas,it,.418f*w,.965f*h,.026f*h,light,width=.225f*w,align=Paint.Align.RIGHT)
        }
    }

    private fun drawAtelierDirections(canvas:Canvas,w:Float,h:Float,next:ClusterTurnGuidance,box:RectF) {
        val wood=theme.layout==ClusterTheme.Layout.WOODLAND_RETREAT
        val gold=theme.layout==ClusterTheme.Layout.AURUM_TOUR
        val radius=if(wood) .10f*h else .025f*h
        if(gold) {
            val p=Path().apply{moveTo(box.left+.035f*w,box.top);lineTo(box.right,box.top);lineTo(box.right,box.bottom);lineTo(box.left+.035f*w,box.bottom);lineTo(box.left,box.centerY());close()}
            canvas.save();canvas.translate(0f,.01f*h);fill.color=Color.argb(120,0,0,0);canvas.drawPath(p,fill);canvas.restore()
            fill.alpha=255;fill.shader=LinearGradient(box.left,box.top,box.right,box.bottom,Color.rgb(43,42,36),Color.rgb(4,8,12),Shader.TileMode.CLAMP);canvas.drawPath(p,fill);fill.shader=null
            line.alpha=255;line.shader=LinearGradient(box.left,box.top,box.right,box.bottom,Color.rgb(246,225,163),Color.rgb(100,89,62),Shader.TileMode.CLAMP)
            line.strokeWidth=.003f*h;canvas.drawPath(p,line);line.shader=null
        } else materialPanel(canvas,box,radius,wood && !theme.id.endsWith("woodland-afterglow"),wood)
        val pad=if(gold) .045f*w else .020f*w
        val side=.11f*h;val x=box.left+pad;val y=box.top+.045f*h
        val icon=if(next.icon in HudRoundaboutGlyph.ICONS) {roundabout.exitNumber=next.roundaboutExit;roundabout.setTint(theme.text);roundabout}
            else ContextCompat.getDrawable(context,clusterTurnGlyphRes(next.icon))?.mutate()?.apply{setTint(theme.text)}
        icon?.setBounds(x.toInt(),y.toInt(),(x+side).toInt(),(y+side).toInt());icon?.draw(canvas)
        val tx=x+side+.02f*h;val available=box.right-tx-.02f*w
        studioText(canvas,distanceLabel(next.distanceMeters),tx,y+.046f*h,.052f*h,weight=500,width=available)
        val road=next.road.ifBlank { if(next.roundaboutExit in 1..9) context.getString(R.string.turn_card_exit,next.roundaboutExit) else "" }
        if(road.isNotBlank()) studioText(canvas,road,tx,y+.105f*h,.037f*h,theme.accent,width=available)
        journeyLine(next)?.let{
            val divider=box.bottom-.068f*h
            line.color=withAlpha(theme.accent,80);line.strokeWidth=.0013f*h;canvas.drawLine(box.left+pad,divider,box.right-.02f*w,divider,line)
            studioText(canvas,it,box.left+pad,box.bottom-.025f*h,.027f*h,theme.secondary,width=box.width()-pad-.02f*w)
        }
    }

    // ---- Nine cluster concepts (Steve's concept sheet, Oct 2026) -----------------------------
    // Aurora+, Zen, Sport, Horizon, Float, Industrial, Vertical, Split and Stealth. Each draws its
    // own speed, fuel, music and directions over a full-width map, placed as on the sheet. Sizes
    // follow the panel height so shapes keep their proportions on the wider cluster.

    private val nineLayouts = setOf(ClusterTheme.Layout.AURORA_PLUS, ClusterTheme.Layout.ZEN, ClusterTheme.Layout.SPORT_ARC,
        ClusterTheme.Layout.HORIZON_BAR, ClusterTheme.Layout.FLOAT_CARDS, ClusterTheme.Layout.INDUSTRIAL,
        ClusterTheme.Layout.VERTICAL_STACK, ClusterTheme.Layout.SPLIT_BAR, ClusterTheme.Layout.STEALTH,
        ClusterTheme.Layout.ECLIPSE, ClusterTheme.Layout.FLOAT_GLASS, ClusterTheme.Layout.HORIZON_PLUS, ClusterTheme.Layout.PRISM,
        ClusterTheme.Layout.OVAL_FRAME, ClusterTheme.Layout.DUAL_DIAL, ClusterTheme.Layout.WIDE_HORIZON, ClusterTheme.Layout.ELONGATED,
        ClusterTheme.Layout.SIG_AURORA_EVO, ClusterTheme.Layout.SIG_ONYX, ClusterTheme.Layout.SIG_HORIZON, ClusterTheme.Layout.SIG_NEXUS, ClusterTheme.Layout.SIG_LUXE, ClusterTheme.Layout.SIG_TERRAIN, ClusterTheme.Layout.SIG_METRO, ClusterTheme.Layout.SIG_VELOCITY, ClusterTheme.Layout.SIG_SERENITY, ClusterTheme.Layout.SIG_NEBULA, ClusterTheme.Layout.SIG_CLASSIC, ClusterTheme.Layout.SIG_CRYSTAL, ClusterTheme.Layout.MAP_FOCUS, ClusterTheme.Layout.MAP_PANORAMIC, ClusterTheme.Layout.MAP_GLASS, ClusterTheme.Layout.MAP_TRIPLE_DIAL, ClusterTheme.Layout.MAP_COCKPIT, ClusterTheme.Layout.MAP_AURORA,
        ClusterTheme.Layout.SIG_FLOW, ClusterTheme.Layout.SIG_GALAXY, ClusterTheme.Layout.SIG_OPEN_ROAD, ClusterTheme.Layout.SIG_HYPERDRIVE, ClusterTheme.Layout.SIG_PLAY, ClusterTheme.Layout.SIG_ELITE, ClusterTheme.Layout.SIG_VISION, ClusterTheme.Layout.SIG_AERO, ClusterTheme.Layout.SIG_FACET)

    private fun isNine() = theme.layout in nineLayouts

    /** Directions for these layouts, on the same terms as every other theme. */
    private fun nineNav(): ClusterTurnGuidance? = guidance?.takeIf {
        it.icon != 0 && (connection == ClusterConnection.CARPLAY || preview || NavDemo.active || ClusterThemeStore.directionsCard(context))
    }

    private fun nineShowsMusic(showMusic: Boolean) = showMusic && (preview || !music.info.title.isNullOrBlank())

    private val ninePath = Path()

    /** Dark glass card with a fine edge, optionally glowing. */
    private fun nineGlass(canvas: Canvas, path: Path, top: Float, bottom: Float, edge: Int = withAlpha(theme.accent, 120),
                          glow: Boolean = false, alpha: Int = 222) {
        val s = height / 720f
        fill.color = Color.BLACK
        fill.shader = LinearGradient(0f, top, 0f, bottom, Color.argb(alpha, 16, 26, 44), Color.argb(alpha, 5, 10, 20), Shader.TileMode.CLAMP)
        canvas.drawPath(path, fill); fill.shader = null
        val join = line.strokeJoin
        line.shader = null; line.strokeJoin = Paint.Join.ROUND
        if (glow) { line.color = withAlpha(edge, 70); line.strokeWidth = 7f * s; canvas.drawPath(path, line) }
        line.color = edge; line.strokeWidth = 1.6f * s; canvas.drawPath(path, line)
        line.strokeJoin = join
    }

    private fun nineCard(canvas: Canvas, box: RectF, edge: Int = withAlpha(theme.accent, 120), glow: Boolean = false, radius: Float = .028f) {
        val r = radius * height
        ninePath.rewind(); ninePath.addRoundRect(box, r, r, Path.Direction.CW)
        nineGlass(canvas, ninePath, box.top, box.bottom, edge, glow)
    }

    /** Darkens the top and bottom of the map, where the header and footer sit. */
    private fun nineFrame(canvas: Canvas, w: Float, h: Float, top: Float = .17f, bottom: Float = .80f) {
        fill.color = Color.BLACK
        fill.shader = LinearGradient(0f, 0f, 0f, top * h, Color.argb(225, 4, 9, 18), Color.argb(0, 4, 9, 18), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, top * h, fill)
        fill.shader = LinearGradient(0f, bottom * h, 0f, h, Color.argb(0, 4, 9, 18), Color.argb(235, 4, 9, 18), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, bottom * h, w, h, fill); fill.shader = null
    }

    /** The shallow notch at the top centre of the frame, around the car's own gear letter. */
    private fun nineNotch(canvas: Canvas, w: Float, h: Float) {
        val s = h / 720f
        ninePath.rewind()
        ninePath.moveTo(.32f * w, 0f); ninePath.lineTo(.35f * w, .075f * h); ninePath.lineTo(.65f * w, .075f * h); ninePath.lineTo(.68f * w, 0f)
        fill.shader = null; fill.color = Color.argb(200, 4, 9, 18); canvas.drawPath(ninePath, fill)
        line.shader = null; line.color = withAlpha(theme.accent, 90); line.strokeWidth = 1.4f * s; canvas.drawPath(ninePath, line)
    }

    private fun nineHeader(canvas: Canvas, w: Float, h: Float, tempLeft: Boolean = true, timeCentre: Boolean = false) {
        val temp = snapshot?.outsideTempC?.let { "${it.roundToInt()}°C" }
        val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
        val y = .085f * h
        val size = .040f * h
        if (tempLeft) {
            temp?.let { studioText(canvas, it, .022f * w, y, size, weight = 500) }
            if (timeCentre) studioText(canvas, time, .5f * w, y, size, weight = 500, align = Paint.Align.CENTER)
            else studioText(canvas, time, .978f * w, y, size, weight = 500, align = Paint.Align.RIGHT)
        } else {
            studioText(canvas, time, .022f * w, y, size, weight = 500)
            temp?.let { studioText(canvas, it, .978f * w, y, size, weight = 500, align = Paint.Align.RIGHT) }
        }
    }

    private fun nineGear() = snapshot?.gear?.trim()?.take(1)?.uppercase().orEmpty()

    /** Speed, "km/h" and the gear letter stacked on [cx]. */
    private fun nineSpeed(canvas: Canvas, cx: Float, y: Float, size: Float, gear: Boolean = true) {
        val h = height.toFloat()
        studioText(canvas, snapshot?.speedKph?.roundToInt()?.toString() ?: "—", cx, y, size, weight = 600, align = Paint.Align.CENTER)
        studioText(canvas, "km/h", cx, y + size * .40f, size * .24f, theme.text, 400, align = Paint.Align.CENTER)
        // No gear letter: the car shows its own at the top centre.
    }

    /** Fuel as a pill gauge, its percentage in the fuel colour, then the range. Returns the end x. */
    private fun nineFuel(canvas: Canvas, x: Float, y: Float, size: Float, percent: Boolean = true, range: Boolean = true): Float {
        val s = height / 720f
        val data = snapshot
        val pw = size * 2.0f
        val ph = size * .78f
        val top = y - ph * .92f
        val box = RectF(x, top, x + pw, top + ph)
        line.shader = null; line.color = theme.charge; line.strokeWidth = 2f * s
        canvas.drawRoundRect(box, ph / 2f, ph / 2f, line)
        canvas.drawRect(box.right + 1.5f * s, top + ph * .3f, box.right + 4.5f * s, top + ph * .7f, fill.apply { shader = null; color = theme.charge })
        val f = (data?.fuelPercent ?: 0f).coerceIn(0f, 100f) / 100f
        val inner = RectF(box.left + 3f * s, box.top + 3f * s, box.left + 3f * s + (box.width() - 6f * s) * f, box.bottom - 3f * s)
        fill.shader = LinearGradient(inner.left, 0f, inner.right, 0f, withAlpha(theme.charge, 170), theme.charge, Shader.TileMode.CLAMP)
        if (f > 0f) canvas.drawRoundRect(inner, inner.height() / 2f, inner.height() / 2f, fill)
        fill.shader = null
        var end = box.right + size * .45f
        if (percent) {
            val t = data?.fuelPercent?.let { "${it.roundToInt()}%" } ?: "—"
            studioText(canvas, t, end, y, size, theme.charge, 500); type(size, theme.charge, 500); end += text.measureText(t) + size * 1.1f
        }
        if (range) {
            val t = data?.rangeKm?.let { "${it.roundToInt()} km" } ?: "— km"
            studioText(canvas, t, end, y, size * 1.08f, weight = 500); type(size * 1.08f, theme.text, 500); end += text.measureText(t)
        }
        return end
    }

    /** A dedicated layout slot; do not substitute trip or range for missing telemetry. */
    private fun drawImportedOdo(canvas: Canvas, w: Float, h: Float,
        left: Float, baseline: Float, width: Float, colour: Int) {
        StandardClusterVehicleReadouts.from(snapshot).odometer?.let {
            studioText(canvas,it,left*w,baseline*h,.028f*h,colour,width=width*w)
        }
    }

    private fun nineOdo(canvas: Canvas, right: Float, y: Float, size: Float) {
        val odo = snapshot?.odometerKm?.let { NumberFormat.getIntegerInstance().format(it.roundToInt()) } ?: return
        val value = "$odo km"
        studioText(canvas, value, right, y, size, weight = 500, align = Paint.Align.RIGHT)
        type(size, theme.text, 500); val vw = text.measureText(value)
        studioText(canvas, "ODO", right - vw - size * .6f, y, size * .62f, theme.secondary, 500, align = Paint.Align.RIGHT)
    }

    private fun nineRange(canvas: Canvas, x: Float, y: Float, size: Float, align: Paint.Align = Paint.Align.LEFT, pump: Boolean = false) {
        val t = snapshot?.rangeKm?.let { "${it.roundToInt()} km" } ?: "— km"
        studioText(canvas, t, x, y, size, weight = 500, align = align)
        if (pump) { type(size, theme.text, 500); drawPump(canvas, x - text.measureText(t) - size * 1.25f, y - size * .85f, size * .9f) }
    }

    /** Previous, play/pause and next, as on the car's own media controls. */
    private fun nineControls(canvas: Canvas, cx: Float, cy: Float, size: Float, gap: Float) {
        val s = height / 720f
        fill.shader = null; fill.color = theme.text
        fun triangle(x: Float, right: Boolean) {
            ninePath.rewind()
            if (right) { ninePath.moveTo(x - size * .45f, cy - size * .5f); ninePath.lineTo(x + size * .45f, cy); ninePath.lineTo(x - size * .45f, cy + size * .5f) }
            else { ninePath.moveTo(x + size * .45f, cy - size * .5f); ninePath.lineTo(x - size * .45f, cy); ninePath.lineTo(x + size * .45f, cy + size * .5f) }
            ninePath.close(); canvas.drawPath(ninePath, fill)
        }
        val bar = 2.6f * s
        triangle(cx - gap + size * .1f, false); canvas.drawRect(cx - gap - size * .5f, cy - size * .5f, cx - gap - size * .5f + bar, cy + size * .5f, fill)
        triangle(cx + gap - size * .1f, true); canvas.drawRect(cx + gap + size * .5f - bar, cy - size * .5f, cx + gap + size * .5f, cy + size * .5f, fill)
        if (music.info.playing || preview) {
            canvas.drawRect(cx - size * .38f, cy - size * .55f, cx - size * .1f, cy + size * .55f, fill)
            canvas.drawRect(cx + size * .1f, cy - size * .55f, cx + size * .38f, cy + size * .55f, fill)
        } else triangle(cx, true)
    }

    /** Album art on top, title, artist and controls centred below. */
    private fun nineMusicTall(canvas: Canvas, box: RectF, edge: Int = withAlpha(theme.accent, 120), glow: Boolean = false) {
        noteMusic(box)
        val h = height.toFloat()
        nineCard(canvas, box, edge, glow)
        val pad = box.width() * .12f
        val side = minOf(box.width() - 2f * pad, box.height() * .46f)
        val art = RectF(box.centerX() - side / 2f, box.top + box.height() * .07f, box.centerX() + side / 2f, box.top + box.height() * .07f + side)
        studioAlbum(canvas, art, .012f * h)
        val title = music.info.title?.takeIf { it.isNotBlank() } ?: "—"
        val ty = art.bottom + box.height() * .12f
        studioText(canvas, title, box.centerX(), ty, .036f * h, weight = 500, width = box.width() - .03f * h, align = Paint.Align.CENTER)
        music.info.artist?.takeIf { it.isNotBlank() }?.let {
            studioText(canvas, it, box.centerX(), ty + .045f * h, .028f * h, theme.secondary, width = box.width() - .03f * h, align = Paint.Align.CENTER)
        }
        nineControls(canvas, box.centerX(), box.bottom - box.height() * .11f, .032f * h, box.width() * .28f)
    }

    /** Album art on the left, title and artist beside it, controls under the text. */
    private fun nineMusicWide(canvas: Canvas, box: RectF, edge: Int = withAlpha(theme.accent, 120), glow: Boolean = false, inline: Boolean = false) {
        noteMusic(box)
        val h = height.toFloat()
        nineCard(canvas, box, edge, glow)
        val pad = box.height() * .14f
        val side = box.height() - 2f * pad
        studioAlbum(canvas, RectF(box.left + pad, box.top + pad, box.left + pad + side, box.top + pad + side), .01f * h)
        val tx = box.left + pad * 2f + side
        val controlsW = if (inline) .16f * h else 0f
        val tw = box.right - tx - pad - controlsW
        val title = music.info.title?.takeIf { it.isNotBlank() } ?: "—"
        val size = minOf(.036f * h, box.height() * .19f)
        val ty = if (inline) box.centerY() - size * .1f else box.top + box.height() * .32f
        studioText(canvas, title, tx, ty, size, weight = 500, width = tw)
        music.info.artist?.takeIf { it.isNotBlank() }?.let { studioText(canvas, it, tx, ty + size * 1.2f, size * .8f, theme.secondary, width = tw) }
        if (inline) nineControls(canvas, box.right - pad - controlsW / 2f, box.centerY(), size * .75f, controlsW * .36f)
        else nineControls(canvas, tx + (box.right - pad - tx) / 2f, box.bottom - box.height() * .22f, size * .85f, (box.right - pad - tx) * .3f)
    }

    private fun nineArrow(canvas: Canvas, next: ClusterTurnGuidance, box: RectF, colour: Int = theme.text) {
        val icon = if (next.icon in HudRoundaboutGlyph.ICONS) { roundabout.exitNumber = next.roundaboutExit; roundabout.setTint(colour); roundabout }
            else ContextCompat.getDrawable(context, clusterTurnGlyphRes(next.icon))?.mutate()?.apply { setTint(colour) }
        icon?.setBounds(box.left.toInt(), box.top.toInt(), box.right.toInt(), box.bottom.toInt()); icon?.draw(canvas)
    }

    /** Time left, distance left and the arrival clock, each only when the phone sent it. */
    private fun nineJourney(next: ClusterTurnGuidance): Triple<String?, String?, String?> {
        val time = next.remainingSeconds?.takeIf { it > 0 }?.let { seconds ->
            val hours = (seconds / 3600).toInt()
            val minutes = ((seconds % 3600) / 60).toInt()
            if (hours > 0) context.getString(R.string.turn_card_info_duration_hm, hours, minutes)
            else context.getString(R.string.turn_card_info_duration_m, minutes)
        }
        val km = next.remainingMeters?.takeIf { it > 0 }?.let { context.getString(R.string.turn_card_info_km, it / 1000f) }
        val clock = next.arrivalEpochSeconds?.takeIf { it > 0 }?.let { SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(it * 1000L)) }
        return Triple(time, km, clock)
    }

    private fun nineRoad(next: ClusterTurnGuidance) =
        next.road.ifBlank { if (next.roundaboutExit in 1..9) context.getString(R.string.turn_card_exit, next.roundaboutExit) else "" }

    /** How a nav card lays out the journey under the turn. */
    private enum class NineJourney { NONE, STACK, TIME_THEN_REST, TIME_AND_CLOCK }

    /**
     * Arrow and distance over the road name, then the journey under a divider. Everything scales to
     * the box, so a tall panel is filled rather than leaving the turn in its top corner.
     */
    private fun nineTurnContent(canvas: Canvas, box: RectF, next: ClusterTurnGuidance, journey: NineJourney, pad: Float, arrowColour: Int = theme.text) {
        val h = height.toFloat()
        val s = h / 720f
        val (time, km, clock) = nineJourney(next)
        val lines = when (journey) {
            NineJourney.NONE -> emptyList()
            NineJourney.STACK -> listOfNotNull(time, km, clock)
            NineJourney.TIME_THEN_REST -> listOfNotNull(time, listOfNotNull(km, clock).joinToString("  ·  ").ifBlank { null })
            NineJourney.TIME_AND_CLOCK -> listOfNotNull(time, clock)
        }
        val inner = box.height() - 2f * pad
        // The turn takes the whole box, or about 45 % of it when the journey sits underneath.
        val turnH = if (lines.isEmpty()) inner else inner * .45f
        val side = minOf(turnH * .82f, .15f * h, box.width() * .26f)
        val ax = box.left + pad
        val ay = box.top + pad + (turnH - side) / 2f
        nineArrow(canvas, next, RectF(ax, ay, ax + side, ay + side), arrowColour)
        val tx = ax + side + side * .3f
        val tw = box.right - tx - pad
        val big = side * .5f
        val road = nineRoad(next)
        val textTop = ay + side / 2f - (if (road.isNotBlank()) big * .55f else -big * .35f)
        studioText(canvas, distanceLabel(next.distanceMeters), tx, textTop, big, weight = 500, width = tw)
        if (road.isNotBlank()) studioText(canvas, road, tx, textTop + big * .95f, big * .62f, width = tw)
        if (lines.isEmpty()) return
        val dy = box.top + pad + turnH + pad * .3f
        line.shader = null; line.color = withAlpha(theme.text, 45); line.strokeWidth = 1.2f * s
        canvas.drawLine(box.left + pad, dy, box.right - pad, dy, line)
        val area = box.bottom - pad - dy
        val rowH = area / lines.size
        val size = minOf(rowH * .55f, big * .62f, .05f * h)
        lines.forEachIndexed { i, t ->
            studioText(canvas, t, box.left + pad, dy + rowH * i + rowH / 2f + size * .38f, size, weight = 500, width = box.width() - 2f * pad)
        }
    }

    // ---- directions never cover the music card ---------------------------------------------
    private val musicNow = ArrayList<RectF>(2)
    private val musicLast = ArrayList<RectF>(2)

    private fun noteMusic(box: RectF) { musicNow += RectF(box) }

    /**
     * Moves a directions card that would land on a music card: below it if there is room, else
     * above it, else beside it on the side with more space. The card keeps its size.
     */
    private fun clearOfMusic(box: RectF) {
        val h = height.toFloat(); val w = width.toFloat()
        val gap = .02f * h
        val music = (musicNow + musicLast).firstOrNull { RectF.intersects(it, box) } ?: return
        val bh = box.height(); val bw = box.width()
        when {
            music.bottom + gap + bh <= .87f * h -> box.offsetTo(box.left, music.bottom + gap)
            music.top - gap - bh >= .09f * h -> box.offsetTo(box.left, music.top - gap - bh)
            music.left > w - music.right -> box.offsetTo((music.left - gap - bw).coerceAtLeast(.02f * w), box.top)
            else -> box.offsetTo((music.right + gap).coerceAtMost(.98f * w - bw), box.top)
        }
    }

    private fun nineTurnCard(canvas: Canvas, box: RectF, next: ClusterTurnGuidance, journey: NineJourney = NineJourney.NONE,
                             edge: Int = withAlpha(theme.accent, 120), glow: Boolean = false) {
        clearOfMusic(box)
        nineCard(canvas, box, edge, glow)
        nineTurnContent(canvas, box, next, journey, .03f * height)
    }

    /** Arc gauge: dark track, lit sweep to the speed, segmented outer ring. */
    private fun nineRing(canvas: Canvas, cx: Float, cy: Float, r: Float, colours: IntArray, start: Float = 135f, sweep: Float = 270f,
                         maxKph: Float = 200f, ticks: Boolean = false) {
        val s = height / 720f
        val oval = RectF(cx - r, cy - r, cx + r, cy + r)
        fill.shader = RadialGradient(cx, cy, r, intArrayOf(Color.argb(245, 6, 12, 24), Color.argb(235, 3, 7, 15)), null, Shader.TileMode.CLAMP)
        fill.color = Color.BLACK; canvas.drawCircle(cx, cy, r * .9f, fill); fill.shader = null
        line.shader = null; line.strokeCap = Paint.Cap.BUTT
        line.color = Color.argb(150, 30, 44, 66); line.strokeWidth = r * .1f; canvas.drawArc(oval, start, sweep, false, line)
        val f = ((snapshot?.speedKph ?: 0f) / maxKph).coerceIn(0f, 1f)
        val sweepShader = android.graphics.SweepGradient(cx, cy, colours, null).also {
            val m = android.graphics.Matrix(); m.setRotate(start - 2f, cx, cy); it.setLocalMatrix(m)
        }
        line.shader = sweepShader
        // Soft glow, then the solid lit arc.
        line.alpha = 255; line.strokeWidth = r * .2f; line.color = Color.argb(70, 255, 255, 255)
        if (f > 0f) canvas.drawArc(oval, start, sweep * f, false, line)
        line.color = Color.BLACK; line.strokeWidth = r * .1f
        if (f > 0f) canvas.drawArc(oval, start, sweep * f, false, line)
        // Outer segmented ring.
        val outer = RectF(cx - r * 1.1f, cy - r * 1.1f, cx + r * 1.1f, cy + r * 1.1f)
        line.strokeWidth = r * .035f
        val segments = 36
        for (i in 0 until segments) {
            val a = start + sweep * i / segments
            line.color = if (i.toFloat() / segments <= f) Color.BLACK else Color.argb(255, 40, 55, 80)
            line.shader = if (i.toFloat() / segments <= f) sweepShader else null
            canvas.drawArc(outer, a + 1f, sweep / segments - 2.2f, false, line)
        }
        line.shader = null; line.strokeCap = Paint.Cap.ROUND
        if (ticks) {
            for (i in 0..12) {
                val a = Math.toRadians((start + sweep * i / 12).toDouble())
                val r0 = r * .80f; val r1 = r * (if (i % 2 == 0) .70f else .74f)
                line.color = withAlpha(theme.text, 150); line.strokeWidth = 1.6f * s
                canvas.drawLine(cx + r0 * cos(a).toFloat(), cy + r0 * sin(a).toFloat(), cx + r1 * cos(a).toFloat(), cy + r1 * sin(a).toFloat(), line)
            }
        }
    }

    private fun drawNine(canvas: Canvas, w: Float, h: Float, showMusic: Boolean) {
        val nav = nineNav()
        val showCard = nineShowsMusic(showMusic)
        when (theme.layout) {
            ClusterTheme.Layout.AURORA_PLUS -> {
                nineFrame(canvas, w, h); nineNotch(canvas, w, h)
                nineRing(canvas, .17f * w, .44f * h, .30f * h, intArrayOf(Color.rgb(20, 90, 230), Color.rgb(40, 170, 255), Color.rgb(120, 230, 255), Color.rgb(20, 90, 230)))
                nineSpeed(canvas, .17f * w, .48f * h, .17f * h)
                ninePath.rewind(); ninePath.addRoundRect(RectF(.012f * w, .80f * h, .245f * w, .95f * h), .02f * h, .02f * h, Path.Direction.CW)
                nineGlass(canvas, ninePath, .80f * h, .95f * h, withAlpha(theme.accent, 90))
                nineFuel(canvas, .025f * w, .905f * h, .042f * h)
                if (showCard) nineMusicTall(canvas, RectF(.78f * w, .17f * h, .978f * w, .82f * h))
                nav?.let { nineTurnCard(canvas, RectF(.26f * w, .70f * h, .48f * w, .93f * h), it) }
                nineOdo(canvas, .975f * w, .925f * h, .036f * h)
                nineHeader(canvas, w, h, timeCentre = true)
            }
            ClusterTheme.Layout.ZEN -> {
                nineFrame(canvas, w, h); nineNotch(canvas, w, h)
                nineCard(canvas, RectF(.015f * w, .13f * h, .19f * w, .70f * h), withAlpha(theme.text, 50))
                nineSpeed(canvas, .1025f * w, .42f * h, .18f * h)
                if (showCard) nineMusicTall(canvas, RectF(.785f * w, .13f * h, .975f * w, .72f * h), withAlpha(theme.text, 50))
                nav?.let { nineTurnCard(canvas, RectF(.215f * w, .70f * h, .475f * w, .90f * h), it, edge = withAlpha(theme.text, 50)) }
                nineRange(canvas, .975f * w, .935f * h, .042f * h, Paint.Align.RIGHT, pump = true)
                drawImportedOdo(canvas,w,h,.639f,.918f,.145f,theme.secondary)
                nineHeader(canvas, w, h, timeCentre = true)
            }
            ClusterTheme.Layout.SPORT_ARC -> {
                nineFrame(canvas, w, h)
                val red = theme.accent
                // Speed arc on the right with a red glow down the edge.
                fill.color = Color.BLACK
                fill.shader = LinearGradient(w, 0f, .70f * w, 0f, withAlpha(red, 90), Color.argb(0, 0, 0, 0), Shader.TileMode.CLAMP)
                canvas.drawRect(.70f * w, 0f, w, h, fill); fill.shader = null
                nineRing(canvas, .82f * w, .37f * h, .30f * h, intArrayOf(Color.rgb(120, 10, 10), red, Color.rgb(255, 120, 90), Color.rgb(120, 10, 10)),
                    start = 150f, sweep = 240f, maxKph = 220f, ticks = true)
                nineSpeed(canvas, .82f * w, .36f * h, .17f * h)
                if (showCard) nineMusicWide(canvas, RectF(.62f * w, .64f * h, .978f * w, .95f * h), withAlpha(red, 200), glow = true)
                nav?.let {
                    ninePath.rewind()
                    ninePath.moveTo(.015f * w, .17f * h); ninePath.lineTo(.26f * w, .17f * h); ninePath.lineTo(.30f * w, .30f * h)
                    ninePath.lineTo(.26f * w, .80f * h); ninePath.lineTo(.015f * w, .80f * h); ninePath.close()
                    nineGlass(canvas, ninePath, .17f * h, .80f * h, red, glow = true)
                    nineTurnContent(canvas, RectF(.015f * w, .17f * h, .26f * w, .80f * h), it, NineJourney.STACK, .035f * h)
                }
                nineRange(canvas, .29f * w, .945f * h, .046f * h, Paint.Align.RIGHT)
                drawImportedOdo(canvas,w,h,.305f,.881f,.125f,theme.secondary)
                nineHeader(canvas, w, h, tempLeft = false)
            }
            ClusterTheme.Layout.HORIZON_BAR -> {
                nineFrame(canvas, w, h, top = .22f, bottom = .74f)
                // Speed block bottom left, its top edge slanting down to the right.
                ninePath.rewind()
                ninePath.moveTo(.008f * w, .60f * h); ninePath.lineTo(.22f * w, .60f * h); ninePath.lineTo(.30f * w, .80f * h)
                ninePath.lineTo(.30f * w, .97f * h); ninePath.lineTo(.008f * w, .97f * h); ninePath.close()
                nineGlass(canvas, ninePath, .60f * h, .97f * h, withAlpha(theme.accent, 90))
                nineSpeed(canvas, .11f * w, .85f * h, .17f * h, gear = false)
                val end = nineFuel(canvas, .32f * w, .925f * h, .042f * h)
                nineOdo(canvas, maxOf(end + .2f * w, .77f * w), .925f * h, .038f * h)
                if (showCard) nineMusicTall(canvas, RectF(.80f * w, .48f * h, .978f * w, .95f * h))
                nav?.let {
                    val box = RectF(.29f * w, .015f * h, .74f * w, .17f * h)
                    ninePath.rewind()
                    ninePath.moveTo(box.left, box.top); ninePath.lineTo(box.right, box.top)
                    ninePath.lineTo(box.right - .03f * w, box.bottom); ninePath.lineTo(box.left + .03f * w, box.bottom); ninePath.close()
                    nineGlass(canvas, ninePath, box.top, box.bottom, withAlpha(theme.accent, 140), glow = true)
                    val side = .09f * h
                    val ax = box.left + .07f * w
                    nineArrow(canvas, it, RectF(ax, box.centerY() - side / 2f, ax + side, box.centerY() + side / 2f))
                    val dist = distanceLabel(it.distanceMeters)
                    studioText(canvas, dist, ax + side + .025f * w, box.centerY() + .018f * h, .05f * h, weight = 500)
                    type(.05f * h, theme.text, 500)
                    val rx = ax + side + .025f * w + text.measureText(dist) + .025f * w
                    nineRoad(it).takeIf { r -> r.isNotBlank() }?.let { r ->
                        studioText(canvas, r, rx, box.centerY() + .016f * h, .038f * h, width = box.right - .04f * w - rx)
                    }
                }
                nineHeader(canvas, w, h)
            }
            ClusterTheme.Layout.FLOAT_CARDS -> {
                nineFrame(canvas, w, h); nineNotch(canvas, w, h)
                val oval = RectF(.14f * w - .27f * h, .13f * h, .14f * w + .27f * h, .73f * h)
                ninePath.rewind(); ninePath.addOval(oval, Path.Direction.CW)
                nineGlass(canvas, ninePath, oval.top, oval.bottom, withAlpha(theme.text, 60))
                nineSpeed(canvas, .14f * w, .45f * h, .18f * h)
                nineFuel(canvas, .025f * w, .925f * h, .042f * h)
                if (showCard) nineMusicTall(canvas, RectF(.80f * w, .15f * h, .975f * w, .72f * h))
                nav?.let { nineTurnCard(canvas, RectF(.24f * w, .70f * h, .475f * w, .92f * h), it, edge = withAlpha(theme.accent, 200), glow = true) }
                nineOdo(canvas, .975f * w, .925f * h, .038f * h)
                nineHeader(canvas, w, h)
            }
            ClusterTheme.Layout.INDUSTRIAL -> {
                nineFrame(canvas, w, h)
                val cx = .18f * w
                val cy = .40f * h
                ninePath.rewind()
                ninePath.moveTo(cx - .36f * h, cy); ninePath.lineTo(cx - .21f * h, cy - .25f * h); ninePath.lineTo(cx + .21f * h, cy - .25f * h)
                ninePath.lineTo(cx + .36f * h, cy); ninePath.lineTo(cx + .21f * h, cy + .25f * h); ninePath.lineTo(cx - .21f * h, cy + .25f * h); ninePath.close()
                nineGlass(canvas, ninePath, cy - .25f * h, cy + .25f * h, theme.accent, glow = true)
                line.color = withAlpha(theme.accent, 120); line.strokeWidth = .012f * h
                canvas.drawPath(ninePath, line)
                nineSpeed(canvas, cx, cy + .02f * h, .17f * h)
                // Live power where the concept shows the drive mode, which the car does not share.
                val kw = kwNow()
                val pill = RectF(.025f * w, .74f * h, .17f * w, .84f * h)
                nineCard(canvas, pill, withAlpha(theme.accent, 160), radius = .02f)
                studioText(canvas, kw?.let { GwmAndroidAutoClusterView.formatKw(it).removePrefix("≈ ") } ?: "— kW", pill.centerX(), pill.centerY() + .016f * h,
                    .042f * h, theme.accent, 700, width = pill.width() - .02f * h, align = Paint.Align.CENTER)
                drawPump(canvas, .18f * w, pill.centerY() - .022f * h, .04f * h)
                studioText(canvas, snapshot?.fuelPercent?.let { "${it.roundToInt()}%" } ?: "—", .205f * w, pill.centerY() + .016f * h, .04f * h, theme.charge, 500)
                nineRange(canvas, .03f * w, .935f * h, .046f * h)
                if (showCard) nineMusicWide(canvas, RectF(.62f * w, .64f * h, .978f * w, .95f * h))
                nav?.let {
                    val box = RectF(.64f * w, .12f * h, .978f * w, .50f * h)
                    ninePath.rewind()
                    ninePath.moveTo(box.left + .03f * w, box.top); ninePath.lineTo(box.right, box.top); ninePath.lineTo(box.right, box.bottom)
                    ninePath.lineTo(box.left + .03f * w, box.bottom); ninePath.lineTo(box.left, box.centerY()); ninePath.close()
                    nineGlass(canvas, ninePath, box.top, box.bottom, withAlpha(Color.rgb(90, 170, 255), 130))
                    nineTurnContent(canvas, RectF(box.left + .03f * w, box.top, box.right, box.bottom), it, NineJourney.TIME_AND_CLOCK, .03f * h)
                }
                drawImportedOdo(canvas,w,h,.289f,.918f,.140f,theme.secondary)
                nineHeader(canvas, w, h)
            }
            ClusterTheme.Layout.VERTICAL_STACK -> {
                nineFrame(canvas, w, h)
                // Glow line between the map and the right-hand column.
                line.shader = LinearGradient(0f, .1f * h, 0f, .9f * h, intArrayOf(withAlpha(theme.accent, 0), theme.accent, withAlpha(theme.secondary, 0)), null, Shader.TileMode.CLAMP)
                line.color = Color.BLACK; line.strokeWidth = 2.4f * h / 720f; canvas.drawLine(.715f * w, .08f * h, .715f * w, .95f * h, line); line.shader = null
                nineRing(canvas, .17f * w, .43f * h, .30f * h, intArrayOf(Color.rgb(230, 40, 200), Color.rgb(150, 70, 255), Color.rgb(40, 150, 255), Color.rgb(230, 40, 200)))
                nineSpeed(canvas, .17f * w, .47f * h, .17f * h)
                ninePath.rewind(); ninePath.addRoundRect(RectF(.012f * w, .80f * h, .36f * w, .95f * h), .02f * h, .02f * h, Path.Direction.CW)
                nineGlass(canvas, ninePath, .80f * h, .95f * h, withAlpha(theme.accent, 90))
                nineFuel(canvas, .03f * w, .905f * h, .042f * h)
                nav?.let { nineTurnCard(canvas, RectF(.728f * w, .11f * h, .978f * w, .50f * h), it, NineJourney.TIME_THEN_REST, withAlpha(Color.rgb(90, 150, 255), 130)) }
                if (showCard) nineMusicWide(canvas, RectF(.728f * w, .53f * h, .978f * w, .86f * h), withAlpha(theme.accent, 170))
                nineOdo(canvas, .975f * w, .945f * h, .036f * h)
                nineHeader(canvas, w, h)
            }
            ClusterTheme.Layout.SPLIT_BAR -> {
                nineFrame(canvas, w, h, bottom = .66f)
                // Bottom bar with a raised centre, edged in a glowing line.
                ninePath.rewind()
                ninePath.moveTo(0f, .76f * h); ninePath.lineTo(.33f * w, .76f * h); ninePath.lineTo(.37f * w, .68f * h)
                ninePath.lineTo(.63f * w, .68f * h); ninePath.lineTo(.67f * w, .76f * h); ninePath.lineTo(w, .76f * h)
                fill.color = Color.BLACK
                fill.shader = LinearGradient(0f, .68f * h, 0f, h, Color.argb(235, 8, 14, 26), Color.argb(250, 3, 6, 12), Shader.TileMode.CLAMP)
                val bar = Path(ninePath).apply { lineTo(w, h); lineTo(0f, h); close() }
                canvas.drawPath(bar, fill); fill.shader = null
                line.shader = null; line.color = withAlpha(theme.accent, 80); line.strokeWidth = 7f * h / 720f; canvas.drawPath(ninePath, line)
                line.color = theme.accent; line.strokeWidth = 2f * h / 720f; canvas.drawPath(ninePath, line)
                nineSpeed(canvas, .46f * w, .88f * h, .15f * h, gear = false)
                nineFuel(canvas, .025f * w, .90f * h, .042f * h)
                nineOdo(canvas, .975f * w, .90f * h, .038f * h)
                drawPump(canvas, .80f * w, .862f * h, .04f * h)
                if (showCard) nineMusicTall(canvas, RectF(.018f * w, .14f * h, .26f * w, .66f * h))
                nav?.let { nineTurnCard(canvas, RectF(.74f * w, .14f * h, .975f * w, .64f * h), it, NineJourney.STACK) }
                nineHeader(canvas, w, h)
            }
            ClusterTheme.Layout.STEALTH -> {
                nineFrame(canvas, w, h, top = .14f, bottom = .78f); nineNotch(canvas, w, h)
                ninePath.rewind()
                ninePath.moveTo(.008f * w, .72f * h); ninePath.lineTo(.18f * w, .72f * h); ninePath.lineTo(.22f * w, .80f * h)
                ninePath.lineTo(.22f * w, .98f * h); ninePath.lineTo(.008f * w, .98f * h); ninePath.close()
                nineGlass(canvas, ninePath, .72f * h, .98f * h, withAlpha(theme.text, 50))
                nineSpeed(canvas, .08f * w, .885f * h, .15f * h, gear = false)
                line.color = withAlpha(theme.text, 200); line.strokeWidth = 2f * h / 720f; canvas.drawLine(.02f * w, .965f * h, .14f * w, .965f * h, line)
                nineFuel(canvas, .26f * w, .935f * h, .042f * h)
                if (showCard) nineMusicWide(canvas, RectF(.575f * w, .71f * h, .978f * w, .87f * h), withAlpha(theme.text, 50), inline = true)
                nav?.let { nineTurnCard(canvas, RectF(.66f * w, .17f * h, .978f * w, .40f * h), it, edge = withAlpha(theme.text, 50)) }
                nineOdo(canvas, .975f * w, .955f * h, .036f * h)
                nineHeader(canvas, w, h)
            }
            else -> Unit
        }
    }

    // ---- Glass set: Eclipse, Float II, Horizon+ and Prism (Steve's second sheet, Oct 2026) ----
    // A header pill around the car's gear letter, fuel and odometer pills along the bottom, a
    // centre-zero charge/power bar, and floating music and directions cards on the right.

    /** The current turn's largest distance, so its card can show progress towards the turn. */
    private var stepKey: String? = null
    private var stepStart = 0

    private fun stepProgress(next: ClusterTurnGuidance): Float? {
        val key = "${next.icon}|${next.road}|${next.roundaboutExit}"
        if (key != stepKey || next.distanceMeters > stepStart) { if (key != stepKey) stepStart = 0; stepKey = key; stepStart = maxOf(stepStart, next.distanceMeters) }
        return if (stepStart > 0) (1f - next.distanceMeters.toFloat() / stepStart).coerceIn(0f, 1f) else null
    }

    private fun glassHeader(canvas: Canvas, w: Float, h: Float) {
        val g = GEAR_X * w
        val box = RectF(g - .14f * w, .008f * h, g + .14f * w, .10f * h)
        nineCard(canvas, box, withAlpha(theme.text, 60), radius = .05f)
        val y = box.centerY() + .016f * h
        snapshot?.outsideTempC?.let { studioText(canvas, "${it.roundToInt()}°C", g - .085f * w, y, .042f * h, weight = 500, align = Paint.Align.CENTER) }
        studioText(canvas, SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date()), g + .085f * w, y, .042f * h, weight = 500, align = Paint.Align.CENTER)
    }

    private fun glassFooter(canvas: Canvas, w: Float, h: Float) {
        val left = RectF(.008f * w, .885f * h, .30f * w, .985f * h)
        nineCard(canvas, left, withAlpha(theme.text, 45), radius = .05f)
        // Fuel: pump, a long bar, the percentage and the range.
        drawPump(canvas, left.left + .02f * w, left.centerY() - .022f * h, .045f * h)
        val bar = RectF(left.left + .06f * w, left.centerY() - .012f * h, left.left + .14f * w, left.centerY() + .012f * h)
        fill.shader = null; fill.color = Color.argb(70, 160, 180, 200); canvas.drawRoundRect(bar, bar.height() / 2, bar.height() / 2, fill)
        snapshot?.fuelPercent?.let { f ->
            fill.color = theme.charge
            canvas.drawRoundRect(RectF(bar.left, bar.top, bar.left + bar.width() * (f / 100f).coerceIn(0f, 1f), bar.bottom), bar.height() / 2, bar.height() / 2, fill)
        }
        val y = left.centerY() + .016f * h
        studioText(canvas, snapshot?.fuelPercent?.let { "${it.roundToInt()}%" } ?: "—", left.left + .19f * w, y, .042f * h, weight = 500, align = Paint.Align.CENTER)
        studioText(canvas, snapshot?.rangeKm?.let { "${it.roundToInt()} km" } ?: "— km", left.right - .015f * w, y, .042f * h, weight = 500, align = Paint.Align.RIGHT)
        val right = RectF(.80f * w, .885f * h, .992f * w, .985f * h)
        nineCard(canvas, right, withAlpha(theme.text, 45), radius = .05f)
        nineOdo(canvas, right.right - .015f * w, y, .042f * h)
    }

    /** Centre-zero bar: charging lights the left half, drawing power the right half. */
    private fun chargePowerBar(canvas: Canvas, left: Float, right: Float, y: Float, labels: Boolean = true) {
        val h = height.toFloat()
        val s = h / 720f
        val box = RectF(left, y - .016f * h, right, y + .016f * h)
        fill.shader = null; fill.color = Color.argb(200, 10, 18, 30); canvas.drawRoundRect(box, box.height() / 2, box.height() / 2, fill)
        line.shader = null; line.color = withAlpha(theme.text, 60); line.strokeWidth = 1.2f * s; canvas.drawRoundRect(box, box.height() / 2, box.height() / 2, line)
        val mid = box.centerX()
        val f = kwNow()?.let { (it / GwmAndroidAutoClusterView.BATTERY_FULL_SCALE_KW).coerceIn(-1f, 1f) } ?: 0f
        val inner = RectF(box.left + 3f * s, box.top + 3f * s, box.right - 3f * s, box.bottom - 3f * s)
        val end = mid + (inner.width() / 2f) * f
        fill.shader = LinearGradient(minOf(mid, end), 0f, maxOf(mid, end), 0f, withAlpha(theme.charge, 150), theme.charge, Shader.TileMode.CLAMP)
        if (kotlin.math.abs(end - mid) > 1f) canvas.drawRoundRect(RectF(minOf(mid, end), inner.top, maxOf(mid, end), inner.bottom), inner.height() / 2, inner.height() / 2, fill)
        fill.shader = null; fill.color = theme.text; canvas.drawRect(mid - 1.5f * s, box.top - 2f * s, mid + 1.5f * s, box.bottom + 2f * s, fill)
        if (labels) {
            studioText(canvas, "CHARGE", box.left + .01f * h, box.bottom + .05f * h, .028f * h, theme.secondary, 500)
            studioText(canvas, "POWER", box.right - .01f * h, box.bottom + .05f * h, .028f * h, theme.secondary, 500, align = Paint.Align.RIGHT)
        }
    }

    /** Arrow, distance, road (with its route number as a yellow badge), progress, then the journey. */
    private fun glassNav(canvas: Canvas, box: RectF, next: ClusterTurnGuidance, path: Path? = null,
                         tint: Int = Color.argb(222, Color.red(theme.accent) / 6, Color.green(theme.accent) / 6, Color.blue(theme.accent) / 5)) {
        if (path == null) clearOfMusic(box)
        val h = height.toFloat()
        val s = h / 720f
        if (path != null) nineGlass(canvas, path, box.top, box.bottom, withAlpha(theme.accent, 140))
        else {
            val r = .03f * h
            fill.color = Color.BLACK
            fill.shader = LinearGradient(0f, box.top, 0f, box.bottom, tint, Color.argb(232, 6, 16, 26), Shader.TileMode.CLAMP)
            canvas.drawRoundRect(box, r, r, fill); fill.shader = null
            line.shader = null; line.color = withAlpha(theme.accent, 150); line.strokeWidth = 1.6f * s; canvas.drawRoundRect(box, r, r, line)
        }
        val pad = .035f * h
        val side = .10f * h
        nineArrow(canvas, next, RectF(box.left + pad, box.top + pad * .8f, box.left + pad + side, box.top + pad * .8f + side))
        val tx = box.left + pad + side + .03f * h
        val tw = box.right - tx - pad
        studioText(canvas, distanceLabel(next.distanceMeters), tx, box.top + .075f * h, .046f * h, weight = 600, width = tw)
        val road = nineRoad(next)
        val number = Regex("""^([A-Z]{1,2}\d{1,3})\s+(.+)$""").find(road)
        var rx = tx
        val ry = box.top + .135f * h
        if (number != null) {
            val badge = number.groupValues[1]
            type(.03f * h, Color.BLACK, 700); val bw = text.measureText(badge) + .02f * h
            fill.shader = null; fill.color = Color.rgb(255, 213, 0)
            canvas.drawRoundRect(RectF(tx, ry - .036f * h, tx + bw, ry + .008f * h), .006f * h, .006f * h, fill)
            studioText(canvas, badge, tx + bw / 2f, ry - .002f * h, .03f * h, Color.BLACK, 700, align = Paint.Align.CENTER)
            rx = tx + bw + .015f * h
        }
        val name = number?.groupValues?.get(2) ?: road
        if (name.isNotBlank()) studioText(canvas, name, rx, ry, .036f * h, weight = 600, width = box.right - rx - pad)
        val py = box.top + .175f * h
        if (py < box.bottom - .02f * h) {
            line.color = Color.argb(70, 160, 190, 210); line.strokeWidth = 3f * s; line.strokeCap = Paint.Cap.ROUND
            canvas.drawLine(box.left + pad, py, box.right - pad, py, line)
            stepProgress(next)?.let { p -> line.color = theme.charge; canvas.drawLine(box.left + pad, py, box.left + pad + (box.width() - 2 * pad) * p, py, line) }
        }
        journeyParts(next).takeIf { it.isNotEmpty() }?.let { parts ->
            val (time, km, clock) = nineJourney(next)
            val joined = listOfNotNull(time, km, clock).joinToString(" · ")
            studioText(canvas, joined.ifBlank { parts.joinToString(" · ") }, box.left + pad, box.bottom - .03f * h, .036f * h, weight = 500, width = box.width() - 2 * pad)
        }
    }

    /** Equaliser-style waveform with the played part lit, as on Float II. */
    private fun glassWaveform(canvas: Canvas, left: Float, right: Float, cy: Float, done: Float) {
        val h = height.toFloat()
        val s = h / 720f
        val bars = 48
        val step = (right - left) / bars
        var seed = (music.info.title ?: "").hashCode()
        line.shader = null; line.strokeCap = Paint.Cap.ROUND; line.strokeWidth = maxOf(1.5f * s, step * .45f)
        for (i in 0 until bars) {
            seed = seed * 1103515245 + 12345
            val k = .25f + .75f * ((seed ushr 16) and 255) / 255f
            val half = k * .022f * h
            val x = left + step * (i + .5f)
            line.color = if ((i + .5f) / bars <= done) theme.charge else withAlpha(theme.text, 90)
            canvas.drawLine(x, cy - half, x, cy + half, line)
        }
        val px = left + (right - left) * done
        line.color = theme.text; line.strokeWidth = 2.4f * s; canvas.drawLine(px, cy - .03f * h, px, cy + .03f * h, line)
    }

    /** Art and text on top, a progress line (wavy, or a waveform), controls underneath. */
    private fun glassMusic(canvas: Canvas, box: RectF, waveform: Boolean = false, path: Path? = null) {
        noteMusic(box)
        val h = height.toFloat()
        if (path != null) nineGlass(canvas, path, box.top, box.bottom, withAlpha(theme.text, 60)) else nineCard(canvas, box, withAlpha(theme.text, 60))
        val pad = .03f * h
        val side = box.height() * .40f
        studioAlbum(canvas, RectF(box.left + pad, box.top + pad, box.left + pad + side, box.top + pad + side), .01f * h)
        val tx = box.left + pad * 2f + side
        val tw = box.right - tx - pad
        studioText(canvas, music.info.title?.takeIf { it.isNotBlank() } ?: "—", tx, box.top + pad + side * .42f, .04f * h, weight = 500, width = tw)
        music.info.artist?.takeIf { it.isNotBlank() }?.let { studioText(canvas, it, tx, box.top + pad + side * .80f, .03f * h, theme.secondary, width = tw) }
        val py = box.top + pad + side + box.height() * .11f
        val done = progress() ?: 0f
        if (waveform) glassWaveform(canvas, box.left + pad, box.right - pad, py, done)
        else wavyProgress(canvas, box.left + pad, box.right - pad, py, done, played = theme.charge)
        nineControls(canvas, box.centerX(), box.bottom - box.height() * .14f, .036f * h, box.width() * .3f)
    }

    private fun drawGlassSet(canvas: Canvas, w: Float, h: Float, showMusic: Boolean) {
        val nav = nineNav()
        val showCard = nineShowsMusic(showMusic)
        when (theme.layout) {
            ClusterTheme.Layout.ECLIPSE -> {
                nineFrame(canvas, w, h, top = .14f, bottom = .82f)
                nineRing(canvas, .19f * w, .40f * h, .27f * h, intArrayOf(Color.rgb(20, 110, 240), Color.rgb(60, 190, 255), Color.rgb(170, 240, 255), Color.rgb(20, 110, 240)),
                    start = 120f, sweep = 300f)
                studioText(canvas, snapshot?.speedKph?.roundToInt()?.toString() ?: "—", .19f * w, .45f * h, .18f * h, weight = 500, align = Paint.Align.CENTER)
                studioText(canvas, "km/h", .19f * w, .53f * h, .038f * h, align = Paint.Align.CENTER)
                chargePowerBar(canvas, .055f * w, .33f * w, .76f * h)
                if (showCard) glassMusic(canvas, RectF(.695f * w, .10f * h, .99f * w, .41f * h))
                nav?.let { glassNav(canvas, RectF(.695f * w, .44f * h, .99f * w, .72f * h), it) }
            }
            ClusterTheme.Layout.FLOAT_GLASS -> {
                nineFrame(canvas, w, h, top = .14f, bottom = .82f)
                studioText(canvas, snapshot?.speedKph?.roundToInt()?.toString() ?: "—", .20f * w, .51f * h, .27f * h, weight = 500, align = Paint.Align.CENTER)
                studioText(canvas, "km/h", .20f * w, .58f * h, .045f * h, align = Paint.Align.CENTER)
                chargePowerBar(canvas, .055f * w, .32f * w, .645f * h)
                nav?.let { glassNav(canvas, RectF(.69f * w, .11f * h, .99f * w, .38f * h), it) }
                if (showCard) glassMusic(canvas, RectF(.69f * w, .47f * h, .99f * w, .84f * h), waveform = true)
            }
            ClusterTheme.Layout.HORIZON_PLUS -> {
                nineFrame(canvas, w, h, top = .14f, bottom = .66f)
                // Instrument bar along the bottom with a raised centre for the speed.
                ninePath.rewind()
                ninePath.moveTo(0f, .73f * h); ninePath.lineTo(.30f * w, .73f * h)
                ninePath.cubicTo(.34f * w, .73f * h, .35f * w, .66f * h, .39f * w, .66f * h); ninePath.lineTo(.61f * w, .66f * h)
                ninePath.cubicTo(.65f * w, .66f * h, .66f * w, .73f * h, .70f * w, .73f * h); ninePath.lineTo(w, .73f * h)
                val bar = Path(ninePath).apply { lineTo(w, h); lineTo(0f, h); close() }
                fill.color = Color.BLACK
                fill.shader = LinearGradient(0f, .66f * h, 0f, h, Color.argb(232, 8, 16, 30), Color.argb(250, 3, 7, 14), Shader.TileMode.CLAMP)
                canvas.drawPath(bar, fill); fill.shader = null
                line.shader = null; line.color = withAlpha(theme.accent, 80); line.strokeWidth = 7f * h / 720f; canvas.drawPath(ninePath, line)
                line.color = theme.accent; line.strokeWidth = 2f * h / 720f; canvas.drawPath(ninePath, line)
                studioText(canvas, snapshot?.speedKph?.roundToInt()?.toString() ?: "—", .49f * w, .835f * h, .16f * h, weight = 500, align = Paint.Align.CENTER)
                studioText(canvas, "km/h", .49f * w, .875f * h, .03f * h, align = Paint.Align.CENTER)
                // Charge on the left of the speed, power on the right.
                val kw = kwNow() ?: 0f
                val full = GwmAndroidAutoClusterView.BATTERY_FULL_SCALE_KW
                fun half(l: Float, r: Float, fraction: Float, fromRight: Boolean, label: String) {
                    val y = .855f * h
                    fill.shader = null; fill.color = Color.argb(160, 30, 44, 64)
                    canvas.drawRoundRect(RectF(l, y - .009f * h, r, y + .009f * h), .009f * h, .009f * h, fill)
                    val f = fraction.coerceIn(0f, 1f)
                    fill.color = theme.charge
                    if (f > 0f) canvas.drawRoundRect(if (fromRight) RectF(r - (r - l) * f, y - .009f * h, r, y + .009f * h)
                        else RectF(l, y - .009f * h, l + (r - l) * f, y + .009f * h), .009f * h, .009f * h, fill)
                    studioText(canvas, label, if (fromRight) l else r, y - .028f * h, .026f * h, theme.secondary, 500,
                        align = if (fromRight) Paint.Align.LEFT else Paint.Align.RIGHT)
                }
                half(.28f * w, .43f * w, -kw / full, true, "CHARGE")
                half(.56f * w, .71f * w, kw / full, false, "POWER")
                if (showCard) {
                    val box = RectF(.006f * w, .10f * h, .645f * w, .305f * h)
                    nineCard(canvas, box, withAlpha(theme.text, 60))
                    val pad = .028f * h
                    val side = box.height() - 2 * pad
                    studioAlbum(canvas, RectF(box.left + pad, box.top + pad, box.left + pad + side, box.top + pad + side), .01f * h)
                    val tx = box.left + pad * 2 + side
                    val tw = .23f * w
                    studioText(canvas, music.info.title?.takeIf { it.isNotBlank() } ?: "—", tx, box.top + box.height() * .34f, .04f * h, weight = 500, width = tw)
                    music.info.artist?.takeIf { it.isNotBlank() }?.let { studioText(canvas, it, tx, box.top + box.height() * .58f, .03f * h, theme.secondary, width = tw) }
                    wavyProgress(canvas, tx, tx + tw * .85f, box.top + box.height() * .80f, progress() ?: 0f, played = theme.charge)
                    nineControls(canvas, box.right - .14f * w, box.centerY(), .04f * h, .065f * w)
                }
                nav?.let { glassNav(canvas, RectF(.675f * w, .065f * h, .985f * w, .355f * h), it) }
            }
            ClusterTheme.Layout.PRISM -> {
                nineFrame(canvas, w, h, top = .14f, bottom = .82f)
                // Angular glass panel for the speed, lit along its left edge.
                ninePath.rewind()
                ninePath.moveTo(.035f * w, .30f * h); ninePath.lineTo(.10f * w, .14f * h); ninePath.lineTo(.31f * w, .14f * h)
                ninePath.lineTo(.375f * w, .58f * h); ninePath.lineTo(.345f * w, .71f * h); ninePath.lineTo(.08f * w, .71f * h)
                ninePath.lineTo(.035f * w, .60f * h); ninePath.close()
                nineGlass(canvas, ninePath, .14f * h, .71f * h, withAlpha(theme.text, 70))
                line.shader = LinearGradient(0f, .14f * h, 0f, .71f * h, intArrayOf(theme.accent, theme.secondary, theme.accent), null, Shader.TileMode.CLAMP)
                line.color = Color.BLACK; line.strokeWidth = 5f * h / 720f
                canvas.drawLine(.035f * w, .30f * h, .10f * w, .14f * h, line); canvas.drawLine(.035f * w, .30f * h, .035f * w, .60f * h, line)
                canvas.drawLine(.035f * w, .60f * h, .08f * w, .71f * h, line); line.shader = null
                studioText(canvas, snapshot?.speedKph?.roundToInt()?.toString() ?: "—", .205f * w, .45f * h, .22f * h, weight = 500, align = Paint.Align.CENTER)
                studioText(canvas, "km/h", .205f * w, .53f * h, .042f * h, align = Paint.Align.CENTER)
                chargePowerBar(canvas, .085f * w, .345f * w, .595f * h)
                nav?.let {
                    val box = RectF(.665f * w, .10f * h, .99f * w, .40f * h)
                    val p = Path().apply {
                        moveTo(box.left, box.top); lineTo(box.right, box.top); lineTo(box.right - .025f * w, box.bottom)
                        lineTo(box.left, box.bottom); close()
                    }
                    glassNav(canvas, box, it, path = p)
                }
                if (showCard) {
                    val box = RectF(.645f * w, .45f * h, .985f * w, .84f * h)
                    val p = Path().apply {
                        moveTo(box.left + .015f * w, box.top); lineTo(box.right, box.top); lineTo(box.right, box.bottom)
                        lineTo(box.left + .015f * w, box.bottom); lineTo(box.left, box.bottom - .06f * h); lineTo(box.left, box.top + .06f * h); close()
                    }
                    glassMusic(canvas, box, path = p)
                }
            }
            else -> Unit
        }
        glassFooter(canvas, w, h)
        glassHeader(canvas, w, h)
    }

    // ---- Signature set (Steve's November 2026 sheets) ------------------------------------------
    // Twelve scene themes (Aurora Evo, Onyx, Horizon Dusk, Nexus, Luxe, Terrain, Metro, Velocity,
    // Serenity, Nebula, Classic Duo, Crystal) and six map-first frames (Map Focus, Panoramic, Glass
    // Sweep, Triple Dial, Cockpit Edge, Aurora Evolution). Each theme's artwork is painted once into
    // a bitmap at the panel's size, with its middle faded out so the live map shows through, and is
    // then drawn with one call per frame. READY, ECO, the gear, speed-limit and assist symbols are
    // left to the car, which draws its own on top.

    private val signatureLayouts = setOf(ClusterTheme.Layout.SIG_AURORA_EVO, ClusterTheme.Layout.SIG_ONYX,
        ClusterTheme.Layout.SIG_HORIZON, ClusterTheme.Layout.SIG_NEXUS, ClusterTheme.Layout.SIG_LUXE, ClusterTheme.Layout.SIG_TERRAIN,
        ClusterTheme.Layout.SIG_METRO, ClusterTheme.Layout.SIG_VELOCITY, ClusterTheme.Layout.SIG_SERENITY, ClusterTheme.Layout.SIG_NEBULA,
        ClusterTheme.Layout.SIG_CLASSIC, ClusterTheme.Layout.SIG_CRYSTAL, ClusterTheme.Layout.MAP_FOCUS, ClusterTheme.Layout.MAP_PANORAMIC,
        ClusterTheme.Layout.MAP_GLASS, ClusterTheme.Layout.MAP_TRIPLE_DIAL, ClusterTheme.Layout.MAP_COCKPIT, ClusterTheme.Layout.MAP_AURORA,
        ClusterTheme.Layout.SIG_FLOW, ClusterTheme.Layout.SIG_GALAXY, ClusterTheme.Layout.SIG_OPEN_ROAD, ClusterTheme.Layout.SIG_HYPERDRIVE, ClusterTheme.Layout.SIG_PLAY, ClusterTheme.Layout.SIG_ELITE, ClusterTheme.Layout.SIG_VISION, ClusterTheme.Layout.SIG_AERO, ClusterTheme.Layout.SIG_FACET)

    private var sigArt: Bitmap? = null
    private var sigArtKey: String? = null

    /** The theme's artwork at this size, painted once. */
    private fun signatureArt(w: Int, h: Int): Bitmap? {
        if (w <= 0 || h <= 0) return null
        val key = "${theme.id}:$w:$h"
        sigArt?.takeIf { key == sigArtKey && !it.isRecycled }?.let { return it }
        sigArt?.recycle()
        val bitmap = runCatching { Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888) }.getOrNull() ?: return null
        val c = Canvas(bitmap)
        paintSignatureArt(c, w.toFloat(), h.toFloat())
        // Fade the middle out so the map, its route and the car marker stay in view.
        val keep = theme.layout in setOf(ClusterTheme.Layout.SIG_METRO, ClusterTheme.Layout.SIG_PLAY)
        if (!keep) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT) }
            val cx = w * .5f; val cy = h * .56f
            p.shader = RadialGradient(cx, cy, h * .52f, intArrayOf(Color.argb(250, 0, 0, 0), Color.argb(190, 0, 0, 0), Color.TRANSPARENT),
                floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP).apply { setLocalMatrix(android.graphics.Matrix().apply { setScale(1.55f, 1f, cx, cy) }) }
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        }
        sigArt = bitmap; sigArtKey = key
        return bitmap
    }

    private fun sigNoise(seed: Int, x: Float): Float =
        (sin(x * 1.7f + seed) * .5f + sin(x * 3.9f + seed * 2.1f) * .3f + sin(x * 8.3f + seed * .7f) * .2f).toFloat()

    private fun paintSignatureArt(c: Canvas, w: Float, h: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val light = theme.layout == ClusterTheme.Layout.SIG_SERENITY
        // Base: a dark (or misty) wash the art sits on.
        p.shader = LinearGradient(0f, 0f, 0f, h,
            // Serenity: a misty mid-blue, light enough to feel calm and dark enough for white text and glass cards.
            if (light) intArrayOf(Color.argb(225, 70, 90, 118), Color.argb(210, 98, 120, 148), Color.argb(230, 58, 76, 102))
            else intArrayOf(Color.argb(235, 4, 7, 15), Color.argb(215, 6, 10, 20), Color.argb(240, 3, 5, 11)),
            null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p); p.shader = null
        fun ribbons(colours: IntArray, top: Boolean, count: Int) {
            p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
            for (i in 0 until count) {
                val k = i / count.toFloat()
                val base = if (top) (.05f + k * .16f) * h else (.80f + k * .16f) * h
                val path = Path().apply {
                    moveTo(-.05f * w, base + sigNoise(i, 0f) * .06f * h)
                    cubicTo(.3f * w, base + sigNoise(i, 1f) * .12f * h, .65f * w, base + sigNoise(i, 2f) * .12f * h, 1.05f * w, base + sigNoise(i, 3f) * .06f * h)
                }
                p.strokeWidth = (.006f + .03f * ((i * 37) % 7) / 7f) * h
                p.shader = LinearGradient(0f, 0f, w, 0f, intArrayOf(withAlpha(colours[0], 40 + i * 12), withAlpha(colours[1], 70 + i * 14),
                    withAlpha(colours[2], 40 + i * 10)), null, Shader.TileMode.CLAMP)
                c.drawPath(path, p)
            }
            p.shader = null; p.style = Paint.Style.FILL
        }
        fun mountains(dusk: Boolean, sky: IntArray? = null, ridge: Int? = null, reflect: Boolean = false) {
            // Sky glow behind the ridges.
            p.shader = LinearGradient(0f, 0f, 0f, .45f * h,
                sky ?: if (dusk) intArrayOf(Color.argb(230, 24, 18, 52), Color.argb(220, 120, 60, 90), Color.argb(200, 238, 128, 72))
                else intArrayOf(Color.argb(230, 226, 234, 246), Color.argb(220, 206, 220, 238), Color.argb(200, 236, 242, 250)),
                null, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w, .45f * h, p); p.shader = null
            for (layer in 0 until 4) {
                val y0 = (.24f + layer * .07f) * h
                val path = Path().apply {
                    moveTo(0f, h)
                    var x = 0f
                    lineTo(0f, y0)
                    while (x <= w) {
                        val peak = kotlin.math.abs(sigNoise(layer * 3 + 1, x / w * 6f)) * (.16f - layer * .025f) * h
                        lineTo(x, y0 - peak); x += w / 90f
                    }
                    lineTo(w, h); close()
                }
                p.color = when {
                    ridge != null -> Color.argb(200 + layer * 12, (Color.red(ridge) * (1f - layer * .18f)).toInt(),
                        (Color.green(ridge) * (1f - layer * .18f)).toInt(), (Color.blue(ridge) * (1f - layer * .15f)).toInt())
                    dusk -> Color.argb(235, 18 + layer * 6, 16 + layer * 5, 30 + layer * 8)
                    else -> Color.argb(150 + layer * 20, 150 - layer * 18, 170 - layer * 16, 196 - layer * 14)
                }
                c.drawPath(path, p)
                if (reflect && layer < 2) {
                    // The ridges mirrored in still water below the horizon.
                    c.save(); c.scale(1f, -1f, 0f, .58f * h); p.alpha = 70; c.drawPath(path, p); p.alpha = 255; c.restore()
                }
            }
        }
        fun facets(seedStart: Int, light: IntArray, dark: Int) {
            var seed = seedStart
            fun rnd(): Float { seed = seed * 1103515245 + 12345; return ((seed ushr 8) and 0xFFFF) / 65535f }
            val cols = 9; val rows = 4
            val pts = Array(rows + 1) { r -> Array(cols + 1) { col ->
                android.graphics.PointF(col * w / cols + (if (col in 1 until cols) (rnd() - .5f) * w / cols * .6f else 0f),
                    r * h / rows + (if (r in 1 until rows) (rnd() - .5f) * h / rows * .6f else 0f)) } }
            for (r in 0 until rows) for (col in 0 until cols) {
                val a = pts[r][col]; val b = pts[r][col + 1]; val cc = pts[r + 1][col + 1]; val d = pts[r + 1][col]
                for (tri in listOf(listOf(a, b, cc), listOf(a, cc, d))) {
                    val path = Path().apply { moveTo(tri[0].x, tri[0].y); lineTo(tri[1].x, tri[1].y); lineTo(tri[2].x, tri[2].y); close() }
                    val shade = rnd()
                    p.shader = LinearGradient(tri[0].x, tri[0].y, tri[2].x, tri[2].y,
                        Color.argb(170, (Color.red(light[0]) + shade * (Color.red(light[1]) - Color.red(light[0]))).toInt(),
                            (Color.green(light[0]) + shade * (Color.green(light[1]) - Color.green(light[0]))).toInt(),
                            (Color.blue(light[0]) + shade * (Color.blue(light[1]) - Color.blue(light[0]))).toInt()),
                        withAlpha(dark, 150), Shader.TileMode.CLAMP)
                    c.drawPath(path, p)
                    p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = 1.1f * h / 720f; p.color = Color.argb(70, 230, 220, 255)
                    c.drawPath(path, p); p.style = Paint.Style.FILL
                }
            }
        }
        fun beams(colour: Int, vx: Float, vy: Float) {
            for (side in listOf(-1f, 1f)) for (i in 0 until 3) {
                val path = Path().apply {
                    moveTo(vx, vy); lineTo(vx + side * (.30f + i * .08f) * w, (.02f + i * .05f) * h)
                    lineTo(vx + side * (.36f + i * .08f) * w, (.10f + i * .05f) * h); close()
                }
                p.shader = LinearGradient(vx, vy, vx + side * .4f * w, 0f, withAlpha(colour, 150), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                c.drawPath(path, p)
            }
            p.shader = null
        }
        fun perspectiveRoad(colour: Int) {
            p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
            val vx = .5f * w; val vy = .30f * h
            for (k in listOf(-3f, -1f, 1f, 3f)) {
                p.strokeWidth = (if (kotlin.math.abs(k) == 3f) 4f else 2f) * h / 720f
                p.shader = LinearGradient(vx, vy, vx, h, Color.TRANSPARENT, withAlpha(colour, 200), Shader.TileMode.CLAMP)
                c.drawLine(vx + k * .01f * w, vy, vx + k * .12f * w, h, p)
            }
            p.shader = null; p.style = Paint.Style.FILL
        }
        when (theme.layout) {
            ClusterTheme.Layout.SIG_AURORA_EVO, ClusterTheme.Layout.MAP_AURORA -> {
                val colours = intArrayOf(Color.rgb(90, 60, 255), Color.rgb(140, 90, 255), Color.rgb(40, 150, 255))
                ribbons(colours, true, 9); ribbons(colours, false, 9)
            }
            ClusterTheme.Layout.SIG_HORIZON -> mountains(dusk = true)
            ClusterTheme.Layout.SIG_SERENITY -> mountains(dusk = false,
                sky = intArrayOf(Color.argb(215, 120, 146, 180), Color.argb(200, 160, 182, 208), Color.argb(190, 196, 212, 230)), ridge = Color.rgb(110, 134, 168))
            ClusterTheme.Layout.SIG_FLOW -> mountains(dusk = true,
                sky = intArrayOf(Color.argb(230, 20, 16, 60), Color.argb(220, 110, 70, 170), Color.argb(210, 230, 140, 190)), ridge = Color.rgb(40, 30, 80))
            ClusterTheme.Layout.SIG_OPEN_ROAD -> { mountains(dusk = true,
                sky = intArrayOf(Color.argb(230, 10, 20, 46), Color.argb(220, 40, 70, 120), Color.argb(200, 120, 150, 190)), ridge = Color.rgb(24, 36, 64))
                perspectiveRoad(theme.accent) }
            ClusterTheme.Layout.SIG_VISION -> mountains(dusk = true,
                sky = intArrayOf(Color.argb(230, 30, 50, 100), Color.argb(220, 90, 120, 180), Color.argb(210, 200, 170, 200)), ridge = Color.rgb(50, 70, 120), reflect = true)
            ClusterTheme.Layout.SIG_HYPERDRIVE -> {
                // Desert dusk: an orange horizon glow and low dunes along the bottom.
                p.shader = RadialGradient(.5f * w, .86f * h, .7f * h, intArrayOf(Color.argb(220, 255, 140, 60), Color.argb(120, 160, 60, 40), Color.TRANSPARENT),
                    null, Shader.TileMode.CLAMP).apply { setLocalMatrix(android.graphics.Matrix().apply { setScale(2.6f, 1f, .5f * w, .86f * h) }) }
                c.drawRect(0f, 0f, w, h, p); p.shader = null
                for (layer in 0 until 3) {
                    val path = Path().apply {
                        moveTo(0f, h); var x = 0f
                        while (x <= w) { lineTo(x, (.80f + layer * .05f) * h - kotlin.math.abs(sigNoise(layer + 9, x / w * 3f)) * .05f * h); x += w / 60f }
                        lineTo(w, h); close()
                    }
                    p.color = Color.argb(230, 40 - layer * 8, 22 - layer * 4, 14 - layer * 2); c.drawPath(path, p)
                }
            }
            ClusterTheme.Layout.SIG_ELITE -> beams(theme.accent, .5f * w, .55f * h)
            ClusterTheme.Layout.SIG_AERO -> { perspectiveRoad(theme.accent); beams(theme.accent, .5f * w, .30f * h) }
            ClusterTheme.Layout.SIG_FACET -> facets(37, intArrayOf(Color.rgb(70, 60, 170), Color.rgb(90, 170, 255)), Color.rgb(16, 12, 40))
            ClusterTheme.Layout.SIG_GALAXY -> {
                p.shader = RadialGradient(.18f * w, .45f * h, .55f * h, intArrayOf(Color.argb(150, 40, 110, 255), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, w, h, p); p.shader = null
            }
            ClusterTheme.Layout.SIG_PLAY -> {
                // A dark frame with a rounded window in the middle for the map.
                val window = RectF(.27f * w, .12f * h, .70f * w, .82f * h)
                val q = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR) }
                c.drawRoundRect(window, .05f * h, .05f * h, q)
                p.style = Paint.Style.STROKE; p.color = withAlpha(theme.accent, 90); p.strokeWidth = 2.4f * h / 720f
                c.drawRoundRect(window, .05f * h, .05f * h, p); p.style = Paint.Style.FILL
            }
            ClusterTheme.Layout.SIG_NEXUS -> {
                val vx = .5f * w; val vy = .48f * h
                p.style = Paint.Style.STROKE
                for (i in 0 until 40) {
                    val a = Math.toRadians(i * 9.0)
                    val r = w * 1.1f
                    p.strokeWidth = (if (i % 5 == 0) 2.4f else 1.2f) * h / 720f
                    p.color = withAlpha(theme.accent, if (i % 5 == 0) 120 else 55)
                    c.drawLine(vx, vy, vx + r * cos(a).toFloat(), vy + r * sin(a).toFloat() * .45f, p)
                }
                for (k in 1..6) {
                    val f = k / 6f
                    p.strokeWidth = 1.6f * h / 720f; p.color = withAlpha(theme.accent, 40 + k * 14)
                    c.drawRoundRect(RectF(vx - f * .62f * w, vy - f * .50f * h, vx + f * .62f * w, vy + f * .52f * h), .04f * h, .04f * h, p)
                }
                p.style = Paint.Style.FILL
            }
            ClusterTheme.Layout.SIG_TERRAIN -> {
                p.style = Paint.Style.STROKE
                for ((cx, cy, n) in listOf(Triple(.22f, .30f, 14), Triple(.70f, .70f, 12), Triple(.92f, .20f, 9))) {
                    for (k in 1..n) {
                        val path = Path()
                        for (step in 0..72) {
                            val a = step / 72f * 2f * Math.PI.toFloat()
                            val r = (k * .028f * h) * (1f + .18f * sigNoise(k, a * 2f))
                            val x = cx * w + r * 1.6f * cos(a); val y = cy * h + r * sin(a)
                            if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        p.strokeWidth = 1.3f * h / 720f; p.color = withAlpha(theme.accent, 34 + (k % 4) * 16)
                        c.drawPath(path, p)
                    }
                }
                p.style = Paint.Style.FILL
            }
            ClusterTheme.Layout.SIG_VELOCITY -> {
                p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
                for (i in 0 until 46) {
                    val y = (.12f + (i * 53 % 46) / 46f * .78f) * h
                    val len = (.12f + (i * 29 % 13) / 13f * .25f) * w
                    val left = i % 2 == 0
                    p.strokeWidth = (1f + (i % 4)) * h / 720f
                    p.shader = LinearGradient(if (left) 0f else w, 0f, if (left) len else w - len, 0f,
                        withAlpha(theme.accent, 150), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                    if (left) c.drawLine(0f, y, len, y + (y - .5f * h) * .1f, p) else c.drawLine(w, y, w - len, y + (y - .5f * h) * .1f, p)
                }
                p.shader = null; p.style = Paint.Style.FILL
            }
            ClusterTheme.Layout.SIG_NEBULA -> {
                for ((x, y, r, colour) in listOf(
                    listOf(.12f, .25f, .45f, Color.rgb(120, 40, 200)), listOf(.30f, .85f, .40f, Color.rgb(40, 60, 210)),
                    listOf(.85f, .20f, .40f, Color.rgb(200, 50, 170)), listOf(.92f, .80f, .45f, Color.rgb(70, 40, 190)),
                    listOf(.60f, .05f, .30f, Color.rgb(60, 120, 230)))) {
                    p.shader = RadialGradient((x as Float) * w, (y as Float) * h, (r as Float) * h,
                        intArrayOf(withAlpha(colour as Int, 150), withAlpha(colour, 50), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
                    c.drawRect(0f, 0f, w, h, p)
                }
                p.shader = null
                var seed = 71
                for (i in 0 until 160) {
                    seed = seed * 1103515245 + 12345
                    val x = ((seed ushr 8) and 0xFFFF) / 65535f * w
                    seed = seed * 1103515245 + 12345
                    val y = ((seed ushr 8) and 0xFFFF) / 65535f * h
                    p.color = Color.argb(60 + (seed and 0x7F), 255, 255, 255)
                    c.drawCircle(x, y, (.6f + (i % 3) * .5f) * h / 720f, p)
                }
            }
            ClusterTheme.Layout.SIG_CRYSTAL -> {
                var seed = 19
                fun rnd(): Float { seed = seed * 1103515245 + 12345; return ((seed ushr 8) and 0xFFFF) / 65535f }
                val cols = 9; val rows = 4
                val pts = Array(rows + 1) { r -> Array(cols + 1) { col ->
                    android.graphics.PointF(col * w / cols + (if (col in 1 until cols) (rnd() - .5f) * w / cols * .6f else 0f),
                        r * h / rows + (if (r in 1 until rows) (rnd() - .5f) * h / rows * .6f else 0f)) } }
                for (r in 0 until rows) for (col in 0 until cols) {
                    val a = pts[r][col]; val b = pts[r][col + 1]; val cc = pts[r + 1][col + 1]; val d = pts[r + 1][col]
                    for (tri in listOf(listOf(a, b, cc), listOf(a, cc, d))) {
                        val path = Path().apply { moveTo(tri[0].x, tri[0].y); lineTo(tri[1].x, tri[1].y); lineTo(tri[2].x, tri[2].y); close() }
                        val shade = rnd()
                        p.shader = LinearGradient(tri[0].x, tri[0].y, tri[2].x, tri[2].y,
                            Color.argb(170, (60 + shade * 90).toInt(), (90 + shade * 100).toInt(), (130 + shade * 110).toInt()),
                            Color.argb(150, 20, 34, 58), Shader.TileMode.CLAMP)
                        c.drawPath(path, p)
                        p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = 1.1f * h / 720f; p.color = Color.argb(70, 220, 236, 255)
                        c.drawPath(path, p); p.style = Paint.Style.FILL
                    }
                }
            }
            ClusterTheme.Layout.MAP_PANORAMIC -> {
                for (top in listOf(true, false)) {
                    val edge = Path().apply {
                        if (top) { moveTo(0f, .17f * h); cubicTo(.3f * w, .08f * h, .7f * w, .08f * h, w, .17f * h) }
                        else { moveTo(0f, .80f * h); cubicTo(.3f * w, .90f * h, .7f * w, .90f * h, w, .80f * h) }
                    }
                    val band = Path(edge).apply { if (top) { lineTo(w, 0f); lineTo(0f, 0f) } else { lineTo(w, h); lineTo(0f, h) }; close() }
                    p.color = Color.argb(240, 3, 6, 14); c.drawPath(band, p)
                    p.style = Paint.Style.STROKE
                    p.color = withAlpha(theme.accent, 70); p.strokeWidth = 12f * h / 720f; c.drawPath(edge, p)
                    p.color = theme.accent; p.strokeWidth = 2.6f * h / 720f; c.drawPath(edge, p)
                    p.style = Paint.Style.FILL
                }
            }
            ClusterTheme.Layout.MAP_FOCUS -> {
                p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
                for (left in listOf(true, false)) {
                    val oval = if (left) RectF(.01f * w, .08f * h, .01f * w + .9f * h, .92f * h) else RectF(.99f * w - .9f * h, .08f * h, .99f * w, .92f * h)
                    val start = if (left) 130f else -50f
                    p.color = withAlpha(theme.accent, 60); p.strokeWidth = 14f * h / 720f; c.drawArc(oval, start, 100f, false, p)
                    p.color = theme.accent; p.strokeWidth = 3f * h / 720f; c.drawArc(oval, start, 100f, false, p)
                }
                p.style = Paint.Style.FILL
            }
            else -> Unit
        }
    }

    private fun sigHeader(canvas: Canvas, w: Float, h: Float, colour: Int) {
        snapshot?.outsideTempC?.let { studioText(canvas, "${it.roundToInt()}°C", .035f * w, .085f * h, .045f * h, colour, 500) }
        studioText(canvas, SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date()), .965f * w, .085f * h, .045f * h, colour, 500,
            align = Paint.Align.RIGHT)
    }

    private fun sigFooter(canvas: Canvas, w: Float, h: Float, colour: Int, secondary: Int) {
        val y = .935f * h
        snapshot?.odometerKm?.let { km ->
            studioText(canvas, "ODO", .035f * w, y, .032f * h, secondary, 500)
            val odo = NumberFormat.getIntegerInstance().format(km.roundToInt())
            studioText(canvas, "$odo km", .075f * w, y, .042f * h, colour, 500)
        }
        // Fuel: pump, range, a long bar and the percentage, bottom right.
        drawPump(canvas, .70f * w, y - .045f * h, .045f * h)
        studioText(canvas, snapshot?.rangeKm?.let { "${it.roundToInt()} km" } ?: "— km", .74f * w, y - .012f * h, .042f * h, colour, 500)
        studioText(canvas, snapshot?.fuelPercent?.let { "${it.roundToInt()}%" } ?: "—", .965f * w, y - .012f * h, .036f * h, colour, 500,
            align = Paint.Align.RIGHT)
        val bar = RectF(.74f * w, y + .008f * h, .965f * w, y + .022f * h)
        fill.shader = null; fill.color = withAlpha(secondary, 70); canvas.drawRoundRect(bar, bar.height() / 2, bar.height() / 2, fill)
        snapshot?.fuelPercent?.let { f ->
            fill.color = theme.charge
            canvas.drawRoundRect(RectF(bar.left, bar.top, bar.left + bar.width() * (f / 100f).coerceIn(0f, 1f), bar.bottom), bar.height() / 2, bar.height() / 2, fill)
        }
    }

    private fun sigSpeed(canvas: Canvas, x: Float, y: Float, size: Float, colour: Int, secondary: Int) {
        studioText(canvas, snapshot?.speedKph?.roundToInt()?.toString() ?: "—", x, y, size, ClusterThemeStore.projectedTextColor(context, colour), 600, align = Paint.Align.CENTER)
        studioText(canvas, "km/h", x, y + size * .32f, size * .2f, secondary, 500, align = Paint.Align.CENTER)
    }

    /** A dial: dark glass face, a lit rim and a speed or power scale. */
    private fun sigDial(canvas: Canvas, cx: Float, cy: Float, r: Float, rim: IntArray) {
        val s = height / 720f
        fill.shader = RadialGradient(cx, cy, r, intArrayOf(Color.argb(235, 10, 16, 28), Color.argb(250, 3, 6, 12)), null, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, r, fill); fill.shader = null
        line.shader = android.graphics.SweepGradient(cx, cy, rim, null)
        line.strokeWidth = 12f * s; line.alpha = 80; canvas.drawCircle(cx, cy, r, line)
        line.alpha = 255; line.strokeWidth = 3f * s; canvas.drawCircle(cx, cy, r, line)
        line.shader = null
    }

    private fun drawSignature(canvas: Canvas, w: Float, h: Float, showMusic: Boolean) {
        signatureArt(width, height)?.let { canvas.drawBitmap(it, 0f, 0f, null) }
        val nav = nineNav()
        val showCard = nineShowsMusic(showMusic)
        val light = theme.layout == ClusterTheme.Layout.SIG_SERENITY
        val text = theme.text
        val secondary = theme.secondary
        val gold = intArrayOf(Color.rgb(120, 84, 30), Color.rgb(250, 210, 140), Color.rgb(160, 110, 40), Color.rgb(255, 230, 170), Color.rgb(120, 84, 30))
        when (theme.layout) {
            // Map-first frames: speed on the left, directions top centre, music on the right.
            ClusterTheme.Layout.MAP_FOCUS, ClusterTheme.Layout.MAP_PANORAMIC, ClusterTheme.Layout.MAP_AURORA -> {
                sigSpeed(canvas, .15f * w, .43f * h, .22f * h, text, secondary)
                chargePowerBar(canvas, .06f * w, .24f * w, .62f * h)
                nav?.let { glassNav(canvas, RectF(.53f * w, .12f * h, .72f * w, .34f * h), it) }
                if (showCard) glassMusic(canvas, RectF(.745f * w, .24f * h, .955f * w, .64f * h))
            }
            ClusterTheme.Layout.MAP_GLASS -> {
                val panel = Path().apply {
                    moveTo(.02f * w, .22f * h); cubicTo(.02f * w, .14f * h, .05f * w, .12f * h, .12f * w, .12f * h)
                    lineTo(.27f * w, .12f * h); cubicTo(.34f * w, .30f * h, .36f * w, .55f * h, .40f * w, .78f * h)
                    lineTo(.06f * w, .80f * h); cubicTo(.03f * w, .80f * h, .02f * w, .76f * h, .02f * w, .70f * h); close()
                }
                nineGlass(canvas, panel, .12f * h, .80f * h, withAlpha(theme.accent, 220), glow = true)
                sigSpeed(canvas, .15f * w, .44f * h, .22f * h, text, secondary)
                chargePowerBar(canvas, .06f * w, .25f * w, .64f * h)
                nav?.let { glassNav(canvas, RectF(.45f * w, .13f * h, .64f * w, .34f * h), it) }
                if (showCard) glassMusic(canvas, RectF(.70f * w, .22f * h, .955f * w, .66f * h))
            }
            ClusterTheme.Layout.MAP_TRIPLE_DIAL -> {
                val r = .36f * h
                sigDial(canvas, .17f * w, .48f * h, r, gold)
                sigDial(canvas, .83f * w, .48f * h, r, gold)
                sigSpeed(canvas, .17f * w, .50f * h, .22f * h, text, secondary)
                nav?.let { glassNav(canvas, RectF(.42f * w, .12f * h, .60f * w, .34f * h), it) }
                if (showCard) glassMusic(canvas, RectF(.83f * w - r * .78f, .48f * h - r * .62f, .83f * w + r * .78f, .48f * h + r * .66f))
            }
            ClusterTheme.Layout.MAP_COCKPIT -> {
                val left = Path().apply {
                    moveTo(.10f * w, .12f * h); lineTo(.30f * w, .12f * h); lineTo(.36f * w, .45f * h); lineTo(.30f * w, .80f * h)
                    lineTo(.10f * w, .80f * h); lineTo(.03f * w, .46f * h); close()
                }
                nineGlass(canvas, left, .12f * h, .80f * h, withAlpha(theme.accent, 230), glow = true)
                sigSpeed(canvas, .19f * w, .45f * h, .22f * h, text, secondary)
                chargePowerBar(canvas, .10f * w, .29f * w, .66f * h)
                nav?.let { glassNav(canvas, RectF(.44f * w, .13f * h, .63f * w, .34f * h), it) }
                if (showCard) {
                    val box = RectF(.70f * w, .26f * h, .955f * w, .68f * h)
                    val shape = Path().apply {
                        moveTo(box.left + .02f * w, box.top); lineTo(box.right - .02f * w, box.top); lineTo(box.right, box.centerY())
                        lineTo(box.right - .02f * w, box.bottom); lineTo(box.left + .02f * w, box.bottom); lineTo(box.left, box.centerY()); close()
                    }
                    glassMusic(canvas, box, path = shape)
                }
            }
            // Scene themes: speed in the centre, directions on the left, music on the right.
            ClusterTheme.Layout.SIG_METRO -> {
                sigSpeed(canvas, .12f * w, .45f * h, .22f * h, text, secondary)
                nav?.let { glassNav(canvas, RectF(.24f * w, .12f * h, .46f * w, .34f * h), it) }
                if (showCard) glassMusic(canvas, RectF(.745f * w, .24f * h, .955f * w, .66f * h))
            }
            ClusterTheme.Layout.SIG_CLASSIC -> {
                val r = .40f * h
                sigDial(canvas, .15f * w, .52f * h, r, intArrayOf(theme.accent, theme.secondary, theme.accent))
                cockpitScale(canvas, .15f * w, .52f * h, r - .03f * h, 135f, 270f, 220)
                sigSpeed(canvas, .15f * w, .58f * h, .17f * h, text, secondary)
                sigDial(canvas, .85f * w, .52f * h, r, intArrayOf(theme.accent, theme.secondary, theme.accent))
                // Power above, charge below, on the right dial.
                val oval = RectF(.85f * w - r + .05f * h, .52f * h - r + .05f * h, .85f * w + r - .05f * h, .52f * h + r - .05f * h)
                val f = kwNow()?.let { (it / GwmAndroidAutoClusterView.BATTERY_FULL_SCALE_KW).coerceIn(-1f, 1f) } ?: 0f
                line.shader = null; line.strokeCap = Paint.Cap.ROUND; line.strokeWidth = .02f * h
                line.color = Color.argb(150, 40, 54, 76); canvas.drawArc(oval, 150f, 240f, false, line)
                line.color = theme.charge; if (kotlin.math.abs(f) > .01f) canvas.drawArc(oval, 270f, 120f * f, false, line)
                studioText(canvas, "POWER", .85f * w, .40f * h, .034f * h, secondary, 600, align = Paint.Align.CENTER)
                studioText(canvas, "CHARGE", .85f * w, .66f * h, .034f * h, secondary, 600, align = Paint.Align.CENTER)
                nav?.let { glassNav(canvas, RectF(.41f * w, .10f * h, .59f * w, .32f * h), it) }
            }
            ClusterTheme.Layout.SIG_FLOW -> {
                sigSpeed(canvas, .50f * w, .24f * h, .19f * h, text, secondary)
                nav?.let { glassNav(canvas, RectF(.04f * w, .30f * h, .27f * w, .54f * h), it) }
                if (showCard) glassMusic(canvas, RectF(.735f * w, .22f * h, .96f * w, .64f * h))
            }
            ClusterTheme.Layout.SIG_GALAXY -> {
                val r = .33f * h
                fill.shader = RadialGradient(.17f * w, .46f * h, r * 1.3f, intArrayOf(withAlpha(theme.accent, 110), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
                canvas.drawCircle(.17f * w, .46f * h, r * 1.3f, fill); fill.shader = null
                sigDial(canvas, .17f * w, .46f * h, r, intArrayOf(theme.accent, Color.WHITE, theme.charge, theme.accent))
                sigSpeed(canvas, .17f * w, .48f * h, .2f * h, text, secondary)
                nav?.let { glassNav(canvas, RectF(.40f * w, .10f * h, .62f * w, .32f * h), it) }
                if (showCard) glassMusic(canvas, RectF(.735f * w, .20f * h, .96f * w, .64f * h))
            }
            ClusterTheme.Layout.SIG_OPEN_ROAD, ClusterTheme.Layout.SIG_VISION, ClusterTheme.Layout.SIG_AERO -> {
                sigSpeed(canvas, .12f * w, .38f * h, .2f * h, text, secondary)
                nav?.let { glassNav(canvas, RectF(.38f * w, .10f * h, .62f * w, .32f * h), it) }
                if (showCard && theme.layout == ClusterTheme.Layout.SIG_VISION) glassMusic(canvas, RectF(.735f * w, .22f * h, .96f * w, .64f * h))
                if (theme.layout == ClusterTheme.Layout.SIG_AERO) {
                    // The car from above in a ring, as on the sheet.
                    val cx = .85f * w; val cy = .45f * h; val r = .17f * h
                    sigDial(canvas, cx, cy, r, intArrayOf(theme.accent, Color.WHITE, theme.accent))
                    fill.color = withAlpha(theme.text, 220)
                    canvas.drawRoundRect(RectF(cx - .045f * h, cy - .10f * h, cx + .045f * h, cy + .10f * h), .04f * h, .04f * h, fill)
                    fill.color = Color.argb(200, 20, 24, 40)
                    canvas.drawRoundRect(RectF(cx - .035f * h, cy - .05f * h, cx + .035f * h, cy + .015f * h), .015f * h, .015f * h, fill)
                } else if (theme.layout == ClusterTheme.Layout.SIG_OPEN_ROAD) {
                    // Lane guide on the right, in the theme's colour.
                    fill.shader = LinearGradient(0f, .62f * h, 0f, .30f * h, withAlpha(theme.accent, 170), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                    canvas.drawPath(Path().apply { moveTo(.84f * w, .32f * h); lineTo(.88f * w, .32f * h); lineTo(.95f * w, .62f * h); lineTo(.77f * w, .62f * h); close() }, fill)
                    fill.shader = null
                }
            }
            ClusterTheme.Layout.SIG_HYPERDRIVE -> {
                val cx = .50f * w; val cy = .62f * h; val r = .50f * h
                line.shader = null; line.color = withAlpha(theme.accent, 70); line.strokeWidth = 14f * h / 720f
                canvas.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), 180f, 180f, false, line)
                line.color = withAlpha(theme.text, 200); line.strokeWidth = 2.4f * h / 720f
                canvas.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), 180f, 180f, false, line)
                sigSpeed(canvas, cx, .48f * h, .24f * h, text, secondary)
                if (showCard) glassMusic(canvas, RectF(.035f * w, .22f * h, .25f * w, .64f * h))
                nav?.let { glassNav(canvas, RectF(.75f * w, .22f * h, .965f * w, .46f * h), it) }
            }
            ClusterTheme.Layout.SIG_PLAY -> {
                sigSpeed(canvas, .13f * w, .42f * h, .22f * h, text, secondary)
                nav?.let { glassNav(canvas, RectF(.29f * w, .14f * h, .50f * w, .34f * h), it) }
                if (showCard) glassMusic(canvas, RectF(.73f * w, .14f * h, .96f * w, .80f * h))
            }
            ClusterTheme.Layout.SIG_ELITE -> {
                val box = RectF(.035f * w, .22f * h, .24f * w, .70f * h)
                nineCard(canvas, box, withAlpha(theme.accent, 120))
                sigSpeed(canvas, box.centerX(), .46f * h, .2f * h, text, secondary)
                val cx = .50f * w; val cy = .40f * h
                fill.shader = RadialGradient(cx, cy, .16f * h, intArrayOf(withAlpha(theme.accent, 160), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
                canvas.drawCircle(cx, cy, .16f * h, fill); fill.shader = null
                line.shader = android.graphics.SweepGradient(cx, cy, intArrayOf(theme.accent, Color.WHITE, theme.charge, theme.accent), null)
                line.strokeWidth = 4f * h / 720f; canvas.drawCircle(cx, cy, .10f * h, line); line.shader = null
                nav?.let { glassNav(canvas, RectF(.38f * w, .58f * h, .62f * w, .78f * h), it) }
                if (showCard) glassMusic(canvas, RectF(.735f * w, .22f * h, .96f * w, .64f * h))
            }
            ClusterTheme.Layout.SIG_FACET -> {
                sigSpeed(canvas, .13f * w, .44f * h, .22f * h, text, secondary)
                nav?.let { glassNav(canvas, RectF(.38f * w, .10f * h, .62f * w, .32f * h), it) }
                if (showCard) glassMusic(canvas, RectF(.72f * w, .20f * h, .96f * w, .66f * h))
            }
            ClusterTheme.Layout.SIG_TERRAIN -> {
                sigSpeed(canvas, .50f * w, .36f * h, .20f * h, text, secondary)
                nav?.let { glassNav(canvas, RectF(.04f * w, .28f * h, .27f * w, .52f * h), it) }
                // Two compass rings on the right, as on the sheet, marked with the cardinal points.
                for ((cx, cy, r) in listOf(Triple(.78f * w, .34f * h, .12f * h), Triple(.90f * w, .56f * h, .10f * h))) {
                    line.shader = null; line.color = withAlpha(theme.accent, 200); line.strokeWidth = 2.4f * h / 720f
                    canvas.drawCircle(cx, cy, r, line)
                    for (i in 0 until 36) {
                        val a = Math.toRadians(i * 10.0)
                        val r1 = r * (if (i % 9 == 0) .78f else .88f)
                        line.strokeWidth = (if (i % 9 == 0) 2.2f else 1f) * h / 720f
                        canvas.drawLine(cx + r * cos(a).toFloat(), cy + r * sin(a).toFloat(), cx + r1 * cos(a).toFloat(), cy + r1 * sin(a).toFloat(), line)
                    }
                    studioText(canvas, "N", cx, cy - r * .45f, .03f * h, theme.accent, 700, align = Paint.Align.CENTER)
                }
            }
            else -> {
                // Onyx, Luxe, Velocity and Nebula ring the speed; the rest leave it bare.
                val cx = .50f * w; val cy = .42f * h
                when (theme.layout) {
                    ClusterTheme.Layout.SIG_ONYX -> nineRing(canvas, cx, cy, .36f * h,
                        intArrayOf(withAlpha(theme.accent, 40), theme.accent, Color.WHITE, theme.accent, withAlpha(theme.accent, 40)), start = 140f, sweep = 260f)
                    ClusterTheme.Layout.SIG_LUXE -> {
                        fill.shader = RadialGradient(cx, cy, .42f * h, intArrayOf(Color.argb(90, 250, 190, 90), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
                        canvas.drawCircle(cx, cy, .42f * h, fill); fill.shader = null
                        sigDial(canvas, cx, cy, .33f * h, gold)
                    }
                    ClusterTheme.Layout.SIG_VELOCITY -> {
                        cockpitScale(canvas, cx, cy + .04f * h, .38f * h, 150f, 240f, 240, labelsInside = true)
                    }
                    ClusterTheme.Layout.SIG_NEBULA -> {
                        line.shader = null; line.color = withAlpha(theme.accent, 60); line.strokeWidth = 14f * h / 720f
                        canvas.drawCircle(cx, cy + .02f * h, .40f * h, line)
                        line.color = withAlpha(theme.text, 180); line.strokeWidth = 2f * h / 720f
                        canvas.drawCircle(cx, cy + .02f * h, .40f * h, line)
                    }
                    else -> Unit
                }
                sigSpeed(canvas, cx, cy + .05f * h, .21f * h, text, secondary)
                nav?.let { glassNav(canvas, RectF(.04f * w, .30f * h, .27f * w, .54f * h), it) }
                if (showCard) glassMusic(canvas, RectF(.735f * w, .22f * h, .96f * w, .64f * h))
            }
        }
        sigHeader(canvas, w, h, text)
        sigFooter(canvas, w, h, text, secondary)
    }

    // ---- Cockpit set: Oval, Dual Dial, Wide Horizon and Elongated (Steve's third sheet) ------
    // The map shows through a shaped window in a dark bezel. Speed-limit signs, cruise speed and
    // driver-assist icons on the sheet are left out: the car does not share them, and it draws
    // its own speed-limit sign.

    /** Dark bezel over everything except [window], with a lit rim. */
    private fun cockpitBezel(canvas: Canvas, w: Float, h: Float, window: Path) {
        val s = h / 720f
        val frame = Path().apply { addRect(0f, 0f, w, h, Path.Direction.CW); addPath(window); fillType = Path.FillType.EVEN_ODD }
        fill.color = Color.BLACK
        fill.shader = LinearGradient(0f, 0f, 0f, h, Color.argb(250, 10, 16, 28), Color.argb(252, 3, 6, 12), Shader.TileMode.CLAMP)
        canvas.drawPath(frame, fill); fill.shader = null
        line.shader = null
        line.color = withAlpha(theme.accent, 60); line.strokeWidth = 9f * s; canvas.drawPath(window, line)
        line.color = withAlpha(theme.accent, 200); line.strokeWidth = 2.2f * s; canvas.drawPath(window, line)
        // A soft inner shade so the rim reads as glass over the map.
        canvas.save(); canvas.clipPath(window)
        line.color = Color.argb(110, 0, 0, 0); line.strokeWidth = 30f * s; canvas.drawPath(window, line)
        canvas.restore()
    }

    /** Speed scale on an arc: ticks every 10 km/h, figures every 20, lit up to the speed. */
    private fun cockpitScale(canvas: Canvas, cx: Float, cy: Float, r: Float, start: Float, sweep: Float, max: Int, labelsInside: Boolean = true) {
        val h = height.toFloat()
        val s = h / 720f
        val speed = snapshot?.speedKph ?: 0f
        val oval = RectF(cx - r, cy - r, cx + r, cy + r)
        line.shader = null; line.strokeCap = Paint.Cap.BUTT
        line.color = Color.argb(160, 30, 46, 70); line.strokeWidth = .012f * h; canvas.drawArc(oval, start, sweep, false, line)
        val f = (speed / max).coerceIn(0f, 1f)
        line.color = withAlpha(theme.accent, 90); line.strokeWidth = .03f * h; if (f > 0f) canvas.drawArc(oval, start, sweep * f, false, line)
        line.color = theme.accent; line.strokeWidth = .012f * h; if (f > 0f) canvas.drawArc(oval, start, sweep * f, false, line)
        line.strokeCap = Paint.Cap.ROUND
        for (v in 0..max step 10) {
            val a = Math.toRadians((start + sweep * v / max).toDouble())
            val major = v % 20 == 0
            val r0 = r - .02f * h
            val r1 = r0 - (if (major) .035f else .018f) * h
            line.color = if (v <= speed) theme.text else withAlpha(theme.text, 120); line.strokeWidth = (if (major) 2.2f else 1.2f) * s
            canvas.drawLine(cx + r0 * cos(a).toFloat(), cy + r0 * sin(a).toFloat(), cx + r1 * cos(a).toFloat(), cy + r1 * sin(a).toFloat(), line)
            if (major) {
                val rl = if (labelsInside) r1 - .045f * h else r + .045f * h
                studioText(canvas, "$v", cx + rl * cos(a).toFloat(), cy + rl * sin(a).toFloat() + .013f * h, .034f * h, theme.secondary, 500, align = Paint.Align.CENTER)
            }
        }
    }

    private fun drawCockpitSet(canvas: Canvas, w: Float, h: Float, showMusic: Boolean) {
        val nav = nineNav()
        val showCard = nineShowsMusic(showMusic)
        when (theme.layout) {
            ClusterTheme.Layout.OVAL_FRAME -> {
                cockpitBezel(canvas, w, h, Path().apply { addOval(RectF(.025f * w, .10f * h, .975f * w, .86f * h), Path.Direction.CW) })
                studioText(canvas, snapshot?.speedKph?.roundToInt()?.toString() ?: "—", .50f * w, .33f * h, .17f * h, weight = 600, align = Paint.Align.CENTER)
                studioText(canvas, "km/h", .50f * w, .40f * h, .036f * h, align = Paint.Align.CENTER)
                if (showCard) glassMusic(canvas, RectF(.075f * w, .46f * h, .36f * w, .76f * h))
                nav?.let { glassNav(canvas, RectF(.675f * w, .42f * h, .945f * w, .70f * h), it) }
            }
            ClusterTheme.Layout.DUAL_DIAL -> {
                val left = RectF(.17f * w - .40f * h, .10f * h, .17f * w + .40f * h, .90f * h)
                val right = RectF(.83f * w - .40f * h, .10f * h, .83f * w + .40f * h, .90f * h)
                val window = Path().apply {
                    addRoundRect(RectF(.02f * w, .12f * h, .98f * w, .86f * h), .2f * h, .2f * h, Path.Direction.CW)
                }
                cockpitBezel(canvas, w, h, window)
                for (dial in listOf(left, right)) {
                    fill.color = Color.BLACK
                    fill.shader = RadialGradient(dial.centerX(), dial.centerY(), dial.width() / 2f,
                        intArrayOf(Color.argb(235, 8, 16, 30), Color.argb(250, 3, 7, 14)), null, Shader.TileMode.CLAMP)
                    canvas.drawOval(dial, fill); fill.shader = null
                    line.color = withAlpha(theme.accent, 70); line.strokeWidth = 10f * h / 720f; canvas.drawOval(dial, line)
                    line.color = theme.accent; line.strokeWidth = 2.4f * h / 720f; canvas.drawOval(dial, line)
                }
                cockpitScale(canvas, left.centerX(), left.centerY(), left.width() / 2f - .02f * h, 135f, 270f, 240)
                studioText(canvas, snapshot?.speedKph?.roundToInt()?.toString() ?: "—", left.centerX(), left.centerY() + .05f * h, .19f * h, weight = 600, align = Paint.Align.CENTER)
                studioText(canvas, "km/h", left.centerX(), left.centerY() + .13f * h, .04f * h, align = Paint.Align.CENTER)
                if (showCard) {
                    val box = RectF(right.left + .05f * h, right.centerY() - .17f * h, right.right - .05f * h, right.centerY() + .19f * h)
                    glassMusic(canvas, box)
                }
                nav?.let { glassNav(canvas, RectF(.36f * w, .14f * h, .64f * w, .42f * h), it) }
            }
            ClusterTheme.Layout.WIDE_HORIZON -> {
                cockpitBezel(canvas, w, h, Path().apply { addRoundRect(RectF(.012f * w, .17f * h, .988f * w, .86f * h), .06f * h, .06f * h, Path.Direction.CW) })
                ninePath.rewind()
                ninePath.moveTo(.02f * w, .30f * h); ninePath.quadTo(.02f * w, .26f * h, .05f * w, .26f * h); ninePath.lineTo(.27f * w, .26f * h)
                ninePath.lineTo(.38f * w, .82f * h); ninePath.lineTo(.02f * w, .82f * h); ninePath.close()
                nineGlass(canvas, ninePath, .26f * h, .82f * h, withAlpha(theme.accent, 150))
                line.color = theme.accent; line.strokeWidth = 4f * h / 720f
                canvas.drawLine(.02f * w, .32f * h, .02f * w, .74f * h, line)
                studioText(canvas, snapshot?.speedKph?.roundToInt()?.toString() ?: "—", .155f * w, .53f * h, .19f * h, weight = 600, align = Paint.Align.CENTER)
                studioText(canvas, "km/h", .155f * w, .60f * h, .038f * h, align = Paint.Align.CENTER)
                chargePowerBar(canvas, .06f * w, .30f * w, .67f * h)
                nav?.let { glassNav(canvas, RectF(.705f * w, .21f * h, .975f * w, .47f * h), it) }
                if (showCard) glassMusic(canvas, RectF(.705f * w, .50f * h, .975f * w, .82f * h))
            }
            ClusterTheme.Layout.ELONGATED -> {
                cockpitBezel(canvas, w, h, Path().apply { addRoundRect(RectF(.012f * w, .17f * h, .988f * w, .85f * h), .2f * h, .2f * h, Path.Direction.CW) })
                cockpitScale(canvas, .25f * w, .51f * h, .29f * h, 112f, 136f, 120, labelsInside = false)
                studioText(canvas, snapshot?.speedKph?.roundToInt()?.toString() ?: "—", .20f * w, .55f * h, .18f * h, weight = 600, align = Paint.Align.CENTER)
                studioText(canvas, "km/h", .20f * w, .62f * h, .038f * h, align = Paint.Align.CENTER)
                nav?.let { glassNav(canvas, RectF(.405f * w, .21f * h, .665f * w, .48f * h), it) }
                // Gear selector: P R N D with the car's current gear lit.
                studioText(canvas, "HYBRID", .86f * w, .38f * h, .032f * h, theme.secondary, 500, align = Paint.Align.CENTER)
                val gear = nineGear()
                listOf("P", "R", "N", "D").forEachIndexed { i, g ->
                    val on = g == gear
                    studioText(canvas, g, .86f * w, (.46f + i * .075f) * h, (if (on) .07f else .04f) * h, if (on) theme.text else withAlpha(theme.text, 110),
                        if (on) 700 else 500, align = Paint.Align.CENTER)
                }
                // Vertical centre-zero power bar on the right edge.
                val top = .40f * h
                val bottom = .72f * h
                val x = .965f * w
                line.color = Color.argb(160, 30, 46, 70); line.strokeWidth = .012f * h; canvas.drawLine(x, top, x, bottom, line)
                val mid = (top + bottom) / 2f
                val f = kwNow()?.let { (it / GwmAndroidAutoClusterView.BATTERY_FULL_SCALE_KW).coerceIn(-1f, 1f) } ?: 0f
                line.color = theme.charge; if (kotlin.math.abs(f) > .01f) canvas.drawLine(x, mid, x, mid - (mid - top) * f, line)
                studioText(canvas, "POWER", .935f * w, top + .07f * h, .026f * h, theme.secondary, 500, align = Paint.Align.RIGHT)
                studioText(canvas, "CHARGE", .935f * w, bottom - .05f * h, .026f * h, theme.secondary, 500, align = Paint.Align.RIGHT)
            }
            else -> Unit
        }
        nineOdo(canvas, .975f * w, .945f * h, .042f * h)
        glassHeader(canvas, w, h)
    }

    // ---- Isar Drive: chevron instruments over a full-width map ------------------------------
    // Speed on the left, battery flow on the right, each a chevron pointing outwards with its own
    // scale, in the style of modern German clusters. No badge or logo. The instruments use the
    // full height and run under the car's own symbols, which the car draws on top.

    private val bavTop = .025f
    private val bavTip = .47f
    private val bavBottom = .965f
    private val bavSpeedMarks = floatArrayOf(0f, 30f, 60f, 100f, 150f, 200f, 260f)
    private val bavKwFull = 60f
    /** Everything that does not move, drawn once per size so a data update only repaints the readings. */
    private var bavBase: Bitmap? = null

    private fun bavChevron(y: Float, tipX: Float, slope: Float) = tipX + slope * kotlin.math.abs(y - bavTip)
    private fun bavRail(y: Float) = bavChevron(y, .015f, .30f)
    private fun bavScale(y: Float) = bavChevron(y, .107f, .30f)
    /** The well's far side points the other way, so each well is a long hexagon. */
    private fun bavWellEnd(y: Float) = .35f - .22f * kotlin.math.abs(y - bavTip)
    private fun bavY(t: Float) = bavBottom - (bavBottom - bavTop) * t
    private fun bavX(right: Boolean, x: Float, w: Float) = (if (right) 1f - x else x) * w
    private fun bavPath(right: Boolean, w: Float, h: Float, from: Float, to: Float, x: (Float) -> Float) = Path().apply {
        moveTo(bavX(right, x(from), w), from * h); lineTo(bavX(right, x(bavTip), w), bavTip * h)
        lineTo(bavX(right, x(to), w), to * h)
    }
    private fun bavSpeedT(v: Float): Float {
        val c = v.coerceIn(0f, bavSpeedMarks.last())
        for (i in 1 until bavSpeedMarks.size) if (c <= bavSpeedMarks[i])
            return (i - 1 + (c - bavSpeedMarks[i - 1]) / (bavSpeedMarks[i] - bavSpeedMarks[i - 1])) / (bavSpeedMarks.size - 1)
        return 1f
    }
    private fun bavKwT(kw: Float) = (kw.coerceIn(-bavKwFull, bavKwFull) + bavKwFull) / (2f * bavKwFull)
    private fun alpha(color: Int, a: Int) = Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))

    private fun drawBavarian(canvas: Canvas, w: Float, h: Float, showMusic: Boolean) {
        val base = bavBase?.takeIf { it.width == w.toInt() && it.height == h.toInt() }
            ?: Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888).also {
                bavBase?.recycle()
                bavBase = it
                drawBavarianBase(Canvas(it), w, h)
            }
        canvas.drawBitmap(base, 0f, 0f, null)

        // Lit band from the scale's zero to the reading, brightest at the reading.
        for (right in listOf(false, true)) {
            val reading = if (right) kwNow() else snapshot?.speedKph
            val from = if (right) bavKwT(0f) else 0f
            val to = reading?.let { if (right) bavKwT(it) else bavSpeedT(it) } ?: from
            val lo = minOf(from, to)
            val hi = maxOf(from, to)
            if (hi <= lo) continue
            val colour = if (right) kwColor(reading) else theme.accent
            val blocks = 56
            val path = Path()
            for (i in 0 until blocks) {
                val t0 = maxOf(i / blocks.toFloat(), lo)
                val t1 = minOf((i + .78f) / blocks, hi)
                if (t1 <= t0) continue
                val mid = ((t0 + t1) / 2f - lo) / (hi - lo)
                val progress = if (to < from) 1f - mid else mid
                val ya = bavY(t0)
                val yb = bavY(t1)
                path.rewind()
                path.moveTo(bavX(right, bavRail(ya) + .028f, w), ya * h); path.lineTo(bavX(right, bavScale(ya) - .014f, w), ya * h)
                path.lineTo(bavX(right, bavScale(yb) - .014f, w), yb * h); path.lineTo(bavX(right, bavRail(yb) + .028f, w), yb * h)
                path.close()
                fill.shader = null
                fill.color = alpha(colour, (80 + 175 * progress).roundToInt())
                canvas.drawPath(path, fill)
            }
        }

        // Readings in the wells.
        studioText(canvas, snapshot?.speedKph?.roundToInt()?.toString() ?: "—", .238f * w, .55f * h, .21f * h,
            weight = 500, align = Paint.Align.CENTER)
        studioText(canvas, "km/h", .238f * w, .635f * h, .04f * h, theme.secondary, 400, align = Paint.Align.CENTER)
        val kw = kwNow()?.roundToInt()
        studioText(canvas, kw?.let { if (it < 0) "−${-it}" else "$it" } ?: "—", .762f * w, .55f * h, .21f * h,
            weight = 500, width = .17f * w, align = Paint.Align.CENTER)
        studioText(canvas, "kW", .762f * w, .635f * h, .04f * h, theme.secondary, 400, align = Paint.Align.CENTER)
        // Fit below the power reading, not in the optional media strip or over the live map.
        legacyOdometerLabel()?.let {
            studioText(canvas, it, .744f * w, .683f * h, .030f * h, theme.secondary,
                weight = 600, width = .142f * w, align = Paint.Align.CENTER)
        }

        // Temperature and time in the top corners.
        snapshot?.outsideTempC?.let {
            studioText(canvas, "${it.roundToInt()}°C", .03f * w, .075f * h, .036f * h, weight = 500)
        }
        studioText(canvas, SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date()), .97f * w, .075f * h, .036f * h,
            weight = 500, align = Paint.Align.RIGHT)

        // Fuel as slanted segments, then the range, bottom right.
        val lit = snapshot?.fuelPercent?.let { (it / 100f * 8f).roundToInt().coerceIn(0, 8) } ?: 0
        val step = .0105f * w
        val bar = Path()
        for (i in 0 until 8) {
            val x = .815f * w + i * step
            bar.rewind()
            bar.moveTo(x + .003f * w, .93f * h); bar.lineTo(x + step - .0015f * w, .93f * h)
            bar.lineTo(x + step - .0045f * w, .956f * h); bar.lineTo(x, .956f * h); bar.close()
            fill.color = if (i < lit) theme.accent else Color.argb(70, 170, 190, 210)
            canvas.drawPath(bar, fill)
        }
        studioText(canvas, snapshot?.rangeKm?.let { "${it.roundToInt()} km" } ?: "— km", .975f * w, .958f * h,
            .036f * h, weight = 500, align = Paint.Align.RIGHT)

        // Keep media text and progress inside the left footer, short of the speed scale rail.
        if (showMusic) studioMusic(canvas, RectF(.025f * w, .915f * h, .14f * w, .99f * h), false)
    }

    private fun drawBavarianBase(canvas: Canvas, w: Float, h: Float) {
        val s = h / 720f
        val ink = theme.surface
        // Shade the map's edges so the instruments read; the middle stays clear. This also covers
        // the small "Google Maps" label and recentre button Android Auto prints on the right.
        fill.color = Color.BLACK
        for (right in listOf(false, true)) {
            val a = if (right) w else 0f
            val b = if (right) .63f * w else .37f * w
            fill.shader = LinearGradient(a, 0f, b, 0f, intArrayOf(alpha(ink, 245), alpha(ink, 225), alpha(ink, 0)),
                floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
            canvas.drawRect(minOf(a, b), 0f, maxOf(a, b), h, fill)
        }
        fill.shader = LinearGradient(0f, 0f, 0f, .14f * h, intArrayOf(alpha(ink, 210), alpha(ink, 0)), null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, .14f * h, fill)
        fill.shader = LinearGradient(0f, .84f * h, 0f, h, intArrayOf(alpha(ink, 0), alpha(ink, 235)), null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, .84f * h, w, h, fill)
        fill.shader = null
        val oldJoin = line.strokeJoin
        line.strokeJoin = Paint.Join.MITER

        for (right in listOf(false, true)) {
            // Dark well holding the reading.
            val well = Path().apply {
                moveTo(bavX(right, bavScale(bavTop) + .03f, w), bavTop * h)
                lineTo(bavX(right, bavScale(bavTip) + .022f, w), bavTip * h)
                lineTo(bavX(right, bavScale(bavBottom) + .03f, w), bavBottom * h)
                lineTo(bavX(right, bavWellEnd(bavBottom), w), bavBottom * h)
                lineTo(bavX(right, bavWellEnd(bavTip), w), bavTip * h)
                lineTo(bavX(right, bavWellEnd(bavTop), w), bavTop * h)
                close()
            }
            fill.shader = LinearGradient(bavX(right, .13f, w), 0f, bavX(right, .35f, w), 0f,
                intArrayOf(Color.argb(235, 3, 7, 13), Color.argb(175, 3, 7, 13), Color.argb(20, 3, 7, 13)),
                floatArrayOf(0f, .6f, 1f), Shader.TileMode.CLAMP)
            canvas.drawPath(well, fill); fill.shader = null
            line.shader = null; line.color = Color.argb(120, 165, 200, 235); line.strokeWidth = 1.5f * s
            canvas.drawPath(bavPath(right, w, h, bavTop, bavBottom) { bavScale(it) + if (it == bavTip) .022f else .03f }, line)
            line.color = Color.argb(45, 165, 200, 235)
            canvas.drawPath(bavPath(right, w, h, bavTop, bavBottom, ::bavWellEnd), line)

            // Soft, faceted diagonal accent inside each instrument: a premium glass bevel,
            // not a solid panel, so the projected map remains visible through it.
            val bevel = Path().apply {
                moveTo(bavX(right, .155f, w), .43f * h)
                lineTo(bavX(right, .19f, w), .37f * h)
                lineTo(bavX(right, .30f, w), .75f * h)
                lineTo(bavX(right, .25f, w), .75f * h)
                close()
            }
            fill.shader = LinearGradient(bavX(right, .17f, w), .4f * h,
                bavX(right, .29f, w), .75f * h,
                intArrayOf(Color.TRANSPARENT, alpha(if (right) theme.charge else theme.accent, 65),
                    alpha(if (right) theme.charge else theme.accent, 28)), floatArrayOf(0f, .62f, 1f), Shader.TileMode.CLAMP)
            canvas.drawPath(bevel, fill)
            fill.shader = null

            // Ticks and figures along the scale.
            val align = if (right) Paint.Align.RIGHT else Paint.Align.LEFT
            for (i in 0..24) {
                val t = i / 24f
                val y = bavY(t)
                val major = if (right) i % 6 == 0 else i % 4 == 0
                line.color = if (major) Color.argb(235, 226, 236, 246) else Color.argb(110, 200, 215, 232)
                line.strokeWidth = (if (major) 2.2f else 1.2f) * s
                val x1 = bavScale(y) - .012f
                val x0 = x1 - if (major) .026f else .013f
                canvas.drawLine(bavX(right, x0, w), y * h, bavX(right, x1, w), y * h, line)
                if (major) {
                    val label = if (right) (-bavKwFull + 2f * bavKwFull * t).roundToInt().let { if (it < 0) "−${-it}" else "$it" }
                        else bavSpeedMarks[i / 4].roundToInt().toString()
                    studioText(canvas, label, bavX(right, bavScale(y) + .004f, w), y * h + .012f * h, .033f * h,
                        theme.secondary, 500, align = align)
                }
            }

            // Brushed-metal rail outside, with a fine highlight and an accent edge.
            line.color = Color.BLACK; line.strokeWidth = 16f * s
            line.shader = LinearGradient(0f, bavTop * h, 0f, bavBottom * h,
                intArrayOf(Color.rgb(57, 71, 86), Color.rgb(157, 178, 196), Color.rgb(109, 130, 149), Color.rgb(54, 66, 80)),
                floatArrayOf(0f, .45f, .62f, 1f), Shader.TileMode.CLAMP)
            canvas.drawPath(bavPath(right, w, h, bavTop - .01f, bavBottom + .01f, ::bavRail), line)
            line.shader = null
            line.color = Color.argb(170, 228, 236, 243); line.strokeWidth = 1.3f * s
            canvas.drawPath(bavPath(right, w, h, bavTop, bavBottom) { bavRail(it) + .008f }, line)
            line.color = alpha(theme.accent, 150); line.strokeWidth = 2.4f * s
            canvas.drawPath(bavPath(right, w, h, bavTop + .03f, bavBottom - .03f) { bavRail(it) - .011f }, line)
        }
        line.strokeJoin = oldJoin

        // Notch around the car's own gear letter.
        val g = GEAR_X * w
        val notch = Path().apply {
            moveTo(g - .09f * w, 0f); lineTo(g - .06f * w, .112f * h); lineTo(g + .06f * w, .112f * h); lineTo(g + .09f * w, 0f)
        }
        fill.color = alpha(ink, 235); canvas.drawPath(Path(notch).apply { close() }, fill)
        line.color = Color.argb(150, 190, 210, 230); line.strokeWidth = 1.5f * s; canvas.drawPath(notch, line)
        line.color = alpha(theme.accent, 200); line.strokeWidth = 2.5f * s
        canvas.drawLine(g - .02f * w, .112f * h, g + .02f * w, .112f * h, line)

        // Fine lines either side of the car's READY on the bottom line.
        for (side in listOf(-1f, 1f)) {
            val a = .5f * w + side * .085f * w
            val b = .5f * w + side * .2f * w
            line.shader = LinearGradient(a, 0f, b, 0f, alpha(theme.accent, 200), alpha(theme.accent, 0), Shader.TileMode.CLAMP)
            line.color = Color.BLACK; line.strokeWidth = 2f * s
            canvas.drawLine(a, .9f * h, b, .9f * h, line)
            line.shader = null
        }
    }


    // ---- CarPlay directions card ----------------------------------------------------------

    /**
     * Where Di-Connect's directions card goes on Android Auto: top centre under the clock, like the
     * car's own navigation card, or top centre of the map for a theme with its own map window.
     */
    private fun directionsBox(w: Float, h: Float, withJourney: Boolean): RectF {
        when (theme.layout) {
            ClusterTheme.Layout.AURORA_OPEN -> return RectF(.69f*w,.59f*h,.975f*w,(if(withJourney) .805f else .765f)*h)
            ClusterTheme.Layout.HORIZON_RIBBON -> return RectF(.035f*w,.62f*h,.35f*w,(if(withJourney) .81f else .775f)*h)
            ClusterTheme.Layout.ORBIT_GLASS -> return RectF(.825f*w,.35f*h,.985f*w,(if(withJourney) .78f else .65f)*h)
            ClusterTheme.Layout.NIGHTFALL_AUDIO -> return RectF(.70f*w,.30f*h,.975f*w,(if(withJourney) .49f else .455f)*h)
            ClusterTheme.Layout.SMOKED_GLASS -> return RectF(.71f*w,.37f*h,.97f*w,(if(withJourney) .66f else .59f)*h)
            ClusterTheme.Layout.AURUM_TOUR -> return RectF(.04f*w,.34f*h,.35f*w,(if(withJourney) .64f else .58f)*h)
            ClusterTheme.Layout.WOODLAND_RETREAT -> return RectF(.715f*w,.35f*h,.98f*w,(if(withJourney) .70f else .63f)*h)
            ClusterTheme.Layout.TURBINE_LUXURY -> return RectF(.62f*w, .17f*h, .975f*w, (if(withJourney) .40f else .35f)*h)
            ClusterTheme.Layout.PERFORMANCE_COCKPIT -> return RectF(.72f*w, .49f*h, .975f*w, (if(withJourney) .77f else .71f)*h)
            ClusterTheme.Layout.MUSIC_PANORAMA -> return RectF(.29f*w, .665f*h, .60f*w, (if(withJourney) .875f else .835f)*h)
            ClusterTheme.Layout.DAYLIGHT_FUTURE -> return RectF(.46f*w, .67f*h, .96f*w, (if(withJourney) .88f else .83f)*h)
            else -> Unit
        }

        // Isar Drive: a little lower, clear of the gear notch.
        if (theme.layout == ClusterTheme.Layout.BAVARIAN)
            return RectF(.37f * w, .14f * h, .63f * w, (if (withJourney) .43f else .35f) * h)
        // Music Lounge keeps its guidance on the map side, away from the music instruments.
        if (theme.layout == ClusterTheme.Layout.MUSIC_LOUNGE)
            return RectF(.69f * w, (if (withJourney) .59f else .67f) * h, .97f * w, .88f * h)
        // Full-map layouts from before the turn-card flag left this right-hand space for Google's
        // card. With Google's card gone, Di-Connect's own turn card sits there, journey below it.
        if (usesRightDirections()) return RectF(RIGHT_LEFT * w, .42f * h, RIGHT_RIGHT * w, .62f * h)
        val (from, to) = theme.mapWindow ?: (0f to 1f)
        val centre = (from + to) / 2f * w
        val half = .135f * w
        // Taller only when the phone sent journey details (time left, distance, arrival).
        return RectF(centre - half, .12f * h, centre + half, (if (withJourney) .41f else .33f) * h)
    }

    // ---- split directions ---------------------------------------------------------------------
    // The next turn (arrow, distance, road) and the journey (time left, distance left, arrival)
    // can sit in different places. A layout that returns a [journeyBox] gets the journey as its
    // own panel; every other layout keeps one combined card.

    /** Set while the turn card draws in split mode, so it leaves the journey out. */
    private var journeyHidden = false

    /** Where this layout puts the journey on its own, or null to keep it in the turn card. */
    private fun journeyBox(w: Float, h: Float): RectF? =
        if (usesRightDirections()) RectF(RIGHT_LEFT * w, .645f * h, RIGHT_RIGHT * w, .715f * h) else null

    /** Layouts drawn for a full map with no directions spot of their own. */
    private fun usesRightDirections() = theme.mapWindow == null && !isConceptLayout() && !isNine() &&
        theme.layout !in setOf(ClusterTheme.Layout.BAVARIAN, ClusterTheme.Layout.MUSIC_LOUNGE)

    private fun drawDirections(canvas: Canvas, w: Float, h: Float, next: ClusterTurnGuidance) {
        val split = journeyBox(w, h)
        val parts = journeyParts(next)
        if (split == null || parts.isEmpty()) {
            drawCard(canvas, w, h, next, directionsBox(w, h, parts.isNotEmpty()))
            return
        }
        journeyHidden = true
        try { drawCard(canvas, w, h, next, directionsBox(w, h, false)) } finally { journeyHidden = false }
        drawJourney(canvas, split, parts)
    }

    /** The journey as its own panel: one column per detail, or one row each in a tall panel. */
    private fun drawJourney(canvas: Canvas, box: RectF, parts: List<String>) {
        val h = height.toFloat()
        val daylight = theme.layout == ClusterTheme.Layout.DAYLIGHT_FUTURE && !theme.id.endsWith("daylight-dusk")
        val radius = minOf(box.height() / 2f, .025f * h)
        if (isConceptLayout()) {
            fill.alpha = 255
            fill.shader = LinearGradient(box.left, box.top, box.right, box.bottom,
                if (daylight) Color.argb(248, 250, 251, 251) else Color.argb(240, 20, 30, 40),
                if (daylight) Color.argb(235, 232, 239, 242) else Color.argb(245, 4, 12, 20), Shader.TileMode.CLAMP)
            canvas.drawRoundRect(box, radius, radius, fill); fill.shader = null
            line.shader = null; line.color = withAlpha(theme.text, 70); line.strokeWidth = 1.2f
            canvas.drawRoundRect(box, radius, radius, line)
        } else cardPanel(canvas, box, .03f * h) // the same material as this theme's turn card
        val tall = box.height() > box.width()
        val count = parts.size
        val size = minOf(.032f * h, if (tall) box.height() / count * .4f else box.height() * .42f)
        parts.forEachIndexed { i, part ->
            val colour = theme.text
            if (tall) {
                val rowH = box.height() / count
                studioText(canvas, part, box.centerX(), box.top + rowH * i + rowH / 2f + size * .35f, size, colour, 500,
                    width = box.width() - .03f * h, align = Paint.Align.CENTER)
            } else {
                val colW = box.width() / count
                val cx = box.left + colW * i + colW / 2f
                studioText(canvas, part, cx, box.centerY() + size * .35f, size, colour, 500,
                    width = colW - .02f * h, align = Paint.Align.CENTER)
                if (i > 0) {
                    line.color = withAlpha(theme.text, 45)
                    canvas.drawLine(box.left + colW * i, box.top + box.height() * .25f, box.left + colW * i, box.bottom - box.height() * .25f, line)
                }
            }
        }
    }

    /** "12min · 9.7 km · Arrive 2:54 pm" from whatever journey details the phone sent, or null. */
    private fun journeyLine(next: ClusterTurnGuidance): String? =
        journeyParts(next).takeIf { it.isNotEmpty() && !journeyHidden }?.joinToString("  ·  ")

    /** Time left, distance left and arrival time, each only when the phone sent it. */
    private fun journeyParts(next: ClusterTurnGuidance): List<String> {
        val parts = mutableListOf<String>()
        next.remainingSeconds?.takeIf { it > 0 }?.let { seconds ->
            val hours = (seconds / 3600).toInt()
            val minutes = ((seconds % 3600) / 60).toInt()
            parts += if (hours > 0) context.getString(R.string.turn_card_info_duration_hm, hours, minutes)
                else context.getString(R.string.turn_card_info_duration_m, minutes)
        }
        next.remainingMeters?.takeIf { it > 0 }?.let { parts += context.getString(R.string.turn_card_info_km, it / 1000f) }
        next.arrivalEpochSeconds?.takeIf { it > 0 }?.let {
            parts += context.getString(R.string.turn_card_info_arrival, SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(it * 1000L)))
        }
        return parts
    }

    /**
     * Moves the turn card by the driver's saved offset, clamped so the whole card stays on the
     * panel. Only the guidance moves: the music plate, speed, flow and footer keep their places.
     */
    private fun placeTurnCard(box: RectF, w: Float, h: Float) {
        val (xPercent, yPercent) = ClusterThemeStore.guidanceOffset(context, theme.id)
        if (xPercent == 0 && yPercent == 0) return
        box.offset(xPercent / 100f * w, yPercent / 100f * h)
        val marginX = .005f * w
        val marginY = .005f * h
        val maxLeft = (w - box.width() - marginX).coerceAtLeast(marginX)
        val maxTop = (h - box.height() - marginY).coerceAtLeast(marginY)
        box.offsetTo(box.left.coerceIn(marginX, maxLeft), box.top.coerceIn(marginY, maxTop))
    }

    private fun drawCard(canvas: Canvas, w: Float, h: Float, next: ClusterTurnGuidance,
                         box: RectF = RectF(CARD_LEFT * w, CARD_TOP * h, CARD_RIGHT * w, CARD_BOTTOM * h)) {
        placeTurnCard(box, w, h)
        clearOfMusic(box)
        val s = h / 720f
        if (isOpenLayout()) {
            drawOpenDirections(canvas,w,h,next,box)
            return
        }
        if (theme.layout in setOf(ClusterTheme.Layout.SMOKED_GLASS, ClusterTheme.Layout.AURUM_TOUR, ClusterTheme.Layout.WOODLAND_RETREAT)) {
            drawAtelierDirections(canvas,w,h,next,box)
            return
        }
        if (isConceptLayout()) {
            drawConceptDirections(canvas, w, h, next, box)
            return
        }
        cardPanel(canvas, box, .03f * h)
        val side = .1f * h
        val gx = box.left + .03f * h
        val gy = box.top + .03f * h
        val icon = if (next.icon in HudRoundaboutGlyph.ICONS) {
            roundabout.exitNumber = next.roundaboutExit; glyphRes = 0; roundabout
        } else {
            val res = clusterTurnGlyphRes(next.icon)
            if (res != glyphRes) { glyph = ContextCompat.getDrawable(context, res)?.mutate()?.apply { setTint(theme.accent) }; glyphRes = res }
            glyph
        }
        val image = turnImage?.takeUnless { it.isRecycled || NavDemo.active }
        if (image != null) {
            rect.set(gx, gy, gx + side, gy + side); canvas.drawBitmap(image, null, rect, art)
        } else {
            icon?.setBounds(gx.toInt(), gy.toInt(), (gx + side).toInt(), (gy + side).toInt())
            icon?.draw(canvas)
        }
        val textLeft = gx + side + .025f * h
        val textWidth = box.right - .03f * h - textLeft
        type(.055f * h, theme.text, 700)
        ProjectedTextFinish.draw(context, false, canvas, fit(distanceLabel(next.distanceMeters), textWidth), textLeft, gy + .06f * h, text)
        val road = if (next.roundaboutExit in 1..9) context.getString(R.string.turn_card_exit, next.roundaboutExit) else next.road
        if (road.isNotEmpty()) {
            type(.032f * h, theme.text, 400)
            ProjectedTextFinish.draw(context, false, canvas, fit(road, textWidth), textLeft, gy + .11f * h, text)
        }
        // Android Auto sends no arrival time with the turn, so the short card stops at the road.
        if (box.height() < .25f * h) return
        fill.shader = null; fill.color = Color.argb(46, 255, 255, 255)
        canvas.drawRect(box.left + .03f * h, box.top + .19f * h, box.right - .03f * h, box.top + .19f * h + 1.2f * s, fill)
        journeyLine(next)?.let { info ->
            type(.028f * h, theme.secondary, 500)
            ProjectedTextFinish.draw(context, false, canvas, fit(info, box.width() - .06f * h), box.left + .03f * h, box.top + .25f * h, text)
        }
    }

    private fun drawConceptDirections(canvas:Canvas,w:Float,h:Float,next:ClusterTurnGuidance,box:RectF) {
        val daylight=theme.layout==ClusterTheme.Layout.DAYLIGHT_FUTURE && !theme.id.endsWith("daylight-dusk")
        val vertical=false
        val radius=if(vertical) .015f*h else .025f*h
        fill.alpha=255;fill.shader=LinearGradient(box.left,box.top,box.right,box.bottom,
            if(daylight) Color.argb(248,250,251,251) else Color.argb(242,22,32,42),
            if(daylight) Color.argb(235,232,239,242) else Color.argb(245,4,13,22),Shader.TileMode.CLAMP)
        canvas.drawRoundRect(box,radius,radius,fill);fill.shader=null
        line.color=if(daylight) Color.WHITE else withAlpha(theme.text,90);line.strokeWidth=1.2f
        canvas.drawRoundRect(box,radius,radius,line)
        val side=if(vertical) .10f*h else .09f*h
        val gx=box.left+.025f*h;val gy=box.top+.03f*h
        val res=clusterTurnGlyphRes(next.icon)
        val direction=if(next.icon in HudRoundaboutGlyph.ICONS) {
            roundabout.exitNumber=next.roundaboutExit;roundabout.setTint(theme.accent);roundabout
        } else ContextCompat.getDrawable(context,res)?.mutate()?.apply{setTint(theme.accent)}
        val ax=if(vertical) box.centerX()-side/2 else gx
        direction?.setBounds(ax.toInt(),gy.toInt(),(ax+side).toInt(),(gy+side).toInt());direction?.draw(canvas)
        val tx=if(vertical) box.centerX() else gx+side+.025f*h
        val alignment=if(vertical) Paint.Align.CENTER else Paint.Align.LEFT
        val available=if(vertical) box.width()-.04f*h else box.right-tx-.025f*h
        val y=if(vertical) gy+side+.065f*h else gy+.047f*h
        studioText(canvas,distanceLabel(next.distanceMeters),tx,y,.049f*h,weight=500,width=available,align=alignment)
        val road=next.road.ifBlank { if(next.roundaboutExit in 1..9) context.getString(R.string.turn_card_exit,next.roundaboutExit) else "" }
        if(road.isNotBlank()) studioText(canvas,road,tx,y+.046f*h,.028f*h,theme.secondary,width=available,align=alignment)
        journeyLine(next)?.let { journey ->
            if(vertical) {
                // Stack actual journey fields in the side rail rather than squash one long line.
                val parts=journey.split("  ·  ")
                parts.forEachIndexed {i,part -> studioText(canvas,part,box.centerX(),box.bottom-.15f*h+(i*.045f*h),
                    .025f*h,theme.secondary,width=box.width()-.035f*h,align=Paint.Align.CENTER)}
            } else {
                line.color=withAlpha(theme.secondary,55);line.strokeWidth=1f
                val separator=box.bottom-.065f*h
                canvas.drawLine(box.left+.025f*h,separator,box.right-.025f*h,separator,line)
                studioText(canvas,journey,box.left+.025f*h,box.bottom-.024f*h,.025f*h,theme.secondary,width=box.width()-.05f*h)
            }
        }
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

    internal companion object {
        const val GEAR_X = .501f
        const val SPEED_X = .15f
        const val BAR_LEFT = .065f
        const val BAR_RIGHT = .235f
        const val BOTTOM_TOP = .905f
        const val BOTTOM_BOTTOM = .975f
        const val ODO_LEFT = .825f
        const val MUSIC_LEFT = .758f
        const val MUSIC_RIGHT = .884f
        const val MUSIC_TOP = .125f
        const val MUSIC_BOTTOM = .379f
        const val AA_LABEL_COVER = .775f
        const val RIGHT_LEFT = .70f
        const val RIGHT_RIGHT = .97f
        /** How quickly a power reading glides to a new value; about 1 s to settle. */
        const val SMOOTH_MS = 300.0
        /** About 0.3 kW: closer than this the bar stops gliding and shows the reading. */
        const val SMOOTH_SETTLE_AMPS = 1f
        private val FUEL_GOLD = Color.rgb(255, 196, 64)
        const val SIDEBAR_RIGHT = .205f
        const val DECK_TOP = .84f
        const val DECK_HUMP = .75f
        /** CarPlay only: where Google's card sits in Android Auto. */
        const val CARD_LEFT = .755f
        const val CARD_RIGHT = .985f
        const val CARD_TOP = .41f
        const val CARD_BOTTOM = .70f

        private val SEGMENTS = mapOf(
            '0' to "abcdef", '1' to "bc", '2' to "abdeg", '3' to "abcdg", '4' to "bcfg",
            '5' to "acdfg", '6' to "acdefg", '7' to "abc", '8' to "abcdefg", '9' to "abcdfg", '-' to "g",
        )

        private val DIGITS = mapOf(
            '0' to listOf("01110", "10001", "10011", "10101", "11001", "10001", "01110"),
            '1' to listOf("00100", "01100", "00100", "00100", "00100", "00100", "01110"),
            '2' to listOf("01110", "10001", "00001", "00110", "01000", "10000", "11111"),
            '3' to listOf("11110", "00001", "00001", "01110", "00001", "00001", "11110"),
            '4' to listOf("00010", "00110", "01010", "10010", "11111", "00010", "00010"),
            '5' to listOf("11111", "10000", "11110", "00001", "00001", "10001", "01110"),
            '6' to listOf("00110", "01000", "10000", "11110", "10001", "10001", "01110"),
            '7' to listOf("11111", "00001", "00010", "00100", "01000", "01000", "01000"),
            '8' to listOf("01110", "10001", "10001", "01110", "10001", "10001", "01110"),
            '9' to listOf("01110", "10001", "10001", "01111", "00001", "00010", "01100"),
            '—' to listOf("00000", "00000", "00000", "11111", "00000", "00000", "00000"),
        )
    }
}

