# Tienda GameLab

Abrir `/#/carrito` o `/#/pedidos` con sesión iniciada (dentro de `index.html`; `/tienda.html` solo redirige a esas rutas). Se usa el catálogo existente y su moneda USD. Es una implementación funcional de prueba para venta directa de GameLab; no es un marketplace de vendedores independientes.

## Recorrido del cliente

1. Añadir productos desde Tienda (el comparador enlaza mediante Comprar).
2. En Carrito, ajustar cantidades y completar contacto. Para envío: departamento, provincia, distrito (lista en Lima y Callao), dirección y referencia.
3. Elegir la entrega entre las opciones que cotiza el servidor para ese destino (Delivery GameLab en Lima y Callao, Olva a domicilio o Shalom en agencia en provincias, o recojo en tienda), cada una con costo y fecha estimada en días hábiles; elegir boleta (DNI) o factura (RUC con dígito verificador y razón social), y el método simulado: tarjeta de crédito o débito, Yape, Plin, transferencia bancaria o efectivo al recibir. Cada método pide y valida sus datos en la página y en el servidor.
4. Crear pedido; recibe un número correlativo (`GL-000001`), se reservan unidades en una transacción y se vacía el carrito. Reintentos con la misma clave devuelven el mismo pedido.
5. Probar un pago aprobado o rechazado. No se cobra dinero. Un rechazo permite reintentar o cancelar. Con efectivo, el cliente solo confirma el pedido y el pago pasa de `CONTRA_ENTREGA` a `COBRADO_PRUEBA` al entregarlo.
6. Al confirmarse el pago se emite la boleta (`B001-…`) o factura (`F001-…`) con IGV 18 % desglosado y monto en letras; antes de pagar se ve una nota de pedido. Mis pedidos muestra la línea de estado, la fecha estimada y, cuando sale, el transportista y la guía.

La boleta y la factura son simulaciones sin valor fiscal: no se envían a SUNAT. Tarifas, plazos y la dirección de la tienda son de prueba.

## Administración

Con una cuenta ADMIN, Tienda permite cambiar existencias y Pedidos muestra las compras de todos los clientes. Flujo: CONFIRMADO → PREPARANDO → ENVIADO (transportista y guía obligatorios; se proponen los del pedido) → ENTREGADO. Para recojo: PREPARANDO → LISTO_RECOJO → ENTREGADO. Los clientes solo ven sus propios pedidos y no pueden modificar el envío. Se puede cancelar un pedido PENDIENTE, con restitución de stock una sola vez. No hay integración automática con transportistas ni devoluciones de cobros reales.

## Patrones State y Observer

El ciclo de vida del pedido usa State (`patrones/comportamiento/state`) y las alertas de stock usan Observer (`patrones/comportamiento/observer`). Ver `docs/PATRONES-PARA-EXPOSICION.md`. Las alertas se configuran en Tienda → Alertas de stock con una cuenta ADMIN; los avisos se guardan en `tienda_alertas` y la configuración en `tienda_alertas_config`, ambas tablas aditivas.

## Datos de pago

Todo es simulado: no hay pasarela. Solo se guarda el método (`metodo`) y un resumen (`metodo_detalle`), por ejemplo `Visa débito •••• 4242`, `Celular ••• ••• 321` o `BCP · operación •••• 3456`. El número completo, el CVV y los códigos de Yape y Plin se validan y se descartan: no llegan a MySQL ni a la bitácora, que registra solo la ruta. La tarjeta se valida con el algoritmo de Luhn, marca, vencimiento y CVV. Tarjeta de prueba: `4242 4242 4242 4242`, vencimiento futuro, CVV `123`. La conexión local usa HTTP sin cifrar, por eso nunca debe escribirse una tarjeta real. Los pedidos anteriores conservan sus claves `*_PRUEBA` y se siguen mostrando.

## Persistencia y validación

Tablas aditivas: tienda_stock, tienda_carrito, tienda_pedidos, tienda_lineas, tienda_eventos. No se modifican usuarios, clientes ni empresas existentes. Se inicializan cinco unidades **simuladas** por producto que aún no tenga inventario; las existentes nunca se reponen al reiniciar. El carrito se vincula al usuario. Los precios históricos se guardan en el pedido, y el servidor calcula todos los importes. Las mutaciones se protegen mediante sesión y validaciones de rol, propiedad y estado. Un UPDATE condicional evita vender unidades no disponibles incluso con varias peticiones concurrentes. La reserva permanece hasta pago o cancelación; no hay vencimiento automático todavía.

Se mantiene el patrón Singleton para TiendaRepository y la fachada HTTP TiendaHandler, con los decoradores de sesión y bitácora existentes.

## Pendiente para venta real

Se debe definir quién vende (GameLab o empresas independientes), pasarela y cuenta comercial, moneda y precios reales, tarifas/cobertura de entrega, punto de recojo, política de devoluciones y servicio de comprobantes electrónicos. Los pagos reales requieren checkout del proveedor, verificación servidor a servidor mediante webhooks firmados, idempotencia de eventos y conciliación; nunca deben activarse sustituyendo el texto “prueba” por “real”. El inventario simulado debe reemplazarse por existencias comprobadas. El seguimiento actual lo actualiza el administrador. Las notificaciones anteriores conservan su configuración independiente.

## Pruebas

`TiendaIntegrationDemo` crea identificadores temporales únicos y limpia exclusivamente sus propios registros. Verifica precios calculados por servidor, carrito vaciado, reintento idempotente, acceso entre cuentas, stock concurrente, cancelación sin doble restitución, pago rechazado/aprobado y flujo de despacho. El catálogo debe tener al menos un equipo. Ejecutar con Java 17 y el conector JDBC de MySQL en el classpath.
