package io.github.assshess.opnlogin

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Contrato con el portal tipo Cisco WLC: hay que reenviar los campos ocultos del formulario con `buttonClicked=4`,
 * y el portal responde HTTP 200 también cuando rechaza las credenciales (lo marca con `err_flag=1`).
 */
class PortalClientTest {
    private val server = MockWebServer()

    @Before fun setUp() = server.start()

    @After fun tearDown() = server.close()

    private fun page(errFlag: String) = MockResponse.Builder().code(200).body(
        """<form method="post" action="/login.html">
             <input type="hidden" name="err_flag" value="$errFlag">
             <input type="hidden" name="redirect_url" value="http://example.com/">
             <input name="username"><input name="password" type="password">
           </form>"""
    ).build()

    @Test
    fun `err_flag=1 en la respuesta del POST es credenciales rechazadas aunque llegue HTTP 200`() {
        server.enqueue(page(errFlag = "0")) // GET previo: formulario limpio
        server.enqueue(page(errFlag = "1")) // POST: el portal devuelve el formulario marcado con error

        val result = PortalClient.login(server.url("/login.html").toString(), "estudiante", "malaclave", null)

        assertEquals(LoginResult.BadCredentials(200), result)
        server.takeRequest() // GET
        val post = server.takeRequest()
        assertEquals("POST", post.method)
        val body = post.body!!.utf8()
        assertTrue("faltan los campos ocultos o buttonClicked=4 en: $body",
            body.contains("err_flag=0") && body.contains("redirect_url=") && body.contains("buttonClicked=4"))
        assertTrue("faltan usuario o clave en: $body", body.contains("username=estudiante") && body.contains("password=malaclave"))
    }

    @Test
    fun `readAtMost corta en el máximo sin depender de readNBytes`() {
        assertArrayEquals(byteArrayOf(0, 1, 2, 3), ByteArray(10) { it.toByte() }.inputStream().readAtMost(4))
        assertArrayEquals(byteArrayOf(0, 1), ByteArray(2) { it.toByte() }.inputStream().readAtMost(10))
    }
}
