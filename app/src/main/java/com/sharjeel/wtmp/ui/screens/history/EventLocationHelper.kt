package com.sharjeel.wtmp.ui.screens.history

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

object EventLocationHelper {

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @Suppress("MissingPermission")
    suspend fun getCurrentLocation(context: Context): Location? {
        if (!hasLocationPermission(context)) return null
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return null

        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        ).filter { runCatching { locationManager.isProviderEnabled(it) }.getOrDefault(false) }

        val lastKnown = providers
            .mapNotNull { provider -> runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull() }
            .maxByOrNull { it.time }

        if (lastKnown != null) return lastKnown

        val activeProvider = providers.firstOrNull() ?: return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return suspendCancellableCoroutine { cont ->
                locationManager.getCurrentLocation(
                    activeProvider,
                    null,
                    ContextCompat.getMainExecutor(context)
                ) { loc ->
                    if (cont.isActive) cont.resume(loc)
                }
            }
        }
        return null
    }

    suspend fun resolveAddress(context: Context, lat: Double, lng: Double): Pair<String, String> =
        withContext(Dispatchers.IO) {
            val fallbackCoords = String.format(Locale.getDefault(), "%.5f, %.5f", lat, lng)
            val geocoder = Geocoder(context, Locale.getDefault())

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(lat, lng, 1) { addresses ->
                        val first = addresses.firstOrNull()
                        val title = first?.featureName
                            ?.takeIf { it.isNotBlank() && it != fallbackCoords }
                            ?: first?.subLocality
                            ?: first?.locality
                            ?: "Current Location"
                        val line = first?.getAddressLine(0)?.takeIf { it.isNotBlank() } ?: fallbackCoords
                        if (cont.isActive) cont.resume(title to line)
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                val addresses = runCatching { geocoder.getFromLocation(lat, lng, 1) }.getOrNull()
                val first = addresses?.firstOrNull()
                val title = first?.featureName
                    ?.takeIf { it.isNotBlank() && it != fallbackCoords }
                    ?: first?.subLocality
                    ?: first?.locality
                    ?: "Current Location"
                val line = first?.getAddressLine(0)?.takeIf { it.isNotBlank() } ?: fallbackCoords
                title to line
            }
        }
}