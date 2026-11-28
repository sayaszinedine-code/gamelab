# GameLab: los 15 patrones de diseño

GameLab es un comparador y tienda de laptops gamer (Java 17, MySQL 8.4, servidor HTTP del JDK, HTML + JS). Usa **15 patrones**, cada uno en una función real del sistema.

Todas las rutas de esta guía están dentro de `src/main/java/com/gamelab/patrones/`, salvo donde se indique otra.

## Índice

| N.º | Patrón | Tipo | Clase principal | Dónde se ve |
|---:|---|---|---|---|
| 1 | Singleton | Creacional | `DatabaseConnection`, `SessionManager`, `ControlDeIntentos` | Toda la app (BD, sesiones, bloqueo de cuenta) |
| 2 | Factory Method | Creacional | `FabricaDeLaptops` | Cargar el catálogo y guardar una laptop |
| 3 | Abstract Factory | Creacional | `FabricaReporte` | Admin → Ver reporte / Descargar CSV |
| 4 | Builder | Creacional | `ReporteBuilder`, `LaptopBuilder`, `DocumentoVentaBuilder` | Reportes, boleta/factura con IGV y proforma |
| 5 | Prototype | Creacional | `PrototipoLaptop` | Admin → Duplicar laptop |
| 6 | Adapter | Estructural | `FilaCatalogoAdapter`, `MercadoPagoAdapter`, `ChatIAAdapter` | Reportes, pago con QR y la IA del chat (Groq o DeepSeek) |
| 7 | Composite | Estructural | `Criterio`, `CriterioCompuesto` | Filtros del catálogo |
| 8 | Decorator | Estructural | `ConSesion`, `ConBitacora`, `ConRol`; `PrecioDeLista`, `DescuentoCampana`, `RedondeoAlDolar` | Rutas en `App.java`, permisos 403; precio de Black Friday |
| 9 | Facade | Estructural | `ReportesFacade` | Generar reportes |
| 10 | Strategy | Comportamiento | `MetodoPago`, `TarifaEnvio`, `VerificadorDni`, `EnvioDeCodigo`, `CriterioDeOrden` | Pagos, envío por departamento, login con DNI, desbloqueo, ordenar catálogo |
| 11 | Observer | Comportamiento | `InventarioTienda`, `ObservadorStock` | Alertas de stock |
| 12 | State | Comportamiento | `PedidoTienda`, `EstadoPedido`; `Mascota`, `EstadoMascota` (js) | Estados del pedido; ánimo de la mascota |
| 13 | Command | Comportamiento | `Comando`, `GestorComandos` | Botón «Deshacer» |
| 14 | Memento | Comportamiento | `CarritoCliente.Memento`, `ExistenciaLaptop.Memento` | Botón «Deshacer» |
| 15 | Chain of Responsibility | Comportamiento | `ManejadorChat`, `AsistenteGameLab`, `ConsultaIA` | Chat de la mascota (cliente), con IA (Groq o DeepSeek) |

---

## Patrones creacionales

### 1. Singleton

- **Problema:** varias partes del sistema necesitan compartir un mismo recurso (conexión, sesiones, contador de intentos) y no deben existir copias.
- **Clases:** `creacional/singleton/DatabaseConnection`, `SessionManager`, `UserRepository`, `LaptopRepository`, `ClienteRepository`, `EmpresaRepository`, `ControlDeIntentos`, `GeneradorDniSintetico`.
- **Cómo funciona:** constructor privado y `getInstance()`.
  - `ControlDeIntentos`: un único contador para todo el servidor. Tras 4 contraseñas incorrectas la cuenta se bloquea y solo se abre con un código de 6 dígitos. Si cada petición tuviera su propio contador, el atacante empezaría de cero en cada intento.
  - `GeneradorDniSintetico`: un único punto que reparte DNI ficticios (rango 90000000–99999999) sin repetir; comprueba en MySQL e inserta dentro de una transacción.
- **Demostración:** mostrar `getInstance()` y el constructor privado. En `/login.html` escribir 4 contraseñas malas: la 3.ª avisa «Te queda 1 intento», la 4.ª bloquea. Por consola: `GeneradorDniSinteticoDemo` (20 hilos, 20 DNI distintos).

