package io.github.assshess.opnlogin

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Humo del arnés: Robolectric arranca la pantalla principal y Roborazzi guarda su captura de referencia. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h914dp-xxhdpi")
class MainActivitySmokeTest {
    @Test
    fun `sin configuracion la pantalla principal pide usuario y contrasena`() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { act ->
                val root = act.window.decorView
                val texts = mutableListOf<String>()
                fun walk(v: android.view.View) {
                    if (v is android.widget.TextView) texts += v.text.toString()
                    if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
                }
                walk(root)
                assertTrue("no aparece la invitación a configurar; textos: $texts",
                    texts.any { it.startsWith("Configura tu usuario y contraseña") })
                root.captureRoboImage("src/test/screenshots/linea-base/main-sin-configurar.png")
            }
        }
    }
}
