package com.padpilot.ui.guide

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.padpilot.controllers.ControllerCatalog
import com.padpilot.controllers.ControllerProfile
import com.padpilot.controllers.Variant
import com.padpilot.favourites.Favourite
import com.padpilot.platform.SystemCapabilities
import com.padpilot.report.ReportBuilder
import com.padpilot.report.ScenarioReport
import com.padpilot.scenarios.ScenarioCatalog
import com.padpilot.ui.LocalBridge
import com.padpilot.ui.power.PowerToolsScreen
import com.padpilot.ui.tester.ControllerPicture
import com.padpilot.ui.theme.PP
import com.padpilot.ui.theme.PrimaryButton
import com.padpilot.ui.theme.QuietButton
import com.padpilot.ui.theme.SecondaryButton
import com.padpilot.ui.theme.remoteVerticalScroll
import com.padpilot.ui.theme.autoFocus
import com.padpilot.ui.theme.focusRing

/** The guide area: picker → steps, with troubleshooting and report overlays. */
@Composable
fun GuidePanel(vm: GuideViewModel, compact: Boolean, modifier: Modifier = Modifier) {
    BackHandler(enabled = vm.page != Page.PICKER || vm.troubleshootOpen || vm.reportOpen) { vm.back() }
    Column(modifier.background(PP.panel).padding(if (compact) 12.dp else 24.dp)) {
        Header(vm)
        Spacer(Modifier.height(12.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                vm.reportOpen -> ReportPanel(vm)
                vm.troubleshootOpen -> TroubleshootPanel(vm)
                vm.page == Page.POWER_TOOLS -> PowerToolsScreen(vm)
                vm.page == Page.PICKER -> ControllerPicker(vm, compact)
                else -> vm.step?.let { step ->
                    key(step.id, vm.scanNonce) {
                    Column(Modifier.fillMaxSize().remoteVerticalScroll()) {
                        StepContent(step, vm)
                        Spacer(Modifier.height(24.dp))
                    }
                    }
                }
            }
        }
        vm.status?.let { msg ->
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp).background(PP.card, RoundedCornerShape(10.dp)).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(msg, Modifier.weight(1f), color = PP.text, style = MaterialTheme.typography.bodyMedium)
                if (!vm.busy) QuietButton("Dismiss", { vm.status = null }, color = PP.textDim)
            }
        }
        if (vm.page == Page.GUIDE && !vm.troubleshootOpen && !vm.reportOpen) Footer(vm)
    }
}

