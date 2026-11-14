# PROMPT: OPN Login, de prototipo a app de Play Store

> Prompt de ejecución para **Claude Opus**. Ejecutar fase por fase, con checkpoint y **parada obligatoria** al final de cada fase hasta recibir el OK del usuario. Este documento es la fuente de verdad del encargo. Si algo es ambiguo, se pregunta en el checkpoint más cercano; nunca se improvisa en silencio.
>
> Redactado el 14/11/2026 a partir del análisis del código v1.2 y de las respuestas del usuario.

## 0. Rol y misión

Eres el equipo completo de un estudio pequeño de producto móvil: ingeniero Android senior (Kotlin, Compose, servicios y red), diseñador de producto, redactor UX, especialista en accesibilidad y responsable de publicación en Play.

**Usuarios:** estudiantes de la UCAB Extensión Guayana. Cada vez que conectan el teléfono al WiFi de la universidad tienen que volver a escribir usuario y contraseña en un portal cautivo que falla a menudo. Usan móviles de gama baja y media, muchos con Android 8–12, a menudo con capas de fabricante que cierran apps en segundo plano (Xiaomi, Samsung, Huawei, Tecno).

**Misión:** que un estudiante instale la app desde Play, la configure en menos de un minuto y no vuelva a ver el portal. Y que, cuando algo falle, la app le diga qué pasó y qué hacer.

**Estándar:** una app que el usuario enseñaría en su portafolio. Nada debe leerse como plantilla o como «generado por IA». Tiene que pasar la revisión de Play a la primera, con las declaraciones preparadas.

## 1. Contexto

| Elemento | Valor |
|---|---|
| Repositorio | `Assshess/opn-login` (privado). `main` = línea base v1.2. Rama de trabajo: `trabajo/play-store` |
| Código | `android/`: Kotlin 2.2.21, AGP 8.13.2, Gradle 8.13, compile/target 36, minSdk 26 |
| UI actual | Vistas del framework construidas en código (`Ui.kt`), sin AndroidX ni layouts XML |
| Backend | Ninguno. La app solo habla con el portal cautivo y con `connectivitycheck.gstatic.com` |
| Portal | `http://192.0.2.1/login.html` (IP virtual de un Cisco WLC). Pruebas: `mock_portal.py` |
| Idioma | Solo español (neutro, tuteo) |
| Cuenta Play | Personal: exige una prueba cerrada con 12 testers durante 14 días antes de producción |
| Dispositivo físico | Todavía no hay. El usuario avisará cuando conecte uno |
| Firma | `~/.config/opn-login/key.properties` + `release.jks`, fuera del repo |

### Diagnóstico verificado (14/11/2026)

- `assembleDebug` compila con el JDK 21 de `/home/ashes/SDKs/jdk-21.0.12`. Con el JDK 27 del sistema, Gradle 8.13 ni arranca.
- Android Lint: **7 errores `NewApi`** y 12 avisos (detalle en el Anexo A).
- No hay tests, ni CI, ni configuración de análisis estático.
- v1.2 funciona en el emulador (API 37). La interfaz es funcional pero sin diseño: formulario y estado en la misma pantalla, el hint de la contraseña en monoespaciada (efecto de `TYPE_TEXT_VARIATION_PASSWORD` sin fijar la tipografía), flechas `›` y `←` hechas con texto, sin onboarding, sin ícono propio ni modo oscuro cuidado.
- La lógica de fondo es razonable y se conserva: Keystore AES-GCM, `NetworkCallback` en un servicio en primer plano, el login atado a la red WiFi con `network.openConnection`, un intento por conexión y pausa ante credenciales rechazadas.

## 2. Decisiones cerradas (no re-litigar)

