package io.github.assshess.opnlogin

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

const val DEFAULT_PORTAL_URL = "http://192.0.2.1/login.html"

data class Config(
    val username: String,
    val password: String,
    val portalUrl: String = DEFAULT_PORTAL_URL,
    val enabled: Boolean = true,
)

data class Status(val time: Long, val message: String)

/**
 * Guarda la configuración en `credentials.json` dentro del almacenamiento PRIVADO de la app
 * (ninguna otra app puede leerlo). La contraseña se cifra con una clave AES-GCM del Android Keystore.
 *
 * Equivale al `credentials.json` del script de Python: si no existe (o está corrupto/incompleto)
 * [load] devuelve null y la UI pide usuario y contraseña.
 */
class CredentialStore(context: Context) {
    private val dir = context.filesDir
    private val credFile = File(dir, "credentials.json")
    private val stateFile = File(dir, "state.json")

    // ------------------------------------------------------------ credenciales
    @Synchronized
    fun load(): Config? = try {
        val j = JSONObject(credFile.readText())
        val user = j.optString("username")
        val enc = j.optString("password_enc")
        if (user.isEmpty() || enc.isEmpty()) null else Config(
            username = user,
            password = decrypt(enc),
            portalUrl = j.optString("portal_url").ifEmpty { DEFAULT_PORTAL_URL },
            enabled = j.optBoolean("enabled", true),
        )
    } catch (e: Exception) {
        null // no existe, corrupto o clave del Keystore perdida -> pedir de nuevo
    }

    @Synchronized
    fun save(c: Config) {
        val j = JSONObject()
            .put("username", c.username)
            .put("password_enc", encrypt(c.password))
            .put("portal_url", c.portalUrl)
            .put("enabled", c.enabled)
        writeAtomic(credFile, j.toString(2))
    }

    // ----------------------------------------------------- estado (último intento)
    @Synchronized
    fun lastStatus(): Status? = try {
        val j = JSONObject(stateFile.readText())
        j.optJSONObject("status")?.let { Status(it.getLong("time"), it.getString("message")) }
    } catch (e: Exception) {
        null
    }

    @Synchronized
    fun setStatus(message: String) = mutateState {
        it.put("status", JSONObject().put("time", System.currentTimeMillis()).put("message", message))
    }

    /** Red (handle) en la que ya iniciamos sesión y cuándo: evita repetir el POST en cada evento. */
    @Synchronized
    fun lastLogin(): Pair<Long, Long>? = try {
        val j = JSONObject(stateFile.readText())
        if (j.has("login_net")) j.getLong("login_net") to j.getLong("login_at") else null
    } catch (e: Exception) {
        null
    }

    @Synchronized
    fun setLastLogin(networkHandle: Long) = mutateState {
        it.put("login_net", networkHandle).put("login_at", System.currentTimeMillis())
    }

    /** Red donde el portal no respondió (no es la de la universidad): no volver a sondear enseguida. */
    @Synchronized
    fun lastSkip(): Pair<Long, Long>? = try {
        val j = JSONObject(stateFile.readText())
        if (j.has("skip_net")) j.getLong("skip_net") to j.getLong("skip_at") else null
    } catch (e: Exception) {
        null
    }

    @Synchronized
    fun setLastSkip(networkHandle: Long) = mutateState {
        it.put("skip_net", networkHandle).put("skip_at", System.currentTimeMillis())
    }

    /** Red cuya "ignorada" ya quedó anotada en el historial (una vez por conexión). */
    @Synchronized
    fun lastIgnored(): Long? = try {
        JSONObject(stateFile.readText()).let { if (it.has("ign_net")) it.getLong("ign_net") else null }
    } catch (e: Exception) {
        null
    }

    @Synchronized
    fun setLastIgnored(networkHandle: Long) = mutateState { it.put("ign_net", networkHandle) }

    @Synchronized
    fun clearNetworkMemory() = mutateState {
        it.remove("login_net"); it.remove("login_at"); it.remove("skip_net"); it.remove("skip_at"); it.remove("ign_net")
    }

    @Synchronized
    fun wipe() {
        credFile.delete(); stateFile.delete()
    }

    // ------------------------------------------------------------------ utilidades
    private fun mutateState(block: (JSONObject) -> Unit) {
        val j = try { JSONObject(stateFile.readText()) } catch (e: Exception) { JSONObject() }
        block(j)
        writeAtomic(stateFile, j.toString())
    }

    private fun writeAtomic(target: File, text: String) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(target)) {
            target.writeText(text); tmp.delete()
        }
    }

    private fun JSONArray?.toList(): List<String> =
        if (this == null) emptyList() else (0 until length()).map { getString(it) }.filter { it.isNotBlank() }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        return Base64.encodeToString(c.iv + c.doFinal(plain.toByteArray()), Base64.NO_WRAP)
    }

    private fun decrypt(b64: String): String {
        val raw = Base64.decode(b64, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
            .apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, 12)) }
        return String(c.doFinal(raw, 12, raw.size - 12))
    }

    private companion object {
        const val KEY_ALIAS = "opn_login_key"
    }
}