### 2. Factory Method

- **Problema:** una laptop se crea desde dos orígenes distintos (fila de MySQL o formulario del admin) y el resto del código no debe saber cuál.
- **Clases:** `creacional/factory/FabricaDeLaptops` (abstracta), `FabricaDesdeBD`, `FabricaDesdeFormulario`.
- **Demostración:** al abrir el catálogo, cada laptop sale de `FabricaDesdeBD`; al guardar una laptop en Administrar, de `FabricaDesdeFormulario`.

### 3. Abstract Factory

- **Problema:** el reporte del catálogo sale en HTML o en CSV, y el documento y el formato de cada fila deben ser de la misma familia.
- **Clases:** `creacional/abstractfactory/FabricaReporte`, `ReporteHtml`, `ReporteCsv`.
- **Demostración:** Admin → «Ver reporte» y luego «Descargar CSV»: mismo contenido, otra familia.

### 4. Builder

- **Problema:** documentos y objetos que se arman por etapas.
- **Clases:** `creacional/builder/ReporteBuilder` (contrato abstracto: `iniciar → agregarFila → finalizar`), `ReporteTextoBuilder` (reporte del catálogo), `DocumentoVentaBuilder` (boleta, factura, nota de pedido y proforma), `LaptopBuilder` (armar una laptop por componentes).
- **Director:** `ReportesFacade` para el reporte y `tienda/VentasRepository.construir` para comprobante y proforma.
- **Boleta y factura:** el mismo builder, con `desgloseIgv`, separa el total (los precios ya incluyen IGV) en operación gravada e IGV 18 % y escribe el monto en letras («SON: … CON 00/100 DÓLARES AMERICANOS», `MontoEnLetras`). El número sale de un correlativo por serie (`B001-00000001`, `F001-00000001`) que se asigna una sola vez, cuando el pago se confirma; antes de eso el mismo builder arma una «nota de pedido». Es una simulación: no se envía a SUNAT.
- **Demostración:** como vendedor, «Guardar como cotización» genera la proforma (7 días, no descuenta stock). Como cliente, pagar un pedido con factura (RUC de prueba `20000000001`) y abrir «Ver e imprimir». `VentasIdentidadDemo` muestra el mismo director armando un reporte y una proforma.

### 5. Prototype

- **Problema:** crear una laptop parecida a otra sin escribir todo de nuevo.
- **Clase:** `creacional/prototype/PrototipoLaptop`.
- **Demostración:** Administrar → «Duplicar». Copia las especificaciones a un borrador con otro ID; el original no cambia y nada se guarda hasta confirmar el formulario.

---

## Patrones estructurales

### 6. Adapter

- **Problema:** usar interfaces ajenas (JDBC, API de Mercado Pago) como si fueran nuestras.
- **Clases:**

| Rol | Clase |
|---|---|
| Adapter de datos | `estructural/adapter/FilaCatalogoAdapter`: convierte un `ResultSet` en una fila de textos para el reporte |
| Target | `ProveedorQr`: `crear(pedido, monto)` y `consultar(cobro)` |
| Adapter | `MercadoPagoAdapter`: traduce la API REST de Mercado Pago a `ProveedorQr` |
| Adapter de respaldo | `QrLocalAdapter`: sin credenciales, el QR abre `/pago-qr.html` del propio servidor |
| Client | `tienda/PagosQr`: elige el adaptador según `config/pagos.properties` |

- **Demostración:** comprar con «Pago con QR»; al pagar, el pedido pasa solo a Confirmado. Con el token vacío el mismo flujo funciona con `QrLocalAdapter`.

### 7. Composite

- **Problema:** combinar filtros del catálogo (marca, precio, texto) con AND/OR.
- **Clases:** `estructural/composite/Criterio` (interfaz), `CriterioSimple` y `CriterioTexto` (hojas), `CriterioCompuesto` (grupo). `CriterioSimple.en("id", ids)` es la hoja del filtro «Black Friday» del catálogo (`/api/laptops?oferta=1`).
- **Demostración:** filtrar el catálogo por marca + rango de precio + texto a la vez.

