package com.padpilot.controllers

/**
 * What the live input strip needs to know to draw a controller's buttons. The illustrations
 * themselves come from tools/draw_controllers.py.
 */
data class ArtSpec(
    val faceLabels: FaceLabels,
    val hasTouchpad: Boolean = false,
)

/**
 * Labels for the four face buttons by *position* (Android maps by position:
 * BUTTON_A = bottom, BUTTON_B = right, BUTTON_X = left, BUTTON_Y = top).
 */
enum class FaceLabels(val bottom: String, val right: String, val left: String, val top: String) {
    SHAPES("✕", "○", "□", "△"),
    XBOX("A", "B", "X", "Y"),
    NINTENDO("B", "A", "Y", "X"),
}
