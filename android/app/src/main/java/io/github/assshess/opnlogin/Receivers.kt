package io.github.assshess.opnlogin

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Tras reiniciar el teléfono o actualizar la app, vuelve a arrancar el servicio vigilante. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val cfg = CredentialStore(context).load()
        if (cfg != null && cfg.enabled) NetworkWatcher.register(context)
    }
}
