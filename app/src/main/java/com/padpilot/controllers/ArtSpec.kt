package com.padpilot.controllers

/**
 * Describes how to draw a controller. Drawings are original, simplified illustrations made
 * from shapes (no logos or product photos), so the same spec drives both the picker card
 * and the live input tester.
 */
data class ArtSpec(
    val layout: StickLayout,
    val faceLabels: FaceLabels,
    val bodyColor: Long,
    val accentColor: Long,
    val bodyShape: BodyShape = BodyShape.GRIPS,
    val hasTouchpad: Boolean = false,
    val hasLightbar: Boolean = false,
    val hasHomeButton: Boolean = true,
    val hasCaptureButton: Boolean = false,
)

/** Where the left stick and d-pad sit. */
enum class StickLayout {
    /** D-pad top-left, both sticks low and centred (PlayStation, Stadia). */
    SYMMETRIC,
    /** Left stick top-left, d-pad lower (Xbox, Switch Pro, many GameSir). */
    OFFSET,
    /** Compact retro body, sticks under the d-pad / face buttons (8BitDo SN30 Pro style). */
    RETRO,
    /** Single half of a split controller. */
    HALF,
}

/**
 * Labels for the four face buttons by *position* (Android maps by position:
 * BUTTON_A = bottom, BUTTON_B = right, BUTTON_X = left, BUTTON_Y = top).
 */
enum class FaceLabels(val bottom: String, val right: String, val left: String, val top: String) {
    SHAPES("✕", "○", "□", "△"),
    XBOX("A", "B", "X", "Y"),
    NINTENDO("B", "A", "Y", "X"),
}

enum class BodyShape { GRIPS, ROUNDED_RECT, SLIM }
