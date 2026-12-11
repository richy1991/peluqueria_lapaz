# QA: reserva, atención, cobro y balance

**Build:** Android debug v1.0.3, compilada con Gradle y reinstalada con `adb install -r`
**Fecha:** 2026-12-10, hora local de La Paz
**Entorno:** APK nativa Kotlin en Infinix X6850; Supabase vinculado al proyecto de desarrollo.

| Caso | Flujo | Tipo | Resultado |
| --- | --- | --- | --- |
| F01-H1 | Reserva: perfil de prueba, Perfilado de cejas, Richard, 11 dic. 09:15 | Feliz, RPC Supabase | **PASS**. Confirmada; ID `ed6e9dd7-d34a-42c4-bcec-59188eb46ed1`. |
| F01-RT1 | Agenda de Richard abierta mientras se crea la reserva | Realtime, Android | **PASS**. El contador pasó de 1 a 2 sin cerrar ni volver a abrir la pantalla; la cita apareció al seleccionar el día. |
| F01-E1 | Cupo ocupado frente a cupo libre | Disponibilidad | **PARCIAL**. Supabase informó 09:00 ocupado y 09:15 libre. No se intentó enviar la hora ocupada desde el formulario cliente. |
| F02-H1 | Iniciar atención de la reserva de hoy | Feliz, Android | **PASS**. El estado cambió de `confirmed` a `in_progress`. |
| F02-H2 | Recomendar Rastrillo y agregar cargo manual de Bs 5 | Feliz, Android | **PASS**. El selector permitió elegir cantidad; la atención llegó a Caja con producto, detalle y monto guardados. |
| F02-UI1 | Revisar selector de producto y sus acciones | Visual, Android | **PASS**. Modal casi a pantalla completa, tarjeta única a todo el ancho, cantidad separada y botones inferiores alineados. Se corrigió el símbolo de disminuir cantidad. Captura: [`product-picker-after.png`](bugs/product-picker-after.png). |
| F02-H3 | Cobrar en Caja: servicio Bs 10 + cargo Bs 5 + producto Bs 15 | Feliz, RPC Supabase | **PASS en backend**. Cobro en efectivo de Bs 30, recibo 22, venta `70669110-17e8-4e68-b3a9-128a65dc31a5`; la cita terminó `completed`. La pantalla web de Caja queda pendiente: no había una sesión de navegador/CDP conectada. |
| F02-BAL | Revisar las comisiones del peluquero | Feliz, Android + Supabase | **PASS**. Balance en pantalla: Bs 40 servicio y Bs 10 venta. Esta venta añadió Bs 5 por servicio, Bs 2,50 por cargo extra y Bs 5 por producto recomendado. |
| F02-PTS | Revisar puntos generados por la venta | Supabase | **PASS**. El perfil de prueba quedó con 25 puntos para Richard: 10 iniciales, 10 del servicio y 5 del producto. |
| F03-N1 | Avisos de reserva y cambios de estado | Realtime + Supabase | **PARCIAL**. Se guardaron avisos de reserva, atención, envío a Caja y finalización; se observó el contador de la app actualizarse. No se verificó sonido ni se abrió la bandeja para confirmar cada tarjeta. |

## Pendiente de verificación manual

- Completar la reserva desde las pantallas del cliente y confirmar que su Inicio se actualiza sin volver a reservar. Esta sesión del teléfono estaba iniciada como peluquero.
- Rechazar desde el formulario cliente un horario ocupado y confirmar que el mensaje permite elegir otro.
- Abrir la página web de Caja y revisar visualmente su fila, el pago y el recibo. El cobro se registró con la misma RPC que usa Caja, mediante la sesión administrativa de desarrollo y el turno abierto.
- Comprobar el sonido de los avisos en el teléfono y revisar la bandeja de notificaciones.

## Datos de prueba creados

- Reserva confirmada para 11 dic. 09:15: `ed6e9dd7-d34a-42c4-bcec-59188eb46ed1`.
- Reserva completada hoy 17:00: `6b21fc7f-c6dc-48e2-91fa-3ab4977b90ce`.
- Venta pagada: `70669110-17e8-4e68-b3a9-128a65dc31a5`; recibo 22.
- La prueba de cobro descontó 1 Rastrillo del inventario: el stock pasó de 3 a 2. Se deja para la limpieza posterior en Supabase.
