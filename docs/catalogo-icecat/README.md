# Catálogo ampliado desde Icecat (709 modelos nuevos)

`src/main/resources/db/catalogo_extendido.sql` lo carga la app al arrancar, después de `schema.sql`
(`INSERT IGNORE`, así que no pisa cambios hechos desde el panel de administración).

- **Fuente de specs y fotos:** fichas del fabricante en Icecat, catálogo abierto
  (`https://live.icecat.biz/api/?UserName=openIcecat-live`). Cada laptop tiene su propia foto en
  `static/img/laptops/icecat/<id>.webp` y su enlace a la ficha en `img/laptops/sources.json`.
- **Números de parte de partida:** dataset público `bogdanpetr/laptop-prices` (GitHub). Desde esos
  productos se exploraron los IDs vecinos de Icecat para encontrar más laptops.
- **Precio:** Icecat no publica precios. `price.py` calcula un **precio de referencia estimado** en USD a
  partir de segmento, CPU, GPU, RAM, SSD y pantalla; contra los 45 modelos originales tiene ~10 % de error
  mediano. La web lo marca como «Precio ref. estimado».
- Campos que el fabricante no publica se guardan como `0` (peso, grosor, batería, brillo, turbo, TGP) y la
  web los muestra como «—»; no cuentan para el ganador del comparador.

## Regenerar (opcional)
Desde una carpeta de trabajo con `products.csv` y `part_numbers.csv` del dataset:
`python3 fetch.py && python3 retry.py && python3 crawl.py && python3 build.py && python3 final.py`
(requiere Pillow). `final.py` tiene la ruta del proyecto escrita al inicio.
