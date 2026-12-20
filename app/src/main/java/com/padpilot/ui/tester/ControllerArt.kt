package com.padpilot.ui.tester

import android.view.KeyEvent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.padpilot.controllers.ArtSpec
import com.padpilot.controllers.BodyShape
import com.padpilot.controllers.StickLayout
import com.padpilot.guide.Control
import com.padpilot.input.LiveInput
import com.padpilot.ui.theme.PP

/**
 * Original, simplified controller illustration drawn from shapes. Used both as the picker
 * "image" and as the live gamepad tester: pressed buttons light up, sticks move, triggers fill.
 */
@Composable
fun ControllerArt(
    spec: ArtSpec,
    modifier: Modifier = Modifier,
    live: LiveInput? = null,
    highlight: Set<Control> = emptySet(),
) {
    val measurer = rememberTextMeasurer()
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 0.35f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "pulse",
    )
    Canvas(modifier.aspectRatio(1.6f)) {
        val p = positions(spec.layout)
        val body = Color(spec.bodyColor)
        val accent = Color(spec.accentColor)
        val dark = body.luminanceApprox() > 0.5f
        val ink = if (dark) Color(0xFF22262E) else Color(0xFFE6E9EE)
        val hl = PP.highlight.copy(alpha = pulse)
        val on = PP.accent

        fun pressed(vararg codes: Int) = live != null && codes.any { live.isDown(it) }
        fun isHl(c: Control) = c in highlight

        // --- shoulders & triggers (drawn first, behind the body) ---
        val lt = live?.leftTrigger ?: 0f
        val rt = live?.rightTrigger ?: 0f
        trigger(Offset(0.16f, 0.02f), lt, pressed(KeyEvent.KEYCODE_BUTTON_L2), body, ink, on, isHl(Control.L2), hl)
        trigger(Offset(0.68f, 0.02f), rt, pressed(KeyEvent.KEYCODE_BUTTON_R2), body, ink, on, isHl(Control.R2), hl)
        bumper(Offset(0.14f, 0.13f), pressed(KeyEvent.KEYCODE_BUTTON_L1), body, on, isHl(Control.L1), hl)
        bumper(Offset(0.66f, 0.13f), pressed(KeyEvent.KEYCODE_BUTTON_R1), body, on, isHl(Control.R1), hl)

        // --- body ---
        drawBody(spec.bodyShape, body)

        // --- pair/sync button on the top edge ---
        val pairAt = Offset(0.58f, 0.215f)
        circle(pairAt, 0.012f, ink.copy(alpha = 0.7f))
        if (isHl(Control.PAIR)) ring(pairAt, 0.03f, hl)

        // --- touchpad / light bar ---
        if (spec.hasTouchpad) {
            val tl = Offset(0.38f, 0.27f); val sz = Size(0.24f, 0.17f)
            drawRoundRect(ink.copy(alpha = 0.18f), tl.px(this), sz.px(this), CornerRadius(size.width * 0.02f))
            if (spec.hasLightbar) drawRect(accent.copy(alpha = 0.8f), Offset(0.40f, 0.255f).px(this), Size(0.20f, 0.008f).px(this))
            live?.touches?.forEach { t ->
                circle(Offset(tl.x + t.x * sz.width, tl.y + t.y * sz.height), 0.014f, on)
            }
            if (isHl(Control.TOUCHPAD)) drawRoundRect(hl, tl.px(this), sz.px(this), CornerRadius(size.width * 0.02f), style = Stroke(size.width * 0.008f))
        }

        // --- d-pad ---
        p.dpad?.let { c ->
            val up = pressed(KeyEvent.KEYCODE_DPAD_UP) || (live?.hatY ?: 0f) < -0.5f
            val down = pressed(KeyEvent.KEYCODE_DPAD_DOWN) || (live?.hatY ?: 0f) > 0.5f
            val left = pressed(KeyEvent.KEYCODE_DPAD_LEFT) || (live?.hatX ?: 0f) < -0.5f
            val right = pressed(KeyEvent.KEYCODE_DPAD_RIGHT) || (live?.hatX ?: 0f) > 0.5f
            dpad(c, ink, on, up, down, left, right)
            if (isHl(Control.DPAD)) ring(c, 0.085f, hl)
        }

        // --- face buttons (by position) ---
        val f = p.face; val d = 0.058f; val r = 0.03f
        face(Offset(f.x, f.y + d), spec.faceLabels.bottom, pressed(KeyEvent.KEYCODE_BUTTON_A), isHl(Control.A), r, ink, on, hl, measurer, dark)
        face(Offset(f.x + d * 0.62f, f.y), spec.faceLabels.right, pressed(KeyEvent.KEYCODE_BUTTON_B), isHl(Control.B), r, ink, on, hl, measurer, dark)
        face(Offset(f.x - d * 0.62f, f.y), spec.faceLabels.left, pressed(KeyEvent.KEYCODE_BUTTON_X), isHl(Control.X), r, ink, on, hl, measurer, dark)
        face(Offset(f.x, f.y - d), spec.faceLabels.top, pressed(KeyEvent.KEYCODE_BUTTON_Y), isHl(Control.Y), r, ink, on, hl, measurer, dark)

        // --- sticks ---
        stick(p.leftStick, live?.lx ?: 0f, live?.ly ?: 0f, pressed(KeyEvent.KEYCODE_BUTTON_THUMBL), ink, on, isHl(Control.L3), hl)
        p.rightStick?.let { stick(it, live?.rx ?: 0f, live?.ry ?: 0f, pressed(KeyEvent.KEYCODE_BUTTON_THUMBR), ink, on, isHl(Control.R3), hl) }

        // --- small buttons ---
        pill(p.select, pressed(KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BACK), ink, on, isHl(Control.SELECT), hl)
        pill(p.start, pressed(KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_MENU), ink, on, isHl(Control.START), hl)
        if (spec.hasHomeButton) {
            circle(p.home, 0.022f, if (pressed(KeyEvent.KEYCODE_BUTTON_MODE, KeyEvent.KEYCODE_HOME)) on else accent)
            if (isHl(Control.HOME)) ring(p.home, 0.04f, hl)
        }
        if (spec.hasCaptureButton) {
            val cap = p.capture
            val down = pressed(KeyEvent.KEYCODE_MEDIA_RECORD, KeyEvent.KEYCODE_BUTTON_SELECT)
            if (cap != p.select) pill(cap, down, ink, on, false, hl)
            if (isHl(Control.CAPTURE)) ring(cap, 0.035f, hl)
        }
    }
}

