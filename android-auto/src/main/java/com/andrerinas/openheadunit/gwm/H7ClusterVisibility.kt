package com.andrerinas.openheadunit.gwm

/** Only a known centre-display transition affects DiConnect's own cluster window. */
internal object H7ClusterVisibility {
    enum class Centre { OFF, ON, UNCONFIRMED }

    fun hidden(supported: Boolean, previous: Boolean, centre: Centre): Boolean = when {
        !supported -> false
        centre == Centre.OFF -> true
        centre == Centre.ON -> false
        else -> previous
    }
}
