# LEGEND CLUB Android

Aplicacion Android nativa escrita en Kotlin y Jetpack Compose. Gradle compila el APK. La autenticacion, los datos y el almacenamiento remoto usan Supabase.

## Requisitos

- JDK 17.
- Android SDK instalado y configurado.
- Gradle Wrapper incluido en `android/`.

## Compilar el APK de prueba

Desde esta carpeta ejecuta:

```powershell
cd android
.\gradlew.bat assembleDebug
```

El APK instalable queda en `android/app/build/outputs/apk/debug/app-debug.apk`.

Para crear la variante release ejecuta `.\gradlew.bat assembleRelease`. La configuracion actual firma ambas variantes con el keystore de desarrollo existente para conservar la huella OAuth del cliente Android.

## Inicio de sesion y backend

El inicio de Google usa Credential Manager nativo y envia el ID token a Supabase Auth. No depende de un navegador ni de Expo. La URL y la clave publicable de Supabase, y el Web Client ID de Google, estan en `android/app/build.gradle` como valores publicos del cliente. Nunca incluyas una clave `service_role` o `sb_secret` en la app.

Para enlaces de autenticacion Supabase permite `legendclub://auth/callback` y `legendclub://auth/reset-password`. Consulta `AUTH_SETUP.md` para configurar los clientes OAuth y las huellas SHA-1.

## Notificaciones push

La APK usa Firebase Cloud Messaging para avisos en segundo plano y Supabase como fuente de datos. Consulta `FIREBASE_PUSH_SETUP.md` para configurar las credenciales de servicio y activar el envío desde `public.notifications`.
