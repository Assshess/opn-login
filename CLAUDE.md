# OPN Login

App Android **no oficial**, de un estudiante para estudiantes de la UCAB Extensión Guayana: inicia sesión sola en el portal cautivo del WiFi de la universidad. El código está en `android/`. El encargo en curso es `docs/PROMPT-play-store.md`, que manda sobre todo lo demás salvo las instrucciones del usuario.

El método general (fases, verificación, commits, informes) está en `~/.claude/CLAUDE.md`; aquí solo va lo propio de este proyecto.

## Límites que no se cruzan

- **Play Console:** nada se sube, publica ni declara sin el OK explícito del usuario. Las subidas las hace él.
- **Firma:** el keystore vive en `~/.config/opn-login/` (`key.properties`, `release.jks`). Nunca se copia al repo, ni se imprime, ni se pega su contenido en un comando o en el chat. Sin ese keystore no hay actualizaciones.
- **Portal real** (`http://192.0.2.1/login.html`, IP virtual de un Cisco WLC): nunca se le envían credenciales desde aquí. Las pruebas van contra `tools/mock_portal.py` (usuario `estudiante`, clave `secreta`; el emulador lo ve en `http://10.0.2.2:8080/login.html`). Las pruebas contra el portal real las hace el usuario en un teléfono físico.
- **Datos:** solo sintéticos en capturas, tests y artifacts. La app v1.2 instalada en el emulador (`app.opnlogin`) tiene un usuario real guardado: sus pantallas no se publican.
- **Git:** se trabaja en `trabajo/play-store` y solo se hace push de esa rama. `main` es la línea base de v1.2: sin merge, PR ni reescritura de historia sin aprobación. Repo privado `Assshess/opn-login`.
- **Marca:** la app no está afiliada a la UCAB. No se usa su logo, sus colores ni su nombre en el título de la tienda.

## Entorno

- **JDK 21:** está en `/home/ashes/SDKs/jdk-21.0.12`. El del sistema es el 27, y Gradle 8.13 no arranca con él. Hasta que la Fase 0 fije la toolchain: `cd android && JAVA_HOME=/home/ashes/SDKs/jdk-21.0.12 ./gradlew …`.
- **Emulador:** AVD `Medium_Phone` (API 37.1), arrancado con `-no-window` cuando no hace falta verlo. Uno solo a la vez (la laptop tiene 11 GB).
- **MCP:** `mobile` (@mobilenext/mobile-mcp 1.0.17, alcance local) más `adb` para manejar la app y capturar pantallas.

## Reglas técnicas

- **minSdk 26:** toda API nueva lleva su comprobación de versión. El fallo que lo motivó: `InputStream.readNBytes` (API 33) rompía el login en Android 8–12. Lint `NewApi` es un error, nunca se mete en una baseline.
- **Credenciales:** la contraseña solo se guarda cifrada con el Keystore (AES-GCM). Nunca va a logs, historial, registro debug, capturas ni mensajes de commit.
- **Portal:** el login replica el formulario del WLC (campos ocultos + `buttonClicked=4`; el fallo llega como HTTP 200 con `err_flag=1`). Un rechazo de credenciales **pausa** el login automático para no bloquear la cuenta del estudiante con reintentos. Esa regla no se relaja.
- **Textos:** todos en `res/values/strings.xml`, en español neutro y tuteando (es una app de estudiantes). Nada de cadenas fijas en el código.

## Verificación antes de dar algo por terminado

1. `./gradlew lint detekt testDebugUnitTest` sin errores nuevos (los comandos exactos los fija la Fase 0).
2. Prueba de regresión por cada bug, vista en rojo al revertir el arreglo.
3. Recorrido en el emulador contra el portal falso: alta, login, rechazo y pausa, red ignorada, sin WiFi. Capturas en claro y oscuro, con letra al 200 % y TalkBack.
4. Lo que dependa de API antiguas se prueba también en un AVD con API 26 o 30.
5. Lo que solo se puede comprobar en un teléfono real o en el portal real se marca **SIN VERIFICAR** y se apunta en el checkpoint.

## Commits

En español, formato `tipo(área): qué cambió`, uno por problema. El cuerpo explica el porqué y el síntoma.
