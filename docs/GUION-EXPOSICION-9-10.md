# Guion de exposición — Puntos 9 y 10 (GameLab)

Duración sugerida: 12–15 minutos. Antes de empezar: MySQL encendido, App.java corriendo en IntelliJ (puerto 8080), una pestaña con `docs/Matriz-Trazabilidad.html`, otra con MySQL Workbench o la consola de MySQL, y la presentación abierta.

---

## Punto 9 — Matriz de trazabilidad (2 pts)

**Qué pide la rúbrica:** formulario → evento/función → patrón → clase/método → evidencia; cubrir cada pantalla e indicar cuándo «no aplica».

**Qué decir (1–2 min):**

> «La matriz tiene 98 filas y cubre todas las pantallas: las tres puertas de acceso, el área del cliente (incluido el carrito en 3 pasos, el pago con Yape/Plin o tarjeta, la confirmación, el comprobante y el seguimiento), el área del administrador (incluidas Campañas y Cobros Yape), el área del vendedor (incluida Pagos Yape) y lo común a las tres, como la mascota y el cambio de tema.
> Cada fila dice qué control se pulsa, qué endpoint o función se llama, qué patrón interviene y en qué clase y método exactos está, y cómo demostrarlo en vivo.
> Cuando una acción no usa un patrón lo marcamos como **“No aplica”** y decimos por qué: por ejemplo, una validación de formato o un filtro en el navegador. Son 21 filas así.
> La matriz no está escrita a mano: la genera `docs/generar_matriz.py`, que busca en el código cada uno de los 294 métodos citados y **falla si alguno no existe**. Así la matriz no puede quedar desactualizada.»

**Cómo mostrarlo:**
1. Abrir `docs/Matriz-Trazabilidad.html` y bajar por las secciones: Acceso · Cliente · Administrador · Vendedor · Común.
2. Señalar una fila con «No aplica» (p. ej. fila 1, validación del DNI).
3. Ir al final: **Resumen por patrón**, donde los 14 patrones tienen al menos una fila.
4. Elegir una fila y comprobarla en vivo. Recomendada: «Cobros Yape · Aprobar pago» → abrir `CobroYape.verificar` y `PorVerificar.verificarPago` en IntelliJ y luego hacerlo en la app.
5. (Opcional) En la terminal: `python3 docs/generar_matriz.py` → «Filas: 98 · referencias verificadas: 294 · errores: 0».

---

## Punto 10 — PowerPoint y defensa (2 pts)

### Presentación (12 diapositivas, ~6 min)

| # | Diapositiva | Idea clave para decir |
|---|---|---|
| 1 | Portada | Comparador y tienda de laptops gamer, Java 17 + MySQL 8.4. |
| 2 | ¿Qué resuelve? | Tres roles; 754 laptops, 14 patrones, 98 filas de matriz. |
| 3 | Mapa de patrones | 5 creacionales, 4 estructurales, 5 de comportamiento. |
| 4 | Creacionales | Singleton para lo que debe ser único (conexión, intentos, DNI sintético). |
| 5 | Estructurales | Decorator en dos lugares: permisos HTTP y precio Black Friday. |
| 6 | Login y seguridad | DNI de 8 dígitos, verificación (Strategy), bloqueo al 4.º intento, código de desbloqueo. |
| 7 | Roles y permisos | ConRol responde 403 antes de llegar al handler. |
| 8 | State y Observer | El pedido Yape pasa por «Por verificar»; el stock avisa a sus observadores. |
| 9 | Command + Memento | Botón «Deshacer» en carrito e inventario. |
| 10 | Strategy | DNI, métodos de pago, tarifa de envío, código/orden. |
| 11 | Base de datos | 27 tablas, `COUNT(*)` ≥ 500, CRUD persistente. |
| 12 | Demo en vivo | Orden de la demo (abajo). |

### Demo en vivo (~6 min) — orden recomendado

**1. Login y seguridad**
- `/admin-login.html`: escribir letras en el DNI → no entran; el botón queda deshabilitado.
- Entrar con el DNI del vendedor (61XXXX51) en la puerta de admin → **401**.
- Con una cuenta de cliente de prueba, 4 contraseñas malas → «quedan 3», «queda 1 intento» → **423, Cuenta bloqueada**. Desbloquear con el código de 6 dígitos (Gmail o consola de IntelliJ).

**2. Cliente (registro + patrones)**
- `/login.html` → Crear cuenta con un DNI que empiece por 9 → rótulo amarillo **SIMULACIÓN** (Strategy VerificadorDni).
- Catálogo: filtro marca + precio (Composite) y «Ver solo ofertas» → precio tachado Black Friday (Decorator).
- Añadir 2 laptops, cambiar la cantidad y pulsar **Deshacer** (Command + Memento).
- Carrito → Envío: elegir Cusco → aparecen Courier y Agencia con precio y fechas (Strategy TarifaEnvio).
- Pago: Yape → n.º de operación → pantalla «Verificando tu pago» (State: Por verificar).

**3. Vendedor** (`/vendedor-login.html`, DNI 61XXXX51)
- Pagos Yape: el contador muestra 1 → **Aprobar** → la pantalla del cliente pasa sola a la confirmación (State).
- Nueva venta en mostrador → comprobante (Builder).
- Clientes → «Editar» → **403 Acceso denegado: solo el administrador** (Decorator ConRol). Permisos → «Probar todos».

