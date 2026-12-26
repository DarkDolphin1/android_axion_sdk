/*
 * Copyright (C) 2026 AxionOS
 *
 * Licensed under the GNU General Public License version 3.0.
 * Model mode lists ported from PairFree data/soundpeats/devices.json (SPP models only;
 * see PAIRFREE_LICENSE).
 */

package com.android.systemui.qs.ax.tiles.bluetooth

/** Verified SOUNDPEATS SPP noise-control mode tables for AxPair. */
internal object AxPairSppNoiseModels {
    private val threeMode = listOf(
        AxPairNoiseMode.OFF,
        AxPairNoiseMode.ANC,
        AxPairNoiseMode.TRANSPARENCY,
    )
    private val twoMode = listOf(
        AxPairNoiseMode.OFF,
        AxPairNoiseMode.ANC,
    )

    private val modesByName: Map<String, List<AxPairNoiseMode>> = mapOf(
        "LE-SOUNDPEATS MINI PRO" to threeMode,
        "SOUNDPEATS A8" to threeMode,
        "SOUNDPEATS AIR3 PRO" to threeMode,
        "SOUNDPEATS AIR3PRO" to threeMode,
        "SOUNDPEATS AIR4" to twoMode,
        "SOUNDPEATS AIR4 PRO" to threeMode,
        "SOUNDPEATS AIR5" to twoMode,
        "SOUNDPEATS AIR5 PRO" to threeMode,
        "SOUNDPEATS AIR5 PRO+" to threeMode,
        "SOUNDPEATS AIR6 PRO" to threeMode,
        "SOUNDPEATS AURA NEBULA" to threeMode,
        "SOUNDPEATS C30" to threeMode,
        "SOUNDPEATS COVE PRO" to threeMode,
        "SOUNDPEATS ECHO" to threeMode,
        "SOUNDPEATS H3" to threeMode,
        "SOUNDPEATS LIFE" to threeMode,
        "SOUNDPEATS MINI PRO" to threeMode,
        "SOUNDPEATS MINI PRO HS" to threeMode,
        "SOUNDPEATS OPERA03" to threeMode,
        "SOUNDPEATS OPERA05" to threeMode,
        "SOUNDPEATS Q3 PRO" to threeMode,
        "SOUNDPEATS SPACE" to threeMode,
        "SOUNDPEATS SPACE LITE" to threeMode,
        "SOUNDPEATS SPACE PRO" to threeMode,
        "SOUNDPEATS T3 PRO" to threeMode,
    )

    fun modes(name: String): List<AxPairNoiseMode>? = modesByName[name.trim().uppercase()]
}
