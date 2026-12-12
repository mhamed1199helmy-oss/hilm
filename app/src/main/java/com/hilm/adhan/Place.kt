package com.hilm.adhan

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sqrt

/**
 * Finds the phone once and turns the fix into the nearest city the app already knows,
 * so prayer times are computed from the real coordinates without needing a network
 * geocoder. Nothing here runs unless the location permission is granted.
 */
object Place {

    fun hasPermission(ctx: Context): Boolean =
        ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Rough distance in kilometres between a fix and a city. */
    private fun km(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = (lat2 - lat1) * 111.0
        val dLon = (lon2 - lon1) * 111.0 * cos(Math.toRadians(lat1))
        return sqrt(dLat * dLat + dLon * dLon)
    }

    /**
     * The city to show for a fix: the nearest known one when the phone is close to it,
     * otherwise a plain "my location" label, because a wrong city name is worse than none.
     */
    fun placeFor(lat: Double, lon: Double): City {
        val nearest = Cities.all.minByOrNull { km(lat, lon, it.lat, it.lon) } ?: Cities.all.first()
        val away = km(lat, lon, nearest.lat, nearest.lon)
        return if (away <= 120.0) nearest else City("موقعي", "الموقع الحالي", lat, lon)
    }

    /**
     * One fix, then done. Tries the last known position first, then asks for a single
     * update, and gives up after [timeoutMs] so the first screen is never held hostage.
     */
    fun detect(ctx: Context, timeoutMs: Long = 12_000L, onDone: (City?) -> Unit) {
        if (!hasPermission(ctx)) {
            onDone(null)
            return
        }
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (lm == null) {
            onDone(null)
            return
        }
        val finished = AtomicBoolean(false)
        val handler = Handler(Looper.getMainLooper())
        fun finish(location: Location?) {
            if (!finished.compareAndSet(false, true)) return
            handler.removeCallbacksAndMessages(null)
            onDone(location?.let { placeFor(it.latitude, it.longitude) })
        }

        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .filter { p ->
                try {
                    lm.isProviderEnabled(p)
                } catch (e: Exception) {
                    false
                }
            }

        val last = providers
            .mapNotNull { p ->
                try {
                    lm.getLastKnownLocation(p)
                } catch (e: Exception) {
                    null
                }
            }
            .maxByOrNull { it.time }
        if (last != null && abs(System.currentTimeMillis() - last.time) < 30 * 60 * 1000L) {
            finish(last)
            return
        }

        val provider = providers.firstOrNull()
        if (provider == null) {
            finish(last)
            return
        }
        try {
            @Suppress("DEPRECATION")
            lm.requestSingleUpdate(provider, object : LocationListener {
                override fun onLocationChanged(location: Location) = finish(location)
                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {}
                @Deprecated("Required by LocationListener on older API levels")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            }, Looper.getMainLooper())
        } catch (e: Exception) {
            finish(last)
            return
        }
        handler.postDelayed({ finish(last) }, timeoutMs)
    }
}