/** Normalised positions (x: 0..1 of width, y: 0..1 of height). */
private data class Layout(
    val dpad: Offset?, val face: Offset, val leftStick: Offset, val rightStick: Offset?,
    val select: Offset, val start: Offset, val home: Offset, val capture: Offset,
)

private fun positions(l: StickLayout) = when (l) {
    StickLayout.SYMMETRIC -> Layout(
        dpad = Offset(0.24f, 0.42f), face = Offset(0.76f, 0.42f),
        leftStick = Offset(0.37f, 0.68f), rightStick = Offset(0.63f, 0.68f),
        select = Offset(0.33f, 0.29f), start = Offset(0.67f, 0.29f), home = Offset(0.5f, 0.6f),
        capture = Offset(0.33f, 0.29f),
    )
    StickLayout.OFFSET -> Layout(
        dpad = Offset(0.37f, 0.66f), face = Offset(0.76f, 0.4f),
        leftStick = Offset(0.24f, 0.4f), rightStick = Offset(0.63f, 0.66f),
        select = Offset(0.42f, 0.4f), start = Offset(0.58f, 0.4f), home = Offset(0.5f, 0.28f),
        capture = Offset(0.5f, 0.48f),
    )
    StickLayout.RETRO -> Layout(
        dpad = Offset(0.22f, 0.42f), face = Offset(0.78f, 0.42f),
        leftStick = Offset(0.37f, 0.66f), rightStick = Offset(0.63f, 0.66f),
        select = Offset(0.43f, 0.42f), start = Offset(0.57f, 0.42f), home = Offset(0.5f, 0.55f),
        capture = Offset(0.5f, 0.32f),
    )
    StickLayout.HALF -> Layout(
        dpad = null, face = Offset(0.68f, 0.52f),
        leftStick = Offset(0.32f, 0.52f), rightStick = null,
        select = Offset(0.5f, 0.38f), start = Offset(0.5f, 0.38f), home = Offset(0.5f, 0.66f),
        capture = Offset(0.5f, 0.66f),
    )
}

// ---------------- drawing helpers ----------------

private fun Offset.px(s: DrawScope) = Offset(x * s.size.width, y * s.size.height)
private fun Size.px(s: DrawScope) = Size(width * s.size.width, height * s.size.height)
private fun DrawScope.u(v: Float) = v * size.width

private fun Color.luminanceApprox() = 0.299f * red + 0.587f * green + 0.114f * blue

private fun DrawScope.circle(c: Offset, r: Float, color: Color) = drawCircle(color, u(r), c.px(this))
private fun DrawScope.ring(c: Offset, r: Float, color: Color) = drawCircle(color, u(r), c.px(this), style = Stroke(u(0.007f)))

