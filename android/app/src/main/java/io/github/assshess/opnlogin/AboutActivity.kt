package io.github.assshess.opnlogin

import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import android.text.method.ScrollingMovementMethod
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/**
 * Información, créditos y (ocultas tras 7 toques en la versión, como en Android) las opciones de desarrollador.
 */
class AboutActivity : Activity() {
    private lateinit var content: LinearLayout
    private var taps = 0
    private var devBox: LinearLayout? = null
    private lateinit var tvDiag: TextView

    private val versionName: String by lazy { packageManager.getPackageInfo(packageName, 0).versionName.orEmpty() }
    @Suppress("DEPRECATION")
    private val versionCode: Long by lazy {
        val info = packageManager.getPackageInfo(packageName, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        content = Ui.screen(this, "Acerca de")

        // --- identidad
        content.addView(Ui.label(this, "OPN Login", 26f, bold = true).apply { setPadding(0, dp(8), 0, 0) })
        content.addView(Ui.label(this, "Versión $versionName ($versionCode)", 14f, color = R.color.text2).apply {
            setPadding(0, dp(2), 0, dp(12))
            setOnClickListener { onVersionTap() }
        })
        content.addView(Ui.label(
            this,
            "Inicia sesión automáticamente en el portal cautivo de la universidad (OPN) cuando el teléfono se conecta a una de las redes WiFi que elijas.",
            14f
        ))

        content.addView(Ui.section(this, "Cómo funciona"))
        content.addView(Ui.label(
            this,
            "• Un servicio ligero escucha las conexiones WiFi.\n" +
                "• Si te conectas a una red que marcaste y el portal responde, envía tu usuario y contraseña al portal.\n" +
                "• Tus datos se guardan solo en este teléfono (la contraseña, cifrada con el Keystore de Android) y únicamente se envían a la URL del portal configurada.",
            14f, color = R.color.text2
        ))

        // --- créditos
        content.addView(Ui.section(this, "Créditos"))
        content.addView(Ui.label(this, "Desarrollado por @Assshess", 16f))
        content.addView(Ui.menuRow(this, "GitHub", "github.com/Assshess") { open(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Assshess"))) })
        content.addView(Ui.divider(this))
        content.addView(Ui.menuRow(this, "Correo", "ssanperezdev26@gmail.com") {
            open(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:ssanperezdev26@gmail.com")).putExtra(Intent.EXTRA_SUBJECT, "OPN Login $versionName"))
        })
        content.addView(Ui.divider(this))

        if (Settings.devUnlocked(this)) showDev()
    }

    override fun onResume() {
        super.onResume()
        if (devBox != null) updateDiagnostics()
    }

    private fun open(intent: Intent) {
        try { startActivity(intent) } catch (e: ActivityNotFoundException) { toast("No hay ninguna app para abrir esto.") }
    }

    private fun onVersionTap() {
        if (Settings.devUnlocked(this)) return toast("Las opciones de desarrollador ya están activadas.")
        taps++
        when {
            taps >= 7 -> {
                Settings.setDevUnlocked(this, true)
                toast("Opciones de desarrollador activadas.")
                showDev()
            }
            taps >= 3 -> toast("Faltan ${7 - taps} toques para activar las opciones de desarrollador.")
        }
    }

    // ------------------------------------------------------- opciones de desarrollador
    private fun showDev() {
        if (devBox != null) return
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        devBox = box
        box.addView(Ui.section(this, "Opciones de desarrollador"))

        box.addView(Switch(this).apply {
            text = "Registro detallado (debug)"
            setTextColor(getColor(R.color.text))
            isChecked = Settings.debug(this@AboutActivity)
            setPadding(0, dp(8), 0, dp(4))
            setOnCheckedChangeListener { _, on ->
                Settings.setDebug(this@AboutActivity, on)
                DebugLog.init(this@AboutActivity)
                HistoryStore.add(this@AboutActivity, HistoryStore.INFO, null, if (on) "Registro detallado activado." else "Registro detallado desactivado.")
            }
        })
        box.addView(Ui.label(this, "Guarda en el teléfono el flujo interno y extractos de las respuestas del portal (nunca la contraseña).", 12f, color = R.color.text2))

        box.addView(Ui.button(this, "Ver registro debug", primary = false) { showDebugLog() })
        box.addView(Ui.button(this, "Compartir registro debug", primary = false) { shareDebugLog() })
        box.addView(Ui.button(this, "Forzar login ahora (cualquier WiFi)", primary = false) { forceLogin() })
        box.addView(Ui.button(this, "Reiniciar servicio vigilante", primary = false) {
            NetworkWatcher.unregister(this)
            if (CredentialStore(this).load()?.enabled == true) NetworkWatcher.register(this)
            HistoryStore.add(this, HistoryStore.INFO, null, "Servicio vigilante reiniciado manualmente.")
            content.postDelayed({ updateDiagnostics() }, 800)
            toast("Servicio reiniciado.")
        })
        box.addView(Ui.button(this, "Olvidar memoria de redes", primary = false) {
            CredentialStore(this).clearNetworkMemory()
            toast("Hecho: se volverá a evaluar la red en la próxima conexión.")
        })
        box.addView(Ui.button(this, "Ajustes de batería de la app", primary = false) {
            open(Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        })
        box.addView(Ui.button(this, "Borrar todos los datos", primary = false) { wipeAll() })
        box.addView(Ui.button(this, "Ocultar opciones de desarrollador", primary = false) {
            Settings.setDevUnlocked(this, false); recreate()
        })

        box.addView(Ui.section(this, "Diagnóstico"))
        tvDiag = Ui.label(this, "", 13f, color = R.color.text2).apply { typeface = android.graphics.Typeface.MONOSPACE }
        box.addView(tvDiag)
        content.addView(box)
        updateDiagnostics()
    }

    private fun yesNo(b: Boolean) = if (b) "sí" else "NO"

    private fun updateDiagnostics() {
        val store = CredentialStore(this)
        val cfg = store.load()
        val nm = getSystemService(NotificationManager::class.java)
        val pm = getSystemService(PowerManager::class.java)
        val last = store.lastStatus()
        tvDiag.text = listOf(
            "Servicio vigilante:  ${if (WatchService.running) "activo" else "detenido"}",
            "Credenciales:        ${if (cfg == null) "sin configurar" else "usuario «${cfg.username}», ${if (cfg.enabled) "activo" else "pausado"}"}",
            "URL del portal:      ${cfg?.portalUrl ?: "-"}",
            "Redes elegidas:      ${Settings.selected(this).size}",
            "Red actual (SSID):   ${Wifi.currentSsid(this) ?: "no legible / sin WiFi"}",
            "Permiso ubicación:   ${yesNo(Wifi.hasLocationPermission(this))}",
            "Ubicación activada:  ${yesNo(Wifi.locationEnabled(this))}",
            "Notificaciones:      ${yesNo(nm.areNotificationsEnabled())}",
            "Sin optim. batería:  ${yesNo(pm.isIgnoringBatteryOptimizations(packageName))}",
            "Android:             ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})",
            "Dispositivo:         ${Build.MANUFACTURER} ${Build.MODEL}",
            "Última acción:       ${last?.message ?: "-"}",
        ).joinToString("\n")
    }

    private fun showDebugLog() {
        val text = DebugLog.read(this).ifEmpty { "(vacío) Activa el «Registro detallado» y provoca una conexión." }
        val tv = TextView(this).apply {
            this.text = text
            textSize = 11f
            typeface = android.graphics.Typeface.MONOSPACE
            setTextColor(getColor(R.color.text))
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setTextIsSelectable(true)
        }
        AlertDialog.Builder(this)
            .setTitle("Registro debug")
            .setView(ScrollView(this).apply { addView(tv) })
            .setPositiveButton("Cerrar", null)
            .setNeutralButton("Copiar") { _, _ ->
                getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("OPN Login debug", text))
                toast("Copiado.")
            }
            .setNegativeButton("Borrar") { _, _ -> DebugLog.clear(this); toast("Registro borrado.") }
            .show()
    }

    private fun shareDebugLog() {
        val text = DebugLog.read(this)
        if (text.isEmpty()) return toast("El registro está vacío.")
        open(Intent.createChooser(
            Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                .putExtra(Intent.EXTRA_SUBJECT, "OPN Login $versionName - registro debug"),
            "Compartir registro"
        ))
    }

    private fun forceLogin() {
        toast("Probando…")
        Thread {
            val msg = LoginRunner.run(applicationContext, force = true)
            runOnUiThread {
                updateDiagnostics()
                AlertDialog.Builder(this).setTitle("Resultado").setMessage(msg).setPositiveButton("OK", null).show()
            }
        }.start()
    }

    private fun wipeAll() {
        AlertDialog.Builder(this)
            .setTitle("¿Borrar todos los datos?")
            .setMessage("Se eliminan credenciales, redes elegidas, historial y registro debug, y se detiene el servicio.")
            .setPositiveButton("Borrar todo") { _, _ ->
                NetworkWatcher.unregister(this)
                CredentialStore(this).wipe()
                HistoryStore.clear(this)
                DebugLog.clear(this)
                Settings.clearAll(this)
                DebugLog.init(this)
                toast("Datos borrados.")
                startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK))
                finish()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}
