package com.one.app.tracking

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.LocationManager
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.google.android.gms.location.LocationAvailability
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.one.app.domain.activity.ActivityType
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

data class LocationSample(
    val latitude: Double,
    val longitude: Double,
    val timestampMillis: Long,
    val accuracyMeters: Float,
    val speedMetersPerSecond: Float?,
)

sealed interface LocationSourceEvent {
    data class Sample(val sample: LocationSample) : LocationSourceEvent
    data class ProviderAvailability(val isEnabled: Boolean) : LocationSourceEvent
}

/**
 * Abstração da fonte de localização para desacoplar o motor de gravação de Google Play Services.
 */
interface ActivityLocationSource {
    fun observeLocation(activityType: ActivityType): Flow<LocationSourceEvent>
    fun isLocationProviderEnabled(): Boolean
}

class FusedActivityLocationSource(
    private val context: Context,
) : ActivityLocationSource {

    private val fusedClient = LocationServices.getFusedLocationProviderClient(context.applicationContext)
    private val locationManager =
        context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    override fun isLocationProviderEnabled(): Boolean =
        LocationManagerCompat.isLocationEnabled(locationManager)

    @SuppressLint("MissingPermission")
    override fun observeLocation(activityType: ActivityType): Flow<LocationSourceEvent> = callbackFlow {
        trySend(LocationSourceEvent.ProviderAvailability(isLocationProviderEnabled()))

        val providerReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                trySend(LocationSourceEvent.ProviderAvailability(isLocationProviderEnabled()))
            }
        }
        ContextCompat.registerReceiver(
            context.applicationContext,
            providerReceiver,
            IntentFilter(LocationManager.PROVIDERS_CHANGED_ACTION),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        val request = LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY,
            activityType.locationUpdateIntervalMillis,
        )
            .setMinUpdateIntervalMillis((activityType.locationUpdateIntervalMillis / 2L).coerceAtLeast(1_000L))
            .setMinUpdateDistanceMeters(activityType.minDistanceMeters)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                for (location in result.locations) {
                    trySend(
                        LocationSourceEvent.Sample(
                            LocationSample(
                                latitude = location.latitude,
                                longitude = location.longitude,
                                timestampMillis = location.time.takeIf { it > 0L } ?: System.currentTimeMillis(),
                                accuracyMeters = location.accuracy,
                                speedMetersPerSecond = if (location.hasSpeed()) location.speed else null,
                            ),
                        ),
                    )
                }
            }

            override fun onLocationAvailability(availability: LocationAvailability) {
                val enabled = isLocationProviderEnabled() && availability.isLocationAvailable
                trySend(LocationSourceEvent.ProviderAvailability(enabled))
            }
        }

        fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())

        awaitClose {
            fusedClient.removeLocationUpdates(callback)
            runCatching { context.applicationContext.unregisterReceiver(providerReceiver) }
        }
    }
}
