package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ml.Face3DExportFormat
import com.example.ml.Face3DPrintPreset
import com.example.ml.Face3DPrintSize
import com.example.ml.Face3DPrintSummary
import com.example.ui.icons.AutoAwesome
import kotlin.math.roundToInt

@Composable
internal fun Face3DShareMediaDialog(
    isRenderingVideo: Boolean,
    isRenderingCard: Boolean,
    videoProgress: Float,
    onShareSpinVideo: () -> Unit,
    onShareStudioCard: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isBusy = isRenderingVideo || isRenderingCard
    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = {
            Text(
                text = stringResource(R.string.face3d_share_dialog_title),
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.face3d_share_dialog_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (isRenderingVideo) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.face3d_share_rendering_video,
                                (videoProgress.coerceIn(0f, 1f) * 100f).roundToInt(),
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        LinearProgressIndicator(
                            progress = { videoProgress.coerceIn(0.05f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50)),
                        )
                    }
                } else if (isRenderingCard) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.face3d_share_rendering_card),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                } else {
                    ShareMediaOptionCard(
                        title = stringResource(R.string.face3d_share_video_title),
                        subtitle = stringResource(R.string.face3d_share_video_desc),
                        icon = Icons.Default.PlayArrow,
                        highlighted = true,
                        onClick = onShareSpinVideo,
                        modifier = Modifier.testTag("face_3d_share_video_option"),
                    )

                    ShareMediaOptionCard(
                        title = stringResource(R.string.face3d_share_card_title),
                        subtitle = stringResource(R.string.face3d_share_card_desc),
                        icon = Icons.Default.Share,
                        highlighted = false,
                        onClick = onShareStudioCard,
                        modifier = Modifier.testTag("face_3d_share_card_option"),
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isBusy,
                modifier = Modifier.testTag("face_3d_share_media_cancel_button"),
            ) {
                Text(text = stringResource(R.string.publish_cancel))
            }
        },
    )
}

@Composable
private fun ShareMediaOptionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor = if (highlighted) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f)
    }
    val borderColor = if (highlighted) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .border(
                width = if (highlighted) 1.5.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(22.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun Face3DExportDialog(
    selectedFormat: Face3DExportFormat,
    selectedPrintPreset: Face3DPrintPreset,
    selectedPrintSize: Face3DPrintSize,
    printSummary: Face3DPrintSummary?,
    isExporting: Boolean,
    onSelectFormat: (Face3DExportFormat) -> Unit,
    onSelectPrintPreset: (Face3DPrintPreset) -> Unit,
    onSelectPrintSize: (Face3DPrintSize) -> Unit,
    onSaveToDevice: () -> Unit,
    onShareFile: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!isExporting) onDismiss() },
        title = {
            Text(
                text = stringResource(R.string.face3d_export_dialog_title),
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = stringResource(R.string.face3d_export_dialog_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                ExportFormatOptionCard(
                    title = stringResource(R.string.face3d_export_stl_title),
                    subtitle = stringResource(R.string.face3d_export_stl_desc),
                    selected = selectedFormat == Face3DExportFormat.STL,
                    onClick = { onSelectFormat(Face3DExportFormat.STL) },
                    modifier = Modifier.testTag("face_3d_format_stl"),
                )

                AnimatedVisibility(visible = selectedFormat == Face3DExportFormat.STL) {
                    Print3DPresetConfigurator(
                        selectedPreset = selectedPrintPreset,
                        selectedSize = selectedPrintSize,
                        summary = printSummary,
                        onSelectPreset = onSelectPrintPreset,
                        onSelectSize = onSelectPrintSize,
                    )
                }

                ExportFormatOptionCard(
                    title = stringResource(R.string.face3d_export_glb_title),
                    subtitle = stringResource(R.string.face3d_export_glb_desc),
                    selected = selectedFormat == Face3DExportFormat.GLB,
                    onClick = { onSelectFormat(Face3DExportFormat.GLB) },
                    modifier = Modifier.testTag("face_3d_format_glb"),
                )

                ExportFormatOptionCard(
                    title = stringResource(R.string.face3d_export_obj_title),
                    subtitle = stringResource(R.string.face3d_export_obj_desc),
                    selected = selectedFormat == Face3DExportFormat.OBJ,
                    onClick = { onSelectFormat(Face3DExportFormat.OBJ) },
                    modifier = Modifier.testTag("face_3d_format_obj"),
                )

                Spacer(modifier = Modifier.height(2.dp))

                if (isExporting) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.face3d_export_working),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onSaveToDevice,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("face_3d_save_device_button"),
                        ) {
                            Text(text = stringResource(R.string.face3d_export_save_device))
                        }

                        OutlinedButton(
                            onClick = onShareFile,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("face_3d_share_file_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = stringResource(R.string.face3d_export_share_file))
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isExporting,
                modifier = Modifier.testTag("face_3d_export_cancel_button"),
            ) {
                Text(text = stringResource(R.string.publish_cancel))
            }
        },
    )
}

