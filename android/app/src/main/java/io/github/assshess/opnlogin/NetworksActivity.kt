package io.github.assshess.opnlogin

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/**
 * Elegir en qué redes WiFi se inicia sesión automáticamente.
 * Android no permite a las apps leer las redes guardadas del teléfono, así que la lista junta: la red actual,
 * las cercanas (escaneo), las que la app ya vio conectadas y las que el usuario añada a mano.
 */
class NetworksActivity : Activity() {
    private lateinit var content: LinearLayout
    private lateinit var permissionBox: LinearLayout
    private lateinit var listBox: LinearLayout
    private lateinit var etManual: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        content = Ui.screen(this, "Redes WiFi")
        content.addView(
            Ui.label(
                this,
                "Activa solo las redes de la universidad. La app inicia sesión únicamente en las que marques; en cualquier otra no hace nada.",
                14f, color = R.color.text2
            ).apply { setPadding(0, 0, 0, dp(12)) }
        )
        permissionBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(permissionBox)

        content.addView(Ui.section(this, "Redes"))
        listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(listBox)

        content.addView(Ui.button(this, "Buscar redes cercanas", primary = false) { scan() })

        content.addView(Ui.section(this, "Añadir por nombre"))
        content.addView(Ui.label(this, "Para una red que no aparece (fuera de alcance u oculta). Escribe su nombre exacto.", 13f, color = R.color.text2))
        etManual = EditText(this).apply {
            hint = "Nombre de la red (SSID)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setSingleLine()
            setTextColor(getColor(R.color.text)); setHintTextColor(getColor(R.color.text2))
        }
        content.addView(etManual)
        content.addView(Ui.button(this, "Añadir y activar", primary = false) { addManual() })
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        // --- permiso / ubicación
        permissionBox.removeAllViews()
        if (!Wifi.hasLocationPermission(this)) {
            permissionBox.addView(
                Ui.card(
                    this,
                    "Para ver y reconocer los nombres de las redes, Android exige el permiso de Ubicación (elige «Precisa»). La app no usa tu ubicación para nada más.",
                    R.color.warn_bg, R.color.warn_fg
                ).apply { (layoutParams as? LinearLayout.LayoutParams) }
            )
            permissionBox.addView(Ui.button(this, "Dar permiso de ubicación", primary = true) {
                requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 2)
            })
        } else if (!Wifi.locationEnabled(this)) {
            permissionBox.addView(
                Ui.card(
                    this,
                    "La Ubicación del teléfono está apagada y Android oculta los nombres de las redes. Enciéndela en Ajustes.",
                    R.color.warn_bg, R.color.warn_fg
                )
            )
            permissionBox.addView(Ui.button(this, "Abrir ajustes de ubicación", primary = true) {
                startActivity(Intent(AndroidSettings.ACTION_LOCATION_SOURCE_SETTINGS))
            })
        }

        // --- lista
        val selected = Settings.selected(this)
        val current = Wifi.currentSsid(this)
        val scanned = Wifi.scanned(this)
        val seen = Settings.seen(this)
        val all = LinkedHashMap<String, String>() // clave en minúsculas -> nombre
        for (s in listOfNotNull(current) + selected + seen + scanned.sorted()) all.putIfAbsent(s.lowercase(), s)

        listBox.removeAllViews()
        if (all.isEmpty()) {
            listBox.addView(Ui.label(this, "Aún no hay redes que mostrar. Conéctate a la red de la universidad, pulsa «Buscar redes cercanas» o añádela por nombre.", 14f, color = R.color.text2))
            return
        }
        for (name in all.values) {
            val on = selected.any { it.equals(name, ignoreCase = true) }
            val sub = buildList {
                if (current.equals(name, ignoreCase = true)) add("Conectada ahora")
                else if (scanned.any { it.equals(name, ignoreCase = true) }) add("Cercana")
                if (seen.any { it.equals(name, ignoreCase = true) } && !current.equals(name, ignoreCase = true)) add("Conectada antes")
            }.joinToString(" · ")
            listBox.addView(networkRow(name, sub.ifEmpty { null }, on))
            listBox.addView(Ui.divider(this))
        }
    }

    private fun networkRow(name: String, subtitle: String?, on: Boolean): LinearLayout {
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            addView(Ui.label(this@NetworksActivity, name, 16f))
            if (subtitle != null) addView(Ui.label(this@NetworksActivity, subtitle, 13f, color = R.color.text2))
        }
        val sw = Switch(this).apply { isChecked = on }
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(12), dp(4), dp(12))
            addView(texts)
            addView(sw)
            setOnClickListener { sw.toggle() }
            sw.setOnCheckedChangeListener { _, checked -> setSelected(name, checked) }
        }
    }

    private fun setSelected(name: String, on: Boolean) {
        val cur = Settings.selected(this).filterNot { it.equals(name, ignoreCase = true) }
        Settings.setSelected(this, if (on) cur + name else cur)
        HistoryStore.add(this, HistoryStore.INFO, name, if (on) "Red «$name» activada para el login automático." else "Red «$name» desactivada.")
        if (on) {
            // Si ya estás en esa red, entra ahora mismo en vez de esperar a la próxima conexión
            CredentialStore(this).clearNetworkMemory()
            Thread { LoginRunner.run(applicationContext, force = false) }.start()
        }
    }

    private fun addManual() {
        val name = etManual.text.toString().trim()
        if (name.isEmpty()) return toast("Escribe el nombre de la red.")
        if (Settings.isSelected(this, name)) return toast("Esa red ya está activada.")
        etManual.setText("")
        setSelected(name, true)
        refresh()
    }

    private fun scan() {
        if (!Wifi.hasLocationPermission(this)) return toast("Primero da el permiso de ubicación.")
        if (!Wifi.locationEnabled(this)) return toast("Enciende la Ubicación del teléfono.")
        toast(if (Wifi.startScan(this)) "Buscando redes…" else "Android limitó el escaneo; mostrando los últimos resultados.")
        refresh()
        content.postDelayed({ if (!isFinishing) refresh() }, 3500)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refresh()
        if (Wifi.hasLocationPermission(this)) Wifi.startScan(this)
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
}