### 8. Decorator

- **Problema:** añadir bitácora, control de sesión y control de rol a cada ruta sin modificar cada handler.
- **Clases:** `estructural/decorator/ManejadorDecorador`, `ConBitacora`, `ConSesion`, `ConRol`.
- **Cómo funciona:** en `App.java` los decoradores se apilan:

```java
// Toda la ruta, solo admin:
server.createContext("/api/clientes",
    new ConBitacora(new ConSesion(new ConRol(new ClienteHandler(), "ADMIN"))));
// Lectura libre, escritura solo admin:
server.createContext("/api/laptops",
    new ConBitacora(new ConSesion(ConRol.alEscribir(new LaptopHandler(), "ADMIN"))));
```

- Si el rol no está permitido, `ConRol` responde **403** sin llamar al handler y en consola queda `[Permisos] VENDEDOR 'vendedor' intentó GET /api/clientes → 403`.
- **Demostración:** como vendedor, Clientes → «Editar (solo admin)» → 403. Sección Permisos → «Probar todos los accesos».

**Segundo uso: el precio de Black Friday.**

- **Problema:** durante la campaña el precio que se cobra ya no es el de lista. Hay que restar un porcentaje y redondear al dólar, y la misma cuenta se necesita en el catálogo, el carrito, el checkout, la venta de mostrador, la proforma y la boleta o factura. Con un `if` en cada lugar, la cuenta se repetiría seis veces.
- **Clases:** `estructural/decorator/PrecioVenta` (interfaz), `PrecioDeLista` (componente concreto), `PrecioDecorador` (decorador abstracto), `DescuentoCampana` y `RedondeoAlDolar` (decoradores concretos). Las usa `tienda/Campanas`.
- **Cómo funciona:** cada capa envuelve a la anterior y ajusta `monto()`; `detalle()` va sumando la explicación.

```java
PrecioVenta precio = new RedondeoAlDolar(
    new DescuentoCampana(new PrecioDeLista(1299), 20, "Black Friday 2026"));
precio.monto();    // 1299.00 → 1039.20 → 1039.00
precio.detalle();  // "Precio de lista · Black Friday 2026 −20 % · redondeado al dólar"
```

- **Reglas de la campaña (`tienda/Campanas`):** el admin crea la campaña con fechas y descuentos por toda la tienda, categoría, marca o una laptop, con tope opcional de unidades. Gana el más específico; si se agota el tope, vale el siguiente. La campaña se activa y vence sola con la hora de Lima. Un pedido cancelado devuelve sus unidades al tope.
- **Demostración:** admin → **Black Friday** → «Activar ahora». Como cliente: banner con cuenta regresiva, insignia «Black Friday −20 %» y precio tachado, filtro «Black Friday», carrito con el ahorro, y la boleta con «precio regular» en cada línea. Como vendedor: Nueva venta con el mismo precio.

### 9. Facade

- **Problema:** generar un reporte requiere consultar MySQL, adaptar filas, elegir familia y construir por etapas; el handler no debe conocer esos pasos.
- **Clase:** `estructural/facade/ReportesFacade`, método `catalogo(formato)`.
- **Flujo:** Admin → `/api/reportes/catalogo?formato=html|csv` → `ReportesFacade` → MySQL → `FilaCatalogoAdapter` → `ReporteBuilder` + familia HTML/CSV → documento.
- Un solo clic usa **cuatro patrones**: Facade, Adapter, Abstract Factory y Builder.

---

## Patrones de comportamiento

### 10. Strategy

- **Problema:** intercambiar un algoritmo sin `if`/`switch` en quien lo usa.
- **Cuatro familias de estrategias** (todas en `comportamiento/strategy`):

