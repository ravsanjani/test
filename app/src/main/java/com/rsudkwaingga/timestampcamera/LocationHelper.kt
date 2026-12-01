package com.rsudkwaingga.timestampcamera

import android.annotation.SuppressLint
import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.os.Build
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

class LocationHelper(private val ctx: Context) {
    private val client = LocationServices.getFusedLocationProviderClient(ctx)

    /** Lokasi GPS akurat terkini; jatuh ke lokasi terakhir bila timeout. */
    @SuppressLint("MissingPermission")
    suspend fun current(timeoutMs: Long): Location? = try {
        withTimeoutOrNull(timeoutMs) {
            client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).await()
        } ?: client.lastLocation.await()
    } catch (e: Exception) {
        null
    }

    /** Alamat lengkap (jalan, kota, provinsi) via Geocoder. */
    @Suppress("DEPRECATION")
    suspend fun address(loc: Location): String? = withContext(Dispatchers.IO) {
        try {
            if (!Geocoder.isPresent()) return@withContext null
            val g = Geocoder(ctx, Locale("id", "ID"))
            val list: List<Address>? = if (Build.VERSION.SDK_INT >= 33) {
                suspendCancellableCoroutine<List<Address>?> { cont ->
                    g.getFromLocation(loc.latitude, loc.longitude, 1, object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<Address>) { cont.resume(addresses) }
                        override fun onError(errorMessage: String?) { cont.resume(null) }
                    })
                }
            } else {
                g.getFromLocation(loc.latitude, loc.longitude, 1)
            }
            val a = list?.firstOrNull() ?: return@withContext null
            a.getAddressLine(0)
                ?: listOfNotNull(a.thoroughfare, a.subLocality, a.locality, a.adminArea).joinToString(", ")
        } catch (e: Exception) {
            null
        }
    }
}
