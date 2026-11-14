# OPN Login

Inicia sesión automáticamente en el portal OPN de la universidad (POST HTTP con usuario y contraseña)
cada vez que el teléfono se conecta al WiFi de la universidad.

## Para usuarios (Android 8.0 o superior)

1. Descarga `OPN-Login.apk` en el teléfono y ábrelo. Android pedirá permitir "instalar apps de esta fuente":
   acéptalo (solo se hace una vez).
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

## Configuración pendiente

La URL por defecto es `http://192.0.2.1/login.html` (marcador de posición). Cámbiala en
**Opciones avanzadas → URL del portal** o en `DEFAULT_PORTAL_URL` (`CredentialStore.kt`). Si el formulario real
usa otros nombres de campo, se ajustan en `PortalClient.login`.

## Compilar

Requiere JDK 17–21, Android SDK 36 y Gradle (se incluye `gradlew`):

```sh
cd android
JAVA_HOME=/ruta/a/jdk-21 ANDROID_HOME=~/Android/Sdk ./gradlew assembleRelease
# APK: android/app/build/outputs/apk/release/app-release.apk
```

La firma de release lee `~/.config/opn-login/key.properties` (`storeFile`, `storePassword`, `keyAlias`,
`keyPassword`). **Respalda ese keystore**: sin él no podrás publicar actualizaciones que se instalen sobre
la versión anterior.

## Alternativa técnica (sin app)

`opn_login.py` + `start_tmux.sh` hacen lo mismo desde Termux/Linux (ver docstring del script).
`mock_portal.py` es un portal falso para pruebas.
