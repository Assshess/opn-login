package io.github.assshess.opnlogin

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.text.DateFormat
import java.util.Date

/**
 * Pantalla principal. Primera vez: pide usuario y contraseña (equivale al prompt del script de Python).
 * Después: muestra el estado y da acceso a Redes WiFi, Historial y Acerca de.
 */
class MainActivity : Activity() {
    private lateinit var store: CredentialStore
    private lateinit var tvState: TextView
    private lateinit var tvLast: TextView
    private lateinit var etUser: EditText
    private lateinit var etPass: EditText
    private lateinit var etUrl: EditText
    private lateinit var swEnabled: Switch
    private lateinit var advanced: LinearLayout
    private lateinit var rowNetworks: LinearLayout
    private var networksSubtitle: TextView? = null
    private var updatingUi = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = CredentialStore(this)
        buildUi()
        refresh()
        // Cada vez que se abre la app se renueva el vigilante (por si el sistema lo perdió)
        store.load()?.takeIf { it.enabled }?.let { NetworkWatcher.register(this) }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    // ------------------------------------------------------------------ acciones
    private fun save() {
        val old = store.load()
        val user = etUser.text.toString().trim()
        val typed = etPass.text.toString()
        val pass = if (typed.isEmpty()) old?.password.orEmpty() else typed
        val url = etUrl.text.toString().trim().ifEmpty { DEFAULT_PORTAL_URL }

        when {
            user.isEmpty() -> return toast("Escribe tu usuario.")
            pass.isEmpty() -> return toast("Escribe tu contraseña.")
            !(url.startsWith("http://") || url.startsWith("https://")) -> return toast("La URL del portal debe empezar con http:// o https://")
        }

        store.save(Config(user, pass, url, enabled = true))
        store.clearNetworkMemory()
        HistoryStore.add(this, HistoryStore.INFO, null, if (old == null) "Configuración guardada (usuario «$user»)." else "Configuración actualizada (usuario «$user»).")
        NetworkWatcher.register(this)
        etPass.setText("")
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        refresh()
        if (Settings.selected(this).isEmpty()) {
            toast("Guardado. Ahora elige las redes WiFi donde se activará.")
            startActivity(Intent(this, NetworksActivity::class.java))
        } else {
            toast("Guardado. Se iniciará sesión automáticamente al conectarte.")
            runLogin(force = false) // si ya estás en el WiFi de la universidad, entra ahora mismo
        }
    }

    private fun runLogin(force: Boolean) {
        if (store.load() == null) return toast("Primero guarda tu usuario y contraseña.")
        tvLast.text = "Probando…"
        Thread {
            val msg = LoginRunner.run(applicationContext, force)
            runOnUiThread { refresh(); if (msg.isNotEmpty()) tvLast.text = msg }
        }.start()
    }

    private fun refresh() {
        val cfg = store.load()
        val selected = Settings.selected(this)
        updatingUi = true
        when {
            cfg == null -> setState(
                "Configura tu usuario y contraseña del portal OPN. Solo se piden esta vez; luego todo es automático.",
                R.color.warn_bg, R.color.warn_fg, null
            )
            !cfg.enabled -> setState(
                "Pausado: activa el interruptor para reanudar (o corrige tus credenciales y guarda).",
                R.color.err_bg, R.color.err_fg, null
            )
            selected.isEmpty() -> setState(
                "Falta un paso: elige en qué redes WiFi debe iniciar sesión. Toca aquí.",
                R.color.warn_bg, R.color.warn_fg
            ) { startActivity(Intent(this, NetworksActivity::class.java)) }
            else -> setState(
                "Activo: iniciará sesión solo en " + selected.joinToString(", ") { "«$it»" } + ".",
                R.color.ok_bg, R.color.ok_fg, null
            )
        }
        swEnabled.visibility = if (cfg == null) View.GONE else View.VISIBLE
        swEnabled.isChecked = cfg?.enabled == true
        if (cfg != null) {
            if (etUser.text.isEmpty()) etUser.setText(cfg.username)
            if (etUrl.text.isEmpty()) etUrl.setText(cfg.portalUrl)
            etPass.hint = "Contraseña (vacía = no cambiar)"
        } else {
            if (etUrl.text.isEmpty()) etUrl.setText(DEFAULT_PORTAL_URL)
            etPass.hint = "Contraseña"
        }
        networksSubtitle?.text = when (selected.size) {
            0 -> "Ninguna seleccionada"
            1 -> "1 seleccionada: ${selected[0]}"
            else -> "${selected.size} seleccionadas"
        }
        tvLast.text = store.lastStatus()?.let {
            "Último intento (${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(it.time))}):\n${it.message}"
        }.orEmpty()
        updatingUi = false
    }

