package io.github.assshess.opnlogin

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities

/**
 * Lógica de "me conecté a un WiFi: ¿toca iniciar sesión en el portal?". La usan el servicio vigilante
 * ([WatchService]), el botón "Probar ahora" y las opciones de desarrollador.
 *
 * Reglas:
 *  - Solo actúa en las redes que el usuario SELECCIONÓ (pantalla "Redes WiFi"). Sin selección, o si Android
 *    oculta el nombre de la red, no hace nada y lo anota en el historial.
 *  - Solo si el portal responde HTTP por ese WiFi, y si ya hay internet no lo toca.
 *  - Un único intento por conexión (30 min de gracia) para no martillar el portal.
 *  - Si el portal rechaza las credenciales se PAUSA el login automático (evita bloqueos de cuenta) hasta
 *    que el usuario las corrija en la app.
 */
object LoginRunner {
    private const val RELOGIN_WINDOW_MS = 30 * 60_000L
    private const val SKIP_WINDOW_MS = 2 * 60_000L

    /** Devuelve un mensaje legible con lo ocurrido (para mostrarlo en la UI). [force] = prueba manual en cualquier WiFi. */
    @Synchronized
    fun run(context: Context, force: Boolean): String {
        val ctx = context.applicationContext
        DebugLog.init(ctx)
        val store = CredentialStore(ctx)
        val cfg = store.load() ?: return "Falta configurar usuario y contraseña."
        if (!cfg.enabled && !force) return "Login automático pausado."

        val nets = wifiNetworks(ctx)
        if (nets.isEmpty()) {
            store.clearNetworkMemory()
            return "No hay conexión WiFi."
        }

        val ssid = Wifi.currentSsid(ctx)
        if (ssid != null) Settings.addSeen(ctx, ssid)
        DebugLog.d("run force=$force ssid=$ssid redes=${nets.size} seleccionadas=${Settings.selected(ctx)}")

        val messages = mutableListOf<String>()
        for (net in nets) {
            val handle = net.networkHandle
            val now = System.currentTimeMillis()
            if (!force) {
                val done = store.lastLogin()
                if (done != null && done.first == handle && now - done.second < RELOGIN_WINDOW_MS) continue
                val skipped = store.lastSkip()
                if (skipped != null && skipped.first == handle && now - skipped.second < SKIP_WINDOW_MS) continue
                if (store.lastIgnored() == handle) continue

                val reason = rejectReason(ctx, ssid)
                if (reason != null) {
                    if (ssid == null) store.setLastSkip(handle) else store.setLastIgnored(handle)
                    HistoryStore.add(ctx, if (ssid == null) HistoryStore.WARN else HistoryStore.INFO, ssid, reason)
                    DebugLog.d("descartada: $reason")
                    messages += reason
                    continue
                }

                // Si ya hay internet (sesión previa del portal), no hay nada que hacer ni se toca el portal.
                if (PortalClient.internetWorks(net) == true) {
                    store.setLastLogin(handle)
                    val m = "Ya había internet en este WiFi (sesión activa en el portal): no hizo falta iniciar sesión."
                    store.setStatus(m)
                    HistoryStore.add(ctx, HistoryStore.INFO, ssid, m)
                    messages += m
                    continue
                }
            }

            // ¿Es la red de la universidad? El portal solo contesta ahí.
            var reachable = PortalClient.probe(cfg.portalUrl, net)
            if (!reachable) {
                Thread.sleep(800)
                reachable = PortalClient.probe(cfg.portalUrl, net)
            }
            if (!reachable) {
                store.setLastSkip(handle)
                val m = "No se detectó el portal OPN en este WiFi (¿no es la red de la universidad?)."
                store.setStatus(m)
                HistoryStore.add(ctx, HistoryStore.WARN, ssid, m)
                messages += m
                continue
            }

            var result = PortalClient.login(cfg.portalUrl, cfg.username, cfg.password, net)
            if (result is LoginResult.NetworkError) { // un reintento: a veces la ruta aún no está lista
                Thread.sleep(1500)
                result = PortalClient.login(cfg.portalUrl, cfg.username, cfg.password, net)
            }
            messages += handleResult(ctx, store, cfg, handle, ssid, result)
        }
        return messages.joinToString("\n").ifEmpty { "Sin cambios (ya se inició sesión en esta conexión)." }
    }

    /** null = esta red está autorizada para el login automático. */
    private fun rejectReason(ctx: Context, ssid: String?): String? {
        val selected = Settings.selected(ctx)
        return when {
            selected.isEmpty() ->
                "No hay redes WiFi seleccionadas: no se hizo nada. Elígelas en «Redes WiFi»."
            ssid == null ->
                "No se pudo leer el nombre de la red (falta el permiso de ubicación o la ubicación está apagada): no se inicia sesión."
            selected.none { it.equals(ssid, ignoreCase = true) } ->
                "Red «$ssid» ignorada: no está en tu lista de redes activas."
            else -> null
        }
    }

    private fun handleResult(
        ctx: Context, store: CredentialStore, cfg: Config, handle: Long, ssid: String?, result: LoginResult,
    ): String {
        val msg: String
        val level: Int
        when (result) {
            is LoginResult.Success -> {
                store.setLastLogin(handle)
                if (result.internet == false) {
                    msg = "El portal respondió (HTTP ${result.code}) pero aún no hay internet. Revisa tu usuario y contraseña."
                    level = HistoryStore.WARN
                    Notifier.problem(ctx, msg)
                } else {
                    msg = "Sesión iniciada en el portal OPN (HTTP ${result.code})." +
                        if (result.internet == true) " Internet OK." else ""
                    level = HistoryStore.OK
                    Notifier.ok(ctx, msg)
                }
            }
            is LoginResult.BadCredentials -> {
                store.setLastLogin(handle)
                store.save(cfg.copy(enabled = false)) // pausa: no reintentar con una clave mala
                NetworkWatcher.unregister(ctx)        // y quita la notificación de "activo"
                msg = "El portal rechazó tus credenciales (HTTP ${result.code}). Login automático pausado: corrígelas en la app."
                level = HistoryStore.ERROR
                Notifier.problem(ctx, msg)
            }
            is LoginResult.Failed -> {
                store.setLastLogin(handle)
                msg = "El portal respondió HTTP ${result.code}. No se pudo iniciar sesión."
                level = HistoryStore.ERROR
                Notifier.problem(ctx, msg)
            }
            is LoginResult.NetworkError -> {
                store.setLastSkip(handle) // enfriamiento: no reintentar en bucle
                msg = "No se pudo contactar el portal: ${result.reason}"
                level = HistoryStore.WARN
                Notifier.problem(ctx, msg)
            }
        }
        store.setStatus(msg)
        HistoryStore.add(ctx, level, ssid, msg)
        return msg
    }

    @Suppress("DEPRECATION")
    private fun wifiNetworks(ctx: Context): List<Network> {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        return cm.allNetworks.filter { n ->
            cm.getNetworkCapabilities(n)?.let {
                it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                    !it.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            } == true
        }
    }
}
