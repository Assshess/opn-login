package io.github.assshess.opnlogin

import android.content.Context
import android.content.Intent

/** Arranca/detiene el servicio vigilante ([WatchService]). Es idempotente: arrancarlo dos veces no duplica nada. */
object NetworkWatcher {
    fun register(context: Context) {
        val ctx = context.applicationContext
        try {
            ctx.startForegroundService(Intent(ctx, WatchService::class.java))
        } catch (e: Exception) {
            // Android 12+ puede negar arrancar un servicio en primer plano desde segundo plano
            // (p. ej. tras actualizar la app). Se reintenta cuando el usuario abre la app.
            android.util.Log.w("OPNLogin", "No se pudo iniciar el servicio ahora: ${e.message}")
        }
    }

    fun unregister(context: Context) {
        val ctx = context.applicationContext
        ctx.stopService(Intent(ctx, WatchService::class.java))
    }
}
