package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocationOn
import com.example.ui.icons.MyLocation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.DeviceLocationHelper
import com.example.data.WORLD_CITY_PRESETS
import com.example.data.WorldCityPreset
import kotlinx.coroutines.launch

private enum class LocationFetchStatus {
    IDLE,
    DETECTING,
    DETECTED,
    DENIED,
    UNAVAILABLE,
}

@Composable
fun PublishProfileDialog(
    initialAlias: String,
    initialCityPreset: WorldCityPreset?,
    onDismiss: () -> Unit,
    onConfirm: (alias: String, cityPreset: WorldCityPreset) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var alias by remember(initialAlias) { mutableStateOf(initialAlias.take(60)) }
    var cityQuery by remember { mutableStateOf("") }
    var detectedCity by remember { mutableStateOf<WorldCityPreset?>(null) }
    var locationStatus by remember { mutableStateOf(LocationFetchStatus.IDLE) }

    var selectedCity by remember(initialCityPreset) {
        mutableStateOf(
            initialCityPreset ?: WORLD_CITY_PRESETS.first(),
        )
    }

    fun fetchDeviceLocation() {
        scope.launch {
            locationStatus = LocationFetchStatus.DETECTING
            val detected = DeviceLocationHelper.detectCurrentCity(context)
            if (detected != null) {
                detectedCity = detected
                selectedCity = detected
                cityQuery = ""
                locationStatus = LocationFetchStatus.DETECTED
            } else {
                locationStatus = LocationFetchStatus.UNAVAILABLE
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            fetchDeviceLocation()
        } else {
            locationStatus = LocationFetchStatus.DENIED
        }
    }

    fun requestOrFetchLocation() {
        val hasCoarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        if (hasCoarse) {
            fetchDeviceLocation()
        } else {
            runCatching {
                locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            }.onFailure {
                locationStatus = LocationFetchStatus.UNAVAILABLE
            }
        }
    }

    // Automatically retrieve device location when opening the publish dialog
    LaunchedEffect(Unit) {
        if (initialCityPreset == null) {
            requestOrFetchLocation()
        } else {
            val hasCoarse = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
            if (hasCoarse) {
                fetchDeviceLocation()
            }
        }
    }

    val allCities = remember(detectedCity, initialCityPreset) {
        buildList {
            detectedCity?.let { add(it) }
            if (initialCityPreset != null && none { it.label.equals(initialCityPreset.label, ignoreCase = true) }) {
                add(initialCityPreset)
            }
            WORLD_CITY_PRESETS.forEach { preset ->
                if (none { it.label.equals(preset.label, ignoreCase = true) }) {
                    add(preset)
                }
            }
        }
    }

    val filteredCities = remember(cityQuery, allCities) {
        if (cityQuery.isBlank()) allCities
        else allCities.filter {
            it.city.contains(cityQuery, ignoreCase = true) ||
                it.country.contains(cityQuery, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.publish_dialog_title),
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.publish_dialog_privacy),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = alias,
                    onValueChange = { alias = it.take(60) },
                    label = { Text(stringResource(R.string.publish_alias_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("publish_alias_input"),
                )

                // Automatic Device Location Action & Status
                FilledTonalButton(
                    onClick = { requestOrFetchLocation() },
                    enabled = locationStatus != LocationFetchStatus.DETECTING,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("detect_device_location_button"),
                ) {
                    if (locationStatus == LocationFetchStatus.DETECTING) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.publish_detecting_location))
                    } else {
                        Icon(
                            imageVector = Icons.Default.MyLocation,
                            contentDescription = stringResource(R.string.publish_use_device_location),
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.publish_use_device_location))
                    }
                }

                when (locationStatus) {
                    LocationFetchStatus.DETECTED -> {
                        detectedCity?.let { city ->
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = stringResource(R.string.publish_location_detected, city.label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }

                    LocationFetchStatus.DENIED -> {
                        Text(
                            text = stringResource(R.string.publish_location_denied),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    LocationFetchStatus.UNAVAILABLE -> {
                        Text(
                            text = stringResource(R.string.publish_location_unavailable),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    LocationFetchStatus.IDLE, LocationFetchStatus.DETECTING -> Unit
                }

                OutlinedTextField(
                    value = cityQuery,
                    onValueChange = { cityQuery = it },
                    label = { Text(stringResource(R.string.publish_city_filter)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = stringResource(R.string.publish_city_filter),
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("publish_city_search"),
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 164.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(filteredCities, key = { it.label }) { preset ->
                        val isSelected = preset.label.equals(selectedCity.label, ignoreCase = true)
                        Surface(
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedCity = preset },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                )
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(alias.trim(), selectedCity) },
                enabled = alias.trim().isNotEmpty(),
                modifier = Modifier.testTag("publish_confirm_button"),
            ) {
                Text(stringResource(R.string.publish_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("publish_cancel_button"),
            ) {
                Text(stringResource(R.string.publish_cancel))
            }
        },
    )
}
