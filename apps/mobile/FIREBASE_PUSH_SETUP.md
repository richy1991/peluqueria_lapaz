# Notificaciones push Android con Firebase y Supabase

La APK registra el token FCM de cada instalación en `public.device_push_tokens`. El trigger `notifications_dispatch_push` envía las nuevas filas de `public.notifications` a la Edge Function `send-fcm`. La migración instala tanto la tabla como el trigger.

## Activar el envío en producción

1. Aplicar las migraciones pendientes:

   ```powershell
   npx.cmd supabase db push --linked
   ```

2. En Firebase Console, abre **Configuración del proyecto > Cuentas de servicio**, crea una cuenta dedicada y descarga su clave JSON. Asigna a esa cuenta el rol **Firebase Cloud Messaging API Admin** (`roles/firebasecloudmessaging.admin`) y habilita la API **Firebase Cloud Messaging**. Guarda el archivo fuera del repositorio. `google-services.json` configura la app Android y no sustituye esta clave de servidor.

3. Guardar la cuenta de servicio como secreto de Supabase. Cambia la ruta por la del JSON descargado:

   ```powershell
   $serviceAccountPath = 'C:\RUTA\FUERA\DEL\REPOSITORIO\firebase-service-account.json'
   $serviceAccountJson = Get-Content -Raw -LiteralPath $serviceAccountPath
   $serviceAccountBase64 = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($serviceAccountJson))
   $secretsFile = Join-Path $env:TEMP 'legendclub-firebase-push.env'
   try {
       "FIREBASE_SERVICE_ACCOUNT_JSON_B64=$serviceAccountBase64" | Set-Content -NoNewline -LiteralPath $secretsFile
       npx.cmd supabase secrets set --project-ref ggiajbauxczmqkylvjow --env-file $secretsFile
       if ($LASTEXITCODE -ne 0) { throw 'No se pudo guardar el secreto de Firebase en Supabase.' }
   } finally {
       Remove-Item -LiteralPath $secretsFile -ErrorAction SilentlyContinue
   }
   ```

4. Configurar en Vault el URL y la clave secreta de Supabase que usa el trigger para llamar la función. El comando no imprime la clave; el archivo SQL temporal se elimina al terminar:

   ```powershell
   $keys = npx.cmd supabase projects api-keys --project-ref ggiajbauxczmqkylvjow --reveal --output json | ConvertFrom-Json
   $secretKey = $keys | Where-Object type -eq 'secret' | Select-Object -First 1 -ExpandProperty api_key
   if (-not $secretKey) { throw 'No se encontró la clave secreta de Supabase.' }
   $escapedKey = $secretKey.Replace("'", "''")
   $sqlFile = Join-Path $env:TEMP 'legendclub-push-vault.sql'
   $sql = "select vault.create_secret('https://ggiajbauxczmqkylvjow.supabase.co', 'legendclub_supabase_project_url');`nselect vault.create_secret('$escapedKey', 'legendclub_supabase_secret_key');"
   try {
       [IO.File]::WriteAllText($sqlFile, $sql, [Text.UTF8Encoding]::new($false))
       npx.cmd supabase db query --linked --file $sqlFile
       if ($LASTEXITCODE -ne 0) { throw 'No se pudieron configurar los secretos de Vault.' }
   } finally {
       Remove-Item -LiteralPath $sqlFile -ErrorAction SilentlyContinue
       Remove-Variable secretKey, escapedKey -ErrorAction SilentlyContinue
   }
   ```

5. Desplegar la función (si todavía no está desplegada):

   ```powershell
   npx.cmd supabase functions deploy send-fcm --project-ref ggiajbauxczmqkylvjow
   ```

El trigger queda instalado por migración; no hace falta crear otro Database Webhook en el Dashboard. Hasta configurar ambos secretos, el trigger no envía llamadas y las inserciones de notificaciones siguen funcionando.

## Flujo de la app

- Al iniciar sesión, la APK obtiene el token FCM y lo asocia al usuario mediante un RPC autenticado.
- Al cerrar sesión intenta retirar ese token; al renovarse, intenta registrarlo de nuevo.
- Cada notificación insertada se envía a los dispositivos del usuario con FCM HTTP v1. Los mensajes y las citas llevan prioridad alta; los demás, normal.
- Los avisos llevan el ID para abrir la bandeja correcta. Los tokens que Firebase marca como expirados se eliminan de la tabla.
- Android usa el canal `account-updates-v3`, con un tono CC0 breve y una vibración de 90 ms. La pantalla bloqueada también depende del permiso y de los ajustes del teléfono.
