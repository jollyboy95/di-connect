package com.shilapi.xcertplay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import android.widget.FrameLayout
import com.andrerinas.openheadunit.DiConnectViews
import com.shilapi.xcertplay.hud.ClusterTurnGuidance
import com.shilapi.xcertplay.media.CarPlayNowPlaying

/**
 * The cluster layer for one connection. It shows the chosen theme and swaps it live when the
 * driver picks another on the Themes screen, carrying over the latest vehicle values and guidance.
 */
internal class ClusterThemeFrame(context: Context, private val connection: ClusterConnection) : FrameLayout(context) {
    private var snapshot: GwmVehicleData.Snapshot? = null
    private var guidance: ClusterTurnGuidance? = null
    private var turnImageBytes: ByteArray? = null
    private var turnImage: android.graphics.Bitmap? = null
    private var shownTheme: ClusterTheme? = null
    private var attachedMapWindow = DiConnectViews.MapWindow.FULL
    private var current: View? = null
    internal val displayedThemeId: String? get() = shownTheme?.id
    private var stopObserving: (() -> Unit)? = null
    private var mapPreviewRequest: ((DiConnectViews.MapWindow) -> Boolean)? = null

    fun setMapPreviewRequest(request: (DiConnectViews.MapWindow) -> Boolean) {
        mapPreviewRequest = request
        syncSelection()
    }

    fun onMapPreviewReady() = syncSelection()

    init { show(ClusterThemeStore.selected(context, connection)) }

    fun setMapWindow(window: DiConnectViews.MapWindow) {
        attachedMapWindow = window
        (current as? ThemedClusterView)?.setMapWindow(window)
        // The map and preference can arrive in either order. Apply an already-selected theme
        // as soon as its real map window is attached; do not require another gallery tap.
        syncSelection()
    }

    fun setSnapshot(next: GwmVehicleData.Snapshot?) {
        snapshot = next
        push()
    }

    fun setGuidance(next: ClusterTurnGuidance?) {
        guidance = next
        push()
    }

    /** Google's arrow for the next turn, as the phone sent it (PNG), or null to draw our own arrow. */
    fun setTurnImage(bytes: ByteArray?) {
        if (bytes == null && turnImageBytes == null) return
        if (bytes != null && turnImageBytes?.contentEquals(bytes) == true) return
        turnImageBytes = bytes?.copyOf()
        turnImage = bytes?.takeIf { it.size <= 262_144 }?.let {
            runCatching { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull()
        }
        push()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        stopObserving = ClusterThemeStore.observe(context) { post { if (isAttachedToWindow) syncSelection() } }
        syncSelection()
    }

    private fun syncSelection() {
        val theme = ClusterThemeStore.selected(context, connection)
        // Do not put a layout over a map it is not compatible with. The current local
        // aperture (not the saved selection) determines whether the render is safe.
        val needsWindow = theme.requiresAttachedMap || shownTheme?.requiresAttachedMap == true
        val requestedWindow = theme.projectionWindow
        if (needsWindow && requestedWindow != attachedMapWindow) {
            if (connection != ClusterConnection.ANDROID_AUTO ||
                mapPreviewRequest?.invoke(requestedWindow) != true) return
            // The existing map now fits inside (but may not fill) this reserved aperture.
            // Future service discovery still uses the saved choice for a native-sized map.
            attachedMapWindow = requestedWindow
            (current as? ThemedClusterView)?.setMapWindow(requestedWindow)
        }
        if (theme.id == displayedThemeId) current?.invalidate() else show(theme)
    }

    override fun onDetachedFromWindow() {
        stopObserving?.invoke()
        stopObserving = null
        super.onDetachedFromWindow()
    }

    private fun show(theme: ClusterTheme) {
        current?.let(::removeView)
        val view = create(context, theme, connection)
        current = view
        shownTheme = theme
        (view as? ThemedClusterView)?.setMapWindow(attachedMapWindow)
        addView(view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        push()
    }

    private fun push() {
        when (val view = current) {
            is ThemedClusterView -> { view.setSnapshot(snapshot); view.setGuidance(guidance); view.setTurnImage(turnImage) }
            is GwmAndroidAutoClusterView -> { view.setSnapshot(snapshot); view.setGuidance(guidance) }
            is GwmClusterHudView -> { view.setSnapshot(snapshot); view.setGuidance(guidance) }
        }
    }

    companion object {
        fun create(context: Context, theme: ClusterTheme, connection: ClusterConnection, preview: Boolean = false): View =
            when (theme.native) {
                ClusterConnection.ANDROID_AUTO -> GwmAndroidAutoClusterView(context)
                ClusterConnection.CARPLAY -> GwmClusterHudView(context)
                null -> ThemedClusterView(context, theme, connection, preview)
            }
    }
}

/** Gallery pictures drawn by the real renderers over a stand-in map, so a preview never lies. */
internal object ClusterThemePreview {
    /**
     * Gallery pictures are drawn at 720x270 (two across fill well under that on the head unit) and
     * kept in a 24 MB LRU, so a long gallery no longer holds every picture it ever drew (58 themes
     * at 960x360 came to over 150 MB) and a revisit still opens instantly.
     */
    private const val GALLERY_WIDTH = 720
    private const val GALLERY_HEIGHT = 270
    private val cache = object : android.util.LruCache<Pair<String, ClusterConnection>, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: Pair<String, ClusterConnection>, value: Bitmap) = value.byteCount
    }