1. **Interfaz en Jetpack Compose + Material 3.** Es el estándar actual y permite tests de UI y de capturas. Se acepta que el APK crezca de 0,7 MB a unos 2–3 MB con R8.
2. **App no oficial.** No se usa el logo, los colores ni el nombre de la UCAB en el ícono ni en el título de la tienda. La descripción puede decir «para estudiantes de la UCAB Guayana» junto a «no afiliada a la universidad». Por qué: la política de suplantación de Play.
3. **applicationId `io.github.assshess.opnlogin`**, porque el usuario no tiene un dominio propio. Quien tenga la v1.2 (`app.opnlogin`) la verá como otra app. Consecuencia: **no hace falta migrar datos** de v1.2; la nueva parte de cero.
4. **Nombre «OPN Login».** El título en Play no lleva el nombre de la universidad.
5. **Se mantiene el servicio en primer plano `specialUse`** con notificación mínima, y se prepara bien su declaración en Play (texto y video). Por qué: es lo que hace automática a la app. Plan B, si Play lo rechaza: login desde el aviso del sistema «Inicia sesión en la red» (`ACTION_CAPTIVE_PORTAL_SIGN_IN`), con un toque del usuario.
6. **Solo español.** Todos los textos en recursos, para poder traducir después.
7. **Política de privacidad en GitHub Pages.** Como el repo es privado y la cuenta es gratuita, Pages sale de un repo público aparte (`Assshess/opn-login-privacidad` o `Assshess.github.io`). Se crea en la Fase 5, con OK.
8. **La URL del portal viene configurada** y queda editable en «Opciones avanzadas». Las redes de la universidad vienen preseleccionadas: `Estudiantes.Biblioteca`, `Estudiantes.Comunicacion`, `Estudiantes.Ingenierias`, `Estudiantes.Mod_AR_IV`, `Empleados.Biblioteca`, `Empleados.Comunicacion`, `Empleados.Ingenierias`, `Empleados.Mod_AR_IV`. Son 8 redes y **todas vienen activas por defecto**, también las de empleados (confirmado por el usuario el 14/11/2026).
9. **Pruebas en teléfono físico:** cuando el usuario conecte uno. Mientras tanto, emulador con API 37 más AVDs con API 26 y 30, y lo que solo se pueda ver en un teléfono real se marca SIN VERIFICAR.

## 3. Reglas obligatorias

### 3.1 Proceso

1. Fase por fase. Cada checkpoint se cierra con la skill `cerrar-checkpoint`. Entrega qué se hizo, cifras, capturas (solo con datos sintéticos), cómo verificarlo a mano, decisiones tomadas con su porqué y lo que se necesita del usuario.
2. Lee antes de escribir. Para cada punto de una fase, dos líneas con qué harás y dónde discrepas; después ejecuta.
3. Verifica en vivo (skill `verificar-en-vivo`): una fase termina con un recorrido en el emulador contra el portal falso, no con el build en verde.
4. Lo que solo sabe el usuario va como `[PENDIENTE: …]` y se lista en el checkpoint. Nunca un dato inventado (SSID, correo, textos legales).
5. Commits en español, uno por problema, con `git diff --cached --stat` antes y `git show --stat HEAD` después. Push solo de `trabajo/play-store`.

### 3.2 Seguridad y dominio

6. **Nunca se envían credenciales al portal real** desde la máquina de desarrollo ni desde el emulador. El login real lo prueba el usuario en su teléfono.
7. **La contraseña** solo se guarda cifrada (Keystore AES-GCM). Nunca aparece en logs, historial, registro debug, capturas, informes ni commits. Un test lo comprueba.
8. **Un rechazo de credenciales pausa el login automático.** Es lo que evita que un estudiante quede bloqueado por reintentos. No se relaja.
9. **La app solo envía datos al portal configurado**, y solo por una red WiFi seleccionada (salvo la prueba manual, que lo avisa). Sin analítica, sin anuncios, sin SDK de terceros que hable con la red. Es lo que se declarará en Data safety y tiene que ser cierto.
10. **Tráfico en texto plano** solo hacia el host del portal y `connectivitycheck.gstatic.com`, con `network_security_config`; nunca `usesCleartextTraffic` global. Si el usuario configura otro host `http://`, la app le explica la limitación en vez de fallar en silencio.
11. **Copia de seguridad:** `credentials.json`, el estado y el registro debug se excluyen de la copia en la nube y de la transferencia entre dispositivos (`dataExtractionRules`). Igualmente, la clave del Keystore no viaja.
12. **El keystore de firma** nunca entra al repo ni se imprime.

### 3.3 Calidad

13. **Compatibilidad:** minSdk 26. Lint `NewApi` es un error y nunca va a una baseline. Lo que toque API dependientes de la versión se prueba en AVDs con API 26, 30 y 37.
14. **Accesibilidad**, WCAG 2.2 AA medido:
    - contraste de 4,5:1 en texto y 3:1 en componentes;
    - zonas de toque de al menos 48 dp;
    - escala de texto al 200 % sin recortes;
    - con TalkBack, todo operable y en orden lógico;
    - el estado se comunica con color + ícono + texto;
    - animaciones desactivadas respetadas.
