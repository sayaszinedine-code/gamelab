#!/usr/bin/env python3
"""Genera docs/MATRIZ-TRAZABILIDAD.md y docs/Matriz-Trazabilidad.html desde una sola lista
y verifica con grep que cada Clase.método citado existe en el código."""
import html, os, re, sys

# Uso: python3 docs/generar_matriz.py   (desde la carpeta del proyecto)
RAIZ = sys.argv[1] if len(sys.argv) > 1 else os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
JAVA = os.path.join(RAIZ, "src/main/java/com/gamelab")
WEB = os.path.join(RAIZ, "src/main/resources/static")
TEST = os.path.join(RAIZ, "src/test/java/com/gamelab")

# (sección, pantalla, control/evento, endpoint o función JS, patrones, [clase.método], evidencia)
F = []
def fila(sec, pantalla, evento, endpoint, patrones, metodos, evidencia, estado="Implementado y probado"):
    F.append((sec, pantalla, evento, endpoint, patrones, metodos, evidencia, estado))

A = "Acceso y cuenta"
fila(A, "login.html · admin-login.html · vendedor-login.html", "Escribir el DNI (input / blur)", "login.js · listener input de #usuario + errDni + validarLogin",
     "No aplica: validación de formato en el navegador (se repite en el servidor)", ["js/login.js#errDni", "js/login.js#validarLogin"],
     "Escribir «10a00b0»: las letras no entran, contador 5/8 y aviso «Faltan dígitos: el DNI tiene 8 (llevas 5)». Botón Entrar deshabilitado.")
fila(A, "login.html", "Entrar (submit #formLogin)", "POST /api/login (dni, password)", "Singleton · Decorator (ConBitacora)",
     ["server/AuthHandler.login", "server/AuthHandler.identificar", "patrones/creacional/singleton/UserRepository.findByDni", "patrones/creacional/singleton/UserRepository.authenticate", "patrones/creacional/singleton/SessionManager.create", "patrones/estructural/decorator/ConBitacora.handle"],
     "Cuenta de cliente registrada con DNI sintético (9xxxxxxx) + su clave → 200 y abre index.html. Consola: «[login] … inició sesión con DNI».")
fila(A, "admin-login.html", "Entrar", "POST /api/login/admin", "Singleton",
     ["server/AuthHandler.rolDelAcceso", "server/AuthHandler.login"],
     "Admin DNI 60XXXX47 + su clave → 200 → #/panel. El vendedor por esta puerta → 401 genérico (cuenta como fallo).")
fila(A, "vendedor-login.html", "Entrar", "POST /api/login/vendedor", "Singleton",
     ["server/AuthHandler.rolDelAcceso", "server/AuthHandler.login"],
     "Vendedor DNI 61XXXX51 + su clave → 200 → vendedor.html. Por /api/login o /api/login/admin → 401.")
fila(A, "Las tres pantallas de acceso", "4.º intento fallido seguido", "POST /api/login → 423", "Singleton",
     ["patrones/creacional/singleton/ControlDeIntentos.registrarFallo", "patrones/creacional/singleton/ControlDeIntentos.estaBloqueada", "patrones/creacional/singleton/ControlDeIntentos.intentosRestantes"],
     "Con una cuenta de cliente de prueba: 1.º «quedan 3», 3.º «queda 1 intento», 4.º → 423 y pantalla «Cuenta bloqueada». Un DNI inexistente se bloquea igual (clave dni:…).")
fila(A, "Pantalla «Cuenta bloqueada»", "Desbloquear cuenta (código de 6 dígitos)", "POST /api/login/desbloquear (cuenta, codigo)", "Singleton · Strategy (EnvioDeCodigo)",
     ["server/AuthHandler.desbloquear", "patrones/creacional/singleton/ControlDeIntentos.verificarCodigo", "notificaciones/CodigosDesbloqueo.enviar", "patrones/comportamiento/strategy/EnvioPorGmail.enviar", "patrones/comportamiento/strategy/EnvioPorConsola.enviar"],
     "El código sale por Gmail (admin.correo / correo del cliente) o en la consola «[Desbloqueo] Código para la cuenta…». Código correcto → 200 y vuelve al login.")
fila(A, "Pantalla «Cuenta bloqueada»", "Enviar otro código", "POST /api/login/codigo (cuenta)", "Singleton · Strategy",
     ["server/AuthHandler.reenviarCodigo", "patrones/creacional/singleton/ControlDeIntentos.nuevoCodigo", "patrones/creacional/singleton/ControlDeIntentos.segundosParaReenviar"],
     "Antes de 60 s → 429 «Espera N s». Después → código nuevo; el anterior deja de valer.")
fila(A, "Las tres pantallas de acceso", "¿Cuenta antigua sin DNI? Entra con tu usuario", "login.js · cambiarModo → POST /api/login (usuario, password)", "No aplica: cambio de campo en la interfaz",
     ["js/login.js#cambiarModo", "server/AuthHandler.identificar"],
     "El campo pasa a «Usuario». Una cuenta sin DNI (registrada antes del cambio) entra; DNI y usuario suman en el mismo contador de intentos.")
fila(A, "login.html · Crear cuenta", "Verificar DNI", "POST /api/register/dni", "Strategy (VerificadorDni)",
     ["server/AuthHandler.verificarDni", "identidad/VerificacionIdentidad.verificar", "patrones/comportamiento/strategy/VerificacionReniec.verificar", "patrones/comportamiento/strategy/VerificacionSimulada.verificar"],
     "Con un DNI sintético: nombre completado y rótulo amarillo «SIMULACIÓN — verificación de prueba». Con token de RENIEC y un DNI real: rótulo verde «Verificado con RENIEC». DNI ya usado → 409.")
fila(A, "login.html · Crear cuenta", "Crear cuenta (submit #formRegistro)", "POST /api/register", "Singleton · Strategy",
     ["server/AuthHandler.register", "server/AuthHandler.nombreParaCuenta", "patrones/creacional/singleton/UserRepository.register", "patrones/creacional/singleton/ControlDeIntentos.anotarAlta", "patrones/creacional/singleton/GeneradorDniSintetico.marcarUso"],
     "201 y entra solo. En MySQL: usuarios.dni, dni_verificado = 1, dni_fuente = 'SIMULACIÓN' o 'RENIEC/Decolecta'. El servidor vuelve a verificar el DNI.")
fila(A, "index.html · vendedor.html", "Salir / Cerrar sesión", "POST /api/logout", "Singleton",
     ["server/AuthHandler.logout", "patrones/creacional/singleton/SessionManager.invalidate"],
     "La cookie se borra; cualquier página privada redirige al login.")
