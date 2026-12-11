# Hallazgos reproducidos

## BUG-001: el pie del selector de productos se desbordaba

- **Severidad:** S2
- **Flujo:** F02, selector de recomendación de producto
- **Pantalla:** Agenda del peluquero → Terminar servicio → Recomendar producto
- **Antes:** el pie mezclaba tres acciones dentro del ancho reducido de un `AlertDialog`; el botón “Confirmar recomendación” ocupaba una caja vertical desproporcionada y las acciones quedaban separadas.
- **Esperado:** catálogo amplio con selección clara y acciones de tamaño consistente en un pie fijo.
- **Solución aplicada:** diálogo liquid glass casi a pantalla completa, productos en cuadrícula adaptativa, control de cantidad separado y botones “Sin producto” / “Confirmar” en una fila equilibrada. El botón Confirmar permanece desactivado hasta elegir un producto.
- **Verificación:** compilación Gradle exitosa, APK instalada y selector abierto en el Infinix X6850. Se probó elegir Rastrillo, aumentar y reducir cantidad y confirmar.
- **Estado:** corregido en el árbol local y en la APK debug instalada; todavía no hay commit.
- **Evidencia:** [`product-picker-after.png`](bugs/product-picker-after.png).