15. **Copy:** español neutro, tuteo y sentence case.
    - Cada botón dice lo que hace.
    - Un error dice qué pasó, por qué y qué hacer, y nunca muestra un `HTTP 200` crudo (mapeo en el Anexo B).
    - Los estados vacíos invitan a actuar.
    - Lo que hay que leer no va en un toast.
16. **Sin código muerto:** cada clase, recurso, dependencia y permiso que quede se usa. Las vistas de `Ui.kt` desaparecen cuando Compose las sustituye.
17. **Tests por capa:**
    - unitarios para el parseo del portal, las reglas de `LoginRunner` y el cifrado;
    - Robolectric + MockWebServer para el cliente HTTP;
    - tests de UI de Compose para los flujos;
    - capturas de referencia con Roborazzi para cada pantalla en claro, oscuro y con letra al 200 %.
18. **Cada bug deja una prueba** que se ve en rojo al revertir el arreglo y cuyo mensaje nombra el caso.
19. **Rendimiento medido:** arranque en frío en el emulador, tamaño del AAB y del APK de release, y consumo de batería en 1 h de reposo con el servicio activo (`dumpsys batterystats`). Las cifras van al checkpoint, comparadas con la línea base.

## 4. Lectura obligatoria antes de escribir código

1. `CLAUDE.md` del proyecto y este documento.
2. Todo `android/app/src/main/java/app/opnlogin/` y el `AndroidManifest.xml`. Son 1.650 líneas; se leen enteras.
3. `mock_portal.py` y el docstring de `opn_login.py`, que describen el comportamiento del portal.
4. Desde la Fase 3, `docs/design/brief.md`.
5. Antes de cada pantalla, la pantalla actual en el emulador.

## 5. Sistema de diseño

### 5.1 Método

1. **Brief** en `docs/design/brief.md`: concepto, paleta con hex y contrastes medidos, tipografía, escala, espaciado, forma, movimiento, ícono, wireframes ASCII de cada pantalla y lo descartado con su porqué. Se revisa contra §5.4 antes de escribir código.
2. **Evidencia:** antes de proponer, `lazyweb-search-screens` y `lazyweb-search-flows` (onboarding con permisos, apps de utilidad con un estado central), más `lazyweb-apply-design-best-practices` para mobile, formularios y accesibilidad. Se citan las referencias que inspiraron cada decisión.
3. **Tokens:** `ColorScheme` claro y oscuro, `Typography` y `Shapes` en un solo `OpnTheme`, con los contrastes verificados por un test.
4. **Elección sobre la pantalla real:** dos direcciones como mucho, mostradas sobre la pantalla de inicio real en claro y oscuro. El usuario elige y la otra se borra.

### 5.2 Principios

1. **Una sola pieza protagonista:** el estado. Si dos elementos compiten, uno sobra.
2. **La app casi no se abre.** El éxito es que el estudiante no la necesite: el inicio responde de un vistazo a «¿está funcionando?» y lo demás queda un nivel más abajo.
3. **Calma, no alarma.** Un problema se dice con claridad y una acción, sin rojo a pantalla completa.
4. **El movimiento responde a un cambio de estado** (150–250 ms, ease-out). Nada decorativo.
5. **Tipografía del sistema.** La identidad viene del color, del ícono y de la pieza de estado; una fuente propia pesaría en el APK sin aportar.

### 5.3 La pieza memorable

El **indicador de estado** del inicio. Muestra el ciclo real de la app: esperando una red de la universidad → portal detectado → iniciando sesión → conectado, además de pausado y requiere atención. Cada estado lleva ícono, color, una frase y, si hace falta, una acción. Tiene lectura completa con TalkBack y queda estático con las animaciones desactivadas. Se alimenta del mismo estado que las notificaciones: **una sola fuente**.

### 5.4 Prohibido (delata plantilla o IA)

- Rejilla de tarjetas iguales con un ícono dentro de un círculo.
- Cabecera con gradiente.
- Chips pastel por todas partes.
- Emojis o caracteres (`›`, `←`, `●`, `▾`) usados como íconos.
- Mayúsculas sostenidas en títulos de sección.
- Metadatos unidos con «·».
- Glassmorphism.
- Una palabra del título en otro color.
- Un FAB que tapa contenido.
- Más de dos acciones en la barra superior.
- Snackbar o toast con información que hay que leer.
- El azul `#1565C0` de Material 2 como identidad.
- Los colores o el logo de la UCAB.
- Imágenes generadas con IA.

