package com.example.ui

import android.Manifest
import android.annotation.SuppressLint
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
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/** The city a phone is in. The coordinates are used only to find the city's name and are never saved or sent. */
data class FoundPlace(val city: String, val country: String, val cc: String)

object PlaceFinder {
    fun allowed(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private suspend fun position(context: Context): Location? {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
        // A recent position is enough: only the city is needed
        providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }?.takeIf { System.currentTimeMillis() - it.time < 6 * 3_600_000L }?.let { return it }
        if (Build.VERSION.SDK_INT >= 30 && LocationManager.NETWORK_PROVIDER in providers) {
            return withTimeoutOrNull(12_000L) {
                suspendCancellableCoroutine { cont ->
                    val signal = android.os.CancellationSignal()
                    cont.invokeOnCancellation { signal.cancel() }
                    manager.getCurrentLocation(LocationManager.NETWORK_PROVIDER, signal, ContextCompat.getMainExecutor(context)) {
                        if (cont.isActive) cont.resume(it)
                    }
                }
            }
        }
        return providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
    }

    /** Null when location is off, not allowed, or the city cannot be named. */
    @Suppress("DEPRECATION")
    suspend fun find(context: Context): FoundPlace? {
        if (!allowed(context)) return null
        val spot = position(context) ?: return null
        return withContext(Dispatchers.IO) {
            runCatching {
                if (!Geocoder.isPresent()) return@runCatching null
                val address = Geocoder(context, Locale.ENGLISH).getFromLocation(spot.latitude, spot.longitude, 1)?.firstOrNull()
                    ?: return@runCatching null
                val city = address.locality ?: address.subAdminArea ?: address.adminArea ?: return@runCatching null
                FoundPlace(city, address.countryName.orEmpty(), address.countryCode.orEmpty())
            }.getOrNull()
        }
    }
}
