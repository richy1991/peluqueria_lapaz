# Módulos por superficie

Las rutas viven en `app/` y delegan sus vistas a `modules/`. La web pública se encuentra en el grupo `app/(website)`; el grupo organiza archivos sin alterar las URLs existentes.

| Superficie | Rutas | Módulo dueño |
| --- | --- | --- |
| Sitio público | `/`, `/galeria`, `/productos`, `/comprobante` | `public-site` |
| Reservas | App Android; detalle de cita del cliente en `/mi-cuenta/citas/[id]` | `booking` |
| Administración | `/admin` | `administration` |
| Caja | `/caja` | `cashier` |
| Peluqueros | `/barbero` | `barber` |
| Clientes | `/mi-cuenta` | `client` |

## Límites de estilos

- Cada layout de superficie declara `data-ui-surface` y carga estilos desde el módulo que los mantiene.
- Los estilos de cada módulo se prefijan con su superficie para que CSS global retenido por Next.js no afecte otra área al navegar.
- Los temas y colores viven en `modules/{superficie}`. Ninguna superficie importa la hoja de tema de otra.
- `modules/panel` contiene la base visual y los overlays comunes de los paneles operativos; el color y las excepciones de cada rol se declaran en su propio tema.
- `app/globals.css` conserva normalización del navegador y transiciones de ruta, no estilos del sitio público ni de los paneles.

## App móvil

`apps/mobile` es la app React Native. `modules/mobile/shared` conserva contratos compartibles; las vistas web de cliente y peluquero no se guardan allí.

La ruta web antigua `/reservar` se conserva solo para redirigir a la portada. Las nuevas citas se crean desde la app Android.