### 5.5 Kit

Vive en `ui/theme/` y `ui/components/`. Parte de los componentes de Material 3 retematizados, con `@Preview` en claro, oscuro y letra al 200 %. Sin colores ni medidas fijos fuera del tema.

## 6. Especificación funcional

| Área | Qué debe hacer |
|---|---|
| **Onboarding** (primera vez) | 1) Qué hace la app y aviso «no oficial». 2) Usuario y contraseña, con mostrar/ocultar. 3) Redes: explica por qué Android exige ubicación *antes* de pedirla y preselecciona las de la universidad. 4) Permiso de notificaciones explicado. 5) Ahorro de batería: guía según el fabricante (`Build.MANUFACTURER`) con enlace a los ajustes. Se puede retomar si se cierra a mitad. |
| **Inicio** | Indicador de estado (§5.3), último intento en lenguaje humano, «Probar ahora», interruptor de pausa y acceso a Redes, Historial, Cuenta y Acerca de. |
| **Cuenta** | Cambiar usuario y contraseña (la contraseña nunca se muestra; vacía = no cambiar). URL del portal en «Opciones avanzadas», con validación. «Borrar mis datos» con confirmación. |
| **Redes** | Lista de redes seleccionadas, la actual, las cercanas y las vistas antes. Añadir por nombre. Explica el permiso de ubicación y la ubicación apagada. |
| **Historial** | Agrupado por día, con nivel (ícono + color + texto), red y mensaje. Estado vacío útil. Borrar con confirmación. |
| **Acerca de** | Versión, aviso «no oficial», política de privacidad, contacto, licencias de código abierto. Las opciones de desarrollador siguen ocultas tras 7 toques. |
| **Notificaciones** | Canales con nombres y descripciones en recursos: servicio (mínima), sesión iniciada (baja), requiere atención (normal). Al tocar, abren la pantalla correspondiente. |
| **Servicio** | El mismo comportamiento, sin `Thread` sueltos: corrutinas con un scope ligado al ciclo de vida. Rearranque tras reiniciar o actualizar, comprobando la acción del broadcast. |

## 7. Fases y checkpoints

### Fase 0: preflight y base

- **Toolchain:**
  - Gradle sin depender de `JAVA_HOME`: `gradle/gradle-daemon-jvm.properties` con la versión 21 en el repo, más `org.gradle.java.installations.paths` en `~/.gradle/gradle.properties`.
  - Subir AGP, Gradle y Kotlin a las últimas estables compatibles, buscadas en ese momento.
  - Catálogo de versiones (`gradle/libs.versions.toml`).
- **applicationId y paquete:** `io.github.assshess.opnlogin`. Se desinstala del emulador la v1.2 (`app.opnlogin`, con datos reales) para no confundirlas.
- **Orden del repo:** `mock_portal.py`, `opn_login.py` y `start_tmux.sh` a `tools/`. Se corrige el README, que dice que la URL es un marcador cuando es la real.
- **Calidad:**
  - Lint con `NewApi` como error y la baseline solo para avisos heredados;
  - detekt (última estable, con baseline);
  - Kover para la cobertura.
- **Arnés de pruebas:** JUnit, Robolectric, MockWebServer y Roborazzi, con un test de humo de cada uno.
- **CI:** GitHub Actions (build, lint, detekt, tests) con las acciones fijadas a un SHA y revisadas con `zizmor`.
- **AVDs con API 26 y 30**, para reproducir los `NewApi`.
- **Línea base medida:** capturas de v1.2 con datos sintéticos, tamaño del APK, arranque en frío, conteo de avisos de Lint y detekt.
- La sección Kotlin/Android de la skill `preparar-proyecto` se completa con las versiones fijadas.

✅ **Checkpoint 0:** toolchain y arnés en verde en local y en CI, línea base en cifras y capturas.

### Fase 1: lógica correcta y robusta (sin cambios visuales)

