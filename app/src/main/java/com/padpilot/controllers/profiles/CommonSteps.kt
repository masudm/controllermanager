package com.padpilot.controllers.profiles

import com.padpilot.guide.DoneStep
import com.padpilot.guide.ForgetOldPairingStep
import com.padpilot.guide.InfoStep
import com.padpilot.guide.PairStep
import com.padpilot.guide.VerifyInputStep

/** Reusable steps so each profile only describes what's different about it. */
object CommonSteps {
    const val PAIRING_LOST_TIP = "Used it with a console, phone or PC since? Then it needs pairing again."

    fun charge(extra: String? = null) = InfoStep(
        id = "charge",
        title = "Before you start",
        body = "",
        bullets = listOf(
            "Charge the controller.",
            "Sit within 2 metres of the TV box.",
            "Turn off Bluetooth on phones and PCs it was used with.",
            "Keep the TV remote nearby.",
        ) + listOfNotNull(extra),
        troubleshooting = listOf("connects-elsewhere"),
    )

    fun forgetOld(always: Boolean = false, body: String = "") = ForgetOldPairingStep(always = always, body = body)

    fun pair(body: String = "") = PairStep(body = body)

    fun verify() = VerifyInputStep()

    fun done(vararg notes: String) = DoneStep(afterNotes = notes.toList())
}
