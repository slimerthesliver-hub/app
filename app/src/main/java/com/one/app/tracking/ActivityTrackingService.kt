package com.one.app.tracking

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.one.app.MainActivity
import com.one.app.OneApplication
import com.one.app.R
import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.ActivityStateMachine
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.activity.GpsSignalStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Interface para acionar o serviço de rastreamento sem acoplar ViewModels a Intents Android.
 */
interface TrackingServiceLauncher {
    fun startTracking(type: ActivityType)
    fun pauseTracking()
    fun resumeTracking()
    fun stopTracking()
}

class AndroidTrackingServiceLauncher(
    private val context: Context,
) : TrackingServiceLauncher {

    override fun startTracking(type: ActivityType) {
        val intent = Intent(context, ActivityTrackingService::class.java).apply {
            action = ActivityTrackingService.ACTION_START
            putExtra(ActivityTrackingService.EXTRA_ACTIVITY_TYPE, type.storageKey)
        }
        ContextCompat.startForegroundService(context, intent)
    }

    override fun pauseTracking() {
        val intent = Intent(context, ActivityTrackingService::class.java).apply {
            action = ActivityTrackingService.ACTION_PAUSE
        }
        context.startService(intent)
    }

    override fun resumeTracking() {
        val intent = Intent(context, ActivityTrackingService::class.java).apply {
            action = ActivityTrackingService.ACTION_RESUME
        }
        ContextCompat.startForegroundService(context, intent)
    }

    override fun stopTracking() {
        val intent = Intent(context, ActivityTrackingService::class.java).apply {
            action = ActivityTrackingService.ACTION_STOP
        }
        context.startService(intent)
    }
}

/**
 * Foreground Service de localização responsável por manter a coleta de GPS ativa
 * mesmo com a tela bloqueada ou app em segundo plano durante uma sessão.
 */
class ActivityTrackingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var locationJob: Job? = null
    private var tickerJob: Job? = null

    private val coordinator: ActivityTrackingCoordinator
        get() = (application as OneApplication).appContainer.activityTrackingCoordinator

    private val locationSource: ActivityLocationSource
        get() = (application as OneApplication).appContainer.activityLocationSource

    private val activityRepository
        get() = (application as OneApplication).appContainer.activityRepository

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val typeKey = intent.getStringExtra(EXTRA_ACTIVITY_TYPE) ?: ActivityType.RUNNING.storageKey
                val type = runCatching { ActivityType.fromStorageKey(typeKey) }.getOrDefault(ActivityType.RUNNING)
                handleStart(type)
            }

            ACTION_PAUSE -> handlePause()
            ACTION_RESUME -> handleResume()
            ACTION_STOP -> handleStop()
        }
        return START_NOT_STICKY
    }

    private fun handleStart(type: ActivityType) {
        if (!hasFineLocationPermission()) {
            stopSelf()
            return
        }
        promoteToForeground(
            title = getString(R.string.notification_tracking_title, type.displayName),
            text = getString(R.string.notification_tracking_acquiring),
        )
        coordinator.setServiceRunning(true)

        serviceScope.launch {
            val session = coordinator.startOrGetActiveSession(type)
            startLocationUpdates(session.type)
            startNotificationTicker()
        }
    }

    private fun handlePause() {
        locationJob?.cancel()
        locationJob = null
        tickerJob?.cancel()
        tickerJob = null

        serviceScope.launch {
            val paused = coordinator.pauseActiveSession()
            if (paused != null) {
                updateNotification(paused, coordinator.runtimeState.value.gpsSignalStatus)
            }
        }
    }

    private fun handleResume() {
        if (!hasFineLocationPermission()) {
            stopSelf()
            return
        }
        promoteToForeground(
            title = getString(R.string.notification_tracking_generic_title),
            text = getString(R.string.notification_tracking_acquiring),
        )
        coordinator.setServiceRunning(true)

        serviceScope.launch {
            val resumed = coordinator.resumeActiveSession() ?: run {
                stopTrackingService()
                return@launch
            }
            startLocationUpdates(resumed.type)
            startNotificationTicker()
            updateNotification(resumed, coordinator.runtimeState.value.gpsSignalStatus)
        }
    }

    private fun handleStop() {
        locationJob?.cancel()
        locationJob = null
        tickerJob?.cancel()
        tickerJob = null

        serviceScope.launch {
            coordinator.completeActiveSession()
            stopTrackingService()
        }
    }

    private fun startLocationUpdates(type: ActivityType) {
        locationJob?.cancel()
        locationJob = serviceScope.launch {
            locationSource.observeLocation(type).collect { event ->
                coordinator.onLocationEvent(event)
            }
        }
    }

    private fun startNotificationTicker() {
        tickerJob?.cancel()
        tickerJob = serviceScope.launch {
            while (isActive) {
                coordinator.refreshSignalTimeout()
                val session = activityRepository.getActiveSession()
                if (session != null) {
                    updateNotification(session, coordinator.runtimeState.value.gpsSignalStatus)
                }
                delay(1_000L)
            }
        }
    }

    private fun promoteToForeground(title: String, text: String) {
        val notification = buildNotification(title, text)
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
    }

    private fun updateNotification(session: ActivitySession, signalStatus: GpsSignalStatus) {
        val elapsedMillis = ActivityStateMachine.computeElapsedDurationMillis(
            session = session,
            nowMillis = System.currentTimeMillis(),
        )
        val formattedTime = formatDuration(elapsedMillis)
        val formattedDistance = String.format(Locale.US, "%.2f km", session.totalDistanceMeters / 1_000.0)
        val statusSuffix = when {
            session.status == ActivityStatus.PAUSED -> getString(R.string.notification_status_paused)
            signalStatus == GpsSignalStatus.PROVIDER_DISABLED -> getString(R.string.notification_status_gps_off)
            signalStatus == GpsSignalStatus.LOST -> getString(R.string.notification_status_gps_lost)
            else -> getString(R.string.notification_status_recording)
        }

        val notification = buildNotification(
            title = getString(R.string.notification_tracking_title, session.type.displayName),
            text = "$statusSuffix • $formattedTime • $formattedDistance",
        )
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, notification)
    }

    private fun buildNotification(title: String, text: String): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_tracking_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notification_channel_tracking_description)
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun hasFineLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED

    private fun stopTrackingService() {
        coordinator.setServiceRunning(false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        coordinator.setServiceRunning(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.one.app.tracking.ACTION_START"
        const val ACTION_PAUSE = "com.one.app.tracking.ACTION_PAUSE"
        const val ACTION_RESUME = "com.one.app.tracking.ACTION_RESUME"
        const val ACTION_STOP = "com.one.app.tracking.ACTION_STOP"
        const val EXTRA_ACTIVITY_TYPE = "extra_activity_type"

        private const val CHANNEL_ID = "activity_tracking_channel"
        private const val NOTIFICATION_ID = 2001

        private fun formatDuration(durationMillis: Long): String {
            val totalSeconds = (durationMillis / 1_000L).coerceAtLeast(0L)
            val hours = totalSeconds / 3_600L
            val minutes = (totalSeconds % 3_600L) / 60L
            val seconds = totalSeconds % 60L
            return if (hours > 0L) {
                String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format(Locale.US, "%02d:%02d", minutes, seconds)
            }
        }
    }
}
