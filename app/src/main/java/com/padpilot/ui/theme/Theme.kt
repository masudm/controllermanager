package com.padpilot.ui.theme

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

object PP {
    val bg = Color(0xFF0F1218)
    val panel = Color(0xFF171B23)
    val card = Color(0xFF1F2530)
    val accent = Color(0xFF4FD1C5)
    val accentDim = Color(0xFF2C7A73)
    val warn = Color(0xFFFFB454)
    val bad = Color(0xFFFF6B6B)
    val good = Color(0xFF7BD88F)
    val text = Color(0xFFE8ECF2)
    val textDim = Color(0xFF9AA4B2)
    val focus = Color(0xFFFFFFFF)
    val highlight = Color(0xFFFFD166)
}

@Composable
fun PadPilotTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = PP.accent,
            onPrimary = Color(0xFF00201D),
            secondary = PP.warn,
            background = PP.bg,
            surface = PP.panel,
            surfaceVariant = PP.card,
            onSurface = PP.text,
            onSurfaceVariant = PP.textDim,
            error = PP.bad,
        ),
        content = content,
    )
}

/**
 * Moves D-pad focus here when this element first appears, so each new guide page can be
 * driven with the remote straight away. Wrap the page in key(...) to re-trigger per page.
 */
fun Modifier.autoFocus(): Modifier = composed {
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(80) // let the layout attach first
        runCatching { requester.requestFocus() }
    }
    this.focusRequester(requester)
}

/**
 * Visible focus for D-pad / remote navigation: a bright ring and slight scale-up.
 * Apply to anything focusable (it observes the focus of the element after it in the chain).
 */
fun Modifier.focusRing(shape: Shape = RoundedCornerShape(12.dp)): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    this
        .onFocusChanged { focused = it.hasFocus || it.isFocused }
        .scale(if (focused) 1.03f else 1f)
        .border(if (focused) 3.dp else 0.dp, if (focused) PP.focus else Color.Transparent, shape)
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick, enabled = enabled,
        modifier = modifier.focusRing(RoundedCornerShape(50)),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
    ) { Text(text) }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(
        onClick = onClick, enabled = enabled,
        modifier = modifier.focusRing(RoundedCornerShape(50)),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    ) { Text(text) }
}

@Composable
fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = PP.warn) {
    TextButton(
        onClick = onClick,
        modifier = modifier.focusRing(RoundedCornerShape(50)),
        colors = ButtonDefaults.textButtonColors(contentColor = color),
    ) { Text(text) }
}
