# Configuracion de autenticacion Android

La app usa Supabase Auth y Google Credential Manager. Google sign-in es nativo de Android: devuelve el ID token directamente a Supabase y no abre un navegador. El flujo usa un nonce aleatorio por intento.

## Google OAuth

Conserva estos dos clientes OAuth en Google Cloud Console:

- Cliente web: debe coincidir con el proveedor Google configurado en Supabase. Su ID publico esta en `android/app/build.gradle`.
- Cliente Android: paquete `com.legendclub.barberia` y SHA-1 del keystore que firma el APK que vas a instalar.

El `applicationId` de producción es `com.legendclub.barberia`. Se conserva estable para que las siguientes APK puedan actualizar esta instalación.

Las APK `release` se firman con la clave persistente `~/.android/legendclub-production.p12`. Gradle carga los datos locales desde `~/.android/legendclub-signing.properties`; ambos archivos están fuera del repositorio y no se deben subir a Git. Conserva una copia de seguridad segura de la clave y de sus datos: si se pierde, no se podrán firmar futuras actualizaciones con esta identidad.

La huella SHA-1 de producción generada para esa clave es:

```text
A5:48:AC:E4:79:02:F3:E2:5C:43:83:6F:C4:A0:AB:BE:6B:89:27:5A
```

El cliente Android de Google Cloud debe estar en el mismo proyecto que el cliente web `416009427003-d5kqiqj8hne5kodtn46ahqrrcgn282dl.apps.googleusercontent.com` y tener exactamente el paquete `com.legendclub.barberia` y esta huella SHA-1. El cliente web debe seguir siendo el configurado en Supabase.

Para comprobar la clave local desde PowerShell:

```powershell
& "$env:JAVA_HOME\bin\keytool.exe" -list -v -keystore "$env:USERPROFILE\.android\legendclub-production.p12" -alias legendclub-release
```

En Supabase Dashboard, en **Authentication > Sign In / Providers > Google**, habilita el proveedor y conserva el Web Client ID y el secreto web. La app solo contiene el ID publico. No hace falta `google-services.json` para el inicio con Web Client ID.

Si publicas en Google Play con Play App Signing, registra también el SHA-1 de Play App Signing en otro cliente OAuth Android con el mismo paquete.

## Correo y recuperacion

En **Supabase Dashboard > Authentication > URL Configuration > Redirect URLs**, permite:

```text
legendclub://auth/callback
legendclub://auth/reset-password
```

El manifiesto Android declara `legendclub://auth` para devolver la autenticacion a la app. La app intercambia el codigo y actualiza la contrasena en Kotlin.

Para que un registro con contrasena inicie sesion inmediatamente, desactiva **Confirm email** en **Authentication > Sign In / Providers > Email**. Si las confirmaciones siguen activas, la persona debe abrir el enlace recibido antes de continuar.
