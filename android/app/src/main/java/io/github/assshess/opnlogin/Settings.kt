package io.github.assshess.opnlogin

import android.content.Context
import org.json.JSONArray

/** Preferencias de la app (no incluye credenciales: esas van cifradas en CredentialStore). */
object Settings {
    private fun p(ctx: Context) = ctx.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun debug(ctx: Context) = p(ctx).getBoolean("debug", false)
    fun setDebug(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("debug", on).apply()

    fun devUnlocked(ctx: Context) = p(ctx).getBoolean("dev_unlocked", false)
    fun setDevUnlocked(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("dev_unlocked", on).apply()

    /** Redes WiFi (SSID) en las que SÍ se inicia sesión. Vacío = en ninguna. */
    fun selected(ctx: Context): List<String> = readList(ctx, "selected")
    fun setSelected(ctx: Context, ssids: List<String>) = writeList(ctx, "selected", ssids)
    fun isSelected(ctx: Context, ssid: String) = selected(ctx).any { it.equals(ssid, ignoreCase = true) }

    /** Redes a las que el teléfono se ha conectado con la app activa (para ofrecerlas en la lista). */
    fun seen(ctx: Context): List<String> = readList(ctx, "seen")
    fun addSeen(ctx: Context, ssid: String) {
        val cur = seen(ctx)
        if (cur.any { it.equals(ssid, ignoreCase = true) }) return
        writeList(ctx, "seen", (listOf(ssid) + cur).take(50))
    }

    fun clearAll(ctx: Context) = p(ctx).edit().clear().apply()

    private fun readList(ctx: Context, key: String): List<String> = try {
        val a = JSONArray(p(ctx).getString(key, "[]"))
        (0 until a.length()).map { a.getString(it) }
    } catch (e: Exception) {
        emptyList()
    }

    private fun writeList(ctx: Context, key: String, list: List<String>) =
        p(ctx).edit().putString(key, JSONArray(list).toString()).apply()
}
