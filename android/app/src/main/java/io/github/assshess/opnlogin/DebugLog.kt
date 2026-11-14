package io.github.assshess.opnlogin

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Registro detallado opcional (Acerca de → Opciones de desarrollador). Guarda el flujo interno y extractos de las
 * respuestas del portal en debug.log (privado, máx. ~200 KB). Nunca escribe la contraseña.
 */
object DebugLog {
    @Volatile var enabled = false
    @Volatile private var appCtx: Context? = null
    private val fmt = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
        enabled = Settings.debug(ctx)
    }

    @Synchronized
    fun d(msg: String) {
        if (!enabled) return
        val c = appCtx ?: return
        val f = File(c.filesDir, "debug.log")
        try {
            if (f.length() > 200_000) f.writeText(f.readText().takeLast(100_000))
            f.appendText("[${fmt.format(Date())}] $msg\n")
        } catch (e: Exception) {
            // el registro nunca debe romper el flujo principal
        }
    }

    fun read(ctx: Context): String = try {
        File(ctx.applicationContext.filesDir, "debug.log").readText()
    } catch (e: Exception) {
        ""
    }

    fun clear(ctx: Context) {
        File(ctx.applicationContext.filesDir, "debug.log").delete()
    }
}
