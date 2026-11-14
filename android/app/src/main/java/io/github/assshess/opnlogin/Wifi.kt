package io.github.assshess.opnlogin

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.wifi.WifiManager

/** Acceso al nombre (SSID) de las redes. Android lo oculta si no hay permiso de ubicación o la ubicación está apagada. */
object Wifi {
    fun hasLocationPermission(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun locationEnabled(ctx: Context): Boolean =
        ctx.getSystemService(LocationManager::class.java)?.isLocationEnabled == true

    /** SSID de la red WiFi actual, o null si no hay WiFi o Android lo oculta. */
    @Suppress("DEPRECATION")
    fun currentSsid(ctx: Context): String? {
        if (!hasLocationPermission(ctx)) return null
        val s = ctx.applicationContext.getSystemService(WifiManager::class.java)
            ?.connectionInfo?.ssid?.trim('"') ?: return null
        return s.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
    }

    /** Pide un escaneo al sistema (Android lo limita a pocas veces por minuto). */
    @Suppress("DEPRECATION")
    fun startScan(ctx: Context): Boolean =
        runCatching { ctx.applicationContext.getSystemService(WifiManager::class.java)?.startScan() == true }.getOrDefault(false)

    /** Redes de los últimos resultados de escaneo. */
    fun scanned(ctx: Context): List<String> {
        if (!hasLocationPermission(ctx)) return emptyList()
        return try {
            ctx.applicationContext.getSystemService(WifiManager::class.java)?.scanResults.orEmpty()
                .map { it.SSID.orEmpty() }.filter { it.isNotBlank() }.distinct()
        } catch (e: SecurityException) {
            emptyList()
        }
    }
}
