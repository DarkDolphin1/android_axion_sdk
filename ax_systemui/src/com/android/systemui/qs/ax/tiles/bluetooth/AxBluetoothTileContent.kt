/*
 * Copyright (C) 2025-2026 AxionOS
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.systemui.qs.ax.tiles.bluetooth

import android.content.Context
import android.view.HapticFeedbackConstants
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.NoiseAware
import androidx.compose.material.icons.rounded.NoiseControlOff
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import com.android.compose.modifiers.thenIf
import com.android.systemui.Flags
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.qs.ax.res.R
import com.android.systemui.qs.ax.shared.model.AxQsSpan
import com.android.systemui.qs.ax.ui.grid.AxTileColors
import com.android.systemui.qs.ax.ui.grid.LocalAxQsCellConfig
import com.android.systemui.qs.ax.ui.grid.interceptParentTouch
import com.android.systemui.qs.panels.ui.compose.infinitegrid.CommonTileDefaults.longPressLabelSettings
import com.android.systemui.qs.panels.ui.compose.infinitegrid.SmallTileContent
import com.android.systemui.qs.ui.compose.borderOnFocus
import kotlinx.coroutines.launch

internal const val BLUETOOTH_TILE_SPEC = "bt"

private const val PAGE_DEVICE_OVERVIEW = 0
private const val PAGE_DEVICE_CONTROLS = 1
private const val DEVICE_VERTICAL_PAGE_COUNT = 2

@Composable
internal fun AxBluetoothConnectedLargeContent(
    snapshot: AxBluetoothTileSnapshot,
    fallbackIconProvider: Context.() -> Icon,
    colors: AxTileColors,
    span: AxQsSpan,
    isClickable: Boolean,
    isDualTarget: Boolean,
    toggleClick: (() -> Unit)?,
    onLongClick: (() -> Unit)?,
    interactionSource: MutableInteractionSource?,
    onRefreshNoiseMode: (address: String, name: String) -> Unit = { _, _ -> },
    onCycleNoiseMode: (address: String, name: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val devices = snapshot.connectedDevices
    if (devices.isEmpty()) return

    val cellConfig = LocalAxQsCellConfig.current
    val focusBorderColor = MaterialTheme.colorScheme.secondary
    val longPressLabel = longPressLabelSettings().takeIf { onLongClick != null }
    val view = LocalView.current

    val chipColor by
        animateColorAsState(
            targetValue = colors.chipBackground,
            label = "AxBtChipBg",
        )
    val chipIconColor by
        animateColorAsState(
            targetValue = colors.chipIcon,
            label = "AxBtChipIcon",
        )

    if (span.rows == 1) {
        val device = devices.first()
        val hasRender = device.productImage != null
        val pillChipBg =
            if (hasRender) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
            } else {
                chipColor
            }
        val clickableIconModifier =
            if (toggleClick != null && isClickable) {
                Modifier.combinedClickable(
                    onClick = toggleClick,
                    onLongClick = onLongClick,
                    onLongClickLabel = longPressLabel,
                    hapticFeedbackEnabled = !Flags.msdlFeedback(),
                    interactionSource = interactionSource,
                )
            } else {
                Modifier
            }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                modifier.padding(
                    start = cellConfig.tileStartPadding.coerceAtLeast(0.dp),
                    end = cellConfig.tileEndPadding.coerceAtLeast(0.dp),
                ),
        ) {
            Box(
                modifier =
                    Modifier.size(cellConfig.iconContainerSize)
                        .background(pillChipBg, CircleShape)
                        .thenIf(isDualTarget) {
                            Modifier.borderOnFocus(color = focusBorderColor, CircleShape.topEnd)
                        }
                        .then(clickableIconModifier),
                contentAlignment = Alignment.Center,
            ) {
                AxBluetoothDeviceVisual(
                    device = device,
                    fallbackIconProvider = fallbackIconProvider,
                    vectorTint = chipIconColor,
                    renderSize = (cellConfig.iconContainerSize * 0.80f).coerceAtLeast(24.dp),
                    vectorSize = cellConfig.iconSize,
                )
            }

            Spacer(Modifier.width(cellConfig.tileStartPadding))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle =
                    if (devices.size > 1 && device.secondaryLabel.isNotBlank()) {
                        "${device.secondaryLabel} (+${devices.size - 1})"
                    } else if (device.secondaryLabel.isNotBlank()) {
                        device.secondaryLabel
                    } else {
                        ""
                    }
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondaryLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        modifier = Modifier.fillMaxWidth().basicMarquee(),
                    )
                }
            }

            device.noiseControl?.let { noiseControl ->
                Spacer(Modifier.width(8.dp))
                AxPairCompactNoiseButton(
                    noiseControl = noiseControl,
                    colors = colors,
                    enabled = isClickable && !noiseControl.isBusy,
                    size = (cellConfig.iconContainerSize * 0.72f).coerceIn(28.dp, 36.dp),
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
                        onCycleNoiseMode(device.address, device.name)
                    },
                )
            }
        }
        return
    }

    val coroutineScope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { devices.size })
    LaunchedEffect(devices.size) {
        if (pagerState.currentPage >= devices.size && devices.isNotEmpty()) {
            pagerState.scrollToPage(devices.lastIndex)
        }
    }

    val currentDeviceSupportsControls =
        devices.getOrNull(pagerState.currentPage)?.noiseControl != null

    val pad = (cellConfig.tileEndPadding * 0.85f).coerceIn(10.dp, 16.dp)
    val toggleBadgeSize = (cellConfig.iconContainerSize * 0.78f).coerceIn(32.dp, 42.dp)
    val toggleIconSize = (cellConfig.iconSize * 0.82f).coerceIn(16.dp, 22.dp)

    BoxWithConstraints(
        modifier =
            modifier
                .fillMaxSize()
                .interceptParentTouch(
                    enabled = isClickable && (devices.size > 1 || currentDeviceSupportsControls),
                    view = view,
                )
                .padding(pad),
    ) {
        val cardHeight = maxHeight
        val cardWidth = maxWidth
        val renderHeight = (cardHeight * 0.46f).coerceIn(48.dp, 78.dp)
        val renderWidth = (cardWidth * 0.68f).coerceIn(64.dp, 112.dp)
        val fallbackHeroVectorSize = (cardHeight * 0.34f).coerceIn(36.dp, 54.dp)

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                userScrollEnabled = isClickable && devices.size > 1,
                beyondViewportPageCount = 1,
                key = { page -> devices.getOrNull(page)?.address ?: page },
            ) { page ->
                val device = devices.getOrNull(page) ?: return@HorizontalPager
                val noiseControl = device.noiseControl

                if (noiseControl == null) {
                    AxBluetoothDeviceOverviewPage(
                        device = device,
                        fallbackIconProvider = fallbackIconProvider,
                        colors = colors,
                        topSpacerHeight = toggleBadgeSize * 0.45f,
                        renderWidth = renderWidth,
                        renderHeight = renderHeight,
                        fallbackHeroVectorSize = fallbackHeroVectorSize,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    val verticalPagerState =
                        rememberPagerState(pageCount = { DEVICE_VERTICAL_PAGE_COUNT })
                    val pageScope = rememberCoroutineScope()

                    LaunchedEffect(device.address, verticalPagerState.currentPage) {
                        if (verticalPagerState.currentPage == PAGE_DEVICE_CONTROLS && !noiseControl.isBusy) {
                            onRefreshNoiseMode(device.address, device.name)
                        }
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        VerticalPager(
                            state = verticalPagerState,
                            modifier = Modifier.fillMaxSize(),
                            userScrollEnabled = isClickable,
                            beyondViewportPageCount = 1,
                        ) { verticalPage ->
                            if (verticalPage == PAGE_DEVICE_OVERVIEW) {
                                AxBluetoothDeviceOverviewPage(
                                    device = device,
                                    fallbackIconProvider = fallbackIconProvider,
                                    colors = colors,
                                    topSpacerHeight = toggleBadgeSize * 0.45f,
                                    renderWidth = renderWidth,
                                    renderHeight = renderHeight,
                                    fallbackHeroVectorSize = fallbackHeroVectorSize,
                                    modifier = Modifier.fillMaxSize().padding(end = 10.dp),
                                )
                            } else {
                                AxPairNoiseControlsPage(
                                    device = device,
                                    noiseControl = noiseControl,
                                    colors = colors,
                                    toggleBadgeSize = toggleBadgeSize,
                                    isClickable = isClickable,
                                    onCycleMode = {
                                        view.performHapticFeedback(
                                            HapticFeedbackConstants.SEGMENT_TICK
                                        )
                                        onCycleNoiseMode(device.address, device.name)
                                    },
                                    modifier = Modifier.fillMaxSize().padding(end = 10.dp),
                                )
                            }
                        }

                        AxVerticalDotIndicator(
                            pageCount = DEVICE_VERTICAL_PAGE_COUNT,
                            currentPage = verticalPagerState.currentPage,
                            activeColor = colors.label,
                            inactiveColor = colors.secondaryLabel.copy(alpha = 0.35f),
                            modifier = Modifier.align(Alignment.CenterEnd),
                            onDotClick = { index ->
                                pageScope.launch {
                                    verticalPagerState.animateScrollToPage(index)
                                }
                            },
                        )
                    }
                }
            }

            if (devices.size > 1) {
                AxHorizontalDotIndicator(
                    pageCount = devices.size,
                    currentPage = pagerState.currentPage,
                    activeColor = colors.label,
                    inactiveColor = colors.secondaryLabel.copy(alpha = 0.35f),
                    modifier = Modifier.padding(top = 4.dp),
                    onDotClick = { index ->
                        coroutineScope.launch { pagerState.animateScrollToPage(index) }
                    },
                )
            }
        }

        Box(
            modifier =
                Modifier.align(Alignment.TopStart)
                    .size(toggleBadgeSize)
                    .background(chipColor, CircleShape)
                    .thenIf(toggleClick != null && isClickable) {
                        Modifier.borderOnFocus(color = focusBorderColor, CircleShape.topEnd)
                            .combinedClickable(
                                onClick = toggleClick!!,
                                onLongClick = onLongClick,
                                onLongClickLabel = longPressLabel,
                                hapticFeedbackEnabled = !Flags.msdlFeedback(),
                                interactionSource = interactionSource,
                            )
                    },
            contentAlignment = Alignment.Center,
        ) {
            SmallTileContent(
                iconProvider = fallbackIconProvider,
                color = chipIconColor,
                size = { toggleIconSize },
            )
        }
    }
}

@Composable
private fun AxBluetoothDeviceOverviewPage(
    device: AxBluetoothDeviceModel,
    fallbackIconProvider: Context.() -> Icon,
    colors: AxTileColors,
    topSpacerHeight: Dp,
    renderWidth: Dp,
    renderHeight: Dp,
    fallbackHeroVectorSize: Dp,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Spacer(Modifier.height(topSpacerHeight))

        Box(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            Crossfade(
                targetState = device.productImage,
                animationSpec = tween(durationMillis = 180),
                label = "AxBt2x2ProductArt",
            ) { productBitmap ->
                if (productBitmap != null) {
                    Image(
                        bitmap = productBitmap,
                        contentDescription = device.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(width = renderWidth, height = renderHeight),
                    )
                } else {
                    val iconProvider: Context.() -> Icon =
                        device.categoryIcon?.let { cat -> { cat } } ?: fallbackIconProvider
                    SmallTileContent(
                        iconProvider = iconProvider,
                        color = colors.label.copy(alpha = 0.90f),
                        size = { fallbackHeroVectorSize },
                    )
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = device.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            if (device.secondaryLabel.isNotBlank()) {
                Text(
                    text = device.secondaryLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.secondaryLabel.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().basicMarquee(),
                )
            }
        }
    }
}

@Composable
private fun AxPairNoiseControlsPage(
    device: AxBluetoothDeviceModel,
    noiseControl: AxPairNoiseControlState,
    colors: AxTileColors,
    toggleBadgeSize: Dp,
    isClickable: Boolean,
    onCycleMode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeMode = noiseControl.currentMode
    val isActiveEffect = activeMode == AxPairNoiseMode.ANC || activeMode == AxPairNoiseMode.TRANSPARENCY
    val buttonBg by
        animateColorAsState(
            targetValue =
                when {
                    isActiveEffect -> MaterialTheme.colorScheme.primary
                    activeMode == AxPairNoiseMode.OFF -> colors.chipBackground
                    else -> colors.chipBackground.copy(alpha = 0.72f)
                },
            label = "AxPairNoiseBtnBg",
        )
    val buttonContentColor by
        animateColorAsState(
            targetValue =
                if (isActiveEffect) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    colors.label
                },
            label = "AxPairNoiseBtnFg",
        )

    val modeLabel = noiseModeLabel(activeMode)
    val statusCaption =
        when {
            noiseControl.isSwitching -> stringResource(R.string.ax_qs_bt_noise_switching)
            noiseControl.isReading -> stringResource(R.string.ax_qs_bt_noise_reading)
            noiseControl.lastError && activeMode == null ->
                stringResource(R.string.ax_qs_bt_noise_unavailable)
            else -> stringResource(R.string.ax_qs_bt_noise_hint)
        }
    val controlTitle = stringResource(R.string.ax_qs_bt_noise_control)
    val canTap = isClickable && !noiseControl.isBusy

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .height(toggleBadgeSize)
                    .padding(start = toggleBadgeSize + 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = controlTitle,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.label.copy(alpha = 0.90f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.height(6.dp))

        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(buttonBg)
                    .clickable(enabled = canTap, onClick = onCycleMode)
                    .semantics {
                        role = Role.Button
                        contentDescription = "${device.name}, $controlTitle"
                        stateDescription = modeLabel
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier.size(26.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (noiseControl.isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = buttonContentColor,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Crossfade(
                            targetState = activeMode,
                            animationSpec = tween(durationMillis = 160),
                            label = "AxPairNoiseIcon",
                        ) { mode ->
                            Icon(
                                imageVector = noiseModeIcon(mode),
                                contentDescription = null,
                                tint = buttonContentColor,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))

                Text(
                    text = modeLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = buttonContentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )

                Text(
                    text = statusCaption,
                    style = MaterialTheme.typography.labelSmall,
                    color = buttonContentColor.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }

        if (noiseControl.supportedModes.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                noiseControl.supportedModes.forEach { mode ->
                    val selected = mode == activeMode
                    val pillBg by
                        animateColorAsState(
                            targetValue =
                                if (selected) {
                                    colors.label.copy(alpha = 0.16f)
                                } else {
                                    Color.Transparent
                                },
                            label = "AxPairModePillBg",
                        )
                    val pillTextColor by
                        animateColorAsState(
                            targetValue =
                                if (selected) {
                                    colors.label
                                } else {
                                    colors.secondaryLabel.copy(alpha = 0.65f)
                                },
                            label = "AxPairModePillFg",
                        )
                    Box(
                        modifier =
                            Modifier.clip(CircleShape)
                                .background(pillBg)
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = noiseModeShortLabel(mode),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = pillTextColor,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AxPairCompactNoiseButton(
    noiseControl: AxPairNoiseControlState,
    colors: AxTileColors,
    enabled: Boolean,
    size: Dp,
    onClick: () -> Unit,
) {
    val activeMode = noiseControl.currentMode
    val isActiveEffect =
        activeMode == AxPairNoiseMode.ANC || activeMode == AxPairNoiseMode.TRANSPARENCY
    val bgColor by
        animateColorAsState(
            targetValue =
                if (isActiveEffect) MaterialTheme.colorScheme.primary else colors.chipBackground,
            label = "AxPairCompactNoiseBg",
        )
    val iconColor by
        animateColorAsState(
            targetValue =
                if (isActiveEffect) MaterialTheme.colorScheme.onPrimary else colors.chipIcon,
            label = "AxPairCompactNoiseFg",
        )
    val label = noiseModeLabel(activeMode)
    val controlTitle = stringResource(R.string.ax_qs_bt_noise_control)

    Box(
        modifier =
            Modifier.size(size)
                .clip(CircleShape)
                .background(bgColor)
                .clickable(enabled = enabled, onClick = onClick)
                .semantics {
                    role = Role.Button
                    contentDescription = controlTitle
                    stateDescription = label
                },
        contentAlignment = Alignment.Center,
    ) {
        if (noiseControl.isBusy) {
            CircularProgressIndicator(
                modifier = Modifier.size(size * 0.52f),
                color = iconColor,
                strokeWidth = 2.dp,
            )
        } else {
            Crossfade(
                targetState = activeMode,
                animationSpec = tween(durationMillis = 160),
                label = "AxPairCompactNoiseIcon",
            ) { mode ->
                Icon(
                    imageVector = noiseModeIcon(mode),
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(size * 0.56f),
                )
            }
        }
    }
}

private fun noiseModeIcon(mode: AxPairNoiseMode?): ImageVector =
    when (mode) {
        AxPairNoiseMode.ANC -> Icons.Rounded.NoiseAware
        AxPairNoiseMode.TRANSPARENCY -> Icons.Rounded.Hearing
        AxPairNoiseMode.OFF -> Icons.Rounded.NoiseControlOff
        null -> Icons.Rounded.Tune
    }

@Composable
private fun noiseModeLabel(mode: AxPairNoiseMode?): String =
    when (mode) {
        AxPairNoiseMode.ANC -> stringResource(R.string.ax_qs_bt_noise_anc)
        AxPairNoiseMode.TRANSPARENCY -> stringResource(R.string.ax_qs_bt_noise_transparency)
        AxPairNoiseMode.OFF -> stringResource(R.string.ax_qs_bt_noise_off)
        null -> stringResource(R.string.ax_qs_bt_noise_unknown)
    }

@Composable
private fun noiseModeShortLabel(mode: AxPairNoiseMode): String =
    when (mode) {
        AxPairNoiseMode.ANC -> stringResource(R.string.ax_qs_bt_noise_anc_short)
        AxPairNoiseMode.TRANSPARENCY -> stringResource(R.string.ax_qs_bt_noise_transparency_short)
        AxPairNoiseMode.OFF -> stringResource(R.string.ax_qs_bt_noise_off_short)
    }

@Composable
private fun AxBluetoothDeviceVisual(
    device: AxBluetoothDeviceModel,
    fallbackIconProvider: Context.() -> Icon,
    vectorTint: Color,
    renderSize: Dp,
    vectorSize: Dp,
) {
    val bitmap = device.productImage
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = device.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(renderSize),
        )
    } else {
        val provider: Context.() -> Icon =
            device.categoryIcon?.let { cat -> { cat } } ?: fallbackIconProvider
        SmallTileContent(
            iconProvider = provider,
            color = vectorTint,
            size = { vectorSize },
        )
    }
}

@Composable
private fun AxHorizontalDotIndicator(
    pageCount: Int,
    currentPage: Int,
    activeColor: Color,
    inactiveColor: Color,
    modifier: Modifier = Modifier,
    onDotClick: ((Int) -> Unit)? = null,
) {
    if (pageCount <= 1) return
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(pageCount) { index ->
            val isActive = index == currentPage
            val dotColor by
                animateColorAsState(
                    targetValue = if (isActive) activeColor else inactiveColor,
                    label = "AxBtDotColor",
                )
            val dotSize by
                animateDpAsState(
                    targetValue = if (isActive) 5.dp else 4.dp,
                    label = "AxBtDotSize",
                )
            Box(
                modifier =
                    Modifier.size(dotSize)
                        .clip(CircleShape)
                        .background(dotColor)
                        .thenIf(onDotClick != null) {
                            Modifier.clickable(
                                interactionSource = interactionSource,
                                indication = null,
                            ) {
                                onDotClick?.invoke(index)
                            }
                        }
            )
        }
    }
}

@Composable
private fun AxVerticalDotIndicator(
    pageCount: Int,
    currentPage: Int,
    activeColor: Color,
    inactiveColor: Color,
    modifier: Modifier = Modifier,
    onDotClick: ((Int) -> Unit)? = null,
) {
    if (pageCount <= 1) return
    val interactionSource = remember { MutableInteractionSource() }
    val overviewLabel = stringResource(R.string.ax_qs_bt_page_overview)
    val controlsLabel = stringResource(R.string.ax_qs_bt_page_controls)
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        repeat(pageCount) { index ->
            val isActive = index == currentPage
            val dotColor by
                animateColorAsState(
                    targetValue = if (isActive) activeColor else inactiveColor,
                    label = "AxBtVerticalDotColor",
                )
            val dotHeight by
                animateDpAsState(
                    targetValue = if (isActive) 10.dp else 4.dp,
                    label = "AxBtVerticalDotHeight",
                )
            val dotLabel = if (index == PAGE_DEVICE_OVERVIEW) overviewLabel else controlsLabel
            Box(
                modifier =
                    Modifier.width(4.dp)
                        .height(dotHeight)
                        .clip(CircleShape)
                        .background(dotColor)
                        .thenIf(onDotClick != null) {
                            Modifier.clickable(
                                interactionSource = interactionSource,
                                indication = null,
                            ) {
                                onDotClick?.invoke(index)
                            }
                        }
                        .semantics { contentDescription = dotLabel }
            )
        }
    }
}
