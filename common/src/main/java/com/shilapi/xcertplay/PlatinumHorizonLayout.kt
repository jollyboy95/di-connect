package com.shilapi.xcertplay

/** Art-space anchors only. Provider and vehicle signals remain native. */
internal object PlatinumHorizonLayout {
    const val W = 960f
    const val H = 360f
    const val MAP_RIGHT_FRACTION = .553f
    data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        fun at(width: Float, height: Float) =
            Box(left * width / W, top * height / H, right * width / W, bottom * height / H)
        fun overlaps(b: Box) = left < b.right && right > b.left && top < b.bottom && bottom > b.top
    }
    val gearClearance = Box(422f, 0f, 538f, 35f)
    val providerCredit = Box(435f, 320f, 525f, 346f)
    val turn = Box(181f, 59f, 418f, 97f)
    val arrival = Box(224f, 301f, 344f, 332f)
    val speed = Box(574f, 69f, 664f, 139f)
    val fuel = Box(574f, 185f, 665f, 218f)
    val clock = Box(574f, 274f, 668f, 292f)
    val mediaArt = Box(732f, 65f, 864f, 193f)
    val mediaText = Box(707f, 204f, 890f, 269f)
}