**4. Administrador** (`/admin-login.html`, DNI 60XXXX47)
- Inventario: cambiar stock → Deshacer; bajar al mínimo → aviso en Alertas (Observer).
- Catálogo → Duplicar (Prototype) → Ver reporte HTML / Descargar CSV (Facade + Abstract Factory + Builder + Adapter).

**5. Base de datos (MySQL)**
```sql
SHOW TABLES;
SELECT COUNT(*) FROM laptops;            -- 754
SELECT numero, estado, pago, dni FROM tienda_pedidos ORDER BY creado DESC LIMIT 1;  -- el pedido recién hecho
SELECT * FROM dni_sinteticos ORDER BY creado DESC LIMIT 3;
```

> Las contraseñas del personal no se proyectan: escríbelas sin compartir la pantalla o con el campo oculto.

---

## Preguntas probables del profesor y respuestas

**¿Dónde está el patrón X en el código y qué problema resuelve?**
Abrir la matriz, buscar el patrón en «Resumen por patrón», ir a la fila y abrir la clase/método citado. Siempre responder con el problema: «sin State, `TiendaRepository` tendría un switch por estado; con State cada clase decide sus transiciones».

**¿Por qué Strategy y no un if para verificar el DNI?**
Porque el algoritmo cambia según la situación (token de RENIEC, red, DNI sintético). `VerificacionIdentidad` elige la estrategia y el resto del sistema solo llama a `verificar(dni)`. Agregar otra fuente es una clase nueva, sin tocar el login.

**¿La verificación con RENIEC es real?**
Sí, con token de Decolecta para DNI reales. Para la demo se usan DNI sintéticos (9xxxxxxx) y la verificación sale rotulada **SIMULACIÓN**, como pide la rúbrica.

**¿Cómo se garantiza que el DNI sintético no se repita?**
`GeneradorDniSintetico` es Singleton (un solo repartidor), sortea un 9xxxxxxx, comprueba en `dni_sinteticos` que no exista y lo inserta; si existe, vuelve a sortear (el número de sorteos se devuelve). Se ve con `GET /api/dni-sintetico?dni=…` o en MySQL.

**¿Qué pasa al 4.º intento y cómo se desbloquea?**
`ControlDeIntentos` (Singleton) cuenta fallos por cuenta y guarda el bloqueo en `bloqueos_cuenta`; el 4.º fallo devuelve 423. El desbloqueo es controlado: código de 6 dígitos enviado por Gmail (o consola) con `EnvioDeCodigo` (Strategy); reenviar exige esperar 60 s y el código anterior deja de valer.

**¿Cómo guardan las contraseñas?**
Con hash SHA-256 (`UserRepository`), nunca en texto plano. Mejora reconocida: usar BCrypt o PBKDF2 con sal.

**¿Cómo se evita que el vendedor haga cosas de admin?**
En el servidor, no solo ocultando botones: `App.java` envuelve cada ruta con `ConRol` (Decorator). Si el rol no está permitido responde 403 y el handler ni se ejecuta. Se demuestra en la pestaña Permisos del vendedor.

**¿Diferencia entre Decorator y herencia aquí?**
Los decoradores se apilan en tiempo de ejecución (`ConBitacora(ConSesion(ConRol(handler)))`, o `RedondeoAlDolar(DescuentoCampana(PrecioDeLista))`) sin crear una subclase por combinación.

**¿Por qué Adapter para Mercado Pago?**
La API de Mercado Pago tiene su propia interfaz. `MercadoPagoAdapter` y `QrLocalAdapter` cumplen la misma interfaz `ProveedorQr`; la tienda no sabe cuál responde. Sin token, funciona el QR de prueba.

**¿Command y Memento no hacen lo mismo?**
No. Command encapsula la acción (ejecutar/deshacer) y `GestorComandos` guarda el historial; Memento es la foto inmutable del estado previo (carrito o stock) que el comando usa para volver atrás.

**¿El pago con Yape es real?**
Sí: el cliente paga al QR del dueño y escribe el n.º de operación; el pedido queda «Por verificar» con stock reservado hasta que el personal lo aprueba o rechaza con motivo. Los comprobantes son internos de GameLab (no se envían a SUNAT).

**¿Dónde se ven los ≥ 500 registros y el CRUD?**
`SELECT COUNT(*) FROM laptops;` → 754. CRUD desde el admin: crear, consultar, editar, borrar una laptop o un cliente, y comprobar la fila en MySQL. Todo con `PreparedStatement` sobre una conexión única (`DatabaseConnection`, Singleton).

**¿Qué significa «No aplica» en la matriz?**
Que esa acción funciona pero no necesita un patrón de diseño (validación de formato, filtro en el navegador, contenido estático). Se declara para no inventar patrones donde no los hay.

**¿Hay pruebas?**
Clases de demostración en `src/test/java` (PatronesDemo, CommandMementoDemo, StateObserverDemo, VentasIdentidadDemo, GeneradorDniSinteticoDemo) que ejecutan los patrones por consola, varias sin MySQL.
