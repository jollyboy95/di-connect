package com.andrerinas.openheadunit.gwm

import com.andrerinas.openheadunit.hud.ClusterMapConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GwmClusterProfileTest {
    private fun profile(w: Int, h: Int, x: Int = 0, y: Int = 0) =
        GwmClusterProfile.profile(w, h, ClusterMapConfig.Detail.NORMAL, x, y)

    @Test fun `an 8 to 3 cluster is drawn full width inside the 1080p frame`() {
        val p = profile(1920, 720)
        assertEquals(1920, p.codecWidth)
        assertEquals(1080, p.codecHeight)
        assertEquals(1920, p.contentWidth)
        assertEquals(720, p.contentHeight)
        assertEquals(0, p.widthMargin)
        assertEquals(360, p.heightMargin)
    }

    @Test fun `an unknown display falls back to the H7 panel shape`() {
        val p = profile(0, 0)
        assertEquals(720, p.contentHeight)
    }

    @Test fun `a panel taller than 16 to 9 is letterboxed at the sides`() {
        val p = profile(1200, 1200)
        assertEquals(1080, p.contentHeight)
        assertEquals(1080, p.contentWidth)
        assertEquals(840, p.widthMargin)
        assertEquals(0, p.heightMargin)
    }

    @Test fun `a top map aperture negotiates its own aspect without changing full and side maps`() {
        val vertical = com.andrerinas.openheadunit.DiConnectViews.MapWindow(0f, 1f, .125f, .625f)
        val side = com.andrerinas.openheadunit.DiConnectViews.MapWindow(.25f, .75f)
        val full = com.andrerinas.openheadunit.DiConnectViews.MapWindow.FULL
        val tooShort = vertical.copy(bottom = .5f)
        assertTrue(vertical.valid && !vertical.full)
        assertTrue(side.valid && !side.full)
        assertTrue(full.valid && full.full)
        assertTrue(!tooShort.valid)
        val (w, h) = vertical.contentSize(1920, 720)
        assertEquals(1920 to 360, w to h)
        assertEquals(90, vertical.pixels(1920,720).top)
        assertEquals(450, vertical.pixels(1920,720).bottom)
        val odd = com.andrerinas.openheadunit.DiConnectViews.MapWindow(.01f, .64f, .13f, .67f)
        for ((pw,ph) in listOf(1920 to 720,960 to 360,1279 to 487)) {
            val bounds = odd.pixels(pw,ph)
            assertEquals(odd.contentSize(pw,ph), (bounds.right-bounds.left) to (bounds.bottom-bounds.top))
        }
        assertEquals(960 to 720, side.contentSize(1920, 720))
        assertEquals(1920 to 720, full.contentSize(1920, 720))
        val declared = profile(w, h)
        assertEquals(360, declared.contentHeight)
        assertEquals(720, declared.heightMargin)
        assertEquals(-360f, ClusterMapConfig.cropMatrix(declared, w, h)[3], .01f)
    }

    @Test fun `the safe area keeps the marker between the nav card and the instrument strip`() {
        val i = profile(1920, 720).contentInsets
        assertEquals(720 * GwmClusterProfile.SAFE_TOP / 100, i.top)
        assertEquals(720 * GwmClusterProfile.SAFE_BOTTOM / 100, i.bottom)
        // Below the navigation card (10.5 % + 20 %) and above the strip (76 %).
        assertTrue(i.top >= (720 * 0.305).toInt())
        assertTrue(720 - i.bottom <= (720 * 0.76).toInt())
    }

    @Test fun `marker steps move the safe area without shrinking it`() {
        val (left, right) = GwmClusterProfile.shift(31, 25, 10)
        assertEquals(41, left)
        assertEquals(44, 100 - left - right)
        assertEquals(12 to 0, GwmClusterProfile.shift(6, 6, 15))
        assertEquals(0 to 12, GwmClusterProfile.shift(6, 6, -50))
    }

    @Test fun `auto compensates a small theme viewport without changing video geometry`() {
        val safe=com.andrerinas.openheadunit.DiConnectViews.MapWindow.SafeContent(15,12,18,14)
        for ((w,h) in listOf(1920 to 720,960 to 720,1119 to 649,720 to 430)) {
            val manual=GwmClusterProfile.profile(w,h,ClusterMapConfig.Detail.SMALL,0,0,safeContent=safe)
            val automatic=GwmClusterProfile.profile(w,h,ClusterMapConfig.Detail.SMALL,0,0,safeContent=safe,autoLabels=true)
            val expected=if (w==1920) 160 else 213
            assertEquals(expected,automatic.density)
            assertEquals(manual.copy(density=expected),automatic)
            assertEquals(1920,automatic.codecWidth)
            assertEquals(120,manual.density)
        }
        val experimental=GwmClusterProfile.profile(900,720,ClusterMapConfig.Detail.SMALL,0,0,
            GwmMapExperiments.Mode.STOCK_STREAM,safe,autoLabels=true)
        assertEquals(160,experimental.density)
        assertEquals(1280,experimental.codecWidth)
    }

    @Test fun `native viewport fills five reported artwork openings without changing the codec`() {
        val safe=com.andrerinas.openheadunit.DiConnectViews.MapWindow.SafeContent(13,7,23,7)
        for ((w,h) in listOf(1288 to 671,1557 to 512,1322 to 612,960 to 720,1161 to 651)) {
            val baseline=GwmClusterProfile.profile(w,h,ClusterMapConfig.Detail.SMALL,0,0,safeContent=safe,autoLabels=true)
            val p=GwmClusterProfile.profile(w,h,ClusterMapConfig.Detail.SMALL,0,0,safeContent=safe,autoLabels=true,nativePixelViewport=true)
            assertEquals(w,p.contentWidth)
            assertEquals(h,p.contentHeight)
            assertEquals(baseline.codecResolution,p.codecResolution)
            assertEquals(1920,p.codecWidth)
            assertEquals(1080,p.codecHeight)
            assertEquals(baseline.density,p.density)
            assertEquals(w*13/100,p.contentInsets.left)
            assertEquals(w*23/100,p.contentInsets.right)
            assertEquals(h*7/100,p.contentInsets.top)
            assertEquals(h*7/100,p.contentInsets.bottom)
            val m=ClusterMapConfig.cropMatrix(p,w,h)
            assertEquals(0f,p.margins.left.toFloat()*w/p.codecWidth*m[0]+m[2],.01f)
            assertEquals(0f,p.margins.top.toFloat()*h/p.codecHeight*m[1]+m[3],.01f)
            assertEquals(w.toFloat(),(p.margins.left+p.contentWidth).toFloat()*w/p.codecWidth*m[0]+m[2],.01f)
            assertEquals(h.toFloat(),(p.margins.top+p.contentHeight).toFloat()*h/p.codecHeight*m[1]+m[3],.01f)
        }
    }

    @Test fun `native viewport preserves compact and explicitly experimental displays`() {
        for ((w,h) in listOf(640 to 320,1920 to 430,1200 to 2330,0 to 0)) {
            val base=GwmClusterProfile.profile(w,h,ClusterMapConfig.Detail.EXTRA_LARGE,0,0)
            assertEquals(base,GwmClusterProfile.profile(w,h,ClusterMapConfig.Detail.EXTRA_LARGE,0,0,nativePixelViewport=true))
        }
        for (mode in GwmMapExperiments.Mode.entries.filter { it!=GwmMapExperiments.Mode.CURRENT }) {
            val base=GwmClusterProfile.profile(1288,671,ClusterMapConfig.Detail.NORMAL,0,0,mode)
            assertEquals(base,GwmClusterProfile.profile(1288,671,ClusterMapConfig.Detail.NORMAL,0,0,mode,nativePixelViewport=true))
        }
    }

    @Test fun `the crop shows exactly the drawn content`() {
        val p = profile(1920, 720)
        val m = ClusterMapConfig.cropMatrix(p, 1920, 720)
        assertEquals(1f, m[0], 0.001f)
        assertEquals(1.5f, m[1], 0.001f)
        assertEquals(0f, m[2], 0.001f)
        assertEquals(-180f, m[3], 0.001f)
    }
}
