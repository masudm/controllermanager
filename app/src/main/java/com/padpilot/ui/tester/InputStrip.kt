package com.padpilot.ui.tester

import android.view.KeyEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padpilot.controllers.ArtSpec
import com.padpilot.input.LiveInput
import com.padpilot.ui.theme.PP

/**
 * Compact one-line gamepad tester: outline icons for every standard input, left to right
 * in roughly the order they sit on a controller:
 *
 *   L2 L1  D-pad  L-stick  Select [Touchpad] Home Start  R-stick  Face  R1 R2
 *
 * Outlines light up / fill / move with live input.
 */
@Composable
fun InputStrip(spec: ArtSpec, live: LiveInput, modifier: Modifier = Modifier, height: Dp = 40.dp) {
    val measurer = rememberTextMeasurer()
    Canvas(modifier.fillMaxWidth().height(height)) {
        val cells = buildList {
            add(Cell.Trigger(left = true)); add(Cell.Bumper(left = true)); add(Cell.Dpad)
            add(Cell.Stick(left = true)); add(Cell.Small(SmallKind.SELECT))
            if (spec.hasTouchpad) add(Cell.Touchpad)
            if (spec.hasHomeButton) add(Cell.Small(SmallKind.HOME))
            add(Cell.Small(SmallKind.START)); add(Cell.Stick(left = false)); add(Cell.Face)
            add(Cell.Bumper(left = false)); add(Cell.Trigger(left = false))
        }
        val weights = cells.map { it.weight }
        val unit = size.width / weights.sum()
        var x = 0f
        cells.forEach { c ->
            val w = c.weight * unit
            draw(c, Offset(x + w / 2, size.height / 2), w, live, spec, measurer)
            x += w
        }
    }
}

private enum class SmallKind { SELECT, HOME, START }

private sealed class Cell(val weight: Float) {
    class Trigger(val left: Boolean) : Cell(0.8f)
    class Bumper(val left: Boolean) : Cell(0.9f)
    data object Dpad : Cell(1.2f)
    class Stick(val left: Boolean) : Cell(1.2f)
    class Small(val kind: SmallKind) : Cell(0.7f)
    data object Touchpad : Cell(1.4f)
    data object Face : Cell(1.3f)
}

private val outline = Color(0xFF7D8796)
private val on get() = PP.accent

