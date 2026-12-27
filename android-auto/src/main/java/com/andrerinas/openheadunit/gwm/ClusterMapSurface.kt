package com.andrerinas.openheadunit.gwm

import com.andrerinas.openheadunit.decoder.DecoderStopPolicy

/** Main-thread ownership for one cluster TextureView, which can recreate its texture. */
internal class ClusterMapSurface<T : Any, S : Any>(private val release: (S, String) -> Unit) {
    private var retired = false
    private var texture: T? = null
    var surface: S? = null
        private set

    fun available(source: T, create: () -> S): S? {
        if (retired || texture === source) return null
        clear(DecoderStopPolicy.REASON_NEW_SURFACE)
        return create().also {
            texture = source
            surface = it
        }
    }

    fun owns(source: T) = texture === source

    fun destroyed(source: T) {
        if (owns(source)) clear(DecoderStopPolicy.REASON_SURFACE_DESTROYED)
    }

    fun retire(sessionEnd: String? = null) {
        retired = true
        clear(sessionEnd ?: DecoderStopPolicy.REASON_SURFACE_DESTROYED)
    }

    private fun clear(reason: String) {
        val previous = surface ?: return
        texture = null
        surface = null
        release(previous, reason)
    }
}
