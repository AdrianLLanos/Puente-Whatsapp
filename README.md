# Puente a WhatsApp

Aplicación Flutter para Android. Recibe enlaces `tel:` o intercepta el botón verde del marcador mediante `CallRedirectionService` (Android 10 o posterior). Con el puente activo, cancela la llamada celular y solicita abrir el chat en WhatsApp normal. No realiza llamadas GSM ni solicita permisos de acceso al teléfono.

## Configuración

1. Abre el puente y activa la redirección de llamadas.
2. Usa «Permitir apertura desde el marcador» para conceder el permiso de mostrar sobre otras apps. Es una excepción de Android que permite abrir una actividad desde segundo plano; la app no dibuja ventanas superpuestas.
3. En Xiaomi / Redmi / POCO (incluido Redmi Note 10), abre «Abrir permisos de Xiaomi / Redmi», entra en **Otros permisos** y permite **Mostrar ventanas emergentes mientras se ejecuta en segundo plano** (o **Abrir nuevas ventanas mientras se ejecuta en segundo plano**). MIUI controla este permiso por separado y la app no puede comprobarlo con `Settings.canDrawOverlays`.
4. Activa las notificaciones para disponer de «Continuar en WhatsApp» cuando el sistema bloquee el salto automático.

Los nombres y rutas de los ajustes pueden variar según la versión de MIUI / Android. Pausa el puente para realizar llamadas normales.

## Por qué puede cancelarse la llamada sin aparecer WhatsApp

Android / MIUI puede bloquear `startActivity` desde un servicio en segundo plano **sin lanzar una excepción**. La versión anterior consideraba esa solicitud una apertura completada y cancelaba la llamada sin ofrecer una salida.

Ahora el servicio prepara una solicitud en memoria, publica una notificación y solicita abrir `WhatsAppHandoffActivity` mientras sigue vinculado a Telecom. Responde con `cancelCall()` dentro de `onPlaceCall`. La actividad abre WhatsApp cuando llega a `onPostResume`; solo entonces completa la solicitud y retira la notificación. Esto confirma que el puente llegó a primer plano, no que WhatsApp haya mostrado el chat o que el número tenga cuenta.

Si Android / MIUI bloquea la actividad, la solicitud sigue pendiente. El usuario puede tocar la notificación (un `PendingIntent` directo a la actividad, sin trampolines) o abrir el puente y tocar **Reabrir**. Si las notificaciones están desactivadas, se muestra un aviso con esa alternativa.

La notificación solo contiene un identificador opaco. El número y el último intento permanecen en memoria, no en preferencias ni archivos. Si Android termina el proceso, el usuario deberá repetir el intento desde el pedido. Una notificación antigua no abre el número de un intento más reciente.

Los números inválidos, emergencias, códigos USSD, llamadas con el puente pausado y solicitudes sin WhatsApp disponible siguen por el marcador normal.

## Intents compatibles

`MainActivity` recibe `ACTION_DIAL` y `ACTION_VIEW` con esquema `tel:`. Flutter recibe los eventos mediante `com.example.puente_whatsapp/phone_intents`. Un móvil boliviano local de ocho dígitos que empieza por 6 o 7 recibe el prefijo `+591`.

PedidosYa Rider puede enviar un intent explícito al marcador. Esto puede impedir que aparezca «Abrir con», pero no explica un fallo posterior a la cancelación: si el puente canceló la llamada del botón verde, el servicio de redirección ya recibió el número.

## Validación

```powershell
flutter analyze
flutter test
cd android
.\gradlew.bat :app:testDebugUnitTest --offline
cd ..
flutter build apk --release
```

En este entorno Windows, el comando de Flutter pasó `lib\main.dart` a Gradle y terminó buscando `/main.dart`. Para generar el APK con la ruta explícita:

```powershell
cd android
.\gradlew.bat :app:assembleRelease '-Ptarget=lib/main.dart' '-Ptarget-platform=android-arm,android-arm64,android-x64' --offline
```

La versión y el código de versión se leen de `android/local.properties`, actualizados por Flutter a partir de `pubspec.yaml`. El APK generado queda en `build/app/outputs/apk/release/app-release.apk`.

Pruebas en dispositivo (pendientes de ejecutar en el Redmi afectado):

1. Con WhatsApp normal instalado, activa redirección y los permisos anteriores. Desde Rider abre el marcador y toca el botón verde: no debe realizarse una llamada celular y debe aparecer el chat.
2. Bloquea las ventanas en segundo plano en MIUI y repite: si no se abre WhatsApp, la notificación debe permitir continuar con un toque.
3. Desactiva las notificaciones y repite el bloqueo: abre el puente y toca **Reabrir**.
4. Haz dos intentos distintos con apertura bloqueada: la notificación vigente debe usar el último número; una solicitud anterior no debe abrir otro cliente.
5. Pausa el puente y verifica que el marcador funcione normalmente.

Para verificar enlaces públicos sin Rider:

```powershell
adb shell am start -a android.intent.action.DIAL -d "tel:70000000"
adb shell am start -a android.intent.action.VIEW -d "tel:+59170000000"
```

Para diagnosticar el bloqueo sin imprimir números:

```powershell
adb logcat -s ActivityTaskManager PuenteCallRedirect PuenteWhatsApp
```

Busca `Background activity launch blocked` o mensajes de bloqueo de MIUI. El servicio solo registra que solicitó la apertura, no que WhatsApp ya se abrió. Los registros de Android pueden contener números; no compartir un volcado completo sin revisarlo.

Documentación: [restricciones de apertura en segundo plano](https://developer.android.com/guide/components/activities/secure-bal), [CallRedirectionService](https://developer.android.com/reference/android/telecom/CallRedirectionService) y [Otros permisos en Redmi](https://www.mi.com/uk/support/faq/details/KA-497759/).
