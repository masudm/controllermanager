package com.padpilot.controllers

/** USB-IF / Bluetooth SIG vendor & product id pair. productId == null matches any product of the vendor. */
data class HardwareId(val vendorId: Int, val productId: Int? = null)

/**
 * Recognises a controller from what Android tells us:
 *  - the Bluetooth name seen during scanning / in the bonded list
 *  - the vendor/product id once it is an InputDevice
 */
data class ControllerMatcher(
    val ids: List<HardwareId> = emptyList(),
    val names: List<Regex> = emptyList(),
) {
    fun matchesIds(vendorId: Int, productId: Int): Boolean =
        ids.any { it.vendorId == vendorId && (it.productId == null || it.productId == productId) }

    fun matchesName(name: String?): Boolean =
        name != null && names.any { it.containsMatchIn(name) }

    /** Higher = more confident. 0 = no match. */
    fun score(name: String?, vendorId: Int? = null, productId: Int? = null): Int {
        var s = 0
        if (vendorId != null && productId != null) {
            if (ids.any { it.vendorId == vendorId && it.productId == productId }) s += 100
            else if (ids.any { it.vendorId == vendorId && it.productId == null }) s += 40
        }
        if (matchesName(name)) s += 50
        return s
    }
}

fun names(vararg patterns: String) = patterns.map { Regex(it, RegexOption.IGNORE_CASE) }
