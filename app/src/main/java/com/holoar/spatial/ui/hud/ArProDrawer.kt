package com.holoar.spatial.ui.hud

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.holoar.spatial.R
import com.holoar.spatial.model.ArProSettings
import com.holoar.spatial.model.ArTelemetryState
import com.holoar.spatial.model.OcclusionMode
import com.holoar.spatial.model.PlacementMode
import com.holoar.spatial.ui.theme.HoloCyan
import com.holoar.spatial.ui.theme.HoloDanger
import com.holoar.spatial.ui.theme.HoloEmerald
import com.holoar.spatial.ui.theme.HoloGlassBorder
import com.holoar.spatial.ui.theme.HoloPanelBg
import java.util.Locale

@Composable
fun ArProDrawer(
    settings: ArProSettings,
    telemetry: ArTelemetryState,
    activePlacementMode: PlacementMode,
    onSelectOcclusion: (OcclusionMode) -> Unit,
    onToggleDepthHeatmap: (Boolean) -> Unit,
    onTogglePlaneGrid: (Boolean) -> Unit,
    onToggleHdr: (Boolean) -> Unit,
    onSelectPlacementMode: (PlacementMode) -> Unit,
    onToggleStudioPreview: () -> Unit,
    onResetWorkspace: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.CenterEnd
    ) {
        Surface(
            color = HoloPanelBg,
            shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
            border = BorderStroke(1.dp, HoloGlassBorder),
            modifier = Modifier
                .width(320.dp)
                .fillMaxHeight()
                .clickable(enabled = false) {}
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.ar_pro_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = HoloCyan,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = null)
                    }
                }

                // Live Telemetry Card
                Surface(
                    color = Color(0x6613223D),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0x3300E5FF))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TelemetryRow(
                            label = stringResource(R.string.ar_pro_tracking_state),
                            value = telemetry.trackingStateLabel,
                            highlight = if (telemetry.trackingStateLabel == "TRACKING") HoloEmerald else HoloCyan
                        )
                        TelemetryRow(
                            label = stringResource(R.string.ar_pro_planes_detected),
                            value = "${telemetry.detectedPlaneCount} (H:${telemetry.horizontalPlaneCount} V:${telemetry.verticalPlaneCount})"
                        )
                        TelemetryRow(
                            label = stringResource(R.string.ar_pro_depth_support),
                            value = when {
                                telemetry.isRawDepthSupported -> "Smooth + Raw"
                                telemetry.isDepthSupported -> "Smooth"
                                else -> "N/A"
                            }
                        )
                        TelemetryRow(
                            label = stringResource(R.string.ar_pro_hdr_lux),
                            value = String.format(Locale.US, "%.2fx", telemetry.ambientIntensityGain)
                        )
                        telemetry.lastSnappedTarget?.let { target ->
                            TelemetryRow(label = "Snap", value = target, highlight = HoloEmerald)
                        }
                    }
                }

                HorizontalDivider(color = Color(0x22FFFFFF))

                Text(
                    text = stringResource(R.string.ar_pro_occlusion),
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val modes = listOf(
                        OcclusionMode.SMOOTH to R.string.ar_pro_occlusion_smooth,
                        OcclusionMode.RAW to R.string.ar_pro_occlusion_raw,
                        OcclusionMode.OFF to R.string.ar_pro_occlusion_off
                    )
                    modes.forEach { (mode, labelRes) ->
                        FilterChip(
                            selected = settings.occlusionMode == mode,
                            onClick = { onSelectOcclusion(mode) },
                            label = { Text(stringResource(labelRes), maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = HoloCyan,
                                selectedLabelColor = Color(0xFF001824)
                            )
                        )
                    }
                }

                ToggleSettingRow(
                    label = stringResource(R.string.ar_pro_depth_heatmap),
                    checked = settings.showDepthHeatmap,
                    onCheckedChange = onToggleDepthHeatmap
                )
                ToggleSettingRow(
                    label = stringResource(R.string.ar_pro_plane_grid),
                    checked = settings.showPlaneGrid,
                    onCheckedChange = onTogglePlaneGrid
                )
                ToggleSettingRow(
                    label = stringResource(R.string.ar_pro_hdr_lighting),
                    checked = settings.enableEnvironmentalHdr,
                    onCheckedChange = onToggleHdr
                )

                HorizontalDivider(color = Color(0x22FFFFFF))

                Text(
                    text = stringResource(R.string.ar_pro_placement_mode),
                    style = MaterialTheme.typography.labelLarge
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val placements = listOf(
                        PlacementMode.WORLD_LOCKED to R.string.ar_pro_mode_world,
                        PlacementMode.FOLLOW_GAZE to R.string.ar_pro_mode_gaze,
                        PlacementMode.WALL_SNAPPED to R.string.ar_pro_mode_wall
                    )
                    placements.forEach { (mode, labelRes) ->
                        FilterChip(
                            selected = activePlacementMode == mode,
                            onClick = { onSelectPlacementMode(mode) },
                            label = { Text(stringResource(labelRes)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = HoloCyan,
                                selectedLabelColor = Color(0xFF001824)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                OutlinedButton(
                    onClick = onToggleStudioPreview,
                    border = BorderStroke(1.dp, HoloCyan),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.ar_pro_studio_switch), color = HoloCyan)
                }

                OutlinedButton(
                    onClick = onResetWorkspace,
                    border = BorderStroke(1.dp, HoloDanger),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = HoloDanger),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.ar_pro_reset_workspace))
                }
            }
        }
    }
}

@Composable
private fun TelemetryRow(
    label: String,
    value: String,
    highlight: Color = Color(0xFFE6F4FA)
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = highlight
        )
    }
}

@Composable
private fun ToggleSettingRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