fila(A, "Sin pantalla (API / consola)", "Generar DNI sintético y consultarlo en la BD", "POST /api/dni-sintetico · GET /api/dni-sintetico?dni=", "Singleton (GeneradorDniSintetico) · Decorator (ConRol ADMIN, VENDEDOR)",
     ["server/DniSinteticoHandler.handle", "patrones/creacional/singleton/GeneradorDniSintetico.generar", "patrones/creacional/singleton/GeneradorDniSintetico.consultar"],
     "201 con un DNI 9xxxxxxx que no se repite (sorteos); el GET muestra la fila (SELECT … FROM dni_sinteticos). En MySQL: SELECT COUNT(*) FROM dni_sinteticos.", "Implementado (sin pantalla propia)")
fila(A, "Cualquier página privada", "Abrir sin sesión / con otro rol", "GET /index.html, /vendedor.html", "Decorator (ConBitacora)",
     ["server/StaticHandler.handle"],
     "Sin sesión → 302 a /login.html. Vendedor que abre / → 302 a /vendedor.html. Cliente que abre /vendedor.html → 302 a /.")

C = "Cliente (index.html)"
fila(C, "Inicio · portada", "Explorar la laptop 3D por capas (scroll / botones)", "anatomia-3d.js · iniciar (three.js)", "No aplica: animación 3D en el navegador",
     ["js/anatomia-3d.js#iniciar"],
     "La laptop se abre y separa sus capas (pantalla, teclado, placa, refrigeración) con su descripción.", "Implementado (sin lógica de servidor)")
fila(C, "Inicio / Catálogo", "Banner Black Friday con cuenta regresiva", "black-friday.js · cargar → GET /api/tienda/campana", "Singleton (Campanas)",
     ["js/black-friday.js#cargar", "js/black-friday.js#pintarBanners", "tienda/Campanas.publico"],
     "Si hay campaña vigente aparece el banner con «Termina en …»; si no hay, no se muestra nada.")
fila(C, "Catálogo · Carrito", "Ver el precio con descuento de campaña", "GET /api/tienda/catalogo · /api/tienda/carrito (Campanas.aplicar)", "Decorator (PrecioVenta)",
     ["tienda/Campanas.aplicar", "tienda/Campanas.oferta", "patrones/estructural/decorator/PrecioDeLista.monto", "patrones/estructural/decorator/DescuentoCampana.monto", "patrones/estructural/decorator/RedondeoAlDolar.monto"],
     "Precio tachado + «Black Friday −N %». new RedondeoAlDolar(new DescuentoCampana(new PrecioDeLista(p))) — se apilan sin tocar la clase base.")
fila(C, "Catálogo", "Ver solo ofertas", "app.js · verOfertas → GET /api/laptops?oferta=1", "Composite · Singleton (Campanas)",
     ["js/app.js#verOfertas", "server/LaptopHandler.listar", "tienda/Campanas.idsEnOferta", "patrones/estructural/composite/CriterioSimple.en"],
     "El catálogo se reduce a las laptops con regla de campaña; el filtro se suma al árbol AND (id IN …).")
fila(C, "Inicio", "Responder el cuestionario (change en #quiz)", "app.js · pintarMisiones → evaluarQuiz", "No aplica: cálculo en el navegador (puntuacion.js)",
     ["js/app.js#pintarMisiones", "js/app.js#evaluarQuiz", "js/puntuacion.js#perfil"],
     "Al cambiar presupuesto o uso, se reordenan las misiones recomendadas con su puntaje 0–10.")
fila(C, "Inicio", "Duelo de dos laptops", "app.js · pintarDuelo", "No aplica: cálculo en el navegador",
     ["js/app.js#pintarDuelo", "js/puntuacion.js#resumen"], "Se elige A y B y se pinta quién gana en cada eje.")
fila(C, "Inicio", "Carga de destacados", "GET /api/laptops?orden=destacado&tam=8", "Composite · Strategy (orden) · Factory Method · Builder",
     ["server/LaptopHandler.listar", "patrones/creacional/singleton/LaptopRepository.buscar", "patrones/comportamiento/strategy/Ordenes.por", "patrones/creacional/factory/FabricaDeLaptops.crear", "patrones/creacional/factory/FabricaDesdeBD.construir", "patrones/creacional/builder/LaptopBuilder.build"],
     "Se ven 8 tarjetas; cada Laptop sale de FabricaDesdeBD + LaptopBuilder.")
fila(C, "Catálogo", "Aplicar filtros (marca, GPU, panel, precio, RAM, texto)", "app.js · aplicarFiltros → GET /api/laptops?…", "Composite",
     ["js/app.js#aplicarFiltros", "patrones/estructural/composite/CriterioCompuesto.con", "patrones/estructural/composite/CriterioSimple.igual", "patrones/estructural/composite/CriterioTexto.contiene", "patrones/creacional/singleton/LaptopRepository.buscar"],
     "Marca ASUS + precio máx. 2000 + texto «4070»: el árbol AND arma un solo WHERE en SQL; el total cambia.")
fila(C, "Catálogo", "Ordenar (precio, potencia…)", "GET /api/laptops?orden=…", "Strategy (CriterioDeOrden)",
     ["patrones/comportamiento/strategy/Ordenes.por", "patrones/creacional/singleton/LaptopRepository.buscar"], "Cambiar el orden reordena sin tocar el filtro.")
fila(C, "Catálogo", "Ver ficha de una laptop", "app.js · abrirDetalle → GET /api/laptops/{id}", "Singleton",
     ["js/app.js#abrirDetalle", "server/LaptopHandler.detalle", "patrones/creacional/singleton/LaptopRepository.findById"], "Se abre el modal con las especificaciones.")
fila(C, "Catálogo / ficha", "Añadir al comparador", "app.js · alternarComparar → POST /api/laptops/comparaciones", "Singleton",
     ["js/app.js#alternarComparar", "server/LaptopHandler.registrarComparacion", "reportes/PanelRepository.registrarComparacion"],
     "La bandeja inferior suma el equipo; el panel del admin cuenta la comparación (solo clientes).")
fila(C, "Comparar", "Ver la comparación", "app.js · pintarComparador → GET /api/laptops/comparar?ids=", "No aplica en servidor (consulta); puntaje en puntuacion.js",
     ["js/app.js#pintarComparador", "server/LaptopHandler.comparar", "patrones/creacional/singleton/LaptopRepository.findByIds", "js/puntuacion.js#resumen"],
     "Radar, barras y veredicto con ganador por fila.")
fila(C, "Catálogo / Carrito", "Añadir al carrito · cambiar cantidad · quitar", "POST /api/tienda/carrito", "Command · Memento · Decorator (ConRol USER)",
     ["js/app.js#anadirAlCarrito", "tienda/TiendaRepository.cambiarCarrito", "patrones/comportamiento/command/CambiarCantidadCarrito.ejecutar", "patrones/comportamiento/memento/CarritoCliente.guardar", "patrones/comportamiento/command/GestorComandos.ejecutar"],
     "El contador del carrito sube; aparece «Último cambio: …» con el botón Deshacer.")
