package io.github.assshess.opnlogin

import android.net.Network
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * `InputStream.readNBytes` is API 33 and minSdk is 26, so reading a portal response with it crashes on
 * Android 8–12. Read at most [max] bytes without it.
 */
internal fun InputStream.readAtMost(max: Int): ByteArray {
    val out = ByteArrayOutputStream(minOf(max, 8192))
    val buffer = ByteArray(8192)
    var remaining = max
    while (remaining > 0) {
        val read = read(buffer, 0, minOf(buffer.size, remaining))
        if (read < 0) break
        out.write(buffer, 0, read)
        remaining -= read
    }
    return out.toByteArray()
}

sealed interface LoginResult {
    /** El portal aceptó el POST. [internet] = resultado de la comprobación posterior (null si no se pudo medir). */
    data class Success(val code: Int, val internet: Boolean?) : LoginResult
    data class BadCredentials(val code: Int) : LoginResult
    data class Failed(val code: Int) : LoginResult
    data class NetworkError(val reason: String) : LoginResult
}

/**
 * Habla con el portal. Todas las conexiones se abren con `network.openConnection`, es decir, atadas a la
 * red WiFi concreta (aunque haya datos móviles o el WiFi aún no tenga internet por estar sin autenticar).
 */
object PortalClient {

    private fun dump(tag: String, code: Int, stream: InputStream?, location: String?) {
        if (!DebugLog.enabled) return
        val body = stream?.use { String(it.readAtMost(3000)) }.orEmpty()
        DebugLog.d("$tag HTTP $code location=$location\n$body")
    }

    private fun open(url: String, network: Network?): HttpURLConnection {
        val u = URL(url)
        return (network?.openConnection(u) ?: u.openConnection()) as HttpURLConnection
    }

    /** ¿Contesta algo HTTP en la URL del portal? (cualquier código vale). */
    fun probe(url: String, network: Network?, timeoutMs: Int = 2000): Boolean {
        var conn: HttpURLConnection? = null
        return try {
            conn = open(url, network).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = false
            }
            val code = conn.responseCode
            dump("GET", code, if (code >= 400) conn.errorStream else conn.inputStream, conn.getHeaderField("Location"))
            true
        } catch (e: IOException) {
            DebugLog.d("GET $url falló: ${e.javaClass.simpleName}: ${e.message}")
            false
        } finally {
            conn?.disconnect()
        }
    }

    /** GET de texto atado a la red (null si falla). Máx. [max] bytes. */
    private fun getText(url: String, network: Network?, max: Int = 65536): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = open(url, network).apply { connectTimeout = 3000; readTimeout = 4000; instanceFollowRedirects = false }
            val code = conn.responseCode
            val stream = if (code >= 400) conn.errorStream else conn.inputStream
            String(stream?.use { it.readAtMost(max) } ?: ByteArray(0))
        } catch (e: IOException) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private val inputTag = Regex("<input\\b[^>]*>", RegexOption.IGNORE_CASE)
    private fun attr(tag: String, name: String): String? =
        Regex("\\b$name\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))", RegexOption.IGNORE_CASE).find(tag)
            ?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }

    /** Campos `<input type=hidden>` del formulario (el portal los rellena/valida: buttonClicked, err_flag…). */
    private fun hiddenFields(html: String): LinkedHashMap<String, String> {
        val out = LinkedHashMap<String, String>()
        for (m in inputTag.findAll(html)) {
            val tag = m.value
            if (attr(tag, "type")?.equals("hidden", ignoreCase = true) != true) continue
            val name = attr(tag, "name") ?: continue
            out[name] = attr(tag, "value").orEmpty()
        }
        return out
    }

    /**
     * POST de formulario. Los portales tipo Cisco WLC exigen los campos ocultos del formulario y
     * `buttonClicked=4` (lo que hace el botón Submit por JavaScript); con solo usuario/clave devuelven
     * la misma página sin error. Se leen los ocultos de la página y se reenvían tal cual.
     */
    fun login(url: String, user: String, pass: String, network: Network?): LoginResult {
        var conn: HttpURLConnection? = null
        try {
            val page = getText(url, network)
            val fields = if (page != null) hiddenFields(page) else LinkedHashMap()
            fields["buttonClicked"] = "4"
            fields["username"] = user
            fields["password"] = pass
            val body = fields.entries.joinToString("&") {
                URLEncoder.encode(it.key, "UTF-8") + "=" + URLEncoder.encode(it.value, "UTF-8")
            }.toByteArray()
            DebugLog.d("POST $url campos: ${fields.keys.joinToString()} (página previa: ${if (page == null) "no disponible" else "${page.length} bytes"})")
            conn = open(url, network).apply {
                requestMethod = "POST"
                connectTimeout = 4000
                readTimeout = 5000
                doOutput = true
                setFixedLengthStreamingMode(body.size)
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            }
            conn.outputStream.use { it.write(body) }
            val code = conn.responseCode
            val stream = if (code >= 400) conn.errorStream else conn.inputStream
            val resp = String(stream?.use { it.readAtMost(65536) } ?: ByteArray(0))
            DebugLog.d("POST HTTP $code location=${conn.getHeaderField("Location")} len=${resp.length}\n${resp.takeLast(1500)}")
            // El portal responde 200 también al fallar: lo marca con err_flag=1 en el formulario
            val errFlag = hiddenFields(resp)["err_flag"]
            return when {
                errFlag == "1" -> LoginResult.BadCredentials(code)
                code in 200..399 -> LoginResult.Success(code, internetWorks(network))
                code == 401 || code == 403 -> LoginResult.BadCredentials(code)
                else -> LoginResult.Failed(code)
            }
        } catch (e: IOException) {
            DebugLog.d("POST falló: ${e.javaClass.simpleName}: ${e.message}")
            return LoginResult.NetworkError(e.message ?: e.javaClass.simpleName)
        } finally {
            conn?.disconnect()
        }
    }

    /** generate_204 solo responde 204 si ya hay internet real (sin portal cautivo en medio). */
    fun internetWorks(network: Network?): Boolean? {
        var conn: HttpURLConnection? = null
        return try {
            conn = open("http://connectivitycheck.gstatic.com/generate_204", network).apply {
                connectTimeout = 3000
                readTimeout = 3000
                instanceFollowRedirects = false
            }
            conn.responseCode == 204
        } catch (e: IOException) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}