private fun DrawScope.drawBody(shape: BodyShape, color: Color) {
    val shadow = Color.Black.copy(alpha = 0.25f)
    when (shape) {
        BodyShape.GRIPS -> {
            for ((c, col) in listOf(Offset(0f, 0.012f) to shadow, Offset.Zero to color)) {
                drawRoundRect(col, Offset(0.08f, 0.2f + c.y).px(this), Size(0.84f, 0.5f).px(this), CornerRadius(u(0.1f)))
                drawOval(col, Offset(0.05f, 0.4f + c.y).px(this), Size(0.33f, 0.58f).px(this))
                drawOval(col, Offset(0.62f, 0.4f + c.y).px(this), Size(0.33f, 0.58f).px(this))
            }
        }
        BodyShape.ROUNDED_RECT -> {
            drawRoundRect(shadow, Offset(0.05f, 0.23f).px(this), Size(0.9f, 0.66f).px(this), CornerRadius(u(0.12f)))
            drawRoundRect(color, Offset(0.05f, 0.21f).px(this), Size(0.9f, 0.66f).px(this), CornerRadius(u(0.12f)))
        }
        BodyShape.SLIM -> {
            drawRoundRect(color, Offset(0.15f, 0.28f).px(this), Size(0.7f, 0.5f).px(this), CornerRadius(u(0.14f)))
        }
    }
}

private fun DrawScope.trigger(tl: Offset, value: Float, down: Boolean, body: Color, ink: Color, on: Color, hl: Boolean, hlColor: Color) {
    val sz = Size(0.16f, 0.09f)
    drawRoundRect(body.copy(alpha = 0.85f), tl.px(this), sz.px(this), CornerRadius(u(0.02f)))
    val v = maxOf(value, if (down) 1f else 0f)
    if (v > 0.02f) {
        val h = sz.height * v
        drawRoundRect(on, Offset(tl.x, tl.y + sz.height - h).px(this), Size(sz.width, h).px(this), CornerRadius(u(0.02f)))
    }
    drawRoundRect(ink.copy(alpha = 0.3f), tl.px(this), sz.px(this), CornerRadius(u(0.02f)), style = Stroke(u(0.003f)))
    if (hl) drawRoundRect(hlColor, tl.px(this), sz.px(this), CornerRadius(u(0.02f)), style = Stroke(u(0.007f)))
}

private fun DrawScope.bumper(tl: Offset, down: Boolean, body: Color, on: Color, hl: Boolean, hlColor: Color) {
    val sz = Size(0.2f, 0.07f)
    drawRoundRect(if (down) on else body, tl.px(this), sz.px(this), CornerRadius(u(0.03f)))
    if (hl) drawRoundRect(hlColor, tl.px(this), sz.px(this), CornerRadius(u(0.03f)), style = Stroke(u(0.007f)))
}

private fun DrawScope.dpad(c: Offset, ink: Color, on: Color, up: Boolean, down: Boolean, left: Boolean, right: Boolean) {
    val arm = 0.03f; val len = 0.045f
    val base = ink.copy(alpha = 0.85f)
    fun seg(dx: Float, dy: Float, active: Boolean) {
        val center = Offset(c.x + dx * len, c.y + dy * len * 1.6f)
        val w = if (dx != 0f) len else arm
        val h = if (dy != 0f) len * 1.6f else arm * 1.6f
        drawRoundRect(if (active) on else base, Offset(center.x - w / 2, center.y - h / 2).px(this), Size(w, h).px(this), CornerRadius(u(0.006f)))
    }
    drawRect(base, Offset(c.x - arm / 2, c.y - arm * 0.8f).px(this), Size(arm, arm * 1.6f).px(this))
    seg(0f, -1f, up); seg(0f, 1f, down); seg(-1f, 0f, left); seg(1f, 0f, right)
}

private fun DrawScope.face(
    c: Offset, label: String, down: Boolean, hl: Boolean, r: Float, ink: Color, on: Color, hlColor: Color,
    measurer: TextMeasurer, darkInk: Boolean,
) {
    circle(c, r, if (down) on else ink.copy(alpha = 0.85f))
    val style = TextStyle(
        color = if (down) Color.Black else if (darkInk) Color.White else Color(0xFF1B1E24),
        fontSize = (size.width * 0.022f / density).sp, fontWeight = FontWeight.Bold,
    )
    val m = measurer.measure(label, style)
    val center = c.px(this)
    drawText(m, topLeft = Offset(center.x - m.size.width / 2f, center.y - m.size.height / 2f))
    if (hl) ring(c, r + 0.012f, hlColor)
}

private fun DrawScope.stick(c: Offset, x: Float, y: Float, down: Boolean, ink: Color, on: Color, hl: Boolean, hlColor: Color) {
    circle(c, 0.055f, ink.copy(alpha = 0.25f))
    val knob = Offset(c.x + x * 0.028f, c.y + y * 0.028f * 1.6f)
    circle(knob, 0.038f, if (down) on else ink.copy(alpha = 0.9f))
    if (x != 0f || y != 0f) circle(knob, 0.012f, on)
    if (hl) ring(c, 0.065f, hlColor)
}

private fun DrawScope.pill(c: Offset, down: Boolean, ink: Color, on: Color, hl: Boolean, hlColor: Color) {
    val sz = Size(0.035f, 0.035f)
    drawRoundRect(if (down) on else ink.copy(alpha = 0.7f), Offset(c.x - sz.width / 2, c.y - sz.height / 2).px(this), sz.px(this), CornerRadius(u(0.01f)))
    if (hl) ring(c, 0.032f, hlColor)
}
