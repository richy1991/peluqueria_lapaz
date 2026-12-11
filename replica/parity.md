# Auditoría de paridad: web y APK Android

Fecha: 10 de diciembre de 2026

## Alcance revisado

Comparé las rutas y componentes web de clientes y peluqueros con las pantallas Compose Android, incluyendo navegación, reservas, agenda, atención, recomendación de productos, balance, perfil, notificaciones, consentimiento legal, temas, encabezado flotante y carga de datos. La matriz completa está en `features.csv`.

| Pantalla Android | Ruta web equivalente |
| --- | --- |
| Inicio y próxima cita del cliente | `/mi-cuenta` |
| Reserva y elección de horario | `/reservar` |
| Productos y reservas de producto | `/mi-cuenta/productos` |
| Puntos y referidos | `/mi-cuenta/puntos` |
| Perfil y apariencia | `/mi-cuenta/perfil` |
| Editar perfil, historial y galería | `/mi-cuenta/editar-perfil`, `/mi-cuenta/historial`, `/mi-cuenta/galeria` |
| Bandeja y preferencias de avisos del cliente | `/mi-cuenta/notificaciones`, `/mi-cuenta/configuracion-avisos` |
| Agenda, cola y atención del peluquero | `/barbero` |
| Balance y liquidaciones | `/barbero/balance` |
| Catálogo personal de trabajos | `/barbero/trabajos` |
| Perfil y preferencias del peluquero | `/barbero/perfil` |
| Bandeja y preferencias de avisos del peluquero | `/barbero/notificaciones`, `/barbero/configuracion-avisos` |

La recomendación de producto se mantiene dentro de la atención de una reserva. Las ventas, puntos y comisiones siguen registrándose en Supabase y se reflejan en los paneles relacionados.

## Ajustes aplicados

- La navegación web de cliente y peluquero usa cuatro destinos en el mismo orden que Android y reserva espacio para el área segura inferior.
- Los fondos de cliente y peluquero usan los mismos colores base de Kotlin y la misma foto del salón. Los JPEG de web y Android tienen SHA-256 idéntico; el velo deja visible aproximadamente el 12 % de la foto como en Compose.
- Las transiciones de ruta ya no atenúan ni desplazan el panel completo. El fondo y el encabezado quedan estables mientras la barra superior indica la carga.
- El cargador de ruta reproduce la entrada 3D del emblema y la aparición letra por letra de LEGEND CLUB en dorado, con variante clara/oscura y respeto por movimiento reducido.
- Al iniciar una sesión de cliente o peluquero, la web precarga en reposo las rutas de esa cuenta. Se limita a una pasada por cuenta y sesión del navegador.
- Se corrigieron los títulos y la marca BARBER-SHOP del panel de peluquero para alinearlos con Android.

## Diferencias pendientes

- La web todavía depende de la caché dinámica de Next (30 segundos); Android conserva snapshots de pantallas en el dispositivo. La precarga reduce esperas, pero no equivale a una caché local duradera.
- La animación web aparece cuando Next suspende una ruta. Android la muestra durante la validación inicial de sesión y el calentamiento de pantallas; por eso el momento de aparición depende de la carga de red en web.
- El envío de avisos web con la página cerrada no está implementado en este repositorio. Realtime y sonido sí funcionan mientras el panel está abierto.
- No había teléfono Android conectado ni navegador de ejecución disponible en este entorno para capturar ambos productos y verificar el ajuste píxel por píxel. La matriz distingue esta revisión de código de una validación visual en dispositivo.

## Resultado de compilación

Next.js 16.3 compiló con webpack, pasó la revisión TypeScript y generó las rutas estáticas y dinámicas. Una caché antigua de `.next/dev/types` todavía apuntaba a la ruta eliminada de productos del peluquero; se limpió únicamente esa caché generada antes de compilar de nuevo.
