/*
 * Copyright (C) 2026 AxionOS
 *
 * Licensed under the GNU General Public License version 3.0.
 * Rebranded as AxPair; coordinates pluggable Bluetooth device noise-control drivers
 * ported from PairFree (see PAIRFREE_LICENSE).
 */

package com.android.systemui.qs.ax.tiles.bluetooth

import com.android.systemui.dagger.SysUISingleton
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Coordinates AxPair noise-control state across all registered [AxPairNoiseDriver] backends.
 */
@SysUISingleton
class AxPairNoiseController
@Inject
constructor(
    sppDriver: AxPairSppNoiseDriver,
    nothingDriver: AxPairNothingNoiseDriver,
) {
    private val drivers: List<AxPairNoiseDriver> = listOf(sppDriver, nothingDriver)

    private val _states = MutableStateFlow<Map<String, AxPairNoiseControlState>>(emptyMap())
    val states: StateFlow<Map<String, AxPairNoiseControlState>> = _states.asStateFlow()

    fun supports(address: String, name: String): Boolean = findDriver(address, name) != null

    fun supportedModes(address: String, name: String): List<AxPairNoiseMode>? =
        findDriver(address, name)?.supportedModes(address, name)

    fun stateFor(
        address: String,
        name: String,
        cachedStates: Map<String, AxPairNoiseControlState> = _states.value,
    ): AxPairNoiseControlState? {
        val modes = supportedModes(address, name) ?: return null
        val cached = cachedStates[address]
        return cached?.copy(supportedModes = modes)
            ?: AxPairNoiseControlState(supportedModes = modes)
    }

    suspend fun refresh(address: String, name: String): AxPairNoiseMode? {
        val driver = findDriver(address, name) ?: return null
        val modes = driver.supportedModes(address, name) ?: return null
        val existing = _states.value[address]
        if (existing?.isBusy == true) return existing.currentMode

        _states.update { current ->
            val prev = current[address] ?: AxPairNoiseControlState(supportedModes = modes)
            current + (address to prev.copy(supportedModes = modes, isReading = true, lastError = false))
        }

        val readMode =
            try {
                driver.readMode(address, name)
            } finally {
                _states.update { current ->
                    val prev = current[address] ?: return@update current
                    current + (address to prev.copy(isReading = false))
                }
            }

        if (readMode != null) {
            _states.update { current ->
                val prev = current[address] ?: AxPairNoiseControlState(supportedModes = modes)
                current + (address to prev.copy(
                    currentMode = readMode,
                    supportedModes = modes,
                    lastError = false,
                ))
            }
        } else {
            _states.update { current ->
                val prev = current[address] ?: AxPairNoiseControlState(supportedModes = modes)
                current + (address to prev.copy(supportedModes = modes, lastError = true))
            }
        }
        return readMode
    }

    suspend fun cycle(address: String, name: String): AxPairNoiseMode? {
        val driver = findDriver(address, name) ?: return null
        val modes = driver.supportedModes(address, name) ?: return null
        val existing = _states.value[address]
        if (existing?.isSwitching == true) return existing.currentMode

        val knownCurrent = existing?.currentMode
        _states.update { current ->
            val prev = current[address] ?: AxPairNoiseControlState(supportedModes = modes)
            current + (address to prev.copy(supportedModes = modes, isSwitching = true, lastError = false))
        }

        val nextMode =
            try {
                driver.cycleMode(address, name, knownCurrent)
            } finally {
                _states.update { current ->
                    val prev = current[address] ?: return@update current
                    current + (address to prev.copy(isSwitching = false))
                }
            }

        if (nextMode != null) {
            _states.update { current ->
                val prev = current[address] ?: AxPairNoiseControlState(supportedModes = modes)
                current + (address to prev.copy(
                    currentMode = nextMode,
                    supportedModes = modes,
                    lastError = false,
                ))
            }
        } else {
            _states.update { current ->
                val prev = current[address] ?: AxPairNoiseControlState(supportedModes = modes)
                current + (address to prev.copy(supportedModes = modes, lastError = true))
            }
        }
        return nextMode
    }

    fun retainAddresses(connectedAddresses: Set<String>) {
        _states.update { current ->
            if (current.keys.all { it in connectedAddresses }) {
                current
            } else {
                current.filterKeys { it in connectedAddresses }
            }
        }
    }

    private fun findDriver(address: String, name: String): AxPairNoiseDriver? =
        drivers.firstOrNull { it.supportedModes(address, name) != null }
}