fila(C, "Carrito", "Vaciar carrito", "POST /api/tienda/carrito/vaciar", "Command · Memento",
     ["tienda/TiendaRepository.vaciarCarrito", "patrones/comportamiento/command/VaciarCarrito.ejecutar"], "El carrito queda vacío y se puede deshacer.")
fila(C, "Carrito", "Deshacer", "POST /api/tienda/carrito/deshacer", "Command · Memento",
     ["tienda/TiendaRepository.deshacerCarrito", "patrones/comportamiento/command/GestorComandos.deshacer", "patrones/comportamiento/memento/CarritoCliente.restaurar"], "Vuelven las líneas anteriores.")
fila(C, "Carrito · paso 1 (Tu carrito)", "Continuar con el envío", "tienda.js · validarPaso → #/carrito/envio", "No aplica: navegación del asistente de compra (stepper)",
     ["js/tienda.js#validarPaso", "js/tienda.js#pasosHtml"],
     "El stepper marca «1 Carrito ✓» y abre el paso Envío; con el carrito vacío se muestra «Tu próxima laptop empieza aquí» y recomendaciones.")
fila(C, "Carrito · paso 2 (Envío)", "Elegir departamento / provincia / distrito", "pedido-envio.js · cargarUbigeo → GET /api/tienda/ubigeo", "No aplica: listas de datos del Perú (UbigeoPeru)",
     ["js/pedido-envio.js#cargarUbigeo", "js/pedido-envio.js#distritos", "tienda/UbigeoPeru.json"],
     "Al elegir Cusco aparecen sus provincias; al elegir provincia, sus distritos.")
fila(C, "Carrito · paso 2 (Envío)", "Cotizar y elegir la opción de envío", "pedido-envio.js · cotizar → GET /api/tienda/envio", "Strategy (TarifaEnvio)",
     ["js/pedido-envio.js#cotizar", "tienda/TiendaRepository.opcionesEnvio", "patrones/comportamiento/strategy/TarifasEnvio.cotizar", "patrones/comportamiento/strategy/TarifaEnvio.costo", "patrones/comportamiento/strategy/TarifaEnvio.dias"],
     "Lima → Delivery Lima; provincia → Courier a domicilio (Olva) y Agencia (Shalom) con costo y fechas hábiles; también Recojo en tienda (gratis).")
fila(C, "Carrito · paso 2 (Envío)", "Comprobante: boleta o factura (RUC)", "Despacho.comprobante (al crear el pedido)", "No aplica: validación de datos (RUC de 11 dígitos)",
     ["tienda/Despacho.comprobante", "tienda/Despacho.rucValido"],
     "Factura con RUC inválido → 400 «RUC no válido»; boleta no pide RUC. El resumen desglosa el IGV 18 %.")
fila(C, "Carrito · paso 3 (Pago)", "Pagar con Yape / Plin (pago real al QR del dueño)", "POST /api/tienda/pedidos (metodo YAPE|PLIN + n.º de operación) → POST /api/yape/captura", "State · Strategy (MetodosPago) · Observer · Singleton (CobroYape) · Decorator (ConRol.alEscribir USER)",
     ["js/tienda.js#yapeCaja", "tienda/TiendaRepository.crear", "patrones/comportamiento/strategy/MetodosPago.de", "tienda/CobroYape.alCrear", "patrones/comportamiento/state/Pendiente.reportarPago", "patrones/comportamiento/observer/InventarioTienda.stockActualizado", "tienda/CobroYape.captura"],
     "Monto en soles con el tipo de cambio; n.º de operación de 6–12 dígitos (+ captura opcional). Pedido GL-000xxx en «Pago por verificar» y stock reservado.")
fila(C, "Carrito · paso 3 (Pago)", "Pagar con tarjeta (Mercado Pago)", "POST /api/tienda/pedidos (metodo QR) → POST /api/tienda/pago-qr", "Adapter (ProveedorQr) · State",
     ["tienda/TiendaRepository.crear", "tienda/PagosQr.crear", "patrones/estructural/adapter/MercadoPagoAdapter.crear", "patrones/estructural/adapter/QrLocalAdapter.crear"],
     "Con Access Token: redirige al Checkout Pro de Mercado Pago. Sin token: QrLocalAdapter muestra un QR de prueba en la misma pantalla.")
fila(C, "pago-retorno.html", "Volver de Mercado Pago", "pago-retorno.html → #/pedido/{id} → GET /api/tienda/pago-qr", "Adapter · State",
     ["tienda/PagosQr.consultar", "patrones/estructural/adapter/MercadoPagoAdapter.consultar", "tienda/TiendaRepository.pagarQr", "patrones/comportamiento/state/Pendiente.confirmarPagoPasarela"],
     "La tienda consulta el pago a Mercado Pago; si está aprobado: PENDIENTE → CONFIRMADO sin intervención.")
fila(C, "Pedido · «Verificando tu pago»", "Esperar la verificación (se actualiza sola)", "tienda.js · esperarVerificacion → GET /api/tienda/pedido", "State (POR_VERIFICAR)",
     ["js/tienda.js#pintarVerificando", "js/tienda.js#esperarVerificacion", "tienda/TiendaRepository.detalle", "patrones/comportamiento/state/PorVerificar.verificarPago"],
     "Cuando el personal aprueba, la pantalla pasa sola a la confirmación; si rechaza, muestra el motivo.")
fila(C, "Pedido · pago rechazado", "Reintentar con otro n.º de operación", "POST /api/yape/reportar", "State · Singleton (CobroYape)",
     ["js/tienda.js#yapeReintento", "server/YapeHandler.handle", "tienda/CobroYape.reportar", "patrones/comportamiento/state/PedidoTienda.reportarPago"],
     "PENDIENTE → POR_VERIFICAR otra vez; el contador del personal sube en 1.")
fila(C, "Pedido · confirmación", "Descargar / imprimir el comprobante de compra", "GET /api/tienda/comprobante?id=", "Builder (DocumentoVentaBuilder)",
     ["js/tienda.js#pintarConfirmacion", "tienda/VentasRepository.comprobante", "tienda/VentasRepository.construir", "patrones/creacional/builder/DocumentoVentaBuilder.iniciar", "patrones/creacional/builder/DocumentoVentaBuilder.agregarFila", "patrones/creacional/builder/DocumentoVentaBuilder.finalizar"],
     "Comprobante de compra (boleta o factura) con correlativo propio, IGV 18 % y monto en letras; rotulado «DOCUMENTO INTERNO DE GAMELAB» (no se envía a SUNAT). Otro cliente → 403.")
