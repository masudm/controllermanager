package com.padpilot

import com.padpilot.controllers.ControllerCatalog
import com.padpilot.features.PlayStationRawHid
import com.padpilot.guide.ButtonComboStep
import com.padpilot.guide.ChooseVariantStep
import com.padpilot.guide.DoneStep
import com.padpilot.guide.InfoStep
import com.padpilot.guide.PairStep
import com.padpilot.guide.QuestionStep
import com.padpilot.guide.pairingCombo
import com.padpilot.platform.SystemCapabilities
import com.padpilot.scenarios.ScenarioCatalog
import com.padpilot.scenarios.ScenarioContext
import com.padpilot.ui.tester.ControllerDrawings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.zip.CRC32

/**
 * Guards the "easy to add controllers" promise: a new profile or scenario that breaks a
 * rule fails here instead of on someone's TV.
 */
class CatalogTest {

    @Test fun everyProfileSaysHowToSwitchOn() {
        ControllerCatalog.all.forEach { p ->
            (listOf(null) + p.variants.map { it.id }).forEach { variantId ->
                val switchOn = p.switchOnFor(variantId)
                assertTrue("${p.id}/$variantId", switchOn.buttons.isNotEmpty() || switchOn.before.isNotEmpty())
            }
        }
    }

    @Test fun noPageJustForTurningAControllerOff() {
        assertTrue(ControllerCatalog.all.flatMap { it.steps }.none { it.id == "power-off" })
    }

    @Test fun variantIsRecognisedFromItsBluetoothName() {
        fun variant(profileId: String, name: String) = ControllerCatalog.get(profileId)!!.variantFor(name)?.id
        assertEquals("nova", variant("gamesir", "GameSir-Nova 2 Lite"))
        assertEquals("t4pro", variant("gamesir", "GameSir-T4 Pro"))
        assertEquals("g7pro", variant("gamesir", "GameSir-G7 Pro"))
        assertEquals("sn30pro", variant("8bitdo", "8BitDo SN30 Pro+"))
        assertEquals("pro2", variant("8bitdo", "8BitDo Pro 2"))
    }

    @Test fun novaReconnectsWithHomeAndA() {
        assertEquals(listOf("Home", "A"), ControllerCatalog.get("gamesir")!!.switchOnFor("nova").buttons)
    }

    @Test fun profileIdsAreUnique() {
        val ids = ControllerCatalog.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertNotNull(ControllerCatalog.get("generic"))
        assertNotNull(ControllerCatalog.get("usb"))
    }

    @Test fun everyHighlightedControlIsOnTheDrawing() {
        val variants = ControllerCatalog.all.flatMap { p -> listOf(p to null) + p.variants.map { p to it.id } }
        val missing = variants.flatMap { (p, variantId) ->
            val anchors = ControllerDrawings.forController(p.id, variantId).anchors
            val steps = p.stepsFor(variantId)
            val highlighted = steps.filterIsInstance<ButtonComboStep>().flatMap { it.highlight } +
                steps.filterIsInstance<InfoStep>().flatMap { it.highlight } +
                p.switchOnFor(variantId).highlight
            highlighted.filter { it !in anchors }.map { "${p.id}/${variantId ?: "-"}: $it" }
        }
        assertTrue("Run tools/draw_controllers.py after adding: $missing", missing.isEmpty())
    }

    @Test fun everyVariantDrawingBelongsToAVariant() {
        val known = ControllerCatalog.all.flatMap { p -> listOf(p.id) + p.variants.map { "${p.id}/${it.id}" } }
        val orphans = ControllerDrawings.byId.keys - known.toSet()
        assertTrue("Drawings with no controller or variant: $orphans", orphans.isEmpty())
    }

    @Test fun everyReferencedScenarioExists() {
        val missing = ControllerCatalog.all.flatMap { p ->
            val stepRefs = p.steps.flatMap { it.troubleshooting } + p.extraScenarios +
                p.steps.filterIsInstance<QuestionStep>().map { it.noScenario }
            stepRefs.filter { ScenarioCatalog.get(it) == null }.map { "${p.id}: $it" }
        }
        assertTrue("Unknown scenario ids: $missing", missing.isEmpty())
    }