| Para qué | Contrato | Estrategias concretas |
|---|---|---|
| Validar el método de pago | `MetodoPago` | tarjeta, Yape, Plin, transferencia, efectivo, QR (registradas en `MetodosPago`) |
| Cotizar la entrega | `TarifaEnvio` | recojo en tienda, Delivery GameLab (Lima y Callao), Olva a domicilio, Shalom en agencia (registradas en `TarifasEnvio`) |
| Verificar el DNI | `VerificadorDni` | `VerificacionReniec` (RENIEC vía Decolecta), `VerificacionSimulada` (rotulada «SIMULACIÓN») |
| Enviar el código de desbloqueo | `EnvioDeCodigo` | `EnvioPorGmail`, `EnvioPorConsola` |
| Ordenar el catálogo | `CriterioDeOrden` | registradas en `Ordenes` |

- **Envío:** cada `TarifaEnvio` responde «¿llegas a este destino?», «¿cuánto cuesta?» y «¿en cuántos días hábiles?». El destino lo valida `tienda/UbigeoPeru` (24 departamentos + Callao, 196 provincias, distritos de Lima y Callao) y le asigna una zona: Lima, costa, sierra o selva. `TarifasEnvio` cuenta los días hábiles en hora de Lima (lunes a sábado, sin feriados nacionales; después de las 15:00 empieza al día siguiente). La página solo pide `/api/tienda/envio` y dibuja lo que vuelve; el servidor recalcula todo al crear el pedido.

| Estrategia | Llega a | Costo (USD) | Plazo (días hábiles) |
|---|---|---|---|
| Recojo en tienda | todos | 0 | 1 |
| Delivery GameLab | Lima Metropolitana y Callao | 6, gratis desde 1,500 | 1 a 2 |
| Olva a domicilio | provincias | costa 12 · sierra 15 · selva 20 | 2–4 · 3–5 · 5–8 |
| Shalom en agencia | provincias | costa 8 · sierra 10 · selva 14 | 2–3 · 3–4 · 4–6 |

- **Demostración:** comprar con tarjeta de prueba `4242 4242 4242 4242` (CVV `123`) y luego con Yape: cada método valida sus propios datos. En el carrito, cambiar el departamento de Lima a Cusco: desaparece el Delivery GameLab y aparecen Olva y Shalom con otro precio y otra fecha, sin un `if` por transportista. Vaciar `gmail.clave_app` cambia el envío del código de Gmail a consola sin tocar el login.

### 11. Observer

- **Problema:** avisar a varios interesados cuando el stock baja, sin que la tienda los conozca.
- **Clases:** `comportamiento/observer/InventarioTienda` (sujeto), `ObservadorStock` (contrato), `AlertaCompras`, `PanelAlmacen`, `AuditoriaStock` (observadores). En el catálogo también: `CatalogoObservador`, `BitacoraDeCambios`, `InvalidadorDeCache`.
- **Regla:** se avisa después de confirmar cada venta o ajuste que deje el stock en el mínimo o por debajo; nunca por una venta rechazada.
- **Demostración:** (1) Admin → Alertas de stock: mínimo 2 y quitar Panel. (2) Inventario: poner 3 unidades a una laptop, no hay aviso. (3) Como cliente, comprarla: Compras y Auditoría reciben el aviso, Panel no.

### 12. State

- **Problema:** lo que se puede hacer con un pedido depende de su estado.
- **Clases:** `comportamiento/state/PedidoTienda` (contexto), `EstadoPedido` (contrato) y 8 estados: `Pendiente`, `PorVerificar`, `Confirmado`, `Preparando`, `Enviado`, `ListoRecojo`, `Entregado`, `Cancelado`.
- **Cómo funciona:** el contrato rechaza por defecto cada operación y cada estado redefine solo las que permite; `TiendaRepository` no tiene `switch`. La pantalla también obedece: el servidor envía las `acciones` permitidas y solo esas se muestran.

```
Pendiente → Confirmado → Preparando → Enviado / ListoRecojo → Entregado
    ├→ PorVerificar ──(personal: «Sí llegó»)──→ Confirmado
    │        └──(personal: «No llegó» + motivo)──→ Pendiente
    └→ Cancelado (desde Pendiente; desde PorVerificar solo el personal)
```

