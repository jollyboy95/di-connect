package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader

/** Decorative surface only. It never sets a provider viewport or clips its TextureView. */
internal class RoadbookDashboard(private val w: Float, private val h: Float) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private fun x(v: Float) = v * w
    private fun y(v: Float) = v * h
    private fun Path.m(px: Float, py: Float) = moveTo(x(px), y(py))
    private fun Path.l(px: Float, py: Float) = lineTo(x(px), y(py))
    private fun Path.c(a: Float,b: Float,c: Float,d: Float,e: Float,f: Float) =
        cubicTo(x(a),y(b),x(c),y(d),x(e),y(f))

    // Rotate the divider in reference space without disturbing the outer rim or map provider.
    private fun bevelX(px: Float, py: Float) = px + .0165f - .023f * py
    private fun Path.bevelMove(px: Float, py: Float) = m(bevelX(px,py),py)
    private fun Path.bevelLine(px: Float, py: Float) = l(bevelX(px,py),py)
    private fun Path.bevelCurve(a: Float,b: Float,cx: Float,d: Float,e: Float,f: Float) =
        c(bevelX(a,b),b,bevelX(cx,d),d,bevelX(e,f),f)

    // Lift the speed ledge to the traced horizon, leaving its lower-rail join fixed.
    private fun shelfY(py: Float) = py - maxOf(0f,.936f-py)*.095f
    private fun Path.shelfMove(px: Float, py: Float) = m(px,shelfY(py))
    private fun Path.shelfLine(px: Float, py: Float) = l(px,shelfY(py))
    private fun Path.shelfCurve(a: Float,b: Float,cx: Float,d: Float,e: Float,f: Float) =
        c(a,shelfY(b),cx,shelfY(d),e,shelfY(f))

    // Measured against the gallery artwork's dashboard silhouette, not its title or margins.
    private fun rim(inset: Float) = Path().apply {
        val dx = inset * h / w
        val dy = inset
        m(.012f + dx, .145f)
        c(.013f + dx,.062f,.025f,.024f + dy,.069f,.021f + dy)
        c(.239f,.015f + dy,.568f,.013f + dy,.791f,.018f + dy)
        c(.927f,.021f + dy,.982f - dx,.010f + dy,.988f - dx,.128f)
        l(.988f - dx,.830f)
        c(.987f - dx,.918f,.970f - dx,.961f - dy,.934f,.961f - dy)
        l(.067f,.961f - dy)
        c(.025f,.961f - dy,.012f + dx,.928f,.012f + dx,.843f)
        close()
    }

    val opening = Path().apply {
        m(.018f,.146f)
        c(.020f,.060f,.038f,.043f,.076f,.042f)
        bevelLine(.719f,.036f)
        bevelCurve(.707f,.050f,.697f,.091f,.690f,.146f)
        bevelCurve(.674f,.270f,.658f,.559f,.640f,.775f)
        bevelCurve(.633f,.869f,.628f,.926f,.609f,.937f)
        shelfLine(.246f,.936f)
        shelfCurve(.237f,.934f,.227f,.862f,.207f,.774f)
        shelfCurve(.188f,.687f,.172f,.656f,.124f,.652f)
        shelfLine(.018f,.652f)
        close()
    }

    private val case = rim(0f)
    private val seating = rim(.016f)
    private val surface = Path().apply {
        fillType = Path.FillType.EVEN_ODD
        addPath(case)
        addPath(opening)
    }
    private val surround = Path().apply {
        fillType = Path.FillType.EVEN_ODD
        addRect(0f,0f,w,h,Path.Direction.CW)
        addPath(case)
    }

    // The metal divider has width across its cross-section, gently tapering at its heel.
    private val shoulder = Path().apply {
        bevelMove(.719f,.036f)
        bevelCurve(.707f,.050f,.697f,.091f,.690f,.146f)
        bevelCurve(.674f,.270f,.658f,.559f,.640f,.775f)
        bevelCurve(.633f,.869f,.628f,.926f,.609f,.937f)
        bevelCurve(.632f,.943f,.646f,.895f,.653f,.795f)
        bevelCurve(.668f,.579f,.689f,.276f,.703f,.160f)
        bevelCurve(.714f,.078f,.727f,.052f,.749f,.042f)
        bevelCurve(.740f,.037f,.729f,.034f,.719f,.036f)
        close()
    }
    private val shelfLip = Path().apply {
        shelfMove(.018f,.653f)
        shelfLine(.124f,.653f)
        shelfCurve(.172f,.657f,.188f,.688f,.207f,.775f)
        shelfCurve(.227f,.863f,.237f,.935f,.246f,.936f)
        shelfCurve(.235f,.942f,.222f,.869f,.201f,.783f)
        shelfCurve(.185f,.705f,.168f,.672f,.124f,.668f)
        shelfLine(.018f,.666f)
        close()
    }
    private val shoulderGlint = Path().apply {
        bevelMove(.722f,.042f)
        bevelCurve(.707f,.054f,.699f,.095f,.692f,.150f)
        bevelCurve(.677f,.273f,.661f,.561f,.643f,.777f)
        bevelCurve(.636f,.872f,.630f,.930f,.613f,.937f)
    }
    private val shoulderRecess = Path().apply {
        bevelMove(.745f,.045f)
        bevelCurve(.720f,.057f,.708f,.102f,.699f,.164f)
        bevelCurve(.682f,.285f,.664f,.573f,.650f,.793f)
        bevelCurve(.643f,.885f,.631f,.933f,.616f,.938f)
    }
    private val shelfGlint = Path().apply {
        shelfMove(.023f,.659f)
        shelfLine(.124f,.659f)
        shelfCurve(.172f,.662f,.188f,.694f,.207f,.781f)
        shelfCurve(.225f,.865f,.236f,.929f,.243f,.934f)
    }
    private val lowerRail = Path().apply {
        m(.025f,.929f)
        c(.038f,.939f,.084f,.947f,.157f,.946f)
        l(.921f,.946f)
        c(.955f,.946f,.970f,.940f,.982f,.914f)
        c(.972f,.940f,.958f,.961f,.922f,.961f)
        l(.071f,.961f)
        c(.044f,.961f,.030f,.948f,.025f,.929f)
        close()
    }
    private val lowerRailGlint = Path().apply {
        m(.025f,.932f)
        c(.040f,.949f,.088f,.954f,.152f,.953f)
        l(.921f,.953f)
        c(.955f,.953f,.972f,.943f,.981f,.917f)
    }
    private val upperRail = Path().apply {
        m(.014f,.147f)
        c(.017f,.055f,.038f,.025f,.071f,.023f)
        c(.251f,.018f,.568f,.019f,.792f,.022f)
        c(.922f,.024f,.979f,.015f,.986f,.126f)
    }
    private val upperSeat = Path().apply {
        m(.017f,.166f)
        c(.022f,.066f,.041f,.039f,.077f,.037f)
        c(.252f,.031f,.566f,.030f,.792f,.032f)
        c(.913f,.033f,.975f,.029f,.983f,.142f)
    }
    private val finish = LinearGradient(x(.69f),y(.12f),x(.91f),y(.94f),
        intArrayOf(0xff211e1c.toInt(),0xff131211.toInt(),0xff08090a.toInt(),0xff141210.toInt()),
        floatArrayOf(0f,.26f,.74f,1f),Shader.TileMode.CLAMP)
    private val shelfShadow = RadialGradient(x(.16f),y(.77f),y(.26f),
        intArrayOf(0xff1b1714.toInt(),0xff0c0b0b.toInt(),0x0014100e),
        floatArrayOf(0f,.57f,1f),Shader.TileMode.CLAMP)
    private val shoulderFinish = LinearGradient(x(.644f),y(.35f),x(.713f),y(.49f),
        intArrayOf(0xff201914.toInt(),0xff725a43.toInt(),0xff9a856f.toInt(),
            0xffb29e88.toInt(),0xff6a594b.toInt(),0xff302822.toInt()),
        floatArrayOf(0f,.21f,.42f,.51f,.68f,1f),Shader.TileMode.CLAMP)
    private val authoredShoulderFinish = LinearGradient(x(.644f),y(.35f),x(.713f),y(.49f),
        intArrayOf(0xff201914.toInt(),0xff574637.toInt(),0xff7b6857.toInt(),
            0xff8e7d6b.toInt(),0xff635346.toInt(),0xff302822.toInt()),
        floatArrayOf(0f,.21f,.42f,.51f,.68f,1f),Shader.TileMode.CLAMP)
    private val shoulderLight = RadialGradient(x(.71f),y(.092f),y(.48f),
        intArrayOf(0x72e9dccc,0x22c7b399,0x00251c15),
        floatArrayOf(0f,.36f,1f),Shader.TileMode.CLAMP)
    private val shelfFinish = LinearGradient(0f,y(.649f),0f,y(.936f),
        intArrayOf(0xffbca791.toInt(),0xff786654.toInt(),0xff3b2c22.toInt(),0xff120f0e.toInt()),
        floatArrayOf(0f,.23f,.65f,1f),Shader.TileMode.CLAMP)
    private val railFinish = LinearGradient(0f,y(.929f),0f,y(.961f),
        intArrayOf(0xff171311.toInt(),0xff2c221b.toInt(),0xffbea17f.toInt(),0xff534438.toInt()),
        floatArrayOf(0f,.53f,.76f,1f),Shader.TileMode.CLAMP)
    private val warmReflection = LinearGradient(0f,y(.041f),0f,y(.943f),
        intArrayOf(0xffe6d8c7.toInt(),0xffad9b87.toInt(),0xff645143.toInt(),0xff392c24.toInt()),
        floatArrayOf(0f,.34f,.76f,1f),Shader.TileMode.CLAMP)
    // Where the source reflection is present, keep a recessed edge instead of a second glint.
    private val authoredReflectionSeat = LinearGradient(0f,y(.041f),0f,y(.943f),
        intArrayOf(0xffe6d8c7.toInt(),0xff7c6855.toInt(),0xff625140.toInt(),
            0xff46382e.toInt(),0xff392c24.toInt()),
        floatArrayOf(0f,.20f,.37f,.77f,1f),Shader.TileMode.CLAMP)
    private val recessedMetal = LinearGradient(0f,y(.045f),0f,y(.940f),
        intArrayOf(0xad514535.toInt(),0xac221c18.toInt(),0xd5090808.toInt(),0x00171312),
        floatArrayOf(0f,.28f,.78f,1f),Shader.TileMode.CLAMP)
    private val shelfReflection = LinearGradient(x(.018f),y(.659f),x(.244f),y(.894f),
        intArrayOf(0xffbba68b.toInt(),0xffede0c7.toInt(),0xff6e5746.toInt(),0xff332720.toInt()),
        floatArrayOf(0f,.40f,.68f,1f),Shader.TileMode.CLAMP)
    private val outerSilver = LinearGradient(x(.06f),0f,x(.72f),h,
        intArrayOf(0xff6b6a71.toInt(),0xffd4d2d8.toInt(),0xff342f2b.toInt(),0xff9d9091.toInt()),
        floatArrayOf(0f,.17f,.67f,1f),Shader.TileMode.CLAMP)
    private val upperSilver = LinearGradient(x(.015f),0f,x(.986f),0f,
        intArrayOf(0xff625851.toInt(),0xffdfdbdf.toInt(),0xffa8a4ad.toInt(),
            0xff4d494e.toInt(),0xffa7a0a4.toInt(),0xff545053.toInt()),
        floatArrayOf(0f,.12f,.36f,.62f,.88f,1f),Shader.TileMode.CLAMP)
    private val upperSeatFinish = LinearGradient(x(.017f),0f,x(.983f),0f,
        intArrayOf(0xff2e2724.toInt(),0xff645445.toInt(),0xff141211.toInt(),
            0xff2c2520.toInt(),0xff4f4136.toInt(),0xff211d1d.toInt()),
        floatArrayOf(0f,.12f,.34f,.64f,.86f,1f),Shader.TileMode.CLAMP)
    private val lowerSilver = LinearGradient(x(.024f),0f,x(.981f),0f,
        intArrayOf(0xff544944.toInt(),0xffecdcc0.toInt(),0xffdec3a0.toInt(),
            0xff8e7661.toInt(),0xfff0dfcb.toInt(),0xff61524a.toInt()),
        floatArrayOf(0f,.13f,.39f,.70f,.96f,1f),Shader.TileMode.CLAMP)
    private val innerWarm = LinearGradient(x(.16f),0f,x(.37f),h,
        intArrayOf(0xffab9476.toInt(),0xff5b4a3a.toInt(),0xff302620.toInt(),0xffd1b08c.toInt()),
        floatArrayOf(0f,.25f,.58f,1f),Shader.TileMode.CLAMP)
    private val grain = BitmapShader(brushedGrain,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT)

    fun draw(canvas: Canvas, approvedTrim: ArtworkThemeOverlay? = null) {
        // Layer 2; the shorter rectangular provider window lies behind the contoured shell.
        paint.style = Paint.Style.FILL
        paint.color = 0xff080809.toInt()
        canvas.drawPath(surround,paint)
        paint.shader = finish
        canvas.drawPath(surface,paint)
        paint.shader = shelfShadow
        canvas.drawPath(surface,paint)
        paint.shader = grain
        canvas.drawPath(surface,paint)
        val held = canvas.save()
        canvas.clipPath(surface)
        // Directional material passes, polished edges and dark seating within layer 2.
        // Leave the high-value reflection to the original art, not the relief underlay.
        paint.shader = if (approvedTrim?.available == true) authoredShoulderFinish else shoulderFinish
        canvas.drawPath(shoulder,paint)
        paint.shader = shoulderLight
        canvas.drawPath(shoulder,paint)
        paint.shader = shelfFinish
        canvas.drawPath(shelfLip,paint)
        paint.shader = railFinish
        canvas.drawPath(lowerRail,paint)
        paint.style = Paint.Style.STROKE
        paint.shader = recessedMetal
        paint.strokeWidth = y(.009f)
        canvas.drawPath(shoulderRecess,paint)
        paint.shader = if (approvedTrim?.available == true) authoredReflectionSeat else warmReflection
        paint.strokeWidth = y(.0036f)
        canvas.drawPath(shoulderGlint,paint)
        paint.shader = shelfReflection
        paint.strokeWidth = y(.0037f)
        canvas.drawPath(shelfGlint,paint)
        paint.shader = null
        paint.color = 0xff202024.toInt()
        paint.strokeWidth = y(.012f)
        canvas.drawPath(case,paint)
        paint.shader = outerSilver
        paint.strokeWidth = y(.0070f)
        canvas.drawPath(case,paint)
        paint.shader = lowerSilver
        paint.strokeWidth = y(.0037f)
        canvas.drawPath(lowerRailGlint,paint)
        paint.shader = innerWarm
        paint.strokeWidth = y(.0046f)
        canvas.drawPath(seating,paint)
        // The upper lip catches a cool reflection; its inset gasket stays warm and recessed.
        // Both passes remain inside the shell, so the map and its attribution pixels can't change.
        paint.shader = upperSeatFinish
        paint.strokeWidth = y(.0095f)
        canvas.drawPath(upperSeat,paint)
        paint.shader = upperSilver
        paint.strokeWidth = y(.0038f)
        canvas.drawPath(upperRail,paint)
        paint.shader = null
        // Only the manually isolated stationary source highlights; never paint map or data pixels.
        approvedTrim?.draw(canvas)
        canvas.restoreToCount(held)
    }

    companion object {
        // One canonical artboard, including the trim. Its visible reference crop is 1086 × 288.
        const val DESIGN_WIDTH = 1109f
        const val DESIGN_HEIGHT = 304f
        val STAGE = ArtworkThemeStage(DESIGN_WIDTH,DESIGN_HEIGHT)

        fun openingOnDisplay(width: Float, height: Float): Path =
            RoadbookDashboard(DESIGN_WIDTH,DESIGN_HEIGHT).opening.apply {
                transform(STAGE.transform(width,height))
            }

        private val brushedGrain by lazy {
            val n = 96
            val pixels = IntArray(n*n) { i ->
                val x = i % n
                val y = i / n
                val a = (((x + y * 17 + x / 13 * 11) xor (y * 131)) % 13)
                if (a < 4) (a + 2) shl 24 or 0xffffff else ((a - 4) shl 24)
            }
            Bitmap.createBitmap(pixels,n,n,Bitmap.Config.ARGB_8888)
        }
    }
}
