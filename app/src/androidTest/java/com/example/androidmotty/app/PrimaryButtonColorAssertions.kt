package com.example.androidmotty.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import kotlin.math.abs

internal fun SemanticsNodeInteraction.assertContainsColor(
    expected: Color,
    tolerance: Float = 0.04f
) {
    val pixelMap = captureToImage().toPixelMap()
    val sample = pixelMap[24, pixelMap.height / 2]
    check(
        abs(sample.red - expected.red) <= tolerance &&
            abs(sample.green - expected.green) <= tolerance &&
            abs(sample.blue - expected.blue) <= tolerance
    ) {
        "Expected color $expected but found $sample"
    }
}