- **Pago real con Yape o Plin (2026-11-19):** el cliente paga al QR de la tienda y manda el número de operación (`reportarPago`), y el pedido pasa a `PorVerificar` con las unidades reservadas. El administrador o el vendedor revisa su app de Yape y pulsa «Sí llegó» o «No llegó» (`verificarPago`). Es un estado nuevo que solo agrega una clase: los demás no cambiaron. Archivos: `tienda/CobroYape`, `server/YapeHandler`, `js/pagos-yape.js`.

- **Línea de estado:** el cliente, el vendedor y el admin ven la misma línea «Pedido recibido → Pagado → Preparando → Enviado (o Listo para recoger) → Entregado» (`js/pedido-envio.js`), con la fecha de cada paso tomada del historial y la fecha estimada de entrega al final. Al pasar a Enviado, el formulario trae el transportista del pedido y una guía sugerida con el formato de esa empresa (`TarifaEnvio.guiaSugerida`).
- **También en el navegador, la mascota** (`js/mascota.js`): el compañero de la esquina (Bit, Miga, Lumen o Zep, personajes originales en SVG) es un contexto `Mascota` que delega en su `EstadoMascota` actual la cara, la animación, el globo de mensajes y la reacción a cada evento (`alRecibirDatos`, `alQuedarInactivo`, `alVolver`, `alTocar`). Seis estados: `Saludando`, `Contento`, `Animando`, `Atento`, `Celebrando`, `Descansando`. Igual que en el pedido, el contrato trae el comportamiento por defecto y cada estado redefine solo lo suyo: `Descansando` ignora los datos nuevos hasta que el usuario vuelve, `Celebrando` termina su festejo antes de mirarlos y `Atento` siempre abre el globo. Cada estado dice además si puede caminar (`camina`): la mascota pasea por el pie de la pantalla o sigue al cursor (opción «Movimiento» del botón ⋯, también «Quieta»), pero `Atento`, `Celebrando` y `Descansando` se detienen.

```
Saludando ──(6 s)──→ según los datos: Atento / Animando / Contento
cualquiera ──(venta nueva o algo al carrito)──→ Celebrando ──(7 s)──→ según los datos
cualquiera ──(3 min sin actividad)──→ Descansando ──(mouse o teclado)──→ según los datos
```

  Los datos salen de `/api/ventas/resumen` (vendedor y admin: pedidos por atender, stock bajo, ventas de hoy) y del carrito (cliente). Cada usuario elige su personaje o «Ocultar mascota» con el botón ⋯; se guarda en el navegador (`localStorage`, clave `gamelab.mascota.<usuario>`).
- **Demostración:** (1) en un pedido, registrar un pago rechazado y luego uno aprobado: el botón de pago desaparece y se emite la boleta. Como admin o vendedor, avanzar el pedido hasta Entregado y verlo avanzar en «Mis pedidos» del cliente. (2) Mascota: en el Inicio del vendedor con un pedido confirmado aparece Atento con «!»; registrar una venta la hace Celebrar; dejar la página 3 minutos la pone a Descansar.

### 13. Command

- **Problema:** poder deshacer cambios del carrito y del inventario.
- **Clases:** `comportamiento/command/`

| Rol | Clase |
|---|---|
| Command | `Comando` (`ejecutar`, `deshacer`, `descripcion`) |
| ConcreteCommand | `CambiarCantidadCarrito`, `VaciarCarrito`, `AjustarStock` |
| Receiver | `CarritoCliente`, `ExistenciaLaptop` |
| Invoker | `GestorComandos` (un historial por cliente y uno del inventario, hasta 20 pasos) |
| Client | `TiendaRepository.cambiarCarrito`, `vaciarCarrito`, `ajustarStock` |

### 14. Memento

- **Problema:** guardar una foto del estado anterior para volver a ella sin exponer los datos internos.
- **Clases:** `comportamiento/memento/`

| Rol | Clase |
|---|---|
| Originator | `CarritoCliente`, `ExistenciaLaptop` |
| Memento | `CarritoCliente.Memento`, `ExistenciaLaptop.Memento` (inmutables: campos `final`, constructor privado, sin getters) |
| Caretaker | `GestorComandos`, a través de cada comando |

- La foto se toma **antes** de cambiar; el carrito se copia con `Map.copyOf` para evitar aliasing.
- Si alguien compró después de un ajuste de stock, «Deshacer» se niega para no crear unidades ya vendidas.