fila(C, "Pedido · seguimiento", "Ver la ruta y la línea de estado", "tienda.js · pintarSeguimiento (GET /api/tienda/pedido)", "State",
     ["js/tienda.js#pintarSeguimiento", "js/tienda.js#rutaHtml", "js/tienda.js#historialHtml", "patrones/comportamiento/state/PedidoTienda.getEventos"],
     "Mapa del almacén al destino con el camión según el estado; historial con cada cambio y la guía del transportista.")
fila(C, "Pedido", "Confirmar pedido contra entrega / reintentar pago de prueba", "POST /api/tienda/pago-prueba", "State",
     ["tienda/TiendaRepository.pagar", "patrones/comportamiento/state/Pendiente.aprobarPago", "patrones/comportamiento/state/Pendiente.confirmarContraEntrega"],
     "PENDIENTE → CONFIRMADO; el seguimiento lo anota. (Solo pedidos de prueba o contra entrega.)")
fila(C, "pago-qr.html (celular)", "Aprobar / Rechazar el pago de prueba", "/api/qr-local", "Adapter",
     ["server/QrLocalHandler.handle", "patrones/estructural/adapter/QrLocalAdapter.responder"], "El pedido del cliente cambia de estado en la otra pantalla.")
fila(C, "Pedidos", "Ver mis pedidos y el ticket", "GET /api/tienda/pedidos · GET /api/tienda/pedido", "State (acciones según el estado)",
     ["tienda/TiendaRepository.pedidos", "tienda/TiendaRepository.detalle"], "Solo ve los suyos; el detalle ofrece pagar/cancelar según el estado.")
fila(C, "Pedido", "Cancelar pedido", "POST /api/tienda/estado (CANCELADO)", "State",
     ["tienda/TiendaRepository.estado", "patrones/comportamiento/state/Pendiente.cancelar"], "CANCELADO y las unidades vuelven al stock.")
fila(C, "Mis avisos (diálogo)", "Consultar DNI", "POST /api/preferencias/dni", "Strategy (VerificadorDni)",
     ["server/DniHandler.consultar", "identidad/VerificacionIdentidad.verificar"], "Completa nombres; el estado dice «Verificado con RENIEC» o «SIMULACIÓN — verificación de prueba».")
fila(C, "Mis avisos (diálogo)", "Elegir ubicación en el mapa", "POST /api/preferencias/direccion", "No aplica: consulta externa de dirección",
     ["server/DireccionHandler.consultar"], "El mapa muestra la dirección aproximada.")
fila(C, "Mis avisos (diálogo)", "Guardar mis datos", "PUT /api/preferencias", "Singleton · Decorator (ConRol USER)",
     ["server/PreferenciasHandler.handle", "patrones/creacional/singleton/ClienteRepository.guardarDeCuenta"], "200; la ficha queda vinculada a la cuenta.")
fila(C, "Guía", "Leer la guía de compra", "Sin endpoint (contenido de index.html)", "No aplica: contenido estático", [],
     "Se muestra al pulsar «Guía».", "Implementado (sin lógica de servidor)")
fila(C, "Soporte", "Leer preguntas frecuentes", "Sin endpoint (contenido de index.html)", "No aplica: contenido estático", [],
     "Se muestra al pulsar «Soporte».", "Implementado (sin lógica de servidor)")

D = "Administrador (index.html)"
fila(D, "Panel (#/panel)", "Abrir / Actualizar", "GET /api/reportes/panel", "Singleton · Decorator (ConRol ADMIN)",
     ["reportes/PanelRepository.panelJson", "server/ReportesHandler.handle", "js/panel-admin.js#mostrar"], "Ventas por mes, más comparadas y clientes nuevos. Vendedor → 403.")
fila(D, "Clientes", "Listar", "GET /api/clientes", "Singleton · Decorator (ConRol ADMIN)",
     ["server/ClienteHandler.handle", "patrones/creacional/singleton/ClienteRepository.listar"], "Tabla de fichas. Vendedor → 403 «solo el administrador».")
fila(D, "Clientes", "Consultar DNI", "POST /api/clientes/dni", "Strategy (VerificadorDni)",
     ["server/DniHandler.consultar", "identidad/VerificacionIdentidad.verificar"], "Completa nombres y rotula la fuente (RENIEC o SIMULACIÓN).")
fila(D, "Clientes", "Guardar cliente (nuevo / editar)", "POST /api/clientes · PUT /api/clientes/{id}", "Singleton",
     ["patrones/creacional/singleton/ClienteRepository.validar", "patrones/creacional/singleton/ClienteRepository.guardar"], "201/200; DNI repetido → 409.")
fila(D, "Clientes", "Eliminar", "DELETE /api/clientes/{id}", "Singleton",
     ["patrones/creacional/singleton/ClienteRepository.eliminar"], "Borra ficha y cuenta vinculada; devuelve stock reservado; las cuentas de personal no se borran.")
fila(D, "Clientes", "Ver estado de envíos", "GET /api/clientes/envios", "Observer (Notificaciones observa el catálogo)",
     ["notificaciones/Notificaciones.resumen", "notificaciones/Notificaciones.alCambiarElCatalogo"], "Bandeja de avisos pendientes/enviados.")
fila(D, "Empresas", "Consultar RUC", "POST /api/empresa/ruc", "No aplica: consulta externa (Decolecta)",
     ["server/RucHandler.consultar"], "Completa razón social y dirección.")
fila(D, "Empresas", "Guardar empresa", "POST /api/empresa · PUT /api/empresa/{id}", "Singleton · Decorator (ConRol ADMIN)",
     ["server/EmpresaHandler.handle", "patrones/creacional/singleton/EmpresasAsociadasRepository.guardar"], "201/200; RUC repetido → 409.")
fila(D, "Catálogo (#/admin)", "Nueva / editar laptop (guardarFormulario)", "POST /api/laptops · PUT /api/laptops/{id}", "Factory Method · Builder · Observer · Decorator (ConRol.alEscribir ADMIN)",
     ["js/app.js#guardarFormulario", "server/LaptopHandler.crear", "server/LaptopHandler.actualizar", "patrones/creacional/factory/FabricaDesdeFormulario.crearDesdeMapa", "patrones/creacional/singleton/LaptopRepository.guardar", "patrones/comportamiento/observer/BitacoraDeCambios.alCambiarElCatalogo"],
     "Guarda y la consola registra el cambio; la caché del catálogo se invalida. Vendedor → 403.")
fila(D, "Catálogo (#/admin)", "Borrar laptop", "DELETE /api/laptops/{id}", "Observer",
     ["js/app.js#borrarLaptop", "server/LaptopHandler.eliminar", "patrones/creacional/singleton/LaptopRepository.eliminar"], "Desaparece del catálogo; los observadores se enteran.")
fila(D, "Catálogo (#/admin)", "Duplicar", "GET /api/laptops/prototipo?id=", "Prototype · Decorator (ConRol ADMIN)",
     ["server/LaptopHandler.prototipo", "patrones/creacional/prototype/PrototipoLaptop.copiar"], "Se abre un borrador con otro ID; nada se guarda hasta confirmar.")
