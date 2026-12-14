package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private const val LOC_TAG = "DeviceLocationHelper"

object DeviceLocationHelper {

    fun hasCoarseLocationPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun fallbackCityForLocale(locale: Locale = Locale.getDefault()): WorldCityPreset {
        val country = locale.country.uppercase(Locale.ROOT)
        val lang = locale.language.lowercase(Locale.ROOT)
        val cityName = when (country) {
            "IT" -> "Milan"
            "GB" -> "London"
            "FR" -> "Paris"
            "ES" -> "Madrid"
            "DE", "AT", "CH" -> "Berlin"
            "US" -> "New York"
            "CA" -> "Toronto"
            "BR", "PT" -> "Sao Paulo"
            "AR" -> "Buenos Aires"
            "MX" -> "Mexico City"
            "JP" -> "Tokyo"
            "KR" -> "Seoul"
            "SG" -> "Singapore"
            "IN" -> "Mumbai"
            "AU", "NZ" -> "Sydney"
            "EG", "SA", "AE" -> "Cairo"
            "NG" -> "Lagos"
            "ZA" -> "Cape Town"
            "CN", "TW", "HK" -> return WorldCityPreset("Shanghai", "China", 31.2304, 121.4737)
            else -> when (lang) {
                "it" -> "Milan"
                "fr" -> "Paris"
                "es" -> "Madrid"
                "de" -> "Berlin"
                "pt" -> "Sao Paulo"
                "ja" -> "Tokyo"
                "ko" -> "Seoul"
                "hi" -> "Mumbai"
                "ar" -> "Cairo"
                "zh" -> return WorldCityPreset("Shanghai", "China", 31.2304, 121.4737)
                else -> "New York"
            }
        }
        return WORLD_CITY_PRESETS.firstOrNull { it.city == cityName } ?: WORLD_CITY_PRESETS.first()
    }

    @SuppressLint("MissingPermission")
    suspend fun detectCurrentCity(context: Context): WorldCityPreset? = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val location = fetchCoarseLocation(appContext) ?: return@withContext null

        // Round to 2 decimal places (~1.1 km) for city-level privacy on the Global Atlas
        val roundedLat = (location.latitude * 100.0).roundToInt() / 100.0
        val roundedLng = (location.longitude * 100.0).roundToInt() / 100.0

        val geocoded = reverseGeocodeCity(appContext, location.latitude, location.longitude)
        if (geocoded != null) {
            val (city, country) = geocoded
            WorldCityPreset(
                city = city.take(80),
                country = country.take(80),
                latitude = roundedLat.coerceIn(-90.0, 90.0),
                longitude = roundedLng.coerceIn(-180.0, 180.0),
            )
        } else {
            // Fallback to nearest curated city name while keeping actual approximate coordinates
            val nearest = nearestPresetCity(roundedLat, roundedLng)
            WorldCityPreset(
                city = nearest.city,
                country = nearest.country,
                latitude = roundedLat.coerceIn(-90.0, 90.0),
                longitude = roundedLng.coerceIn(-180.0, 180.0),
            )
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchCoarseLocation(context: Context): Location? {
        val fusedClient = runCatching {
            LocationServices.getFusedLocationProviderClient(context)
        }.getOrNull()

        if (fusedClient != null) {
            // 1. Try fresh balanced-accuracy current location
            val fresh = withTimeoutOrNull(8_000L) {
                val cts = CancellationTokenSource()
                try {
                    fusedClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token).await()
                } catch (e: Exception) {
                    Log.w(LOC_TAG, "getCurrentLocation failed: ${e.message}")
                    null
                } finally {
                    cts.cancel()
                }
            }
            if (fresh != null) return fresh

            // 2. Fallback to Fused lastLocation
            val lastFused = try {
                withTimeoutOrNull(3_000L) { fusedClient.lastLocation.await() }
            } catch (e: Exception) {
                Log.w(LOC_TAG, "lastLocation failed: ${e.message}")
                null
            }
            if (lastFused != null) return lastFused
        }

        // 3. Fallback to system LocationManager last known coarse/network/passive location
        return try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            val providers = listOf(
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER,
                LocationManager.GPS_PROVIDER,
            )
            providers.firstNotNullOfOrNull { provider ->
                runCatching { lm?.getLastKnownLocation(provider) }.getOrNull()
            }
        } catch (e: Exception) {
            Log.w(LOC_TAG, "LocationManager fallback failed: ${e.message}")
            null
        }
    }

    private suspend fun reverseGeocodeCity(
        context: Context,
        latitude: Double,
        longitude: Double,
    ): Pair<String, String>? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale.getDefault())
        val address: Address? = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                withTimeoutOrNull(5_000L) {
                    suspendCancellableCoroutine { cont ->
                        geocoder.getFromLocation(
                            latitude,
                            longitude,
                            1,
                            object : Geocoder.GeocodeListener {
                                override fun onGeocode(addresses: MutableList<Address>) {
                                    if (cont.isActive) {
                                        cont.resume(addresses.firstOrNull())
                                    }
                                }

                                override fun onError(errorMessage: String?) {
                                    if (cont.isActive) {
                                        cont.resume(null)
                                    }
                                }
                            },
                        )
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
            }
        } catch (e: Exception) {
            Log.w(LOC_TAG, "Geocoder failed: ${e.message}")
            null
        }

        if (address == null) return null
        val city = listOfNotNull(
            address.locality,
            address.subAdminArea,
            address.adminArea,
        ).firstOrNull { it.isNotBlank() }?.trim() ?: return null
        val country = address.countryName?.trim()?.takeIf { it.isNotBlank() }
            ?: address.countryCode?.trim()?.takeIf { it.isNotBlank() }
            ?: return null
        return city to country
    }

    private fun nearestPresetCity(lat: Double, lng: Double): WorldCityPreset {
        return WORLD_CITY_PRESETS.minByOrNull { preset ->
            haversineKm(lat, lng, preset.latitude, preset.longitude)
        } ?: WORLD_CITY_PRESETS.first()
    }

    private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }
}