**Demostración de Command + Memento:** (1) Como cliente, añadir dos laptops y abrir Carrito: aparece «Último cambio: añadir…». (2) Cambiar una cantidad, quitar un equipo y pulsar «Vaciar carrito». (3) Pulsar «Deshacer» varias veces: el carrito vuelve paso a paso. (4) Como admin, en Inventario cambiar un stock y pulsar «Deshacer».

### 15. Chain of Responsibility

- **Problema:** el cliente escribe en lenguaje libre («laptop gaming hasta $1500», «¿cuánto cuesta el envío a Cusco?», «¿dónde está mi pedido?») y cada tipo de pregunta se responde de forma distinta. Sin el patrón, sería un `if/else` gigante por intención.
- **Clases:** `comportamiento/chain/` + `server/ChatHandler` (`POST /api/chat`, solo rol USER).

| Rol | Clase |
|---|---|
| Handler | `ManejadorChat` (`enlazar`, `atender` como método plantilla, `puedeAtender`, `responder`) |
| ConcreteHandler | `Saludo` → `SeguirPedido` → `ConsultaIA` (preguntas abiertas) → `Recomendar` → `PagosChat` → `EnvioChat` → `Navegar` → `ConsultaIA` (respaldo) → `PorDefecto` |
| Client | `AsistenteGameLab` arma la cadena; `ChatHandler` solo conoce la cabeza |
| Request | `Consulta` (texto normalizado sin tildes, presupuesto, número de pedido GL-…) |

- **El orden importa:** lo más específico va primero. «Envío de mi pedido GL-000012» lo atiende `SeguirPedido`, no `EnvioChat`. `PorDefecto` cierra la cadena y responde siempre.
- **Trabaja con otros patrones:** `PagosChat` lee los nombres de las estrategias de `MetodosPago`, y `EnvioChat` cotiza con `TarifasEnvio.cotizar` (Strategy). En el navegador, la mascota entra al estado `Conversando` (State) mientras el chat está abierto.
- **IA híbrida (Groq gratis o DeepSeek):** `ConsultaIA` va en dos puntos. Antes de `Recomendar` atiende preguntas abiertas («¿qué diferencia hay entre…?», «¿vale la pena…?»); antes de `PorDefecto` atiende lo que ninguna regla entendió. Recibe un extracto del catálogo con stock (24 laptops, las más parecidas a la pregunta) y las políticas de la tienda, y devuelve JSON. Se aceptan solo ids de laptops que existen y enlaces `#/…` de GameLab. Si falla, `responder()` devuelve `null`, la cadena sigue y la IA se pausa 30 s. Los pedidos nunca llegan a la IA. Hay un límite de 15 consultas por cliente cada 10 min y 3 simultáneas. `ChatIAAdapter` (Adapter) traduce `ModeloLenguaje` a la API HTTP con formato OpenAI de Groq o de DeepSeek. Para cambiar de proveedor basta con cambiar `ia.proveedor` en `config/ia.properties`; el chat no se modifica. Es el mejor argumento para el Adapter.
- **Datos reales sin acoplarse a MySQL:** el catálogo (precio con campaña y stock) y los pedidos del cliente se inyectan como `Supplier`/`Function`; la Demo usa listas en memoria.

**Demostración:** (1) Entrar como cliente y tocar la mascota: se abre el chat. (2) Escribir «laptop gaming hasta $1500»: salen 3 tarjetas con stock y el botón «Compararlas» las carga en el comparador. (3) «¿Cuánto cuesta el envío a Cusco?» cotiza Olva y Shalom con fechas. (4) «¿Dónde está mi pedido?» muestra el estado y lleva al seguimiento. (5) Con la clave de Groq: «¿Qué diferencia hay entre una RTX 4060 y una 4070?» responde la IA, con la etiqueta «IA · Groq» y laptops reales. Sin clave, o si la IA falla, la misma pregunta cae en `PorDefecto`, con sugerencias. Por consola: `patrones/ChatbotDemo`.

---

## Patrones que trabajan juntos