fila(D, "Catálogo (#/admin)", "Ver reporte HTML · Descargar CSV", "GET /api/reportes/catalogo?formato=html|csv", "Facade · Abstract Factory · Builder · Adapter",
     ["patrones/estructural/facade/ReportesFacade.catalogo", "patrones/creacional/abstractfactory/FabricaReporte.para", "patrones/creacional/builder/ReporteTextoBuilder.agregarFila", "patrones/estructural/adapter/FilaCatalogoAdapter.adaptar"],
     "Mismo reporte en HTML (imprimible) y CSV. Vendedor → 403.")
fila(D, "Inventario", "Guardar stock", "POST /api/tienda/stock", "Command · Memento · Observer · Decorator (ConRol ADMIN)",
     ["tienda/TiendaRepository.ajustarStock", "patrones/comportamiento/command/AjustarStock.ejecutar", "patrones/comportamiento/memento/ExistenciaLaptop.guardar", "patrones/comportamiento/observer/InventarioTienda.stockActualizado"],
     "«Existencias actualizadas» + botón Deshacer. Vendedor → 403.")
fila(D, "Inventario", "Deshacer ajuste", "POST /api/tienda/stock/deshacer", "Command · Memento",
     ["tienda/TiendaRepository.deshacerStock", "patrones/comportamiento/memento/ExistenciaLaptop.restaurar"], "Vuelve el valor anterior («4 → 4»).")
fila(D, "Pedidos", "Avanzar estado / registrar envío", "POST /api/tienda/estado", "State",
     ["tienda/TiendaRepository.estado", "patrones/comportamiento/state/PedidoTienda.avanzar", "patrones/comportamiento/state/Confirmado.avanzar"], "Confirmado → Preparando → Enviado/Listo → Entregado; el seguimiento anota «Gestionado por…».")
fila(D, "Pedidos", "Ver quién vendió cada pedido", "GET /api/tienda/pedidos (columna vendedor)", "No aplica: dato de tienda_pedidos.vendedor",
     ["js/tienda.js#vendidoPor", "tienda/TiendaRepository.pedidos"], "«Vendido por vendedor en mostrador» o «Compra en la tienda web».")
fila(D, "Campañas (#/campanas)", "Crear / editar campaña (nombre, fechas)", "POST /api/tienda/campanas", "Singleton · Decorator (ConRol ADMIN)",
     ["js/campanas-admin.js#abrirFormulario", "server/TiendaHandler.handle", "tienda/Campanas.guardar"],
     "La campaña aparece en la lista con su vigencia; fin antes del inicio → 400. Vendedor → 403.")
fila(D, "Campañas (#/campanas)", "Agregar / quitar regla (categoría o laptop, % y tope de unidades)", "POST /api/tienda/campanas/regla · /regla/quitar", "Singleton · Decorator (PrecioVenta)",
     ["js/campanas-admin.js#accion", "tienda/Campanas.guardarRegla", "tienda/Campanas.quitarRegla", "tienda/Campanas.reservar"],
     "El catálogo muestra el nuevo precio al instante; al agotarse el tope, vuelve el precio de lista.")
fila(D, "Campañas (#/campanas)", "Eliminar campaña", "POST /api/tienda/campanas/eliminar", "Singleton",
     ["tienda/Campanas.eliminar"], "Desaparece el banner y los precios vuelven a los de lista.")
fila(D, "Cobros Yape (#/cobros)", "Ver pagos por verificar (con contador)", "GET /api/yape/pendientes · /api/yape/contador", "Singleton (CobroYape)",
     ["js/pagos-yape.js#mostrarAdmin", "js/pagos-yape.js#contador", "tienda/CobroYape.pendientes", "tienda/CobroYape.contarPendientes"],
     "Tarjetas con cliente, monto en S/, app, n.º de operación y captura; el número rojo del menú cuenta los pendientes.")
fila(D, "Cobros Yape · Pagos Yape (vendedor)", "Aprobar pago / Rechazar con motivo", "POST /api/yape/verificar", "State (PorVerificar) · Singleton",
     ["js/pagos-yape.js#decidir", "tienda/CobroYape.verificar", "patrones/comportamiento/state/PedidoTienda.verificarPago", "patrones/comportamiento/state/PorVerificar.verificarPago", "notificaciones/AvisosDePago.pagoRevisado"],
     "Aprobar: POR_VERIFICAR → CONFIRMADO. Rechazar sin motivo → aviso; con motivo: → PENDIENTE y el cliente ve el motivo. Se envía correo si hay Gmail.")
fila(D, "Cobros Yape (#/cobros)", "Ver la captura del pago", "GET /api/yape/captura?id=", "Singleton",
     ["tienda/CobroYape.verCaptura"], "Se abre la imagen; un cliente que no es dueño del pedido → 403.")
fila(D, "Cobros Yape (#/cobros)", "Ajustes: QR, titular, número y tipo de cambio", "POST /api/yape/ajustes", "Singleton",
     ["js/pagos-yape.js#ajustes", "tienda/CobroYape.guardarAjustes", "tienda/CobroYape.recortarQr"],
     "El QR subido se recorta solo; el checkout del cliente muestra el nuevo titular y el monto en soles. Vendedor → 403.")
fila(D, "Cobros Yape (#/cobros)", "Estado de la pasarela Mercado Pago", "GET /api/yape/mercadopago", "Adapter",
     ["js/pagos-yape.js#estadoMercadoPago", "tienda/PagosQr.estadoPasarela", "patrones/estructural/adapter/MercadoPagoAdapter.esPrueba"],
     "Indica si hay Access Token (de prueba o de producción) y los pasos para configurarlo.")
fila(D, "Alertas de stock", "Guardar suscripciones", "POST /api/tienda/alertas", "Observer · Decorator (ConRol ADMIN)",
     ["tienda/TiendaRepository.configurarAlertas", "patrones/comportamiento/observer/InventarioTienda.suscribir", "patrones/comportamiento/observer/AlertaCompras.actualizar"], "Tras una venta que deja el stock en el mínimo, aparece el aviso en la lista.")

V = "Vendedor (vendedor.html)"
fila(V, "Inicio", "Abrir / Actualizar (cada 60 s)", "GET /api/ventas/resumen", "Singleton · Decorator (ConRol ADMIN, VENDEDOR)",
     ["js/vendedor.js#pintarInicio", "js/vendedor.js#panelSemana", "js/vendedor.js#panelMasVendidos", "server/VentasHandler.handle", "tienda/VentasRepository.resumen"], "Ventas de hoy, por atender, stock bajo, gráfico de ventas de la semana y top 5 más vendidos. Cliente → 403.")
