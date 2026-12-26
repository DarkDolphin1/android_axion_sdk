/*
 * Copyright (C) 2026 AxionOS
 *
 * Licensed under the GNU General Public License version 3.0.
 * Rebranded as AxPair; Nothing and CMF model capabilities ported from PairFree
 * data/nothing/devices.json (see PAIRFREE_LICENSE).
 */

package com.android.systemui.qs.ax.tiles.bluetooth

/** Verified Nothing and CMF noise-control capabilities for AxPair. */
internal object AxPairNothingNoiseModels {
    /**
     * @param modes Supported AxPair noise modes in cycle order.
     * @param ancLevels Cancelling strength codes in Nothing X's preference order
     *   (4 = adaptive, 1 = high, 2 = mid, 3 = low).
     * @param useCrc Whether outbound frames include CRC-16/MODBUS (false for Ear (1)).
     * @param activate Whether Nothing X sends GET_PROTOCOL_VERSION first.
     */
    data class Spec(
        val modes: List<AxPairNoiseMode>,
        val ancLevels: List<Int>,
        val useCrc: Boolean = true,
        val activate: Boolean = true,
    )

    private val threeMode = listOf(
        AxPairNoiseMode.OFF,
        AxPairNoiseMode.ANC,
        AxPairNoiseMode.TRANSPARENCY,
    )
    private val twoMode = listOf(
        AxPairNoiseMode.OFF,
        AxPairNoiseMode.ANC,
    )

    private val levelsFull = listOf(4, 1, 2, 3)
    private val levelsHighMidLow = listOf(1, 2, 3)
    private val levelsHighLow = listOf(1, 3)
    private val levelsHighOnly = listOf(1)

    private val specFull = Spec(modes = threeMode, ancLevels = levelsFull)
    private val specFullNoActivate = Spec(modes = threeMode, ancLevels = levelsFull, activate = false)
    private val specHighMidLow = Spec(modes = threeMode, ancLevels = levelsHighMidLow)
    private val specHighOnly = Spec(modes = threeMode, ancLevels = levelsHighOnly)
    private val specEar1 = Spec(modes = threeMode, ancLevels = levelsHighLow, useCrc = false)
    private val specEarStick = Spec(modes = twoMode, ancLevels = levelsHighOnly)

    /** Open-ear models with no ANC (`Nothing ear (open)`, `CMF Clip Pro`) are excluded. */
    private val specsByName: Map<String, Spec> = mapOf(
        "BUDS PRO" to specHighMidLow,
        "CMF BUDS" to specHighOnly,
        "CMF BUDS 2" to specFull,
        "CMF BUDS 2 PLUS" to specFull,
        "CMF BUDS 2A" to specHighOnly,
        "CMF BUDS NEO" to specFull,
        "CMF BUDS PRO" to specHighMidLow,
        "CMF BUDS PRO 2" to specFull,
        "CMF HEADPHONE PRO" to specFull,
        "CMF NECKBAND PRO" to specFull,
        "EAR (1)" to specEar1,
        "EAR (2)" to specFullNoActivate,
        "EAR (3)" to specFull,
        "EAR (3A)" to specFull,
        "EAR (STICK)" to specEarStick,
        "NOTHING EAR" to specFull,
        "NOTHING EAR (1)" to specEar1,
        "NOTHING EAR (2)" to specFullNoActivate,
        "NOTHING EAR (3)" to specFull,
        "NOTHING EAR (3A)" to specFull,
        "NOTHING EAR (A)" to specFullNoActivate,
        "NOTHING EAR (STICK)" to specEarStick,
        "NOTHING HEADPHONE (1)" to specFull,
        "NOTHING HEADPHONE (1) PRO" to specFull,
        "NOTHING HEADPHONE (A)" to specFull,
    )

    fun spec(name: String): Spec? = specsByName[name.trim().uppercase()]

    fun modes(name: String): List<AxPairNoiseMode>? = spec(name)?.modes
}