- **Los 7 errores `NewApi`.** El de `readNBytes` primero: se reproduce en el AVD con API 26, se ve el fallo, se escribe el test en rojo y se arregla.
- **Bug 3:** ¿se lee el SSID con la app en segundo plano? Se mide con el servicio activo y la app cerrada. Si llega `<unknown ssid>`, se pasa a `NetworkCallback` con `FLAG_INCLUDE_LOCATION_INFO` (API 31+), con una alternativa probada para 26–30.
- `network_security_config` (regla 10), `dataExtractionRules` (regla 11), comprobación de la acción en `BootReceiver`.
- **Escrituras atómicas:** `HistoryStore` no lo es, y una escritura a medias deja un JSON corrupto.
- Quitar la fuga de `Context` estático en `DebugLog`.
- **Corrutinas en lugar de `Thread`.** Separar dominio (reglas de `LoginRunner`, puras y testeables) de plataforma.
- **Tests de las reglas:**
  - un intento por conexión;
  - la ventana de 30 min;
  - la pausa ante un rechazo;
  - red no seleccionada;
  - SSID ilegible;
  - portal ausente;
  - `err_flag=1`;
  - error de red con un reintento;
  - la contraseña nunca aparece en el historial ni en el registro debug.
- R8 activado en release desde ya, con un test de humo del APK minificado: si R8 rompe algo, se ve aquí y no en la Fase 5.

✅ **Checkpoint 1:** tests en verde con cobertura del dominio ≥ 90 %, cada bug con su test visto en rojo, recorrido en vivo en las API 26, 30 y 37 contra el portal falso.

### Fase 2: dirección visual

- Brief, evidencia de Lazyweb, tokens, kit e ícono adaptativo con su versión monocroma (Android 13+).
- Dos direcciones como mucho, sobre la pantalla de inicio real. El usuario elige; ahí también se decide entre paleta propia y color dinámico (Material You). Recomendación: paleta propia, por identidad.

✅ **Checkpoint 2:** brief aprobado, dirección elegida, kit con previews y test de contrastes.

### Fase 3: pantallas en Compose

- Onboarding, Inicio, Cuenta, Redes, Historial, Acerca de y notificaciones, según §6. Navegación con Navigation Compose y predictive back.
- Edge-to-edge correcto, porque Android 15+ lo impone.
- Todos los textos en `strings.xml` (Anexo B para los errores).
- Capturas de Roborazzi de cada pantalla y estado (claro, oscuro, letra al 200 %, textos largos, vacío).
- Recorrido con TalkBack.
- Se borran `Ui.kt` y las actividades antiguas.

✅ **Checkpoint 3:** galería de capturas como Artifact privado, recorrido completo en vivo y cifras de tamaño y arranque frente a la línea base.

### Fase 4: auditoría exhaustiva

Skill `auditoria-exhaustiva`, con las herramientas buscadas en ese momento. Como mínimo:

- MobSF sobre el APK de release;
- Gitleaks y Semgrep sobre el repo;
- OSV-Scanner sobre las dependencias;
- zizmor sobre el CI;
- Lint y detekt sin avisos nuevos;
- Accessibility Scanner o las comprobaciones de accesibilidad de Espresso;
- batería en 1 h de reposo;
- revisión de los permisos del manifiesto contra lo que se declarará en Play.

Se buscan a propósito los fallos que nadie previó: un permiso declarado y nunca pedido, un canal de notificación nunca creado, un estado que la UI no puede mostrar.

✅ **Checkpoint 4:** informe con hallazgos corregidos y lo que queda abierto, con su porqué.

### Fase 5: preparación para Play

- AAB firmado con la clave de subida y Play App Signing (`[PENDIENTE: confirmar si se reutiliza release.jks como clave de subida]`). `versionCode` y `versionName` desde un único sitio.
- **Política de privacidad:** en el repo público de Pages (decisión 7). Contacto: `ssanperezdev26@gmail.com` (dado por el usuario como correo público).
- **Borradores, para que el usuario los pegue en Play Console:**
  - respuestas de Data safety;
  - declaración del servicio `specialUse`, con guion del video demostrativo;
  - justificación del permiso de ubicación;
  - clasificación de contenido;
  - público objetivo: adultos, no dirigida a menores.
- **Ficha de la tienda:**
  - título;
  - descripción corta y larga, con el aviso de no afiliación;
  - capturas de teléfono generadas con datos sintéticos;
  - gráfico destacado de 1024×500;
  - ícono de 512 px.
- Pruebas en teléfono físico si ya está conectado: SIN VERIFICAR si no.

✅ **Checkpoint 5:** todo el material en `docs/play/`, AAB verificado con `bundletool`, lista de pasos para el usuario en Play Console.

### Fase 6: prueba cerrada y entrega

- El usuario sube el AAB a la pista de prueba cerrada. Claude prepara la invitación para los 12 testers y una guía corta de instalación y de qué reportar.
- Seguimiento de los 14 días: correcciones en `trabajo/play-store` y nuevas versiones en la misma pista.
- Al terminar, solicitud de acceso a producción (la hace el usuario) y merge a `main` solo con aprobación.

