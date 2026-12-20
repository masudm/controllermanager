package com.padpilot.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.padpilot.ui.guide.GuidePanel
import com.padpilot.ui.guide.GuideViewModel
import com.padpilot.ui.tester.ControllersPanel

/**
 * Responsive split:
 *  - landscape (TV): controllers on the left 40%, guide on the right 60%
 *  - portrait: guide on top 70%, controllers below 30%
 */
@Composable
fun MainScreen() {
    val bridge = LocalBridge.current
    val vm: GuideViewModel = viewModel { GuideViewModel(bridge.graph) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val landscape = maxWidth >= maxHeight
        val compact = (if (landscape) maxHeight else maxWidth) < 500.dp
        if (landscape) {
            Row(Modifier.fillMaxSize()) {
                ControllersPanel(vm, compact, Modifier.weight(0.4f).fillMaxHeight())
                GuidePanel(vm, compact, Modifier.weight(0.6f).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                GuidePanel(vm, compact, Modifier.weight(0.7f).fillMaxWidth())
                ControllersPanel(vm, compact = true, modifier = Modifier.weight(0.3f).fillMaxWidth())
            }
        }
    }
}
