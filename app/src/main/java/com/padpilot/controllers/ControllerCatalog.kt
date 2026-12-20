package com.padpilot.controllers

import com.padpilot.controllers.profiles.DualSense
import com.padpilot.controllers.profiles.DualShock3
import com.padpilot.controllers.profiles.DualShock4
import com.padpilot.controllers.profiles.EightBitDo
import com.padpilot.controllers.profiles.GameSir
import com.padpilot.controllers.profiles.GenericBluetooth
import com.padpilot.controllers.profiles.JoyCon
import com.padpilot.controllers.profiles.ShieldController
import com.padpilot.controllers.profiles.Stadia
import com.padpilot.controllers.profiles.SteamController
import com.padpilot.controllers.profiles.Switch2
import com.padpilot.controllers.profiles.SwitchPro
import com.padpilot.controllers.profiles.UsbWired
import com.padpilot.controllers.profiles.XboxWireless

object ControllerCatalog {
    /** Register new profiles here. */
    val all: List<ControllerProfile> = listOf(
        DualSense, DualShock4, DualShock3, XboxWireless, SwitchPro, JoyCon, Switch2,
        Stadia, EightBitDo, GameSir, ShieldController, SteamController, GenericBluetooth, UsbWired,
    ).sortedBy { it.sortOrder }

    private val byId = all.associateBy { it.id }

    fun get(id: String) = byId[id]

    /** Best profile for a device, or null if nothing matches. */
    fun identify(name: String?, vendorId: Int? = null, productId: Int? = null): ControllerProfile? =
        all.map { it to it.matcher.score(name, vendorId, productId) }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }
            ?.first
}