@Composable
private fun Print3DPresetConfigurator(
    selectedPreset: Face3DPrintPreset,
    selectedSize: Face3DPrintSize,
    summary: Face3DPrintSummary?,
    onSelectPreset: (Face3DPrintPreset) -> Unit,
    onSelectSize: (Face3DPrintSize) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                shape = RoundedCornerShape(14.dp),
            )
            .testTag("face_3d_print_configurator"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.face3d_print_preset_label),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PrintPresetMiniCard(
                    title = stringResource(R.string.face3d_print_preset_medallion),
                    subtitle = stringResource(R.string.face3d_print_preset_medallion_desc),
                    selected = selectedPreset == Face3DPrintPreset.RELIEF_MEDALLION,
                    onClick = { onSelectPreset(Face3DPrintPreset.RELIEF_MEDALLION) },
                    modifier = Modifier.testTag("face_3d_print_preset_medallion"),
                )
                PrintPresetMiniCard(
                    title = stringResource(R.string.face3d_print_preset_monolith),
                    subtitle = stringResource(R.string.face3d_print_preset_monolith_desc),
                    selected = selectedPreset == Face3DPrintPreset.DESK_MONOLITH,
                    onClick = { onSelectPreset(Face3DPrintPreset.DESK_MONOLITH) },
                    modifier = Modifier.testTag("face_3d_print_preset_monolith"),
                )
                PrintPresetMiniCard(
                    title = stringResource(R.string.face3d_print_preset_mask),
                    subtitle = stringResource(R.string.face3d_print_preset_mask_desc),
                    selected = selectedPreset == Face3DPrintPreset.SOLID_MASK,
                    onClick = { onSelectPreset(Face3DPrintPreset.SOLID_MASK) },
                    modifier = Modifier.testTag("face_3d_print_preset_mask"),
                )
            }

            Text(
                text = stringResource(R.string.face3d_print_size_label),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Face3DPrintSize.entries.forEach { sizeOption ->
                    val isSelected = selectedSize == sizeOption
                    val labelRes = when (sizeOption) {
                        Face3DPrintSize.COMPACT -> R.string.face3d_print_size_compact
                        Face3DPrintSize.STANDARD -> R.string.face3d_print_size_standard
                        Face3DPrintSize.LARGE -> R.string.face3d_print_size_large
                    }
                    Surface(
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                width = 1.dp,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                                shape = RoundedCornerShape(10.dp),
                            )
                            .clickable { onSelectSize(sizeOption) }
                            .testTag("face_3d_print_size_${sizeOption.id}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            if (summary != null) {
                val kb = ((summary.estimatedBytes + 512) / 1024).coerceAtLeast(1)
                Text(
                    text = stringResource(
                        R.string.face3d_print_specs_summary,
                        summary.widthMm,
                        summary.depthMm,
                        summary.heightMm,
                        kb,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("face_3d_print_specs_summary"),
                )
            }
        }
    }
}

@Composable
private fun PrintPresetMiniCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f)
        } else {
            MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
        },
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                },
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun ExportFormatOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    }
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