    fun bitmap(context: Context, theme: ClusterTheme, connection: ClusterConnection,
               width: Int = GALLERY_WIDTH, height: Int = GALLERY_HEIGHT): Bitmap =
        cache.get(theme.id to connection) ?: render(context, theme, connection, width, height).also { cache.put(theme.id to connection, it) }

    /** The picture if it is already drawn, so the gallery can show it at once and draw the rest after. */
    fun cached(theme: ClusterTheme, connection: ClusterConnection): Bitmap? = cache.get(theme.id to connection)

    /** Drops a theme's cached pictures, for example after the Co-Pilot photo changes. */
    fun forget(id: String) {
        cache.snapshot().keys.filter { it.first == id }.forEach { cache.remove(it) }
    }

    fun render(context: Context, theme: ClusterTheme, connection: ClusterConnection, width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawMap(canvas, width.toFloat(), height.toFloat(), theme.projectionWindow)
        val view = ClusterThemeFrame.create(context, theme, connection, preview = true)
        val sample = GwmVehicleData.Snapshot(54f, "D", 58f, 523f, 19f, SystemClock.elapsedRealtime(), 34868f, 35f)
        val guidance = ClusterTurnGuidance(3, 0, 300, "Harbour Road", arrivalEpochSeconds = System.currentTimeMillis() / 1000 + 1500)
        when (view) {
            is ThemedClusterView -> {
                view.setSnapshot(sample); view.setGuidance(guidance)
                view.setPreviewMusic(ClusterMusicState.Snapshot(CarPlayNowPlaying(title = "Blue Hour", artist = "Demo Track",
                    durationMillis = 200_000L, elapsedMillis = 90_000L, playing = false)))
            }
            is GwmAndroidAutoClusterView -> view.setSnapshot(sample)
            is GwmClusterHudView -> { view.setSnapshot(sample); view.setGuidance(guidance) }
        }
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, width, height)
        view.draw(canvas)
        return bitmap
    }

    /**
     * A fictional harbour map in a low-contrast palette. The road hierarchy and map window
     * resemble a projection without imitating either provider's UI or inventing a provider card.
     */
    internal fun drawMap(canvas: Canvas, width: Float, height: Float, window: DiConnectViews.MapWindow) {
        val exact = window.pixels(width.toInt(),height.toInt())
        val left = exact.left.toFloat()
        val right = exact.right.toFloat()
        val top = exact.top.toFloat()
        val bottom = exact.bottom.toFloat()
        val w = right - left
        val h = bottom - top
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawColor(Color.rgb(12, 19, 26))
        canvas.save()
        canvas.clipPath(window.visualPath(width.toInt(), height.toInt()))
        canvas.translate(left, top)
        paint.shader = LinearGradient(0f, 0f, w, h, Color.rgb(24, 35, 43), Color.rgb(32, 43, 50), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        val harbour = Path().apply {
            moveTo(w * .50f, 0f)
            cubicTo(w * .59f, h * .08f, w * .61f, h * .24f, w * .72f, h * .25f)
            cubicTo(w * .85f, h * .26f, w * .82f, h * .43f, w, h * .47f)
            lineTo(w, 0f)
            close()
        }
        paint.color = Color.rgb(17, 32, 43)
        canvas.drawPath(harbour, paint)
        fun greenSpace(vararg points: Float) {
            paint.color = Color.rgb(28, 47, 44)
            canvas.drawPath(mapPath(w, h, *points).apply { close() }, paint)
        }
        greenSpace(.08f, .24f, .22f, .18f, .28f, .36f, .23f, .46f, .12f, .40f)
        greenSpace(.68f, .70f, .77f, .61f, .86f, .67f, .87f, .81f, .78f, .91f, .67f, .86f)

        fun road(color: Int, stroke: Float, vararg points: Float) =
            drawMapStroke(canvas, paint, mapPath(w, h, *points), color, h * stroke)

        val lane = Color.rgb(48, 59, 66)
        road(lane, .003f, -.03f, .31f, .14f, .45f, .25f, .46f, .32f, .35f, .40f, .31f)
        road(lane, .003f, -.03f, .57f, .12f, .52f, .25f, .61f, .36f, .59f, .43f, .49f)
        road(lane, .003f, .02f, .84f, .19f, .76f, .30f, .82f, .46f, .78f, .52f, .64f)
        road(lane, .003f, .13f, 1.05f, .19f, .76f, .14f, .45f, .23f, .10f)
        road(lane, .003f, .29f, 1.05f, .35f, .76f, .32f, .55f, .36f, .44f, .34f, .08f)
        road(lane, .003f, .48f, 1.05f, .50f, .87f, .60f, .73f, .59f, .56f, .68f, .44f)
        road(lane, .003f, .59f, .91f, .77f, .91f, .91f, .78f, 1.02f, .80f)
        road(lane, .003f, .67f, .57f, .77f, .61f, .88f, .59f, .92f, .50f, 1.01f, .53f)
        road(lane, .003f, .88f, 1.03f, .87f, .81f, .92f, .69f, .92f, .50f)

        val arterial = Color.rgb(65, 78, 84)
        road(arterial, .005f, -.03f, .73f, .12f, .66f, .28f, .69f, .43f, .60f, .57f, .64f, .71f, .55f, .85f, .53f, 1.02f, .63f)
        road(arterial, .005f, .36f, -.04f, .40f, .20f, .44f, .31f, .51f, .42f, .58f, .42f, .69f, .34f, .79f, .40f)
        road(arterial, .005f, .41f, 1.04f, .45f, .87f, .51f, .76f, .57f, .64f, .55f, .50f, .51f, .42f)
        road(arterial, .005f, .61f, 1.04f, .65f, .82f, .71f, .74f, .87f, .71f, 1.02f, .87f)

        val route = mapPath(w, h, .48f, .82f, .51f, .76f, .57f, .64f, .55f, .50f, .51f, .42f, .44f, .31f, .40f, .20f)
        drawMapStroke(canvas, paint, route, Color.rgb(16, 32, 42), h * .026f)
        drawMapStroke(canvas, paint, route, Color.rgb(98, 161, 189), h * .011f)
        paint.color = Color.rgb(22, 43, 56)
        canvas.drawCircle(w * .48f, h * .82f, h * .019f, paint)
        paint.color = Color.rgb(169, 219, 236)
        canvas.drawCircle(w * .48f, h * .82f, h * .010f, paint)
        canvas.restore()
    }

    private fun mapPath(w: Float, h: Float, vararg points: Float) = Path().apply {
        moveTo(w * points[0], h * points[1])
        for (i in 2 until points.size step 2) lineTo(w * points[i], h * points[i + 1])
    }

    private fun drawMapStroke(canvas: Canvas, paint: Paint, path: Path, color: Int, width: Float) {
        paint.color = color
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.FILL
    }
}
