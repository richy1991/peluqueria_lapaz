# Contratos compartidos con la app móvil

La aplicación React Native vive en `apps/mobile`. Este directorio conserva contratos que pueden compartirse entre esa app y los módulos web; las experiencias web de peluqueros y clientes viven en `modules/barber` y `modules/client`.

Los contratos compartidos no deben importar Next.js, componentes HTML ni clientes Supabase específicos de servidor. La app móvil mantiene navegación, componentes y estilos nativos propios.
