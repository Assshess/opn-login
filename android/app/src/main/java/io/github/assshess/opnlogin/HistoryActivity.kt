package io.github.assshess.opnlogin

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import java.text.DateFormat
import java.util.Date

/** Historial de lo que ha hecho la app (logins, rechazos, redes ignoradas, cambios de configuración). */
class HistoryActivity : Activity() {
    private lateinit var content: LinearLayout
    private lateinit var listBox: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        content = Ui.screen(this, "Historial")
        listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(listBox)
        content.addView(Ui.button(this, "Borrar historial", primary = false) {
            AlertDialog.Builder(this)
                .setTitle("¿Borrar el historial?")
                .setPositiveButton("Borrar") { _, _ -> HistoryStore.clear(this); refresh() }
                .setNegativeButton("Cancelar", null)
                .show()
        })
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        listBox.removeAllViews()
        val entries = HistoryStore.list(this)
        if (entries.isEmpty()) {
            listBox.addView(Ui.label(this, "Todavía no hay nada. Aquí verás cada inicio de sesión, rechazo o red ignorada.", 14f, color = R.color.text2)
                .apply { setPadding(0, dp(8), 0, dp(16)) })
            return
        }
        val fmt = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM)
        for (e in entries) {
            val (symbol, color) = when (e.level) {
                HistoryStore.OK -> "●" to R.color.ok_fg
                HistoryStore.WARN -> "●" to R.color.warn_fg
                HistoryStore.ERROR -> "●" to R.color.err_fg
                else -> "●" to R.color.text2
            }
            val texts = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                addView(Ui.label(this@HistoryActivity, e.message, 14f))
                addView(Ui.label(this@HistoryActivity, fmt.format(Date(e.time)) + (e.ssid?.let { " · $it" } ?: ""), 12f, color = R.color.text2))
            }
            listBox.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(10), 0, dp(10))
                addView(TextView(this@HistoryActivity).apply {
                    text = symbol; textSize = 14f; setTextColor(getColor(color)); gravity = Gravity.TOP
                    setPadding(0, 0, dp(12), 0)
                })
                addView(texts)
            })
            listBox.addView(Ui.divider(this))
        }
    }
}
