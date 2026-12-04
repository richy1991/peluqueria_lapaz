# Ilustraciones de la consola de cobro

Los dos artes de las tarjetas interactivas se generaron con el generador de imágenes del entorno y se guardan en `public/cashier/illustrations/`.

- `service-tools.jpg`: tijeras, máquina y peine sobre violeta para la tarjeta de selección de servicio.
- `barber.jpg`: retrato de peluquero y poste de barbería sobre rosa para la tarjeta de selección de peluquero.

Se optimizaron desde los PNG generados a JPEG para reducir la descarga. El flujo de selección, el catálogo y sus diálogos siguen siendo controles HTML accesibles; las imágenes solo aportan el arte de cada tarjeta.

En los modales, los productos muestran su primera foto registrada (`image_paths` o `image_path`) y los peluqueros su foto de perfil (`photo_path`). Si un peluquero no tiene foto, se usa `barber.jpg`; los productos sin foto mantienen el icono de paquete para no mostrar una imagen que pueda confundirse con ese producto.
