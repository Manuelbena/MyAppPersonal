# Publicar Syncro en Google Play — lo legal y los formularios

Guía para rellenar Play Console y la verificación de Google con lo que hace la app de verdad
(revisada contra el código el 9 de noviembre de 2026). Si cambia cómo se tratan los datos, hay que
actualizar `LegalDocuments.kt`, regenerar `docs/legal` y repasar esta guía.

> Es una guía práctica, no asesoramiento jurídico. Conviene que un profesional revise los textos
> antes de publicar.

## 1. Antes de nada: datos del titular

Ya están en `app/src/main/java/com/syncro/presentation/legal/LegalDocuments.kt` (`LegalInfo`):
nombre y apellidos, domicilio y correo de contacto (`LegalDocumentsTest` falla si vuelve a quedar
algún `[…]`). La LSSI exige que aparezcan en el aviso legal y el RGPD en la política de privacidad.
El NIF no se publica a propósito. Si cambia algún dato, regenerar las páginas web:

```
UPDATE_LEGAL_HTML=true ./gradlew testDebugUnitTest --tests "*LegalHtmlTest"
```

## 2. Publicar la política de privacidad (URL pública)

Play Console y la pantalla de consentimiento de Google piden una URL pública. Las páginas están en
`docs/legal/` (`privacidad.html`, `terminos.html`, `aviso-legal.html`, `licencias.html`).

- Opción sencilla: GitHub Pages sirviendo la carpeta `docs/` (el repositorio tiene que ser
  público, o tener un plan que permita Pages en privados). La URL quedará como
  `https://<usuario>.github.io/<repo>/legal/privacidad.html`.
- Para la verificación de Google (punto 5) el dominio de la política tiene que estar verificado en
  Google Search Console como tuyo. Un `usuario.github.io` se puede verificar; un dominio propio
  también.

## 3. Seguridad de los datos (Data safety)

Lo que el código hace hoy:

| Dato | ¿Sale del móvil? | A dónde | Para qué |
| --- | --- | --- | --- |
| Nombre, correo y foto de Google | Sí (inicio de sesión) | Google | Gestión de la cuenta |
| Eventos de Calendar (título, horas, descripción, ubicación) | Sí | Google Calendar (tu cuenta) | Funcionalidad |
| Invitados de un evento compartido (correo; nombre y respuesta si Google los da) | Sí | Google Calendar (`attendees`; Google manda la invitación) | Funcionalidad (compartir eventos) |
| Tareas de Google Tasks (título, notas, fecha, hecha) | Sí | Google Tasks (tu cuenta) | Funcionalidad |
| Notas, ingresos, gastos, presupuestos, cuentas de ahorro, repeticiones, avisos, ajustes, chat del asistente | **No** | Solo en el móvil | — |
| Si hay versión nueva (librería In-App Updates de Google Play) | La consulta la hace Google Play en el móvil; sin datos del usuario | Google Play | Avisar en el chat de que hay actualización |
| Resumen del correo (remitente, asunto y fragmento de los avisos de Gmail/Outlook/Samsung Email; desactivado de fábrica) | **No** | Solo en el móvil, 48 h como mucho, fuera de la copia de seguridad de Android | Resumen de la mañana y tarjeta de Inicio |
| Lo que se escribe o dicta en el chat del asistente | **No** (lo entienden reglas en el móvil). El dictado lo hace el servicio de voz del sistema, fuera de la app | Solo en el móvil, una semana | Apuntar, mover y contestar |
| Fotos de tickets ("Leer un ticket") | **No**: ML Kit lee el texto en el móvil (modelo incluido) | Caché de la app hasta la siguiente foto | Rellenar el gasto |
| Métricas técnicas de ML Kit (modelo de móvil, rendimiento) | Puede que sí, las envía la librería de Google | Google | Diagnóstico de ML Kit, sin la foto ni el texto |
| Frases del chat con "IA en el móvil" (Gemini Nano) | **No**: se procesan en el móvil con AICore | Nada nuevo: la frase ya se guarda una semana en el móvil | Entender lo que se escribe o dicta |

Respuestas recomendadas:

- **¿Recoge o comparte datos?** Sí, recoge (salen del móvil hacia Google para que funcione la app).
- **Información personal → Nombre y Correo electrónico**: recogidos, no compartidos, obligatorios,
  finalidad *Funcionalidad de la app* y *Gestión de la cuenta*.