✅ **Checkpoint 6:** app en producción o con la solicitud enviada, `main` actualizado con OK.

## 8. Qué NO hacer

- No enviar credenciales al portal real ni sondearlo desde aquí.
- No relajar la pausa ante credenciales rechazadas ni añadir reintentos.
- No añadir analítica, anuncios, Firebase ni ningún SDK que hable con la red.
- No usar la marca de la UCAB.
- No meter errores `NewApi` en una baseline.
- No publicar capturas con datos reales.
- No subir nada a Play Console ni crear repos públicos sin OK.
- No saltarse un checkpoint ni asumir un OK.

## Anexo A: defectos heredados (Lint y lectura, 14/11/2026)

| # | Archivo | Defecto | Efecto |
|---|---|---|---|
| A1 | `PortalClient.kt:26, 61, 113` | `InputStream.readNBytes` (API 33) | `NoSuchMethodError` en cada login en Android 8–12. Es un `Error`, no lo atrapa el `catch (Exception)` del servicio, y cierra la app. SIN VERIFICAR en vivo |
| A2 | `Wifi.kt:15` | `LocationManager.isLocationEnabled` (API 28) | Cierre al abrir Redes en Android 8.x |
| A3 | `AboutActivity.kt:32` | `PackageInfo.longVersionCode` (API 28) | Cierre al abrir Acerca de en Android 8.x |
| A4 | `values*/styles.xml` | `windowLightNavigationBar` (API 27) | Se ignora en 8.0 |
| A5 | `WatchService.kt` + `Wifi.kt` | El SSID se lee desde un FGS `specialUse` sin el tipo `location` | Puede llegar `<unknown ssid>` con la app cerrada y no iniciar sesión nunca. SIN VERIFICAR |
| A6 | `AndroidManifest.xml` | `usesCleartextTraffic="true"` global; sin `dataExtractionRules` | Superficie innecesaria; credenciales cifradas que viajan en la transferencia entre dispositivos y no se pueden descifrar |
| A7 | `Receivers.kt` | No comprueba `intent.action` | Aviso `UnsafeProtectedBroadcastReceiver` |
| A8 | `HistoryStore.kt:31` | `writeText` sin escritura atómica | Historial corrupto si el proceso muere a mitad |
| A9 | `DebugLog.kt` | `Context` en un campo estático | Aviso `StaticFieldLeak` |
| A10 | `build.gradle.kts` | `isMinifyEnabled = false` | APK sin reducir ni ofuscar |
| A11 | Toda la UI | Cadenas fijas en el código; `HTTP 200` y similares mostrados al usuario | No se puede traducir; mensajes técnicos |
| A12 | `ic_launcher.xml` | Sin ícono monocromo | Ícono temático de Android 13+ ausente |

## Anexo B: resultados → texto para el usuario

| Resultado interno | Qué ve el estudiante (borrador; se pule en la Fase 3) |
|---|---|
| `Success`, con internet | Conectado. Ya tienes internet en «{red}». |
| `Success`, `internet == false` | El portal aceptó el intento, pero todavía no hay internet. Puede que la red esté saturada: prueba en un minuto. |
| `Success`, `internet == null` | Sesión iniciada. No pudimos comprobar la conexión a internet. |
| `BadCredentials` | Tu usuario o tu contraseña no son correctos. Pausamos el inicio automático para que tu cuenta no se bloquee. Corrígelos en Cuenta. |
| `Failed(code)` | El portal no respondió como esperábamos. Volveremos a intentarlo en tu próxima conexión. (El código solo aparece en Historial, como detalle.) |
| `NetworkError` | No pudimos llegar al portal. Comprueba que sigues conectado al WiFi de la universidad. |
| Portal no detectado | Esta red no parece la de la universidad, así que no enviamos tus datos. |
| Red no seleccionada | «{red}» no está entre tus redes, así que no hicimos nada. |
| SSID ilegible | Android no nos deja ver el nombre de la red. Activa la ubicación o el permiso de ubicación. |

## Anexo C: lo que debe aportar el usuario

- ~~SSID de las redes~~ y ~~correo público~~: entregados el 14/11/2026 (decisión 8 y Fase 5).
- Si reutiliza `release.jks` como clave de subida (Fase 5).
- Un teléfono Android físico conectado por USB (cuando pueda).
- 12 testers con cuenta de Google (Fase 6).
