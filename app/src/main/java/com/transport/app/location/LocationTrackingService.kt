package com.transport.app.location

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.transport.app.R
import com.transport.app.data.GpsPoint
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * GPS только пока рейс активен. Используем платформенный LocationManager, а не Google Play Services,
 * потому что на части телефонов в РФ GMS нет.
 * Точки копятся в очереди; отправка при появлении сети (TODO: Room + WorkManager).
 * Батарейные «оптимизаторы» могут убить сервис, поэтому ручные этапы рейса остаются запасным вариантом.
 */
class LocationTrackingService : Service(), LocationListener {

    private lateinit var lm: LocationManager

    override fun onCreate() {
        super.onCreate()
        lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        startInForeground()
    }

    @SuppressLint("MissingPermission")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Разрешение на геолокацию запрашивается в UI до запуска сервиса.
        runCatching {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, INTERVAL_MS, MIN_DISTANCE_M, this)
        }
        return START_STICKY
    }

    override fun onLocationChanged(l: Location) {
        queue.add(GpsPoint(l.latitude, l.longitude, l.accuracy, l.time))
    }

    override fun onDestroy() {
        lm.removeUpdates(this)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startInForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Рейс", NotificationManager.IMPORTANCE_LOW))
        }
        val n: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(getString(R.string.location_title))
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else startForeground(1, n)
    }

    companion object {
        private const val CHANNEL = "trip"
        private const val INTERVAL_MS = 30_000L
        private const val MIN_DISTANCE_M = 50f
        val queue = ConcurrentLinkedQueue<GpsPoint>()
    }
}
