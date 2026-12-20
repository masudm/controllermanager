package com.padpilot.ui.tester

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import com.padpilot.controllers.ControllerProfile
import com.padpilot.guide.Control
import com.padpilot.ui.theme.PP

private const val PULSE_MILLIS = 700
private const val PULSE_MIN_ALPHA = 0.35f
private const val GLOW_ALPHA = 0.3f
private const val RING_WIDTH_FRACTION = 0.01f

/** Illustration of a controller, with pulsing rings around the [highlight]ed controls. */
@Composable
fun ControllerArt(
    profile: ControllerProfile,
    modifier: Modifier = Modifier,
    highlight: Set<Control> = emptySet(),
    variantId: String? = null,
) {
    val drawing = ControllerDrawings.forController(profile.id, variantId)
    Box(modifier.aspectRatio(ControllerDrawings.ASPECT_RATIO)) {
        Image(painterResource(drawing.image), contentDescription = profile.displayName, modifier = Modifier.fillMaxSize())
        if (highlight.isNotEmpty()) HighlightRings(highlight.flatMap { drawing.anchors[it].orEmpty() })
    }
}

@Composable
private fun HighlightRings(anchors: List<Anchor>) {
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = PULSE_MIN_ALPHA, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(PULSE_MILLIS), RepeatMode.Reverse), label = "pulse",
    )
    Canvas(Modifier.fillMaxSize()) {
        anchors.forEach { anchor ->
            val center = Offset(anchor.x * size.width, anchor.y * size.height)
            val radius = anchor.radius * size.width
            drawCircle(PP.highlight.copy(alpha = pulse * GLOW_ALPHA), radius, center)
            drawCircle(PP.highlight.copy(alpha = pulse), radius, center, style = Stroke(size.width * RING_WIDTH_FRACTION))
        }
    }
}