| Función | Patrones |
|---|---|
| Reporte del catálogo | Facade + Adapter + Abstract Factory + Builder |
| Compra del cliente | State (pedido) + Strategy (método de pago y tarifa de envío) + Observer (stock) + Builder (boleta/factura) |
| Pago con QR | Adapter (pasarela) + Strategy (método QR) + State (`Pendiente.aprobarPago` → `Confirmado`) |
| Venta en mostrador del vendedor | State + Strategy (pago y envío) + Observer + Builder (comprobante) + Decorator (`ConRol`) |
| Login y bloqueo | Singleton (`ControlDeIntentos`) + Strategy (`VerificadorDni`, `EnvioDeCodigo`) |
| Deshacer | Command + Memento |
| Black Friday | Decorator (precio) + Composite (filtro de ofertas) + Builder (boleta con precio regular y ahorro) |

## Roles y permisos

| Rol | Acceso | Página | Puede |
|---|---|---|---|
| ADMIN | `/admin-login.html` | `index.html` (vistas de administración) | CRUD de laptops y clientes, prototipo, stock y deshacer, alertas, campañas de Black Friday, reportes y panel |
| VENDEDOR | `/vendedor-login.html` | `vendedor.html` | Venta en mostrador, cotizaciones, comparar, pedidos, crear clientes, ver stock. Editar/borrar clientes, laptops, stock y reportes → 403 |
| USER (cliente) | `/login.html` | `index.html` | Catálogo, comparar, carrito, comprar, pagar, sus pedidos |

Todos entran con **DNI de 8 dígitos + contraseña**. Una cuenta que entra por la puerta equivocada recibe 401 y cuenta como fallo para el bloqueo. Cliente de prueba: `10000003 / gamer123`.

## Guion para la exposición

1. Presentar el problema: elegir, comparar y comprar una laptop gamer, y gestionar la tienda.
2. **Login con DNI** (Strategy `VerificadorDni`) y **bloqueo al 4.º intento** (Singleton `ControlDeIntentos` + Strategy `EnvioDeCodigo`).
3. **Catálogo:** filtros combinados (Composite), carga de laptops (Factory Method + Builder) y orden (Strategy).
4. **Administrar → Duplicar** (Prototype).
5. **Reporte HTML y CSV** (Facade + Adapter + Abstract Factory + Builder).
6. **Compra:** carrito, envío a provincia con fecha estimada (Strategy `TarifaEnvio`), pago, boleta o factura con IGV (Builder) y seguimiento hasta Entregado (State). Pago con QR (Adapter).
7. **Deshacer** en carrito e inventario (Command + Memento).
8. **Black Friday:** el admin activa la campaña y el precio cambia en catálogo, carrito y boleta (Decorator `DescuentoCampana` + `RedondeoAlDolar`).
9. **Vendedor:** venta en mostrador, proforma (Builder) y accesos denegados (Decorator `ConRol`).
10. Mostrar la matriz de trazabilidad: `docs/Matriz-Trazabilidad.html`.

## Demostraciones por consola (IntelliJ, sin servidor)

Todas en `src/test/java/com/gamelab/`:

| Clase | Qué muestra |
|---|---|
| `patrones/PatronesRequeridosDemo` | Prototype, Factory, Abstract Factory, Builder, Adapter, Facade, Decorator, Composite |
| `patrones/creacional/singleton/SingletonDemo` | Una sola instancia |
| `patrones/StateObserverDemo` | Estados del pedido y avisos de stock |
| `patrones/CommandMementoDemo` | Deshacer paso a paso |
| `patrones/ChatbotDemo` | Chain of Responsibility del chat: cada intención, el orden de la cadena y el JSON |
| `patrones/VentasIdentidadDemo` | Builder de proforma y Strategy de verificación de DNI |
| `patrones/creacional/singleton/GeneradorDniSinteticoDemo` | 20 hilos generan DNI sin repetir |

## Ejecutar

Abrir el proyecto en IntelliJ y ejecutar `com.gamelab.App`. Abrir `http://localhost:8080` y recargar con Ctrl+F5. Después de cambiar código Java, reiniciar `App`.
