package com.andrerinas.openheadunit.gwm

import com.andrerinas.openheadunit.decoder.DecoderStopPolicy
import org.junit.Test

class ClusterMapSurfaceTest {
    @Test fun standbyPreservesStreamAndLateCallbacksCannotReleaseTheReplacement() {
        val released = mutableListOf<Any>()
        fun window() = ClusterMapSurface<Any, Any> { surface, reason ->
            check(!DecoderStopPolicy.endsSession(reason))
            released.add(surface)
        }
        for (destroyFirst in listOf(true, false)) {
            val old = window()
            val texture = Any()
            val first = checkNotNull(old.available(texture) { Any() })
            if (destroyFirst) old.destroyed(texture)
            old.retire()
            val next = window()
            val second = checkNotNull(next.available(Any()) { Any() })
            old.destroyed(texture)
            old.retire()
            check(old.available(Any()) { error("retired") } == null)
            check(released == listOf(first) && next.surface === second)
            next.retire()
            check(released == listOf(first, second))
            released.clear()
        }
    }

    @Test fun recreatedTextureIgnoresDuplicatesAndStaleDestroy() {
        val released = mutableListOf<Pair<Any, String>>()
        val window = ClusterMapSurface<Any, Any> { surface, reason -> released.add(surface to reason) }
        val a = Any()
        val b = Any()
        val first = checkNotNull(window.available(a) { Any() })
        check(window.available(a) { error("duplicate keyframe") } == null)
        val second = checkNotNull(window.available(b) { Any() })
        window.destroyed(a)
        check(window.owns(b) && window.surface === second && !window.owns(a))
        check(released == listOf(first to DecoderStopPolicy.REASON_NEW_SURFACE))
        window.destroyed(b)
        window.destroyed(b)
        check(window.surface == null && released.size == 2)
        check(released.last() == second to DecoderStopPolicy.REASON_SURFACE_DESTROYED)
        val third = checkNotNull(window.available(Any()) { Any() })
        window.retire("session ended")
        check(released.size == 3 && released.last().first === third)
        check(DecoderStopPolicy.endsSession(released.last().second))
    }
}
