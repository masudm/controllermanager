package com.padpilot.ui.guide

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.padpilot.ui.theme.AUTO_FOCUS_DELAY_MS
import com.padpilot.ui.theme.PP
import com.padpilot.ui.theme.REMOTE_SCROLL_FRACTION
import com.padpilot.ui.theme.SecondaryButton
import com.padpilot.ui.theme.scrollWithRemote
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** At least as tall as the "more below" hint, so the hint never covers the last line. */
private val MORE_HINT_ROOM = 32.dp
private val MORE_HINT_PADDING = 4.dp
private val BUTTON_SPACING = 12.dp
private val BUTTON_ROW_SPACING = 8.dp
private val BUTTON_BAR_TOP_PADDING = 10.dp

/**
 * Text that starts at the top and scrolls, above a fixed bar of buttons. Focus starts on the
 * bar, and Up/Down on a bar button scrolls the text until it reaches that end.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GuidePage(actions: @Composable () -> Unit, focusActions: Boolean = true, content: @Composable () -> Unit) {
    val scrollState = rememberScrollState()
    val actionsRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (!focusActions) return@LaunchedEffect
        delay(AUTO_FOCUS_DELAY_MS)
        runCatching { actionsRequester.requestFocus() }
    }
    val hintRoom = with(LocalDensity.current) { MORE_HINT_ROOM.roundToPx() }
    // The room kept free for the hint is not text worth scrolling to.
    val moreBelow by remember(hintRoom) { derivedStateOf { scrollState.maxValue - scrollState.value > hintRoom } }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Column(Modifier.fillMaxSize().scrollWithRemote(scrollState).verticalScroll(scrollState)) {
                content()
                Spacer(Modifier.height(MORE_HINT_ROOM))
            }
            if (moreBelow) {
                Text(
                    "▼ More: press Down",
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(PP.panel).padding(vertical = MORE_HINT_PADDING),
                    color = PP.highlight, style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        FlowRow(
            modifier = Modifier
                .padding(top = BUTTON_BAR_TOP_PADDING)
                .focusRequester(actionsRequester)
                .scrollTextWithArrows(scrollState)
                .focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(BUTTON_SPACING),
            verticalArrangement = Arrangement.spacedBy(BUTTON_ROW_SPACING),
        ) { actions() }
    }
}

/**
 * Up/Down scroll the text while a button in this bar has focus, then move focus as usual once
 * the text is at that end. Reads the keys because focus never "leaves" the bar when nothing is below it.
 */
private fun Modifier.scrollTextWithArrows(state: ScrollState): Modifier = composed {
    val scope = rememberCoroutineScope()
    onKeyEvent { event ->
        val step = state.viewportSize * REMOTE_SCROLL_FRACTION
        val scrollBy = when {
            event.type != KeyEventType.KeyDown -> 0f
            event.key == Key.DirectionDown && state.canScrollForward -> step
            event.key == Key.DirectionUp && state.canScrollBackward -> -step
            else -> 0f
        }
        if (scrollBy == 0f) return@onKeyEvent false
        scope.launch { state.animateScrollBy(scrollBy) }
        true
    }
}

/** A guide step: its own buttons, then help and Back. */
@Composable
fun StepPage(
    vm: GuideViewModel,
    focusActions: Boolean = true,
    actions: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    GuidePage(
        actions = {
            actions()
            // Shown on every page, as requested.
            SecondaryButton("This isn't happening", { vm.openTroubleshoot() })
            SecondaryButton("◀ Back", { vm.back() })
        },
        focusActions = focusActions,
        content = content,
    )
}