    @Test fun scenarioIdsAreUnique() {
        val ids = ScenarioCatalog.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test fun variantsAreChosenBeforeTheyAreUsed() {
        for (p in ControllerCatalog.all) {
            val variantIds = p.variants.map { it.id }.toSet()
            val chooser = p.steps.indexOfFirst { it is ChooseVariantStep }
            p.steps.forEachIndexed { i, s ->
                assertTrue("${p.id}/${s.id} uses unknown variant", variantIds.containsAll(s.onlyForVariants))
                if (s.onlyForVariants.isNotEmpty()) assertTrue("${p.id}/${s.id} is before the variant chooser", chooser in 0 until i)
            }
            if (p.variants.isNotEmpty()) assertTrue("${p.id} has variants but no chooser", chooser >= 0)
            if (chooser >= 0) assertTrue("${p.id}: chooser must not be variant-limited", p.steps[chooser].onlyForVariants.isEmpty())
        }
    }

    @Test fun everyPathHasSteps() {
        for (p in ControllerCatalog.all) {
            val paths = if (p.variants.isEmpty()) listOf(null) else p.variants.map { it.id }
            for (v in paths) {
                val steps = p.stepsFor(v)
                assertTrue("${p.id}/$v has no steps", steps.isNotEmpty())
                val last = steps.last()
                assertTrue("${p.id}/$v must end with a Done or Info step", last is DoneStep || last is InfoStep)
                assertEquals("${p.id}/$v has duplicate step ids", steps.size, steps.map { it.id }.toSet().size)
            }
        }
    }

    @Test fun comboStepsHighlightSomething() {
        ControllerCatalog.all.flatMap { p -> p.steps.filterIsInstance<ButtonComboStep>().map { p.id to it } }
            .forEach { (pid, s) -> assertTrue("$pid/${s.id}", s.highlight.isNotEmpty() && s.buttons.isNotEmpty()) }
    }

    @Test fun gameSirNovaForcesPairingRightBeforeTheSearch() {
        val steps = ControllerCatalog.get("gamesir")!!.stepsFor("nova")
        val combo = pairingCombo(steps)!!
        assertEquals(listOf("Home", "Screenshot"), combo.buttons)
        assertEquals(3, combo.holdSeconds)
        assertTrue(steps[steps.indexOf(combo) + 1] is PairStep)
    }

    @Test fun dualSensePairingComboIsNotPowerOff() {
        val steps = ControllerCatalog.get("dualsense")!!.stepsFor(null)
        assertEquals(listOf("Create", "PS"), pairingCombo(steps)!!.buttons)
    }

    @Test fun comboStepsSayHowLongAndWhatToExpect() {
        ControllerCatalog.all.flatMap { p -> p.steps.filterIsInstance<ButtonComboStep>().map { p.id to it } }
            .forEach { (pid, s) -> assertTrue("$pid/${s.id}", s.expect.isNotBlank() && s.holdSeconds > 0) }
    }

    @Test fun identifiesCommonControllers() {
        fun id(name: String?, v: Int? = null, p: Int? = null) = ControllerCatalog.identify(name, v, p)?.id
        assertEquals("dualsense", id("DualSense Wireless Controller", 0x054C, 0x0CE6))
        assertEquals("dualsense", id("DualSense Wireless Controller"))
        assertEquals("dualshock4", id("Wireless Controller", 0x054C, 0x09CC))
        assertEquals("dualshock4", id("Wireless Controller"))
        assertEquals("xbox", id("Xbox Wireless Controller"))
        assertEquals("xbox", id("Xbox Wireless Controller", 0x045E, 0x0B13))
        assertEquals("switch-pro", id("Pro Controller"))
        assertEquals("joycon", id("Joy-Con (L)"))
        assertEquals("stadia", id("StadiaAB12-3c4d"))
        assertEquals("8bitdo", id("8BitDo SN30 Pro+"))
        assertEquals("gamesir", id("GameSir-T4 Pro"))
        assertEquals(null, id("Living Room TV"))
    }

    @Test fun scenariosFilterByCapabilities() {
        val caps = SystemCapabilities(
            sdk = 33, release = "13", manufacturer = "x", model = "y", isTv = true, isShield = false,
            hasBluetooth = true, hasBle = true, hasCompanionDeviceSetup = false, hasTvPairingScreen = true,
            hasBluetoothSettingsScreen = true,
        )
        val ctx = ScenarioContext(ControllerCatalog.get("dualsense"), caps, 0, locationEnabled = true, hasPermissions = true)
        val pair = ControllerCatalog.get("dualsense")!!.steps.first { it.id == "pair" }
        val ids = ScenarioCatalog.forStep(pair, ctx).map { it.id }
        assertTrue("location advice must be hidden on Android 13", "location-off" !in ids)
        assertTrue("bluetooth-limit" in ids)
        assertTrue("not-found" in ids)

        val oldCaps = caps.copy(sdk = 30, release = "11")
        val oldIds = ScenarioCatalog.forStep(pair, ctx.copy(caps = oldCaps)).map { it.id }
        assertTrue("location advice shown on Android 11", "location-off" in oldIds)
    }

    @Test fun dualSenseReportHasValidCrc() {
        val r = PlayStationRawHid.dualSenseReport(rumbleLeft = 10, rumbleRight = 20, rgb = 0x112233)
        assertEquals(78, r.size)
        assertEquals(0x31, r[0].toInt())
        val crc = CRC32().apply { update(0xA2); update(r, 0, 74) }.value
        val stored = (0 until 4).fold(0L) { acc, i -> acc or ((r[74 + i].toLong() and 0xFF) shl (8 * i)) }
        assertEquals(crc, stored)
        assertEquals(0x11, r[3 + 44].toInt())
        assertEquals(20, r[3 + 2].toInt())
    }
}
