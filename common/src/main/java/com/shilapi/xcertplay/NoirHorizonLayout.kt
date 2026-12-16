package com.shilapi.xcertplay

/** Distinct central-map arrangement; never reuses the aluminium speed spine. */
internal object NoirHorizonLayout {
    // Rectangular starter window inside the opening; fit and verify actual provider credit on H7.
    val map = box(194f, 36f, 668f, 313f)
    val providerCredit = box(565f, 293f, 647f, 307f)
    val fixedGearClearance = box(422f, 0f, 538f, 37f)
    val nextTurn = box(332f, 70f, 567f, 104f)
    val arrival = box(373f, 303f, 489f, 329f)
    val speed = box(40f, 118f, 134f, 187f)
    val fuel = box(44f, 220f, 142f, 256f)
    val clock = box(40f, 285f, 147f, 307f)
    val artwork = box(729f, 158f, 824f, 251f)
    val media = box(836f, 176f, 933f, 219f)
    private fun box(l: Float, t: Float, r: Float, b: Float) = PlatinumHorizonLayout.Box(l,t,r,b)
}