- **Calendario → Eventos del calendario**: recogidos, no compartidos, obligatorios, finalidad
  *Funcionalidad de la app*. Incluye los invitados de los eventos compartidos (correos de terceros
  que el usuario elige; van a su propio Google Calendar, que les manda la invitación).
- **Actividad en apps / Otro contenido generado por el usuario** (las tareas de Google Tasks):
  igual que los eventos.
- **Información financiera: NO declarar como recogida**: ingresos y gastos no salen del móvil.
- **Mensajes → Correos electrónicos: NO declarar como recogidos** (Resumen del correo). Google solo
  considera «recogido» lo que se transmite fuera del dispositivo, y estos datos se procesan y se
  guardan solo en el móvil (sin Internet: el módulo `:feature:maildigest` no habla con ningún
  servicio, y su base de datos y su ajuste están excluidos de la copia de seguridad en
  `backup_rules.xml` y `data_extraction_rules.xml`). Si algún día salen del móvil (un servidor, una
  IA en la nube, la copia de seguridad…), hay que declararlos y actualizar la política.
- **Cifrado en tránsito**: Sí (HTTPS con las API de Google).
- **¿Pueden pedir que se borren?** Sí: cerrando sesión o desinstalando (borra todo lo del móvil) y
  quitando el acceso en myaccount.google.com/permissions. Está explicado en la política,
  apartado «Cómo borrar tus datos».
- **Eliminación de cuenta**: la app no crea cuentas propias (usa la de Google y no guarda nada en
  servidores propios), así que no aplica el requisito de borrar una cuenta de la app. Si Play lo
  pide, enlaza el apartado «Cómo borrar tus datos» de la política.
- **Publicidad / analítica / SDK de terceros que recojan datos**: ninguno. La librería In-App Updates
  de Google Play (`app-update-ktx`) solo pregunta a la tienda si hay versión nueva y no envía datos
  del usuario; revisa al rellenar el formulario si Play pide declararla (es una librería de Google Play).
- **Gemini Nano (ML Kit GenAI Prompt API, opcional en Ajustes > Asistente)**: la frase del chat se
  procesa en el móvil con Android AICore y no sale de él; Google descarga el modelo y puede recoger
  métricas técnicas como en el resto de ML Kit. Se aplican las *ML Kit GenAI API Additional Terms of
  Service*: revísalas antes de publicar. Solo funciona con la app delante y en móviles compatibles.
- **ML Kit (reconocimiento de texto de los tickets)**: la foto y el texto no salen del móvil, pero
  la librería puede enviar a Google métricas técnicas (modelo del móvil, versión, si la lectura
  funcionó). Google indica en su documentación de ML Kit cómo declararlo en Data safety; normalmente
  como *Información y rendimiento de la app → Diagnóstico*, recogido, no compartido, para
  *Analíticas* del propio SDK. Revísalo con la guía actual de ML Kit antes de publicar.
- **Dictado por voz**: con el permiso `RECORD_AUDIO` la app usa `SpeechRecognizer` (la taza que
  escucha) y, sin él, el dictado del sistema (`RecognizerIntent`); en los dos casos solo recibe el
  texto; el audio lo trata el servicio de voz del móvil, no la app, así que no se declara como
  recogido por Syncro.

## 4. Permisos sensibles

- **`USE_EXACT_ALARM`** (alarmas exactas): Play solo lo permite a apps cuya función principal sea de
  alarma o calendario. Syncro es una app de calendario y tareas con avisos a una hora concreta:
  rellena la declaración de «Alarmas exactas» en Play Console explicándolo (resúmenes diarios y
  avisos de eventos/tareas a la hora elegida). Si Google lo rechazara, la alternativa es
  `SCHEDULE_EXACT_ALARM` con su pantalla de permiso, y el código ya cae a una ventana corta si no
  hay alarma exacta.
- **Notificaciones** (`POST_NOTIFICATIONS`): se piden en la guía de inicio, el asistente o Ajustes,
  no al abrir la app.
