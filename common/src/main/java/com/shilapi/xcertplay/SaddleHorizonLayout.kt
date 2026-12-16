package com.shilapi.xcertplay

internal object SaddleHorizonLayout {
    const val DESIGN_W = 960f
    const val DESIGN_H = 360f
    data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        fun scale(width: Float, height: Float) = Box(
            left * width / DESIGN_W, top * height / DESIGN_H,
            right * width / DESIGN_W, bottom * height / DESIGN_H
        )
        fun overlaps(other: Box): Boolean =
            left < other.right && right > other.left && top < other.bottom && bottom > other.top
    }
    const val raisedSeamY = 224f
    const val lowerSeamY = 266f
    const val flatLedgeEnd = 154f
    const val transitionC1X = 198f
    const val transitionC2X = 232f
    const val transitionEnd = 290f
    val badgeSlot = Box(18f, 16f, 116f, 73f)
    val guidance = Box(351f, 32f, 609f, 74f)
    val speed = Box(57f, 239f, 165f, 298f)
    val clockAndTemp = Box(63f, 308f, 191f, 334f)
    val fuel = Box(277f, 279f, 446f, 317f)
    val arrival = Box(490f, 279f, 637f, 317f)
    val media = Box(683f, 279f, 905f, 325f)
    val providerCredit = Box(841f, 239f, 948f, 261f)
}