fila(V, "Nueva venta", "Buscar cliente por DNI", "GET /api/ventas/cliente?dni=", "Singleton",
     ["js/vendedor.js#buscarClienteVenta", "tienda/VentasRepository.ficha"], "Si existe, se carga; si no, se ofrece registrarlo. DNI con formato inválido → aviso.")
fila(V, "Nueva venta / Clientes", "Verificar DNI del cliente nuevo", "POST /api/ventas/clientes/dni", "Strategy (VerificadorDni)",
     ["js/vendedor.js#formularioCliente", "server/DniHandler.consultar", "identidad/VerificacionIdentidad.verificar"], "Nombres y apellidos completados; rótulo SIMULACIÓN o RENIEC.")
fila(V, "Nueva venta / Clientes", "Guardar cliente", "POST /api/ventas/clientes", "Strategy · Singleton · Decorator (ConRol)",
     ["tienda/VentasRepository.crearCliente", "patrones/creacional/singleton/ClienteRepository.validar"], "201; DNI repetido → 409; el DNI sintético anota usado_en = «cliente N».")
fila(V, "Nueva venta", "Buscar en el catálogo con fotos (filtros por marca, GPU, precio, stock)", "vendedor.js · pintarCatalogo (datos de /api/tienda/catalogo)", "No aplica: filtrado en el navegador",
     ["js/vendedor.js#pintarCatalogo", "js/vendedor.js#grupoChips", "js/vendedor.js#pintarGrilla", "js/vendedor.js#cumple"],
     "Tarjetas con foto, precio (con Black Friday si aplica) y stock; los chips reducen la grilla al instante.")
fila(V, "Nueva venta", "Agregar laptop · cambiar cantidad · quitar", "vendedor.js · agregarAVenta (stock de /api/tienda/catalogo)", "No aplica: armado en el navegador; el servidor vuelve a comprobar el stock",
     ["js/vendedor.js#agregarAVenta", "js/vendedor.js#pintarVentaEquipos", "tienda/TiendaRepository.catalogo"], "Pedir más unidades de las que hay se limita al stock con aviso «Solo hay N unidades».")
fila(V, "Nueva venta", "Elegir método de pago y entrega", "vendedor.js · mostrarMetodo", "Strategy (validación en el servidor)",
     ["js/vendedor.js#mostrarMetodo", "patrones/comportamiento/strategy/MetodosPago.de"], "Cada método muestra sus campos (tarjeta, Yape/Plin, transferencia); QR → 400 «solo en la tienda web».")
fila(V, "Nueva venta", "Confirmar venta", "POST /api/ventas/mostrador", "State · Strategy · Observer · Decorator (ConRol)",
     ["tienda/VentasRepository.venderEnMostrador", "patrones/comportamiento/state/PedidoTienda.confirmarContraEntrega", "patrones/comportamiento/state/PedidoTienda.aprobarPago", "patrones/comportamiento/state/PedidoTienda.avanzar", "tienda/TiendaRepository.guardar", "patrones/comportamiento/observer/InventarioTienda.stockActualizado"],
     "Efectivo + «se lo lleva ahora» → ENTREGADO; el seguimiento muestra Pendiente → Confirmado → Preparando → Listo → Entregado. Stock insuficiente / vacía / DNI sin registrar → 400 con mensaje claro.")
fila(V, "Nueva venta", "Ver e imprimir el comprobante", "GET /api/ventas/comprobante?id=", "Builder (DocumentoVentaBuilder)",
     ["tienda/VentasRepository.comprobante", "tienda/VentasRepository.construir", "patrones/creacional/builder/DocumentoVentaBuilder.finalizar"], "Comprobante en pantalla y en otra pestaña; Ctrl+P → PDF. Rotulado «DOCUMENTO DE PRUEBA».")
fila(V, "Nueva venta", "Guardar como cotización", "POST /api/ventas/cotizaciones", "Builder (proforma)",
     ["tienda/VentasRepository.cotizar", "tienda/VentasRepository.proforma"], "COT-00000N con validez de 7 días; el stock no cambia.")
fila(V, "Cotizaciones", "Listar · Ver proforma", "GET /api/ventas/cotizaciones · GET /api/ventas/proforma?id=", "Builder",
     ["js/vendedor.js#pintarCotizaciones", "tienda/VentasRepository.cotizaciones", "patrones/creacional/builder/DocumentoVentaBuilder.iniciar"], "Tabla con vigente/vencida; la proforma se imprime con Ctrl+P.")
fila(V, "Comparar", "Elegir 2–3 laptops y el uso del cliente", "GET /api/laptops/comparar?ids=", "No aplica en servidor; puntaje con puntuacion.js",
     ["js/vendedor.js#pintarComparacion", "server/LaptopHandler.comparar", "js/puntuacion.js#perfil"], "Tabla lado a lado; en dorado el mejor valor; cambia el puntaje al cambiar el perfil.")
fila(V, "Pagos Yape (#/verificar)", "Ver y verificar pagos (mismo panel que el admin)", "GET /api/yape/pendientes · POST /api/yape/verificar", "State · Singleton",
     ["js/pagos-yape.js#conectar", "js/pagos-yape.js#lista", "tienda/CobroYape.verificar"],
     "El vendedor ve el contador y aprueba o rechaza; no puede cambiar los ajustes (POST /api/yape/ajustes → 403).")
fila(V, "Pedidos", "Filtrar (estado, origen, fechas, DNI o n.º, solo mis ventas)", "GET /api/ventas/pedidos", "No aplica: consulta SQL parametrizada",
     ["js/vendedor.js#pintarPedidos", "tienda/VentasRepository.pedidos"], "«Solo mis ventas» y la búsqueda por DNI reducen la lista; fecha inválida → 400.")
fila(V, "Pedidos / Detalle", "Marcar siguiente estado · Registrar envío · Cancelar", "POST /api/tienda/estado", "State",
     ["js/vendedor.js#cambiarEstado", "tienda/TiendaRepository.estado", "tienda/TiendaRepository.personalQue"], "El seguimiento agrega «Gestionado por el vendedor «Vendedor»».")
fila(V, "Clientes", "Buscar y ver ficha (compras y cotizaciones)", "GET /api/ventas/clientes · GET /api/ventas/cliente", "Singleton",
     ["js/vendedor.js#pintarFicha", "tienda/VentasRepository.buscarClientes", "tienda/VentasRepository.ficha"], "Ficha con total comprado, compras web y de mostrador, y cotizaciones.")
fila(V, "Clientes", "Editar / Borrar (solo admin)", "PUT/DELETE /api/ventas/clientes/{id}", "Decorator (dos ConRol apilados)",
     ["patrones/estructural/decorator/ConRol.enMetodos", "patrones/estructural/decorator/ConRol.handle"], "403 «Acceso denegado: solo el administrador» en pantalla.")
fila(V, "Stock", "Buscar · filtro stock bajo / agotados / con stock", "GET /api/tienda/catalogo", "No aplica: lectura",
     ["js/vendedor.js#pintarStock", "tienda/TiendaRepository.catalogo"], "Solo lectura; «Vender» lleva el equipo a la venta.")
