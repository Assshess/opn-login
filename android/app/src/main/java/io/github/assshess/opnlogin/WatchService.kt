package io.github.assshess.opnlogin

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.IBinder
import java.util.concurrent.Executors

/**
 * Servicio en primer plano (notificación mínima y silenciosa) que escucha las conexiones WiFi con un
 * NetworkCallback y dispara [LoginRunner] cuando aparece una red.
 *
 * Por qué un servicio y no un PendingIntent: Android libera los registros con PendingIntent después de
 * cada envío (ver ConnectivityService.onSendFinished), así que solo servirían para un único evento.
 */
class WatchService : Service() {
    private lateinit var cm: ConnectivityManager
    private val executor = Executors.newSingleThreadExecutor()
    private var callback: ConnectivityManager.NetworkCallback? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        cm = getSystemService(ConnectivityManager::class.java)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = Notifier.serviceNotification(this)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(SERVICE_NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(SERVICE_NOTIFICATION_ID, notification)
        }

        val cfg = CredentialStore(this).load()
        if (cfg == null || !cfg.enabled) { // nada que vigilar
            stopSelf()
            return START_NOT_STICKY
        }

        if (callback == null) {
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = trigger()
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = trigger()
                override fun onLost(network: Network) {
                    executor.execute { CredentialStore(applicationContext).clearNetworkMemory() }
                }
            }
            cm.registerNetworkCallback(
                NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), cb
            )
            callback = cb
        }
        return START_STICKY
    }

    /** Los eventos llegan en ráfaga; LoginRunner es sincronizado y recuerda la red, así que los duplicados salen rápido. */
    private fun trigger() {
        executor.execute {
            try {
                LoginRunner.run(applicationContext, force = false)
            } catch (e: Exception) {
                android.util.Log.w("OPNLogin", "Error en login automático", e)
            }
        }
    }

    override fun onDestroy() {
        running = false
        callback?.let { runCatching { cm.unregisterNetworkCallback(it) } }
        callback = null
        executor.shutdown()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        /** ¿Está corriendo el vigilante en este proceso? (para el diagnóstico) */
        @Volatile var running = false
    }
}

const val SERVICE_NOTIFICATION_ID = 100
