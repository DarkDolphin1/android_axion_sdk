/*
 * Copyright (C) 2026 AxionOS
 *
 * Licensed under the GNU General Public License version 3.0.
 * Noise-control abstraction for AxPair Bluetooth device controls.
 * Protocol concepts adapted from PairFree (see PAIRFREE_LICENSE).
 */

package com.android.systemui.qs.ax.tiles.bluetooth

import androidx.compose.runtime.Immutable

/** Common noise-control modes exposed by AxPair device controls. */
enum class AxPairNoiseMode(val protocolCode: Int) {
    OFF(0),
    ANC(1),
    TRANSPARENCY(2);

    companion object {
        fun fromProtocolCode(code: Int): AxPairNoiseMode? =
            entries.firstOrNull { it.protocolCode == code }
    }
}

/** UI-ready noise-control state for a single connected Bluetooth device. */
@Immutable
data class AxPairNoiseControlState(
    val currentMode: AxPairNoiseMode? = null,
    val supportedModes: List<AxPairNoiseMode> = emptyList(),
    val isReading: Boolean = false,
    val isSwitching: Boolean = false,
    val lastError: Boolean = false,
) {
    val isBusy: Boolean
        get() = isReading || isSwitching

    /** Returns the next mode in the device's cycle order, or null if unsupported. */
    fun nextMode(): AxPairNoiseMode? {
        if (supportedModes.isEmpty()) return null
        val current = currentMode ?: return supportedModes.first()
        val index = supportedModes.indexOf(current)
        if (index < 0) return supportedModes.first()
        return supportedModes[(index + 1) % supportedModes.size]
    }
}

/**
 * Pluggable transport/protocol driver for AxPair noise control.
 *
 * Additional vendor protocols ported from PairFree can implement this interface
 * and register with [AxPairNoiseController] without modifying tile UI code.
 */
interface AxPairNoiseDriver {
    val id: String

    fun supportedModes(address: String, name: String): List<AxPairNoiseMode>?

    suspend fun readMode(address: String, name: String): AxPairNoiseMode?

    suspend fun cycleMode(
        address: String,
        name: String,
        knownCurrent: AxPairNoiseMode?,
    ): AxPairNoiseMode?
}