- `RECEIVE_BOOT_COMPLETED`, `INTERNET`, `ACCESS_NETWORK_STATE`: normales, sin declaración.
- **Acceso a notificaciones** (`MailNotificationListenerService`, `BIND_NOTIFICATION_LISTENER_SERVICE`,
  en el manifest de `feature/maildigest`): no tiene formulario de declaración propio, pero la política
  de Datos de usuario de Play exige **divulgación destacada y consentimiento** antes de pedir un
  acceso así. Está en `presentation/maildigest/MailDigestScreen.kt` (`DISCLOSURE_POINTS`, probado en
  `MailDigestContentTest`): se muestra antes de abrir los ajustes de Android y la función está
  desactivada de fábrica. Si cambias qué se lee, cambia a la vez ese aviso y la política. En la
  revisión, Google puede pedir un vídeo del flujo: graba Ajustes > Resumen del correo > aviso >
  «Aceptar y activar» > ajustes del sistema > tarjeta en Inicio.

## 5. Verificación de Google (OAuth) — imprescindible

La app pide los ámbitos `https://www.googleapis.com/auth/calendar.events` y
`https://www.googleapis.com/auth/tasks`, que Google considera **sensibles**. Sin verificar la app
en Google Cloud Console, los usuarios ven «Google no ha verificado esta app» y hay un límite de
100 usuarios. Para verificarla:

1. Pantalla de consentimiento OAuth: nombre de la app, logo, correo de asistencia, dominio
   autorizado, **URL de la página de inicio** y **URL de la política de privacidad** (la del punto 2,
   en un dominio verificado).
2. Justificar cada ámbito: `calendar.events` para leer y escribir los eventos del usuario; Tasks para leer
   y escribir sus tareas. Es la función principal de la app.
3. Un vídeo (YouTube, puede ser oculto) que muestre el inicio de sesión, la pantalla de permisos de
   Google y cómo se usan los eventos y las tareas en la app.
4. La política ya incluye la cláusula de **Uso limitado** que Google exige (apartado «Uso de los
   datos de Google»).
5. Registrar también el SHA-1 de la clave de firma de la versión de Play (Play App Signing) en el
   cliente OAuth de Android.

## 6. Resto de la ficha

- **Acceso a la app**: hace falta iniciar sesión con Google. Facilita a los revisores una cuenta de
  Google de pruebas (con algún evento y tarea) en «Acceso a la app».
- **Anuncios**: No contiene anuncios.
- **Público objetivo**: mayores de edad (o 16+). No está dirigida a niños; la política indica que
  los menores de 14 necesitan consentimiento de sus padres.
- **Clasificación de contenido**: cuestionario IARC; la app no tiene violencia, apuestas, chats
  entre usuarios ni compras. Herramienta de productividad.
- **App de finanzas**: Syncro no presta servicios financieros (no conecta con bancos, no da
  préstamos ni mueve dinero). En la declaración de «Funciones financieras», marca que no ofrece
  ninguna de las funciones reguladas.
- **Categoría**: Productividad.

## 7. Recomendación técnica pendiente

`res/xml/backup_rules.xml` y `data_extraction_rules.xml` solo excluyen los ajustes (`app_settings`,
para que la guía de inicio vuelva a salir al reinstalar): la copia de seguridad de Android incluye
toda la base de datos, también la sesión de Google. La política lo
dice, pero sería más seguro excluir la sesión (`user_profile`) de la copia en la nube.

## 8. Publicar una versión nueva

1. Sube `versionCode` y `versionName` en `app/build.gradle.kts`. Si cambió el tratamiento de datos,
   actualiza `LegalInfo.LAST_UPDATED` y regenera `docs/legal/` (ver CLAUDE.md).
2. `./gradlew test` en verde y la prueba de arranque (`AppSmokeTest`) en un móvil con la última
   versión de Android.
3. `./gradlew bundleRelease` → `app/build/outputs/bundle/release/app-release.aab` (firmado con
   `keystore.properties`).
4. Prueba antes la release (R8) desde la pista de **Prueba interna** de Play Console: un APK debug
   instalado tiene otra firma y hay que desinstalarlo, así que haz antes una copia en Ajustes >
   Tus datos. Comprueba iniciar sesión y sincronizar.
5. Producción con **lanzamiento por fases** (10–20 %), mirando Android vitals (cierres y ANR) un
   par de días antes de subir al 100 %.
6. Texto de «Novedades»: `docs/play-store/novedades/<versión>.txt` (máx. 500 caracteres).

Mejor versiones pequeñas y frecuentes (una por función grande) que muchas novedades juntas: si algo
falla se sabe qué fue, y se puede detener el lanzamiento por fases.
