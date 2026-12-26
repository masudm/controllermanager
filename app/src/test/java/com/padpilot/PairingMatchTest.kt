package com.padpilot

import com.padpilot.bluetooth.BondedDevice
import com.padpilot.bluetooth.addressesInUse
import com.padpilot.bluetooth.matchingPairings
import com.padpilot.input.AxisMap
import com.padpilot.input.ConnectedController
import com.padpilot.input.LiveInput
import org.junit.Assert.assertEquals
import org.junit.Test

/** Guards which pairings "Fix" and "Re-pair" may forget. */
class PairingMatchTest {

    private fun bonded(address: String, name: String, connected: Boolean? = null) =
        BondedDevice(address, name, isGamepadClass = true, profileId = null, connected = connected)

    @Test fun sameNameWithOneConnectedReturnsOnlyThatOne() {
        val idle = bonded("AA:BB:CC:DD:EE:01", "Pad", connected = false)
        val active = bonded("AA:BB:CC:DD:EE:02", "Pad", connected = true)
        assertEquals(listOf(active), matchingPairings(listOf(idle, active), "Pad"))
    }

    @Test fun sameNameWithNoneKnownConnectedReturnsAll() {
        val pads = listOf(bonded("AA:BB:CC:DD:EE:01", "Pad"), bonded("AA:BB:CC:DD:EE:02", "Pad"))
        assertEquals(pads, matchingPairings(pads, "Pad"))
    }

    @Test fun noMatchReturnsEmpty() {
        val pads = listOf(bonded("AA:BB:CC:DD:EE:01", "Pad"))
        assertEquals(emptyList<BondedDevice>(), matchingPairings(pads, "Another pad"))
    }

    @Test fun connectedControllerKeepsItsPairingWhenAddingAnotherOfTheSameType() {
        val connected = bonded("AA:BB:CC:DD:EE:01", "Pad", connected = true)
        val switchedOff = bonded("AA:BB:CC:DD:EE:02", "Pad", connected = false)
        val controller = ConnectedController(
            deviceId = 1, descriptor = "one", name = "Pad", vendorId = 0, productId = 0, number = 1, profile = null,
            siblingIds = emptySet(), axisMap = AxisMap(0, 0, null, null), live = LiveInput(),
        )
        assertEquals(setOf(connected.address), addressesInUse(listOf(connected, switchedOff), listOf(controller)))
    }
}
