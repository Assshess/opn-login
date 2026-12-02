# OPN Login

[![CI](https://github.com/Assshess/opn-login/actions/workflows/ci.yml/badge.svg)](https://github.com/Assshess/opn-login/actions/workflows/ci.yml)

Inicia sesión automáticamente en el portal OPN de la UCAB Extensión Guayana (POST HTTP con usuario y
contraseña) cada vez que el teléfono se conecta al WiFi de la universidad.

**App no oficial:** proyecto de un estudiante para estudiantes, sin afiliación con la universidad.
El trabajo hacia Play Store sigue `docs/PROMPT-play-store.md`.

**English summary** — OPN Login is an unofficial Android app that signs in to the UCAB Guayana captive
portal whenever the phone joins the campus Wi-Fi. It runs a foreground service, stores the password
encrypted with the Android Keystore, retries once per connection, and pauses itself when the portal
rejects the credentials, so retries cannot lock the account. It only acts on networks where the portal
responds. Kotlin, Android 8.0+, CI with detekt, lint and unit tests.

<p align="center">
  <img src="android/app/src/test/screenshots/linea-base/main-sin-configurar.png" width="360" alt="OPN Login: first run, before the portal credentials are configured">
</p>

## Para usuarios (Android 8.0 o superior)

1. Compila el APK con las instrucciones de [Compilar](#compilar) y ábrelo en el teléfono. Android pedirá
   permitir "instalar apps de esta fuente": acéptalo (solo se hace una vez). La publicación en Play Store
   está pendiente.
2. Abre **OPN Login**, escribe tu **usuario** y **contraseña** del portal y pulsa **Guardar y activar**.
   Acepta el permiso de notificaciones cuando lo pida.
3. Listo. Verás una notificación mínima "OPN Login activo"; cada vez que te conectes al WiFi de la
   universidad la app inicia sesión sola y te avisa.

Para cambiar tus datos: abre la app, escribe lo nuevo y vuelve a guardar. El interruptor pausa/reanuda el
inicio automático. "Probar ahora" fuerza un intento y muestra el resultado.

Notas:
- Si el portal rechaza tu contraseña, la app **se pausa sola** (para no bloquear tu cuenta con reintentos) y
  te avisa. Corrígela en la app y guarda.
- La app solo actúa en WiFi donde el portal responde; en otras redes no hace nada ni envía tus datos.
- Algunos fabricantes (Xiaomi, Huawei, Samsung…) matan apps en segundo plano: si deja de iniciar sesión,
  desactiva el ahorro de batería para OPN Login en los ajustes del teléfono.

## Cómo funciona

- `credentials.json` (almacenamiento privado de la app): usuario, URL del portal, redes opcionales y la
  contraseña **cifrada** con una clave del Android Keystore. Si no existe, la app pide los datos (primera vez).
- Un servicio en primer plano (`WatchService`) escucha las conexiones WiFi con un `NetworkCallback`.
- Al aparecer una red: comprueba que el portal responde por ese WiFi, hace el `POST` (`username`, `password`,
  `application/x-www-form-urlencoded`) **por esa red concreta**, y verifica el acceso a internet con `generate_204`.
- Se reintenta una sola vez por conexión (30 min de gracia).

## Portal

`http://192.0.2.1/login.html` es la URL real: la IP virtual del controlador Cisco WLC de la universidad
(`DEFAULT_PORTAL_URL` en `CredentialStore.kt`; editable en **Opciones avanzadas**). El formulario exige los
campos ocultos de la página y `buttonClicked=4`, y marca el rechazo con `err_flag=1` (`PortalClient.login`).

## Compilar

Requiere un JDK 21 (Gradle lo elige por `gradle/gradle-daemon-jvm.properties`; si no está en una ruta estándar,
añade `org.gradle.java.installations.paths=/ruta/al/jdk-21` a `~/.gradle/gradle.properties`) y el Android SDK 36:

```sh
cd android
./gradlew assembleRelease
./gradlew lint detekt testDebugUnitTest   # verificación
# APK: android/app/build/outputs/apk/release/app-release.apk
```

La firma de release lee `~/.config/opn-login/key.properties` (`storeFile`, `storePassword`, `keyAlias`,
`keyPassword`). **Respalda ese keystore**: sin él no podrás publicar actualizaciones que se instalen sobre
la versión anterior.

## Alternativa técnica (sin app)

`tools/opn_login.py` + `tools/start_tmux.sh` hacen lo mismo desde Termux/Linux (ver docstring del script).
`tools/mock_portal.py` es un portal falso para pruebas (usuario `estudiante`, clave `secreta`; el emulador lo
ve en `http://10.0.2.2:8080/login.html`).

## Estado

- En preparación para Play Store; la app no está afiliada a la UCAB.
- CI: build, detekt, lint y tests en cada push.