private fun DrawScope.draw(c: Cell, center: Offset, w: Float, live: LiveInput, spec: ArtSpec, m: TextMeasurer) {
    val h = size.height
    val stroke = Stroke(width = 1.6f * density)
    val s = minOf(w, h) * 0.86f // usable square
    fun down(vararg codes: Int) = codes.any { live.isDown(it) }

    when (c) {
        is Cell.Trigger -> {
            val v = if (c.left) live.leftTrigger else live.rightTrigger
            val bw = s * 0.42f; val bh = s * 0.9f
            val tl = Offset(center.x - bw / 2, center.y - bh / 2)
            if (v > 0.02f) drawRoundRect(on, Offset(tl.x, tl.y + bh * (1 - v)), Size(bw, bh * v), CornerRadius(bw * 0.3f))
            drawRoundRect(outline, tl, Size(bw, bh), CornerRadius(bw * 0.3f), style = stroke)
            label(m, if (c.left) "L2" else "R2", Offset(center.x, center.y), v > 0.5f, s * 0.26f)
        }
        is Cell.Bumper -> {
            val pressed = down(if (c.left) KeyEvent.KEYCODE_BUTTON_L1 else KeyEvent.KEYCODE_BUTTON_R1)
            val bw = s * 0.85f; val bh = s * 0.4f
            val tl = Offset(center.x - bw / 2, center.y - bh / 2)
            if (pressed) drawRoundRect(on, tl, Size(bw, bh), CornerRadius(bh / 2))
            drawRoundRect(outline, tl, Size(bw, bh), CornerRadius(bh / 2), style = stroke)
            label(m, if (c.left) "L1" else "R1", center, pressed, s * 0.24f)
        }
        Cell.Dpad -> {
            val arm = s * 0.3f; val len = s * 0.34f
            val up = down(KeyEvent.KEYCODE_DPAD_UP) || live.hatY < -0.5f
            val dn = down(KeyEvent.KEYCODE_DPAD_DOWN) || live.hatY > 0.5f
            val lf = down(KeyEvent.KEYCODE_DPAD_LEFT) || live.hatX < -0.5f
            val rt = down(KeyEvent.KEYCODE_DPAD_RIGHT) || live.hatX > 0.5f
            fun seg(dx: Float, dy: Float, active: Boolean) {
                val cx = center.x + dx * (arm / 2 + len / 2); val cy = center.y + dy * (arm / 2 + len / 2)
                val sz = if (dx != 0f) Size(len, arm) else Size(arm, len)
                val tl = Offset(cx - sz.width / 2, cy - sz.height / 2)
                if (active) drawRoundRect(on, tl, sz, CornerRadius(arm * 0.2f))
                drawRoundRect(outline, tl, sz, CornerRadius(arm * 0.2f), style = stroke)
            }
            seg(0f, -1f, up); seg(0f, 1f, dn); seg(-1f, 0f, lf); seg(1f, 0f, rt)
        }
        is Cell.Stick -> {
            val r = s * 0.46f
            val x = if (c.left) live.lx else live.rx
            val y = if (c.left) live.ly else live.ry
            val pressed = down(if (c.left) KeyEvent.KEYCODE_BUTTON_THUMBL else KeyEvent.KEYCODE_BUTTON_THUMBR)
            if (pressed) drawCircle(on.copy(alpha = 0.35f), r, center)
            drawCircle(outline, r, center, style = stroke)
            val moved = x != 0f || y != 0f
            drawCircle(if (moved || pressed) on else outline, r * 0.32f, Offset(center.x + x * r * 0.6f, center.y + y * r * 0.6f))
        }
        is Cell.Small -> {
            val pressed = when (c.kind) {
                SmallKind.SELECT -> down(KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_MEDIA_RECORD)
                SmallKind.START -> down(KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_MENU)
                SmallKind.HOME -> down(KeyEvent.KEYCODE_BUTTON_MODE, KeyEvent.KEYCODE_HOME)
            }
            val r = s * 0.24f
            if (c.kind == SmallKind.HOME) {
                if (pressed) drawCircle(on, r * 1.15f, center)
                drawCircle(outline, r * 1.15f, center, style = stroke)
            } else {
                val sz = Size(r * 2.2f, r * 1.3f)
                val tl = Offset(center.x - sz.width / 2, center.y - sz.height / 2)
                if (pressed) drawRoundRect(on, tl, sz, CornerRadius(sz.height / 2))
                drawRoundRect(outline, tl, sz, CornerRadius(sz.height / 2), style = stroke)
            }
        }
        Cell.Touchpad -> {
            val sz = Size(minOf(w * 0.9f, h * 1.4f), h * 0.62f)
            val tl = Offset(center.x - sz.width / 2, center.y - sz.height / 2)
            drawRoundRect(outline, tl, sz, CornerRadius(sz.height * 0.15f), style = stroke)
            live.touches.forEach { t -> drawCircle(on, sz.height * 0.12f, Offset(tl.x + t.x * sz.width, tl.y + t.y * sz.height)) }
        }
        Cell.Face -> {
            val d = s * 0.3f; val r = s * 0.17f
            val labels = spec.faceLabels
            face(m, Offset(center.x, center.y + d), r, labels.bottom, down(KeyEvent.KEYCODE_BUTTON_A))
            face(m, Offset(center.x + d, center.y), r, labels.right, down(KeyEvent.KEYCODE_BUTTON_B))
            face(m, Offset(center.x - d, center.y), r, labels.left, down(KeyEvent.KEYCODE_BUTTON_X))
            face(m, Offset(center.x, center.y - d), r, labels.top, down(KeyEvent.KEYCODE_BUTTON_Y))
        }
    }
}

private fun DrawScope.face(m: TextMeasurer, c: Offset, r: Float, text: String, pressed: Boolean) {
    if (pressed) drawCircle(on, r, c)
    drawCircle(outline, r, c, style = Stroke(1.4f * density))
    label(m, text, c, pressed, r * 1.1f)
}

private fun DrawScope.label(m: TextMeasurer, text: String, c: Offset, pressed: Boolean, px: Float) {
    val style = TextStyle(
        color = if (pressed) Color.Black else PP.textDim,
        fontSize = (px / density / fontScale).sp, fontWeight = FontWeight.Bold,
    )
    val layout = m.measure(text, style)
    drawText(layout, topLeft = Offset(c.x - layout.size.width / 2f, c.y - layout.size.height / 2f))
}
