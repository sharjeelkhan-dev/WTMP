package com.sharjeel.wtmp.ui.screens.history

import android.Manifest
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
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.milliseconds

data class CapturedLocation(
    val latitude: Double,
    val longitude: Double,
    val locationName: String,
    val addressLine: String
)

object CaptureLocationHelper {

    private const val TAG = "CaptureLocationHelper"
    private const val FRESH_LOCATION_MAX_AGE_MS = 15_000L
    private const val RECENT_FALLBACK_MAX_AGE_MS = 60_000L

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

    fun isLocationEnabled(context: Context): Boolean {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { manager.isLocationEnabled }.getOrDefault(false)
        } else {
            runCatching {
                manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                        manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            }.getOrDefault(false)
        }
    }

    @Suppress("MissingPermission")
    suspend fun captureExactLocation(context: Context): CapturedLocation? = withContext(Dispatchers.IO) {
        if (!hasLocationPermission(context)) {
            Log.w(TAG, "Location permission not granted.")
            return@withContext null
        }

        if (!isLocationEnabled(context)) {
            Log.w(TAG, "Device location setting is turned OFF.")
            return@withContext null
        }

        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return@withContext null

        val providers = buildList {
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.GPS_PROVIDER)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.PASSIVE_PROVIDER)
        }.distinct().filter { provider ->
            runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
        }

        if (providers.isEmpty()) {
            Log.w(TAG, "No enabled location providers found.")
            return@withContext null
        }

        val now = System.currentTimeMillis()
        val bestLastKnown: Location? = providers
            .mapNotNull { provider ->
                runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
            }
            .filter { loc ->
                (loc.latitude != 0.0 || loc.longitude != 0.0) &&
                        loc.time > 0L &&
                        (now - loc.time) <= RECENT_FALLBACK_MAX_AGE_MS
            }
            .maxByOrNull { it.time }

        val targetLocation: Location? = if (
            bestLastKnown != null &&
            (now - bestLastKnown.time) <= FRESH_LOCATION_MAX_AGE_MS
        ) {
            Log.d(TAG, "Using fresh lastKnown fix (${bestLastKnown.latitude}, ${bestLastKnown.longitude})")
            bestLastKnown
        } else {
            val freshFix = requestFreshFix(context, manager, providers)
            freshFix ?: bestLastKnown
        }

        val resolvedLoc = targetLocation ?: run {
            Log.w(TAG, "No fresh or recent location fix returned.")
            return@withContext null
        }

        val (title, address) = reverseGeocode(context, resolvedLoc.latitude, resolvedLoc.longitude)

        Log.d(TAG, "Exact location captured: lat=${resolvedLoc.latitude}, lng=${resolvedLoc.longitude}, name=$title")
        CapturedLocation(
            latitude = resolvedLoc.latitude,
            longitude = resolvedLoc.longitude,
            locationName = title,
            addressLine = address
        )
    }

    @Suppress("MissingPermission")
    private suspend fun requestFreshFix(
        context: Context,
        manager: LocationManager,
        providers: List<String>
    ): Location? {
        val activeProviders = providers.filter {
            it == LocationManager.NETWORK_PROVIDER || it == LocationManager.GPS_PROVIDER
        }.ifEmpty {
            providers.filter { it != LocationManager.PASSIVE_PROVIDER }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            for (provider in activeProviders) {
                val loc = withTimeoutOrNull(1_800L.milliseconds) {
                    suspendCancellableCoroutine { cont ->
                        val signal = CancellationSignal()
                        cont.invokeOnCancellation {
                            runCatching { signal.cancel() }
                        }
                        try {
                            manager.getCurrentLocation(
                                provider,
                                signal,
                                ContextCompat.getMainExecutor(context)
                            ) { result ->
                                if (cont.isActive) {
                                    val valid = result?.takeIf {
                                        it.latitude != 0.0 || it.longitude != 0.0
                                    }
                                    cont.resume(valid)
                                }
                            }
                        } catch (e: Exception) {
                            Log.w(TAG, "getCurrentLocation failed for $provider", e)
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                }
                if (loc != null) return loc
            }
        }

        return withTimeoutOrNull(2_000L.milliseconds) {
            suspendCancellableCoroutine { cont ->
                val provider = activeProviders.firstOrNull() ?: run {
                    if (cont.isActive) cont.resume(null)
                    return@suspendCancellableCoroutine
                }
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        runCatching { manager.removeUpdates(this) }
                        if (cont.isActive) {
                            val valid = location.takeIf {
                                it.latitude != 0.0 || it.longitude != 0.0
                            }
                            cont.resume(valid)
                        }
                    }
                    @Deprecated("Deprecated in Java", ReplaceWith("Unit"))
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                    override fun onProviderEnabled(provider: String) = Unit
                    override fun onProviderDisabled(provider: String) = Unit
                }
                cont.invokeOnCancellation {
                    runCatching { manager.removeUpdates(listener) }
                }
                try {
                    manager.requestLocationUpdates(
                        provider,
                        0L,
                        0f,
                        listener,
                        Looper.getMainLooper()
                    )
                } catch (_: Exception) {
                    runCatching { manager.removeUpdates(listener) }
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }
    private suspend fun reverseGeocode(
        context: Context,
        lat: Double,
        lng: Double
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        val coordText = String.format(Locale.getDefault(), "%.5f, %.5f", lat, lng)
        if (!Geocoder.isPresent()) {
            return@withContext coordText to coordText
        }
        val geocoder = Geocoder(context, Locale.getDefault())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            withTimeoutOrNull(2_000L.milliseconds) {
                suspendCancellableCoroutine { cont ->
                    try {
                        geocoder.getFromLocation(lat, lng, 1) { list ->
                            val first = list.firstOrNull()
                            val title = first?.subLocality
                                ?: first?.locality
                                ?: first?.subAdminArea
                                ?: first?.featureName
                                ?: coordText
                            val address = first?.getAddressLine(0)?.takeIf { it.isNotBlank() } ?: coordText
                            if (cont.isActive) cont.resume(title to address)
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Geocoder lookup failed", e)
                        if (cont.isActive) cont.resume(coordText to coordText)
                    }
                }
            } ?: (coordText to coordText)
        } else {
            @Suppress("DEPRECATION")
            val first = runCatching { geocoder.getFromLocation(lat, lng, 1)?.firstOrNull() }.getOrNull()
            val title = first?.subLocality
                ?: first?.locality
                ?: first?.subAdminArea
                ?: first?.featureName
                ?: coordText
            val address = first?.getAddressLine(0)?.takeIf { it.isNotBlank() } ?: coordText
            title to address
        }
    }
}