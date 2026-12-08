package com.holoar.spatial.ui.hud

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewSidebar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.holoar.spatial.R
import com.holoar.spatial.model.InteractionMode
import com.holoar.spatial.model.SpatialBrowserWindow
import com.holoar.spatial.ui.theme.HoloCyan
import com.holoar.spatial.ui.theme.HoloGlassBg
import com.holoar.spatial.ui.theme.HoloGlassBorder
import com.holoar.spatial.ui.theme.HoloViolet
import java.util.Locale

@Composable
fun HolographicSpatialDock(
    activeWindow: SpatialBrowserWindow?,
    interactionMode: InteractionMode,
    onNewBrowser: () -> Unit,
    onToggleInteractionMode: () -> Unit,
    onCurvatureChange: (Float) -> Unit,
    onDistanceChange: (Float) -> Unit,
    onScaleChange: (Float) -> Unit,
    onSnapToWall: () -> Unit,
    onLevelUpright: () -> Unit,
    onOpenArPro: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    var showSliders by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimatedVisibility(visible = showSliders && activeWindow != null) {
            if (activeWindow != null) {
                Surface(
                    color = HoloGlassBg,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, HoloGlassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        SpatialSliderRow(
                            label = stringResource(R.string.hud_curvature),
                            valueLabel = "${(activeWindow.curvature * 100).toInt()}%",
                            value = activeWindow.curvature,
                            valueRange = 0f..1f,
                            onValueChange = onCurvatureChange
                        )
                        SpatialSliderRow(
                            label = stringResource(R.string.hud_distance),
                            valueLabel = String.format(Locale.US, "%.1fm", activeWindow.distanceMeters),
                            value = activeWindow.distanceMeters,
                            valueRange = 0.6f..4.0f,
                            onValueChange = onDistanceChange
                        )
                        SpatialSliderRow(
                            label = stringResource(R.string.hud_scale),
                            valueLabel = String.format(Locale.US, "%.2fx", activeWindow.scale),
                            value = activeWindow.scale,
                            valueRange = 0.4f..2.6f,
                            onValueChange = onScaleChange
                        )
                    }
                }
            }
        }

        Surface(
            color = HoloGlassBg,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, HoloGlassBorder),
            tonalElevation = 8.dp
        ) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DockActionChip(
                    icon = Icons.Default.Add,
                    label = stringResource(R.string.hud_new_browser),
                    highlighted = false,
                    accent = HoloCyan,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onNewBrowser()
                    }
                )

                val isArrange = interactionMode == InteractionMode.ARRANGE
                DockActionChip(
                    icon = if (isArrange) Icons.Default.OpenWith else Icons.Default.TouchApp,
                    label = stringResource(
                        if (isArrange) R.string.hud_mode_arrange else R.string.hud_mode_interact
                    ),
                    highlighted = isArrange,
                    accent = if (isArrange) HoloViolet else HoloCyan,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleInteractionMode()
                    }
                )

                DockActionChip(
                    icon = Icons.Default.Tune,
                    label = stringResource(R.string.hud_curvature),
                    highlighted = showSliders,
                    accent = HoloCyan,
                    onClick = { showSliders = !showSliders }
                )

                DockActionChip(
                    icon = Icons.Default.ViewSidebar,
                    label = stringResource(R.string.hud_snap_wall),
                    highlighted = false,
                    accent = HoloCyan,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSnapToWall()
                    }
                )

                DockActionChip(
                    icon = Icons.Default.Straighten,
                    label = stringResource(R.string.hud_level_upright),
                    highlighted = false,
                    accent = HoloCyan,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onLevelUpright()
                    }
                )

                DockActionChip(
                    icon = Icons.Default.AutoFixHigh,
                    label = stringResource(R.string.hud_ar_pro),
                    highlighted = false,
                    accent = HoloViolet,
                    onClick = onOpenArPro
                )
            }
        }
    }
}

@Composable
private fun SpatialSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(74.dp)
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = HoloCyan,
                activeTrackColor = HoloCyan,
                inactiveTrackColor = Color(0x44FFFFFF)
            ),
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = valueLabel,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = HoloCyan,
            modifier = Modifier.width(42.dp)
        )
    }
}

@Composable
private fun DockActionChip(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        color = if (highlighted) accent.copy(alpha = 0.25f) else Color(0x4413223D),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (highlighted) accent else Color(0x33FFFFFF)),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) accent else Color(0xFFE6F4FA),
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (highlighted) accent else Color(0xFFE6F4FA),
                maxLines = 1
            )
        }
    }
}
