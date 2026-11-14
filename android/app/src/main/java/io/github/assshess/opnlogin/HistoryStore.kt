package io.github.assshess.opnlogin

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class HistoryEntry(val time: Long, val level: Int, val ssid: String?, val message: String)

/** Historial de acciones de la app (history.json en almacenamiento privado, máx. [MAX] entradas). Nunca guarda contraseñas. */
object HistoryStore {
    const val INFO = 0
    const val OK = 1
    const val WARN = 2
    const val ERROR = 3
    private const val MAX = 300

    private fun file(ctx: Context) = File(ctx.applicationContext.filesDir, "history.json")

    @Synchronized
    fun add(ctx: Context, level: Int, ssid: String?, message: String) {
        val arr = readArray(ctx)
        arr.put(
            JSONObject().put("t", System.currentTimeMillis()).put("l", level)
                .put("s", ssid ?: JSONObject.NULL).put("m", message)
        )
        val start = maxOf(0, arr.length() - MAX)
        val out = JSONArray()
        for (i in start until arr.length()) out.put(arr.get(i))
        file(ctx).writeText(out.toString())
    }

    /** Más reciente primero. */
    @Synchronized
    fun list(ctx: Context): List<HistoryEntry> {
        val arr = readArray(ctx)
        return (arr.length() - 1 downTo 0).mapNotNull {
            val o = arr.optJSONObject(it) ?: return@mapNotNull null
            HistoryEntry(o.optLong("t"), o.optInt("l"), if (o.isNull("s")) null else o.optString("s"), o.optString("m"))
        }
    }

    @Synchronized
    fun clear(ctx: Context) {
        file(ctx).delete()
    }

    private fun readArray(ctx: Context): JSONArray = try {
        JSONArray(file(ctx).readText())
    } catch (e: Exception) {
        JSONArray()
    }
}
