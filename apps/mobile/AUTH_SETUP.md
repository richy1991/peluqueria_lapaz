# Configuracion de autenticacion Android

La app usa Supabase Auth y Google Credential Manager. Google sign-in es nativo de Android: devuelve el ID token directamente a Supabase y no abre un navegador. El flujo usa un nonce aleatorio por intento.

## Google OAuth

Conserva estos dos clientes OAuth en Google Cloud Console:

- Cliente web: debe coincidir con el proveedor Google configurado en Supabase. Su ID publico esta en `android/app/build.gradle`.
- Cliente Android: paquete `com.legendclub.barberia` y SHA-1 del keystore que firma el APK que vas a instalar.

El APK de prueba se firma con `android/app/debug.keystore`, que se conserva localmente y queda fuera de Git. Registra su SHA-1 en el cliente OAuth Android; si cambias el keystore, actualiza esa huella. Consulta la huella desde `apps/mobile/android`:

```powershell
& "$env:JAVA_HOME\bin\keytool.exe" -list -v -keystore .\app\debug.keystore -alias androiddebugkey -storepass android
```

En Supabase Dashboard, en **Authentication > Sign In / Providers > Google**, habilita el proveedor y conserva el Web Client ID y el secreto web. La app solo contiene el ID publico. No hace falta `google-services.json` para el inicio con Web Client ID.

Si firmas con otra clave o publicas en Google Play, registra tambien su SHA-1 en el cliente OAuth Android. Para Play, usa la huella de Play App Signing.

## Correo y recuperacion

En **Supabase Dashboard > Authentication > URL Configuration > Redirect URLs**, permite:

```text
legendclub://auth/callback
legendclub://auth/reset-password
```

El manifiesto Android declara `legendclub://auth` para devolver la autenticacion a la app. La app intercambia el codigo y actualiza la contrasena en Kotlin.

Para que un registro con contrasena inicie sesion inmediatamente, desactiva **Confirm email** en **Authentication > Sign In / Providers > Email**. Si las confirmaciones siguen activas, la persona debe abrir el enlace recibido antes de continuar.