fila(V, "Mi cuenta", "Ver mis datos", "GET /api/cuenta", "Singleton",
     ["js/vendedor.js#pintarCuenta", "server/AuthHandler.cuenta", "patrones/creacional/singleton/UserRepository.identidad"], "DNI con su fuente (SIMULACIÓN · ficticio), rol y vencimiento de la sesión.")
fila(V, "Mi cuenta", "Cambiar contraseña", "POST /api/cuenta/clave", "Singleton",
     ["server/AuthHandler.cambiarClave", "patrones/creacional/singleton/UserRepository.cambiarClave", "validation/AuthValidation.newPassword"], "Actual incorrecta → 400; débil → 400; correcta → 200 y la nueva sirve en el login.")
fila(V, "Permisos", "Probar acceso / Probar todos", "Varias rutas", "Decorator (ConBitacora → ConSesion → ConRol)",
     ["js/vendedor.js#probar", "patrones/estructural/decorator/ConRol.handle", "patrones/estructural/decorator/ConSesion.handle"], "200 en lo permitido; 403 con el motivo en lo de admin y de cliente. Consola: líneas [Permisos].")

T = "Común a las tres áreas (cliente, vendedor, admin)"
fila(T, "Mascota (abajo a la derecha)", "La mascota reacciona a los datos (ventas, pendientes, carrito)", "mascota.js · Mascota.recibir → estadoSegunDatos (GET /api/ventas/resumen · /api/tienda/carrito)", "State (EstadoMascota)",
     ["js/mascota.js#class Mascota", "js/mascota.js#class EstadoMascota", "js/mascota.js#cambiarA", "js/mascota.js#estadoSegunDatos", "js/mascota.js#class Celebrando", "js/mascota.js#class Atento"],
     "Saludando → Contento/Animando según los datos; con pagos por verificar pasa a Atento y abre el globo; tras una venta, Celebrando.")
fila(T, "Mascota", "Tocar la mascota / quedar inactivo", "mascota.js · alTocar · alQuedarInactivo · alVolver", "State",
     ["js/mascota.js#alTocar", "js/mascota.js#alQuedarInactivo", "js/mascota.js#class Descansando"],
     "Tocar muestra el siguiente consejo; sin actividad se duerme (Descansando, ojos cerrados) y despierta al mover el mouse.")
fila(T, "Mascota", "Elegir personaje, ocultar y modo de movimiento", "mascota.js · elegir · aplicarVisibilidad · Andar", "No aplica: preferencia guardada en el navegador (localStorage)",
     ["js/mascota.js#elegir", "js/mascota.js#aplicarVisibilidad", "js/mascota.js#class Andar"],
     "Bit, Miga, Lumen o Zep; Pasea / Sigue el cursor / Quieta; se recuerda por usuario.", "Implementado (sin lógica de servidor)")
fila(T, "Cabecera", "Cambiar tema claro / oscuro", "app.js · listener click de #btnTema", "No aplica: preferencia visual",
     ["js/app.js#btnTema", "js/app.js#aplicarTema"], "Toda la interfaz cambia de paleta y se recuerda al recargar.", "Implementado (sin lógica de servidor)")

PATRONES = ["Singleton", "Factory Method", "Abstract Factory", "Builder", "Prototype", "Adapter", "Facade", "Decorator",
            "Composite", "Strategy", "State", "Observer", "Command", "Memento"]

# ---------------------------------------------------------------- verificación
def resolver(token):
    if token.startswith("js/"):
        archivo, nombre = token.split("#")
        return os.path.join(WEB, archivo), nombre, True
    ruta, metodo = token.rsplit(".", 1)
    return os.path.join(JAVA, ruta + ".java"), metodo, False

errores = []
for f in F:
    for t in f[5]:
        archivo, nombre, js = resolver(t)
        if not os.path.exists(archivo):
            errores.append(f"{t}: no existe {archivo}"); continue
        texto = open(archivo, encoding="utf-8").read()
        patron = re.escape(nombre) if js else r"\b" + re.escape(nombre) + r"\s*\("
        if not re.search(patron, texto):
            errores.append(f"{t}: no se encontró «{nombre}» en {os.path.relpath(archivo, RAIZ)}")
print(f"Filas: {len(F)} · referencias verificadas: {sum(len(f[5]) for f in F)} · errores: {len(errores)}")
for e in errores: print("  ✗", e)
if errores: sys.exit(1)

resumen = []
for p in PATRONES:
    filas = [str(i + 1) for i, f in enumerate(F) if re.search(r"\b" + re.escape(p) + r"\b", f[4])]
    resumen.append((p, filas))
faltan = [p for p, fs in resumen if not fs]
if faltan: print("Patrones sin fila:", faltan); sys.exit(1)
no_aplica = [str(i + 1) for i, f in enumerate(F) if f[4].startswith("No aplica")]

# ---------------------------------------------------------------- Markdown
def cod(t):
    return f"`{t.replace('#', ' · ')}`"
md = ["# Matriz de trazabilidad — GameLab", "",
      "Formulario / pantalla → evento → endpoint o función → patrón → clase.método → evidencia en vivo.", "",
      "- Rutas Java relativas a `src/main/java/com/gamelab/`; rutas web (`js/…`) relativas a `src/main/resources/static/`.",
      "- Cada clase.método de la columna 6 se comprobó con búsqueda en el código al generar este documento (" + str(sum(len(f[5]) for f in F)) + " referencias, 0 inexistentes).",
      "- «No aplica» indica que esa acción no usa un patrón de diseño, con el motivo.",
      "- Se regenera y se vuelve a verificar con `python3 docs/generar_matriz.py` (falla si algún método citado no existe).",
      "- Cuentas reales del personal: administrador DNI `60XXXX47` (/admin-login.html) y vendedor DNI `61XXXX51` (/vendedor-login.html); las contraseñas no se imprimen. Cliente: se registra en vivo con un DNI sintético (9xxxxxxx, rótulo SIMULACIÓN).",
      "- Versión imprimible: `docs/Matriz-Trazabilidad.html` (abrir en el navegador → Ctrl+P → Guardar como PDF).", ""]
seccion = None
for i, f in enumerate(F, 1):
    if f[0] != seccion:
        seccion = f[0]
        md += ["", f"## {seccion}", "", "| N.º | Pantalla | Control / evento | Endpoint o función JS | Patrón(es) | Clase.método exacto (ruta) | Evidencia (cómo demostrarlo y qué se ve) | Estado |",
               "|---:|---|---|---|---|---|---|---|"]
    md.append(f"| {i} | {f[1]} | {f[2]} | {f[3]} | {f[4]} | {'<br>'.join(cod(t) for t in f[5]) or '—'} | {f[6]} | {f[7]} |")
