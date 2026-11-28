# Frontend GameLab: fotografías y presentación

Portada renovada, acceso por marcas, tarjetas con resumen de RAM/SSD/refresco, precios de referencia y fotografías compartidas por el catálogo, ficha y comparación. Diseño adaptable y estados de foto no disponible. API, MySQL y patrones Java sin cambios.

## Cobertura

22 de 45 modelos tienen fotografías oficiales guardadas localmente. Las imágenes ilustran el modelo; color y configuración pueden variar.

La procedencia exacta está en `src/main/resources/static/img/laptops/sources.json`. `js/photos.js` vincula por ID; no hace coincidencias aproximadas por marca. Sin foto verificada se muestra «Foto no disponible». No se presentan ilustraciones como fotografías. Las imágenes pertenecen a sus fabricantes.

## Pendientes de fotografía verificable

- MSI Katana 15 HX B14V
- Lenovo Legion 9i Gen 10
- Lenovo Legion Slim 5 16 (2025)
- Lenovo LOQ 16 (2024)
- Acer Predator Helios 18 AI
- Acer Predator Triton 14X
- Acer Predator Helios Neo 16 (2025)
- Acer Nitro V 16 AI
- Acer Nitro 17 (2025)
- HP OMEN 17 (2025)
- HP OMEN Transcend 14 (2025)
- HP OMEN 16 Slim (2025)
- HP Victus 16 (2025)
- HP Victus 15 (2024)
- Alienware 16 Area-51
- Alienware 18 Area-51
- Alienware 16X Aurora
- Alienware m16 R2 (2024)
- Gigabyte AORUS Master 16
- Gigabyte AORUS Master 18
- Gigabyte G6X (2025)
- Gigabyte G5 KF (2024)
- Dell G16 (2025)

## Verificación

Prueba de navegador con respuestas de API simuladas basadas en los 45 registros del SQL del proyecto: inicio, carga de imagen, catálogo, filtro ASUS, comparación de dos modelos, diferencias, detalle y crédito de imagen, búsqueda vacía, móvil 390 px sin desbordamiento, tema claro y fallo de imagen. No se escribió en MySQL.

Para actualizar fotos existentes: `python3 docs/actualizar-fotos.py` (Pillow). Para ejecutar el frontend actualizado, recompilar en IntelliJ y reiniciar App, o ejecutar Maven package y el JAR.