    private fun setState(text: String, bg: Int, fg: Int, onClick: (() -> Unit)?) {
        tvState.text = text
        tvState.setTextColor(getColor(fg))
        tvState.background = Ui.rounded(this, getColor(bg), 16)
        tvState.setOnClickListener(onClick?.let { c -> View.OnClickListener { c() } })
        tvState.isClickable = onClick != null
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

    // ---------------------------------------------------------------------- UI
    private fun buildUi() {
        val col = Ui.screen(this, "OPN Login", back = false)
        col.addView(Ui.label(this, "Inicia sesión automáticamente en el portal de la universidad cuando te conectes al WiFi.", 14f, color = R.color.text2)
            .also { it.setPadding(0, 0, 0, dp(16)) })

        tvState = Ui.label(this, "", 14f).apply { setPadding(dp(16), dp(12), dp(16), dp(12)) }
        col.addView(tvState)

        swEnabled = Switch(this).apply {
            text = "Inicio de sesión automático"
            setTextColor(getColor(R.color.text))
            setPadding(0, dp(16), 0, dp(8))
            setOnCheckedChangeListener { _, on ->
                if (updatingUi) return@setOnCheckedChangeListener
                store.load()?.let {
                    store.save(it.copy(enabled = on))
                    HistoryStore.add(this@MainActivity, HistoryStore.INFO, null, if (on) "Login automático activado." else "Login automático pausado.")
                    if (on) { store.clearNetworkMemory(); NetworkWatcher.register(this@MainActivity) }
                    else NetworkWatcher.unregister(this@MainActivity)
                    refresh()
                }
            }
        }
        col.addView(swEnabled)

        etUser = edit("Usuario (username)", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
        etPass = edit("Contraseña", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        col.addView(etUser); col.addView(etPass)

        val btnAdvanced = Ui.label(this, "Opciones avanzadas ▾", 14f, color = R.color.accent).apply {
            setPadding(0, dp(16), 0, dp(8))
            setOnClickListener {
                val show = advanced.visibility != View.VISIBLE
                advanced.visibility = if (show) View.VISIBLE else View.GONE
                text = if (show) "Opciones avanzadas ▴" else "Opciones avanzadas ▾"
            }
        }
        col.addView(btnAdvanced)

        advanced = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        etUrl = edit("URL del portal", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        advanced.addView(etUrl)
        col.addView(advanced)

        col.addView(Ui.button(this, "Guardar y activar", primary = true) { save() })
        col.addView(Ui.button(this, "Probar ahora", primary = false) { runLogin(force = true) })

        tvLast = Ui.label(this, "", 13f, color = R.color.text2).apply { setPadding(0, dp(16), 0, 0) }
        col.addView(tvLast)

        col.addView(Ui.section(this, "Más"))
        rowNetworks = Ui.menuRow(this, "Redes WiFi", "") { startActivity(Intent(this, NetworksActivity::class.java)) } as LinearLayout
        networksSubtitle = ((rowNetworks.getChildAt(0)) as LinearLayout).getChildAt(1) as? TextView
        col.addView(rowNetworks)
        col.addView(Ui.divider(this))
        col.addView(Ui.menuRow(this, "Historial", "Lo que ha hecho la app") { startActivity(Intent(this, HistoryActivity::class.java)) })
        col.addView(Ui.divider(this))
        col.addView(Ui.menuRow(this, "Acerca de", "Versión, créditos y opciones de desarrollador") { startActivity(Intent(this, AboutActivity::class.java)) })
    }

    private fun edit(hint: String, type: Int) = EditText(this).apply {
        this.hint = hint; inputType = type; setSingleLine()
        setTextColor(getColor(R.color.text)); setHintTextColor(getColor(R.color.text2))
    }
}