@Composable
private fun Header(vm: GuideViewModel) {
    val p = vm.profile
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            when {
                vm.page == Page.POWER_TOOLS -> Title("Power tools")
                p == null -> {
                    Title("Connect a controller")
                    Text("Pick your controller and PadPilot walks you through it.", color = PP.textDim)
                }
                else -> {
                    Text(p.displayName, color = PP.textDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val step = vm.step
                    if (vm.troubleshootOpen) Title("This isn't happening")
                    else if (vm.reportOpen) Title("Report a new scenario")
                    else if (step != null) Title(step.title)
                    val total = vm.steps.size
                    if (total > 1) {
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { (vm.stepIndex + 1f) / total },
                            modifier = Modifier.fillMaxWidth(0.6f),
                        )
                        Text("Step ${vm.stepIndex + 1} of $total", color = PP.textDim, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        if (vm.page == Page.GUIDE && p != null) FavouriteToggle(p, vm.variantId)
        if (vm.page != Page.POWER_TOOLS) QuietButton("⚙ Power tools", vm::openPowerTools, color = PP.textDim)
    }
}

/** Favourites the controller, narrowed to the chosen variant once there is one. */
@Composable
private fun FavouriteToggle(profile: ControllerProfile, variantId: String?) {
    val favourites = LocalBridge.current.graph.favourites
    val saved by favourites.favourites.collectAsState()
    val favourite = Favourite(profile, profile.variants.firstOrNull { it.id == variantId })
    val label = if (favourite in saved) "★ Favourite" else "☆ Add to favourites"
    QuietButton(label, { favourites.toggle(favourite) }, color = PP.highlight)
}

@Composable
private fun Title(t: String) = Text(t, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = PP.text)

@Composable
private fun Footer(vm: GuideViewModel) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        SecondaryButton("◀ Back", { vm.back() })
        Spacer(Modifier.weight(1f))
        // Shown on every page, as requested.
        SecondaryButton("This isn't happening", { vm.openTroubleshoot() })
    }
}

// ---------------------------------------------------------------- picker

/** Space around the grid so a focused card's ring and scale-up aren't clipped. */
private val FOCUS_RING_ROOM = 10.dp

@Composable
private fun ControllerPicker(vm: GuideViewModel, compact: Boolean) {
    val graph = LocalBridge.current.graph
    val connected by graph.input.controllers.collectAsState()
    val favourites by graph.favourites.favourites.collectAsState()
    val favouriteProfiles = favourites.filter { it.variant == null }.map { it.profile }.toSet()
    val others = ControllerCatalog.all.filter { it !in favouriteProfiles }
    val firstKey = favourites.firstOrNull()?.key ?: others.first().id
    fun connectedCount(p: ControllerProfile) = connected.count { it.profile?.id == p.id }
    Column {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(if (compact) 150.dp else 200.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(FOCUS_RING_ROOM),
            modifier = Modifier.weight(1f),
        ) {
            if (favourites.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { SectionLabel("★ Favourites") }
                items(favourites, key = { "favourite-" + it.key }) { f ->
                    ProfileCard(f.profile, f.variant, connectedCount(f.profile), first = f.key == firstKey) {
                        vm.start(f.profile, chosenVariantId = f.variant?.id)
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) { SectionLabel("All controllers") }
            }
            items(others, key = { it.id }) { p ->
                ProfileCard(p, null, connectedCount(p), first = p.id == firstKey) { vm.start(p) }
            }
        }
        Row(Modifier.padding(top = 8.dp)) {
            QuietButton("My controller isn't listed / something else is wrong", { vm.start(ControllerCatalog.get("generic")!!); vm.openTroubleshoot() })
        }
    }
}

@Composable
private fun SectionLabel(text: String) =
    Text(text, color = PP.textDim, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

@Composable
private fun ProfileCard(p: ControllerProfile, variant: Variant?, connectedCount: Int, first: Boolean, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = (if (first) Modifier.autoFocus() else Modifier).focusRing(RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = PP.card),
    ) {
        Column(Modifier.padding(12.dp)) {
            ControllerPicture(p, Modifier.fillMaxWidth(), variantId = variant?.id)
            Text(p.displayName, fontWeight = FontWeight.SemiBold, color = PP.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(variant?.label ?: p.maker, color = PP.textDim, style = MaterialTheme.typography.labelMedium)
            if (connectedCount > 0) Text("● $connectedCount connected", color = PP.good, style = MaterialTheme.typography.labelMedium)
        }
    }
}

// ---------------------------------------------------------------- troubleshooting

@Composable
private fun TroubleshootPanel(vm: GuideViewModel) {
    val bridge = LocalBridge.current
    val graph = bridge.graph
    val ctx = vm.scenarioContext(
        graph.caps,
        hasPermissions = graph.bluetooth.hasScanPermission(),
        locationEnabled = SystemCapabilities.isLocationEnabled(graph.app),
    )
    val scenarios = ScenarioCatalog.forStep(vm.step, ctx)
    Column(Modifier.fillMaxSize().remoteVerticalScroll(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Pick what's happening:", color = PP.textDim)
        scenarios.forEachIndexed { index, s ->
            val open = vm.expandedScenario == s.id
            val focusHere = if (vm.expandedScenario == null) index == 0 else open
            Card(
                onClick = { vm.expandedScenario = if (open) null else s.id },
                modifier = Modifier.fillMaxWidth().then(if (focusHere) Modifier.autoFocus() else Modifier).focusRing(RoundedCornerShape(12.dp)),
                colors = CardDefaults.cardColors(containerColor = if (open) PP.card else PP.bg),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text((if (open) "▾ " else "▸ ") + s.symptom, fontWeight = FontWeight.SemiBold, color = PP.text)
                    if (open) {
                        Text(s.why, color = PP.textDim)
                        s.fixes.forEachIndexed { i, f ->
                            Text("${i + 1}. ${f.text}", color = PP.text)
                        }
                    }
                }
            }
            if (open) FixButtons(vm, s.fixes.mapNotNull { it.action }.distinct())
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryButton("◀ Back to the guide", { vm.troubleshootOpen = false })
            PrimaryButton("None of these: report it", { vm.reportOpen = true })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FixButtons(vm: GuideViewModel, actions: List<com.padpilot.scenarios.FixAction>) {
    if (actions.isEmpty()) return
    val bridge = LocalBridge.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        actions.forEach { a ->
            PrimaryButton(a.label, { vm.perform(a) { bridge.requestBluetoothPermissions {} } }, enabled = !vm.busy)
        }
    }
}

// ---------------------------------------------------------------- report

private val quickPicks = listOf(
    "Nothing happened",
    "The light did something different",
    "It connected to another device",
    "An error or pop-up appeared",
    "It connected but buttons don't work",
    "Something else",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReportPanel(vm: GuideViewModel) {
    val bridge = LocalBridge.current
    val graph = bridge.graph
    var what by remember { mutableStateOf<String?>(null) }
    var notes by remember { mutableStateOf("") }
    var savedPath by remember { mutableStateOf<String?>(null) }
    var url by remember { mutableStateOf<String?>(null) }
    val controllers by graph.input.controllers.collectAsState()
    val bt by graph.bluetooth.state.collectAsState()
    val priv by graph.privileged.state.collectAsState()

    Column(Modifier.fillMaxSize().remoteVerticalScroll(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Tell us what happened on this step. The report includes your device model, Android version, the controllers it sees and PadPilot's recent log. MAC addresses are partly hidden.", color = PP.textDim)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            quickPicks.forEachIndexed { i, q ->
                val m = if (i == 0) Modifier.autoFocus() else Modifier
                if (what == q) PrimaryButton("✓ $q", { what = q }, m) else SecondaryButton(q, { what = q }, m)
            }
        }
        OutlinedTextField(
            value = notes, onValueChange = { notes = it.take(500) },
            label = { Text("Details (optional)") },
            modifier = Modifier.fillMaxWidth().focusRing(RoundedCornerShape(6.dp)),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PrimaryButton("Create report", {
                val r = ScenarioReport(vm.profile?.id, vm.variantId, vm.step?.id, what ?: "Not specified", notes)
                val text = ReportBuilder.buildText(r, graph.caps, priv, controllers, bt.bonded)
                savedPath = ReportBuilder.save(graph.app, text).absolutePath
                url = ReportBuilder.issueUrl(r, graph.caps, controllers)
            }, enabled = what != null)
            SecondaryButton("Cancel", { vm.reportOpen = false })
        }
        url?.let { u ->
            Text("Report saved. Scan to send it from your phone:", color = PP.good, style = MaterialTheme.typography.titleMedium)
            val bmp = remember(u) { ReportBuilder.qr(u, 600).asImageBitmap() }
            Image(bmp, "QR code to file this report", Modifier.size(220.dp).background(androidx.compose.ui.graphics.Color.White).padding(6.dp))
            savedPath?.let { path ->
                Text("Full report: $path", color = PP.textDim, style = MaterialTheme.typography.bodySmall)
                val share = remember(path) {
                    val uri = FileProvider.getUriForFile(graph.app, graph.app.packageName + ".files", java.io.File(path))
                    Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                if (share.resolveActivity(graph.app.packageManager) != null) {
                    SecondaryButton("Share report file", {
                        graph.app.startActivity(Intent.createChooser(share, "Share report").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    })
                }
            }
            PrimaryButton("Done", { vm.reportOpen = false; vm.troubleshootOpen = false })
        }
    }
}
