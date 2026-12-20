package com.padpilot.controllers.profiles

import com.padpilot.guide.DoneStep
import com.padpilot.guide.ForgetOldPairingStep
import com.padpilot.guide.InfoStep
import com.padpilot.guide.PairStep
import com.padpilot.guide.VerifyInputStep

/** Reusable steps so each profile only describes what's different about it. */
object CommonSteps {
    fun charge(extra: String = "") = InfoStep(
        id = "charge",
        title = "Before you start",
        body = "Make sure the controller has some charge. Keep it within a metre or two of the TV box.$extra",
        bullets = listOf(
            "Turn off Bluetooth on phones/PCs this controller used before, or it may connect to them instead.",
            "Keep the TV remote handy: you may need it to confirm a pop-up.",
        ),
        troubleshooting = listOf("connects-elsewhere"),
    )

    fun forgetOld(always: Boolean = false, body: String = "") = ForgetOldPairingStep(always = always, body = body)

    fun pair(body: String = "") = PairStep(body = body)

    fun verify() = VerifyInputStep()

    fun done(vararg notes: String) = DoneStep(afterNotes = notes.toList())
}
