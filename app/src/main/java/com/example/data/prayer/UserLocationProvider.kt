package com.example.data.prayer

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.domain.prayer.LocationPrayerManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.math.hypot

data class UserLocationData(
    val latitude: Double,
    val longitude: Double,
    val cityName: String,
    val countryName: String,
    val isGpsAccurate: Boolean = true
)

object UserLocationProvider {

    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(context: Context): Result<UserLocationData> = withContext(Dispatchers.IO) {
        try {
            val hasFine = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            val hasCoarse = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

            if (!hasFine && !hasCoarse) {
                return@withContext Result.failure(Exception("يرجى السماح بإذن الموقع الجغرافي لتحديد موقعك تلقائياً."))
            }

            val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                ?: return@withContext Result.failure(Exception("خدمة الموقع غير متوفرة على هذا الجهاز."))

            val candidateProviders = buildList {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    add(LocationManager.FUSED_PROVIDER)
                } else {
                    add("fused")
                }
                add(LocationManager.NETWORK_PROVIDER)
                add(LocationManager.GPS_PROVIDER)
                add(LocationManager.PASSIVE_PROVIDER)
            }.distinct()

            var bestLastKnown: Location? = null
            for (provider in candidateProviders) {
                val loc = runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull()
                if (loc != null && (loc.latitude != 0.0 || loc.longitude != 0.0)) {
                    if (bestLastKnown == null || loc.time > bestLastKnown!!.time) {
                        bestLastKnown = loc
                    }
                }
            }

            val now = System.currentTimeMillis()
            // If we have a recent cached location (within 20 minutes), use it immediately for instant UX
            val freshCached = bestLastKnown?.takeIf { (now - it.time) in 0..(20 * 60 * 1000L) }

            val liveLocation = freshCached ?: withTimeoutOrNull(5000L) {
                requestFastLiveLocation(context, locationManager)
            } ?: bestLastKnown

            if (liveLocation != null) {
                val lat = liveLocation.latitude
                val lng = liveLocation.longitude
                val (city, country) = resolveCityAndCountry(context, lat, lng)
                return@withContext Result.success(
                    UserLocationData(
                        latitude = lat,
                        longitude = lng,
                        cityName = city,
                        countryName = country,
                        isGpsAccurate = true
                    )
                )
            }

            // Graceful fallback when indoor GPS/Network has no fix yet: infer from timezone or closest preset
            val fallbackPreset = inferFallbackCityFromTimezone()
            Result.success(
                UserLocationData(
                    latitude = fallbackPreset.latitude,
                    longitude = fallbackPreset.longitude,
                    cityName = fallbackPreset.cityNameAr,
                    countryName = fallbackPreset.countryNameAr,
                    isGpsAccurate = false
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestFastLiveLocation(
        context: Context,
        locationManager: LocationManager
    ): Location? = suspendCancellableCoroutine { cont ->
        val resumed = AtomicBoolean(false)
        val activeProviders = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                runCatching { locationManager.isProviderEnabled(LocationManager.FUSED_PROVIDER) }.getOrDefault(false)
            ) {
                add(LocationManager.FUSED_PROVIDER)
            }
            if (runCatching { locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)) {
                add(LocationManager.NETWORK_PROVIDER)
            }
            if (runCatching { locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)) {
                add(LocationManager.GPS_PROVIDER)
            }
        }

        if (activeProviders.isEmpty()) {
            if (cont.isActive && resumed.compareAndSet(false, true)) {
                cont.resume(null)
            }
            return@suspendCancellableCoroutine
        }

        val cancellationSignals = mutableListOf<CancellationSignal>()
        val listeners = mutableListOf<LocationListener>()

        fun cleanupAll() {
            cancellationSignals.forEach { runCatching { it.cancel() } }
            listeners.forEach { runCatching { locationManager.removeUpdates(it) } }
        }

        fun deliver(loc: Location?) {
            if (loc != null && (loc.latitude != 0.0 || loc.longitude != 0.0)) {
                if (cont.isActive && resumed.compareAndSet(false, true)) {
                    cleanupAll()
                    cont.resume(loc)
                }
            }
        }

        try {
            val mainExecutor = ContextCompat.getMainExecutor(context)
            for (provider in activeProviders) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val signal = CancellationSignal()
                    cancellationSignals.add(signal)
                    runCatching {
                        locationManager.getCurrentLocation(
                            provider,
                            signal,
                            mainExecutor
                        ) { location ->
                            if (location != null) {
                                deliver(location)
                            }
                        }
                    }
                } else {
                    val listener = object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            deliver(location)
                        }
                        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                        override fun onProviderEnabled(provider: String) {}
                        override fun onProviderDisabled(provider: String) {}
                    }
                    listeners.add(listener)
                    runCatching {
                        locationManager.requestLocationUpdates(
                            provider,
                            0L,
                            0f,
                            listener,
                            Looper.getMainLooper()
                        )
                    }
                }
            }

            cont.invokeOnCancellation {
                cleanupAll()
            }
        } catch (_: Exception) {
            cleanupAll()
            if (cont.isActive && resumed.compareAndSet(false, true)) {
                cont.resume(null)
            }
        }
    }

    private suspend fun resolveCityAndCountry(
        context: Context,
        latitude: Double,
        longitude: Double
    ): Pair<String, String> {
        val geocoded = withTimeoutOrNull(2500L) {
            runCatching {
                if (!Geocoder.isPresent()) return@runCatching null
                val geocoder = Geocoder(context, Locale("ar"))
                @Suppress("DEPRECATION")
                val addresses = geocoder.getFromLocation(latitude, longitude, 1)
                if (!addresses.isNullOrEmpty()) {
                    val addr = addresses[0]
                    val city = addr.locality ?: addr.subAdminArea ?: addr.adminArea
                    val country = addr.countryName
                    if (!city.isNullOrBlank()) {
                        Pair(city, country ?: "مصر")
                    } else null
                } else null
            }.getOrNull()
        }

        if (geocoded != null) {
            return geocoded
        }

        // Check closest preset city across Egypt & Arab world first
        var closestPreset = LocationPrayerManager.presetCities.first()
        var minPresetDist = Double.MAX_VALUE
        for (preset in LocationPrayerManager.presetCities) {
            val dist = hypot(preset.latitude - latitude, preset.longitude - longitude)
            if (dist < minPresetDist) {
                minPresetDist = dist
                closestPreset = preset
            }
        }
        if (minPresetDist < 1.8) {
            return Pair(closestPreset.cityNameAr, closestPreset.countryNameAr)
        }

        // Check Egyptian governorates map
        var closestCity = "القاهرة"
        var minDistance = Double.MAX_VALUE
        for ((name, coords) in PrayerTimeCalculator.EGYPT_CITY_COORDINATES) {
            val dist = hypot(coords.first - latitude, coords.second - longitude)
            if (dist < minDistance) {
                minDistance = dist
                closestCity = name
            }
        }

        return if (minDistance < 1.5) {
            Pair(closestCity, "مصر")
        } else {
            Pair(
                "موقعي (${String.format(Locale.US, "%.2f", latitude)}, ${String.format(Locale.US, "%.2f", longitude)})",
                "موقع جغرافي"
            )
        }
    }

    private fun inferFallbackCityFromTimezone(): com.example.domain.prayer.CityLocationPreset {
        val tzId = runCatching { java.util.TimeZone.getDefault().id.lowercase(Locale.ROOT) }.getOrDefault("")
        val presets = LocationPrayerManager.presetCities
        return when {
            tzId.contains("riyadh") || tzId.contains("aden") ->
                presets.firstOrNull { it.cityNameAr == "الرياض" } ?: presets.first()
            tzId.contains("dubai") || tzId.contains("muscat") ->
                presets.firstOrNull { it.cityNameAr == "دبي" } ?: presets.first()
            tzId.contains("amman") ->
                presets.firstOrNull { it.cityNameAr == "عمّان" } ?: presets.first()
            tzId.contains("casablanca") ->
                presets.firstOrNull { it.cityNameAr == "الدار البيضاء" } ?: presets.first()
            tzId.contains("khartoum") ->
                presets.firstOrNull { it.cityNameAr == "الخرطوم" } ?: presets.first()
            else -> presets.first() // القاهرة، مصر
        }
    }
}
