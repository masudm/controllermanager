package com.padpilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.padpilot.ui.guide.GuidePanel
import com.padpilot.ui.guide.GuideViewModel
import com.padpilot.ui.tester.ControllersPanel
import com.padpilot.ui.theme.PP

/** Narrower than this, e.g. half of a phone screen, the side-by-side panels get clipped. */
private val MIN_SIDE_BY_SIDE_WIDTH = 600.dp

/**
 * Responsive split:
 *  - landscape (TV): controllers on the left 40%, guide on the right 60%
 *  - portrait or narrow: guide on top 70%, controllers below 30%
 */
@Composable
fun MainScreen() {
    val bridge = LocalBridge.current
    val vm: GuideViewModel = viewModel { GuideViewModel(bridge.graph) }
    val barsAndCutout = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    BoxWithConstraints(Modifier.fillMaxSize().background(PP.bg).windowInsetsPadding(barsAndCutout)) {
        // Measured without the keyboard, so opening it can't flip the layout and lose typed text.
        val landscape = maxWidth >= maxHeight && maxWidth >= MIN_SIDE_BY_SIDE_WIDTH
        val compact = (if (landscape) maxHeight else maxWidth) < 500.dp
        if (landscape) {
            Row(Modifier.fillMaxSize().imePadding()) {
                ControllersPanel(vm, compact, Modifier.weight(0.4f).fillMaxHeight())
                GuidePanel(vm, compact, Modifier.weight(0.6f).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize().imePadding()) {
                GuidePanel(vm, compact, Modifier.weight(0.7f).fillMaxWidth())
                ControllersPanel(vm, compact = true, modifier = Modifier.weight(0.3f).fillMaxWidth())
            }
        }
    }
}