md += ["", "## Resumen por patrón", "", "| Patrón | Filas donde aparece | N.º de filas |", "|---|---|---:|"]
for p, fs in resumen:
    md.append(f"| {p} | {', '.join(fs)} | {len(fs)} |")
md += ["", f"Filas sin patrón (\"No aplica\"): {', '.join(no_aplica)}.", "",
       "Patrones de los nueve solicitados: Singleton, Prototype, Factory Method, Abstract Factory, Builder, Adapter, Facade, Decorator y Composite. "
       "Adicionales: Strategy, State, Observer, Command y Memento (14 en total).", ""]
open(os.path.join(RAIZ, "docs/MATRIZ-TRAZABILIDAD.md"), "w", encoding="utf-8").write("\n".join(md))

# ---------------------------------------------------------------- HTML imprimible
e = html.escape
filas_html = []
seccion = None
for i, f in enumerate(F, 1):
    if f[0] != seccion:
        seccion = f[0]
        filas_html.append(f"<tr class='sec'><th colspan='8'>{e(seccion)}</th></tr>")
    pat = e(f[4])
    clase = "na" if f[4].startswith("No aplica") else ""
    metodos = "<br>".join(f"<code>{e(t.replace('#', ' · '))}</code>" for t in f[5]) or "—"
    filas_html.append(f"<tr><td class='n'>{i}</td><td>{e(f[1])}</td><td>{e(f[2])}</td><td><code>{e(f[3])}</code></td>"
                      f"<td class='{clase}'>{pat}</td><td>{metodos}</td><td>{e(f[6])}</td><td>{e(f[7])}</td></tr>")
resumen_html = "".join(f"<tr><td>{e(p)}</td><td>{e(', '.join(fs))}</td><td class='n'>{len(fs)}</td></tr>" for p, fs in resumen)
doc = f"""<!doctype html>
<html lang="es"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>Matriz de trazabilidad — GameLab</title>
<style>
:root {{ --marino:#0f172a; --oro:#c59645; --oro-osc:#8a6114; --marfil:#f5ecd7; --marfil-2:#ebdfc2; }}
* {{ box-sizing:border-box; }}
body {{ margin:0; background:var(--marino); color:var(--marino); font:12.5px/1.45 Inter, system-ui, sans-serif; }}
.hoja {{ max-width:1500px; margin:24px auto; padding:32px; background:var(--marfil); border-radius:16px; }}
header {{ display:flex; justify-content:space-between; align-items:flex-end; gap:24px; border-bottom:2px solid var(--oro); padding-bottom:14px; margin-bottom:16px; }}
h1 {{ margin:0; font-size:26px; letter-spacing:-.02em; }} h1 b {{ color:var(--oro-osc); }}
header p {{ margin:4px 0 0; color:#5b5340; }}
.notas {{ margin:0 0 16px; padding-left:18px; color:#3b2f17; }}
table {{ width:100%; border-collapse:collapse; }} table.matriz {{ table-layout:fixed; }}
th, td {{ padding:7px 8px; border-bottom:1px solid #0f172a1c; vertical-align:top; text-align:left; }}
thead th {{ position:sticky; top:0; background:var(--marino); color:var(--marfil); font-size:11px; text-transform:uppercase; letter-spacing:.05em; }}
tr.sec th {{ background:var(--marfil-2); color:#3b2f17; font-size:14px; padding:10px 8px; border-top:2px solid var(--oro); }}
td.n {{ text-align:right; font-weight:700; color:var(--oro-osc); }}
td.na {{ color:#5b5340; font-style:italic; }}
code {{ font:11px/1.4 ui-monospace, SFMono-Regular, Menlo, monospace; color:#3b2f17; background:#0f172a0d; padding:1px 4px; border-radius:4px; overflow-wrap:anywhere; }}
h2 {{ margin:28px 0 8px; font-size:18px; }}
.boton {{ font:600 13px Inter, system-ui; padding:9px 16px; border:0; border-radius:10px; background:var(--oro); color:var(--marino); cursor:pointer; }}
@media print {{
  @page {{ size:A4 landscape; margin:10mm; }}
  body {{ background:#fff; font-size:9.5px; }}
  .hoja {{ margin:0; padding:0; max-width:none; border-radius:0; }}
  .boton {{ display:none; }}
  thead {{ display:table-header-group; }}
  tr {{ break-inside:avoid; }}
  code {{ font-size:8.5px; }}
}}
</style></head>
<body><main class="hoja">
<header><div><h1>Game<b>Lab</b> · Matriz de trazabilidad</h1>
<p>Pantalla → evento → endpoint o función → patrón → clase.método → evidencia en vivo · {len(F)} filas · {sum(len(f[5]) for f in F)} referencias verificadas en el código</p></div>
<button class="boton" onclick="print()">Imprimir / PDF (Ctrl+P)</button></header>
<ul class="notas">
<li>Rutas Java relativas a <code>src/main/java/com/gamelab/</code>; rutas web (<code>js/…</code>) relativas a <code>src/main/resources/static/</code>.</li>
<li>«No aplica» = la acción no usa un patrón de diseño (se indica el motivo).</li>
<li>Cuentas del personal: administrador DNI <code>60XXXX47</code> · vendedor DNI <code>61XXXX51</code> (contraseñas no impresas). Cliente: se registra en vivo con un DNI sintético 9xxxxxxx (SIMULACIÓN).</li>
</ul>
<table class="matriz"><colgroup><col style="width:3%"><col style="width:9%"><col style="width:11%"><col style="width:13%"><col style="width:11%"><col style="width:23%"><col style="width:22%"><col style="width:8%"></colgroup>
<thead><tr><th>N.º</th><th>Pantalla</th><th>Control / evento</th><th>Endpoint o función JS</th><th>Patrón(es)</th><th>Clase.método exacto (ruta)</th><th>Evidencia (cómo demostrarlo y qué se ve)</th><th>Estado</th></tr></thead>
<tbody>{''.join(filas_html)}</tbody></table>
<h2>Resumen por patrón</h2>
<table><thead><tr><th>Patrón</th><th>Filas donde aparece</th><th>N.º</th></tr></thead><tbody>{resumen_html}</tbody></table>
<p>Filas sin patrón («No aplica»): {e(', '.join(no_aplica))}. Patrones solicitados: Singleton, Prototype, Factory Method, Abstract Factory, Builder, Adapter, Facade, Decorator y Composite. Adicionales: Strategy, State, Observer, Command y Memento (14 en total).</p>
</main></body></html>"""
open(os.path.join(RAIZ, "docs/Matriz-Trazabilidad.html"), "w", encoding="utf-8").write(doc)
for p, fs in resumen: print(f"  {p:<17} {len(fs):>2} filas")
print("Generados docs/MATRIZ-TRAZABILIDAD.md y docs/Matriz-Trazabilidad.html")
