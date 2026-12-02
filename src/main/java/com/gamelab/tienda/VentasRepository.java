package com.gamelab.tienda;

import com.gamelab.identidad.VerificacionIdentidad;
import com.gamelab.model.Json;
import com.gamelab.patrones.comportamiento.observer.InventarioTienda;
import com.gamelab.patrones.comportamiento.state.PedidoTienda;
import com.gamelab.patrones.comportamiento.strategy.MetodoPago;
import com.gamelab.patrones.comportamiento.strategy.MetodosPago;
import com.gamelab.patrones.creacional.builder.DocumentoVentaBuilder;
import com.gamelab.patrones.creacional.builder.ReporteBuilder;
import com.gamelab.patrones.creacional.singleton.ClienteRepository;
import com.gamelab.patrones.creacional.singleton.GeneradorDniSintetico;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.gamelab.tienda.TiendaRepository.ejecutar;
import static com.gamelab.tienda.TiendaRepository.filas;
import static com.gamelab.tienda.TiendaRepository.json;

/**
 * Trabajo diario del PERSONAL de tienda (vendedor y administrador): resumen del día,
 * pedidos con filtros, clientes, venta en mostrador y cotizaciones.
 *
 * Reutiliza los mismos patrones que la compra web:
 *   STATE    → la venta nace en Pendiente y avanza con PedidoTienda (TiendaRepository.contexto/guardar)
 *   STRATEGY → MetodosPago valida los datos de cada método de pago
 *   OBSERVER → InventarioTienda avisa a los observadores tras descontar stock
 *   BUILDER  → DocumentoVentaBuilder arma la proforma y el comprobante (este repositorio es el director)
 */
public final class VentasRepository {

    private static final VentasRepository INSTANCE = new VentasRepository();
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    /** Días que vale una cotización. */
    public static final int VALIDEZ_COTIZACION = 7;
    /** Máximo de equipos distintos y de unidades por equipo en una venta o cotización. */
    public static final int MAX_LINEAS = 10, MAX_UNIDADES = 10;

    private final TiendaRepository tienda = TiendaRepository.getInstance();

    private VentasRepository() {}

    public static VentasRepository getInstance() { return INSTANCE; }

    // =====================================================================
    //  RESUMEN DEL DÍA
    // =====================================================================

    /** Tarjetas del inicio del vendedor. Todo sale de MySQL en una sola transacción. */
    public String resumen(String usuario) throws SQLException {
        return tienda.transaccion(c -> {
            var hoy = filas(c, "SELECT COUNT(*) n, COALESCE(SUM(total),0) monto FROM tienda_pedidos WHERE DATE(creado)=CURDATE() AND estado<>'CANCELADO'").get(0);
            var mias = filas(c, "SELECT COUNT(*) n, COALESCE(SUM(total),0) monto FROM tienda_pedidos WHERE DATE(creado)=CURDATE() AND estado<>'CANCELADO' AND vendedor=?", usuario).get(0);
            var mes = filas(c, "SELECT COUNT(*) n, COALESCE(SUM(total),0) monto FROM tienda_pedidos WHERE creado>=DATE_FORMAT(CURDATE(),'%Y-%m-01') AND estado<>'CANCELADO'").get(0);
            var estados = filas(c, "SELECT estado, COUNT(*) n FROM tienda_pedidos GROUP BY estado ORDER BY FIELD(estado,'PENDIENTE','POR_VERIFICAR','CONFIRMADO','PREPARANDO','ENVIADO','LISTO_RECOJO','ENTREGADO','CANCELADO')");
            int minimo = Integer.parseInt(filas(c, "SELECT minimo FROM tienda_alertas_config WHERE id=1").get(0).get("minimo"));
            var bajo = filas(c, "SELECT l.id, l.marca, l.modelo, COALESCE(s.unidades,0) stock FROM laptops l LEFT JOIN tienda_stock s ON s.laptop_id=l.id WHERE COALESCE(s.unidades,0)<=? ORDER BY stock, l.marca, l.modelo LIMIT 8", minimo);
            var nBajo = filas(c, "SELECT COUNT(*) n FROM laptops l LEFT JOIN tienda_stock s ON s.laptop_id=l.id WHERE COALESCE(s.unidades,0)<=?", minimo).get(0);
            var ultimas = filas(c, "SELECT id, COALESCE(numero,'') numero, creado, nombre, dni, total, estado, metodo FROM tienda_pedidos WHERE vendedor=? ORDER BY creado DESC LIMIT 6", usuario);
            var porAtender = filas(c, "SELECT id, COALESCE(numero,'') numero, creado, nombre, dni, total, estado, entrega, COALESCE(vendedor,'') vendedor FROM tienda_pedidos WHERE estado IN ('CONFIRMADO','PREPARANDO') ORDER BY creado LIMIT 6");
            // Gráfico de la semana (los días sin ventas los completa la página) y los 5 más vendidos del último mes.
            var semana = filas(c, "SELECT DATE_FORMAT(creado,'%Y-%m-%d') dia, COUNT(*) n, COALESCE(SUM(total),0) monto FROM tienda_pedidos WHERE creado>=CURDATE()-INTERVAL 6 DAY AND estado<>'CANCELADO' GROUP BY dia ORDER BY dia");
            var masVendidos = filas(c, "SELECT x.laptop_id id, COALESCE(l.marca,'') marca, MAX(x.modelo) modelo, SUM(x.cantidad) unidades, COALESCE(SUM(x.cantidad*x.precio),0) monto FROM tienda_lineas x JOIN tienda_pedidos p ON p.id=x.pedido_id LEFT JOIN laptops l ON l.id=x.laptop_id WHERE p.estado<>'CANCELADO' AND p.creado>=CURDATE()-INTERVAL 30 DAY GROUP BY x.laptop_id, l.marca ORDER BY unidades DESC, monto DESC LIMIT 5");
            return "{\"ok\":true,\"hoy\":" + json(hoy) + ",\"misVentasHoy\":" + json(mias) + ",\"mes\":" + json(mes)
                + ",\"porEstado\":" + json(estados) + ",\"stockMinimo\":" + minimo + ",\"stockBajo\":" + json(bajo)
                + ",\"totalStockBajo\":" + nBajo.get("n") + ",\"ultimasMias\":" + json(ultimas) + ",\"porAtender\":" + json(porAtender)
                + ",\"semana\":" + json(semana) + ",\"masVendidos\":" + json(masVendidos) + "}";
        });
    }

    // =====================================================================
    //  PEDIDOS CON FILTROS
    // =====================================================================

    /**
     * Pedidos de la tienda filtrados por estado, rango de fechas (yyyy-MM-dd), texto
     * (DNI, n.º de pedido o nombre) y "solo mis ventas". Máximo 200 filas.
     */
    public List<Map<String, String>> pedidos(Map<String, String> filtro, String usuario) throws SQLException {
        StringBuilder sql = new StringBuilder("SELECT id, COALESCE(numero,'') numero, COALESCE(envio_tipo,'') envio_tipo, entrega_desde, entrega_hasta, COALESCE(transportista,'') transportista, COALESCE(seguimiento,'') seguimiento, usuario, COALESCE(vendedor,'') vendedor, COALESCE(dni,'') dni, creado, estado, pago, metodo, total, nombre, entrega FROM tienda_pedidos WHERE 1=1");
        List<Object> args = new ArrayList<>();
        String estado = filtro.getOrDefault("estado", "");
        if (!estado.isEmpty()) {
            if (!estado.matches("[A-Z_]{4,20}")) throw new IllegalArgumentException("Estado no válido");
            sql.append(" AND estado=?"); args.add(estado);
        }
        String desde = filtro.getOrDefault("desde", ""), hasta = filtro.getOrDefault("hasta", "");
        if (!desde.isEmpty()) { sql.append(" AND creado>=?"); args.add(fecha(desde)); }
        if (!hasta.isEmpty()) { sql.append(" AND creado<DATE_ADD(?, INTERVAL 1 DAY)"); args.add(fecha(hasta)); }
        String q = filtro.getOrDefault("q", "").strip();
        if (!q.isEmpty()) {
            if (q.length() > 60) throw new IllegalArgumentException("Búsqueda demasiado larga");
            if (q.matches("[0-9]{8}")) { sql.append(" AND dni=?"); args.add(q); }
            else { sql.append(" AND (id LIKE ? OR numero LIKE ? OR nombre LIKE ?)"); args.add(q.toLowerCase() + "%"); args.add("%" + q.toUpperCase() + "%"); args.add("%" + q + "%"); }
        }
        if ("1".equals(filtro.get("mias"))) { sql.append(" AND vendedor=?"); args.add(usuario); }
        if ("MOSTRADOR".equals(filtro.get("origen"))) sql.append(" AND vendedor IS NOT NULL");
        if ("WEB".equals(filtro.get("origen"))) sql.append(" AND vendedor IS NULL");
        sql.append(" ORDER BY creado DESC LIMIT 200");
        return tienda.transaccion(c -> filas(c, sql.toString(), args.toArray()));
    }

    private static String fecha(String texto) {
        try { return LocalDate.parse(texto).toString(); }
        catch (Exception e) { throw new IllegalArgumentException("Fecha no válida (usa el calendario)"); }
    }

    // =====================================================================
    //  CLIENTES (el vendedor busca, consulta y crea; no edita ni borra)
    // =====================================================================

    public List<Map<String, String>> buscarClientes(String q) throws SQLException {
        String t = q == null ? "" : q.strip();
        if (t.length() > 60) throw new IllegalArgumentException("Búsqueda demasiado larga");
        return tienda.transaccion(c -> t.isEmpty()
            ? filas(c, "SELECT id, dni, nombres, apellidos, telefono, creado FROM clientes ORDER BY id DESC LIMIT 30")
            : t.matches("[0-9]{1,8}")
                ? filas(c, "SELECT id, dni, nombres, apellidos, telefono, creado FROM clientes WHERE dni LIKE ? ORDER BY dni LIMIT 30", t + "%")
                : filas(c, "SELECT id, dni, nombres, apellidos, telefono, creado FROM clientes WHERE CONCAT(nombres,' ',apellidos) LIKE ? ORDER BY apellidos, nombres LIMIT 30", "%" + t + "%"));
    }

    /** Ficha del cliente + sus compras (web y mostrador) + sus cotizaciones. null si no existe. */
    public String ficha(String dni) throws SQLException {
        if (dni == null || !dni.matches("[0-9]{8}")) throw new IllegalArgumentException("El DNI debe tener 8 dígitos");
        return tienda.transaccion(c -> {
            var f = filas(c, "SELECT c.id, c.dni, c.nombres, c.apellidos, c.correo, c.telefono, c.direccion, c.creado, COALESCE(v.usuario,'') cuenta FROM clientes c LEFT JOIN cliente_cuentas v ON v.cliente_id=c.id WHERE c.dni=?", dni);
            if (f.isEmpty()) return null;
            var compras = filas(c, "SELECT id, COALESCE(numero,'') numero, creado, estado, total, metodo, COALESCE(vendedor,'') vendedor FROM tienda_pedidos WHERE dni=? ORDER BY creado DESC LIMIT 50", dni);
            var cotizaciones = filas(c, "SELECT id, creado, vence, total, vendedor FROM cotizaciones WHERE dni=? ORDER BY id DESC LIMIT 20", dni);
            var gastado = filas(c, "SELECT COALESCE(SUM(total),0) monto FROM tienda_pedidos WHERE dni=? AND estado<>'CANCELADO'", dni).get(0);
            return "{\"ok\":true,\"cliente\":" + json(f.get(0)) + ",\"compras\":" + json(compras) + ",\"cotizaciones\":" + json(cotizaciones)
                + ",\"totalComprado\":\"" + gastado.get("monto") + "\"}";
        });
    }

    /** Resultado del alta de un cliente: su id y cómo se verificó el DNI. */
    public record ClienteNuevo(long id, String fuente, boolean simulada) {}

    /**
     * Alta de cliente desde el mostrador. El servidor vuelve a verificar el DNI (STRATEGY
     * VerificadorDni) y usa los nombres verificados; correo, teléfono y dirección los
     * escribe el vendedor. Lanza SQLIntegrityConstraintViolationException si el DNI ya existe.
     */
    public ClienteNuevo crearCliente(Map<String, String> form) throws SQLException {
        String dni = form.getOrDefault("dni", "").strip();
        var v = VerificacionIdentidad.verificar(dni);
        if (!v.ok()) throw new IllegalArgumentException(v.aviso());
        var datos = new LinkedHashMap<>(form);
        datos.put("nombres", titulo(v.persona().nombres()));
        datos.put("apellidos", titulo(v.persona().apellidos().isEmpty() ? "Sin Apellido" : v.persona().apellidos()));
        var ficha = ClienteRepository.validar(datos);
        long id = tienda.transaccion(c -> {
            try (var st = c.prepareStatement("INSERT INTO clientes (dni,nombres,apellidos,correo,telefono,direccion) VALUES (?,?,?,?,?,?)", Statement.RETURN_GENERATED_KEYS)) {
                int i = 1;
                for (String campo : ClienteRepository.CAMPOS) st.setString(i++, ficha.get(campo));
                st.executeUpdate();
                try (var rs = st.getGeneratedKeys()) { rs.next(); return rs.getLong(1); }
            }
        });
        if (GeneradorDniSintetico.getInstance().esSintetico(dni)) GeneradorDniSintetico.getInstance().marcarUso(dni, "cliente " + id);
        return new ClienteNuevo(id, v.fuente(), v.simulada());
    }

    /** "QUISPE ROJAS" → "Quispe Rojas". */
    private static String titulo(String s) {
        StringBuilder out = new StringBuilder();
        for (String p : s.strip().toLowerCase().split("\\s+")) {
            if (p.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return out.toString();
    }

    // =====================================================================
    //  VENTA EN MOSTRADOR
    // =====================================================================

    /** Línea de una venta o cotización ya comprobada contra el catálogo. */
    private record Linea(String id, String modelo, int cantidad, BigDecimal precio) {
        BigDecimal subtotal() { return precio.multiply(BigDecimal.valueOf(cantidad)); }
    }

    /** "acer-x:2,msi-y:1" → mapa id → unidades, con límites y sin repetidos. */
    private static Map<String, Integer> leerItems(String texto) {
        Map<String, Integer> items = new LinkedHashMap<>();
        if (texto == null || texto.isBlank()) throw new IllegalArgumentException("Agrega al menos una laptop.");
        for (String parte : texto.split(",")) {
            String[] kv = parte.split(":");
            if (kv.length != 2 || !kv[0].matches("[a-z0-9-]{1,40}")) throw new IllegalArgumentException("Lista de equipos no válida.");
            int n;
            try { n = Integer.parseInt(kv[1]); } catch (NumberFormatException e) { throw new IllegalArgumentException("Cantidad no válida."); }
            if (n < 1 || n > MAX_UNIDADES) throw new IllegalArgumentException("Cada equipo admite de 1 a " + MAX_UNIDADES + " unidades.");
            if (items.put(kv[0], n) != null) throw new IllegalArgumentException("Un equipo aparece dos veces en la lista.");
        }
        if (items.size() > MAX_LINEAS) throw new IllegalArgumentException("Máximo " + MAX_LINEAS + " equipos distintos por documento.");
        return items;
    }

    private static Map<String, String> cliente(Connection c, String dni) throws SQLException {
        if (dni == null || !dni.matches("[0-9]{8}")) throw new IllegalArgumentException("El DNI debe tener exactamente 8 dígitos.");
        var f = filas(c, "SELECT dni, nombres, apellidos, correo, telefono, direccion FROM clientes WHERE dni=?", dni);
        if (f.isEmpty()) throw new IllegalArgumentException("No hay ningún cliente con DNI " + dni + ". Regístralo primero.");
        return f.get(0);
    }

    /** Venta registrada: su id y el stock que quedó de cada equipo (para el Observer). */
    public record Venta(String id, String numero, String estado, BigDecimal total) {}

    /**
     * Registra una venta en mostrador. Todo o nada: si un equipo no tiene stock, no se
     * descuenta nada. La venta nace en PENDIENTE y es el STATE quien la confirma (pago
     * aprobado o efectivo al entregar) y, si el cliente se la lleva, la entrega.
     */
    public Venta venderEnMostrador(String vendedor, Map<String, String> f) throws SQLException {
        var items = leerItems(f.get("items"));
        Despacho.entrega(f, null);                                    // STRATEGY de envío: valida destino y dirección
        Despacho.Comprobante comprobante = Despacho.comprobante(f);
        if (MetodosPago.esQr(f.get("metodo"))) throw new IllegalArgumentException("El pago con QR solo está disponible en la tienda web.");
        MetodoPago metodo = MetodosPago.de(f.get("metodo"));          // STRATEGY: el método valida sus propios datos
        // Tarjeta en mostrador: se cobra en el POS; el sistema no recibe el número completo ni el CVV.
        String detallePago = "TARJETA".equals(metodo.clave()) ? MetodosPago.resumenPos(f) : metodo.resumen(f);
        boolean entregarAhora = "RECOJO".equals(Despacho.entrega(f, null).entrega()) && "true".equals(f.get("entregarAhora"));
        String clave = f.getOrDefault("clave", "");
        try { UUID.fromString(clave); } catch (Exception e) { throw new IllegalArgumentException("Identificador de venta no válido. Recarga la página."); }

        List<Map<String, String>> vendidos = new ArrayList<>();
        Venta venta = tienda.transaccion(c -> {
            filas(c, "SELECT usuario FROM usuarios WHERE usuario=? FOR UPDATE", vendedor);
            var previa = filas(c, "SELECT id, numero, estado, total FROM tienda_pedidos WHERE usuario=? AND clave=?", vendedor, clave);
            if (!previa.isEmpty()) return new Venta(previa.get(0).get("id"), previa.get(0).get("numero"), previa.get(0).get("estado"), new BigDecimal(previa.get(0).get("total")));
            var cli = cliente(c, f.get("dni"));
            // Las fichas que nacen del registro web no traen teléfono: el vendedor lo completa
            // al vender, solo si la ficha aún no tiene uno (nunca reemplaza uno existente).
            String telefono = cli.get("telefono");
            if (!telefono.matches("[0-9]{9}")) {
                telefono = f.getOrDefault("telefonoCliente", "").strip();
                if (!telefono.matches("[0-9]{9}")) throw new IllegalArgumentException("El cliente no tiene un teléfono de 9 dígitos en su ficha. Escríbelo en el paso 1.");
                ejecutar(c, "UPDATE clientes SET telefono=? WHERE dni=? AND telefono NOT REGEXP '^[0-9]{9}$'", telefono, cli.get("dni"));
            }
            List<Map<String, String>> lineas = new ArrayList<>();
            for (var it : items.entrySet()) {
                var l = filas(c, "SELECT l.id, l.modelo, l.precio, " + Campanas.COLUMNAS + ", COALESCE(s.unidades,0) stock FROM laptops l LEFT JOIN tienda_stock s ON s.laptop_id=l.id WHERE l.id=? FOR UPDATE", it.getKey());
                if (l.isEmpty()) throw new IllegalArgumentException("El equipo " + it.getKey() + " ya no está en el catálogo.");
                int stock = Integer.parseInt(l.get(0).get("stock"));
                if (stock < it.getValue() || ejecutar(c, "UPDATE tienda_stock SET unidades=unidades-? WHERE laptop_id=? AND unidades>=?", it.getValue(), it.getKey(), it.getValue()) != 1)
                    throw new IllegalArgumentException("Stock insuficiente para " + l.get(0).get("modelo") + ": quedan " + stock + " y pediste " + it.getValue() + ".");
                l.get(0).put("cantidad", String.valueOf(it.getValue()));
                lineas.add(l.get(0));
                vendidos.add(Map.of("id", it.getKey(), "modelo", l.get(0).get("modelo"), "stock", String.valueOf(stock - it.getValue())));
            }
            // Black Friday: el mismo precio que vería el cliente en la web (DECORATOR en Campanas).
            Campanas.aplicar(c, lineas);
            Campanas.reservar(c, lineas);
            BigDecimal subtotal = BigDecimal.ZERO, ahorro = BigDecimal.ZERO;
            for (var l : lineas) {
                BigDecimal n = new BigDecimal(l.get("cantidad"));
                subtotal = subtotal.add(new BigDecimal(l.get("precio")).multiply(n));
                ahorro = ahorro.add(new BigDecimal(l.get("precio_lista")).subtract(new BigDecimal(l.get("precio"))).multiply(n));
            }
            var despacho = Despacho.entrega(f, subtotal);                 // costo y fechas con el subtotal real
            String entrega = despacho.entrega();
            BigDecimal envio = despacho.costo();
            String id = UUID.randomUUID().toString();
            String nombre = (cli.get("nombres") + " " + cli.get("apellidos")).strip();
            // Solo si el vendedor confirma que el cliente le mostró su cuenta web, la venta se ve en esa cuenta.
            String cuentaWeb = null;
            if ("true".equals(f.get("vincularCuenta"))) {
                var cuentas = filas(c, "SELECT usuario FROM usuarios WHERE dni=? AND rol='USER'", cli.get("dni"));
                if (cuentas.isEmpty()) throw new IllegalArgumentException("Ese DNI no tiene cuenta web en GameLab. Desmarca «vincular a su cuenta web» para continuar.");
                cuentaWeb = cuentas.get(0).get("usuario");
            }
            ejecutar(c, "INSERT INTO tienda_pedidos(id,usuario,vendedor,dni,cliente_usuario,clave,metodo,metodo_detalle,subtotal,envio,total,nombre,correo,telefono,direccion,ciudad,entrega) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                id, vendedor, vendedor, cli.get("dni"), cuentaWeb, clave, metodo.clave(), detallePago, subtotal, envio, subtotal.add(envio),
                nombre.length() > 100 ? nombre.substring(0, 100) : nombre, cli.get("correo"), telefono,
                "DOMICILIO".equals(entrega) ? despacho.direccion() : "Venta en tienda (mostrador)",
                despacho.ciudad(), entrega);
            TiendaRepository.guardarLineas(c, id, lineas, ahorro);
            TiendaRepository.evento(c, id, "Venta en mostrador registrada por " + TiendaRepository.personalQue(c, vendedor) + ". Pendiente de pago con " + metodo.etiqueta() + ".");
            String numero = TiendaRepository.guardarDespacho(c, id, despacho, comprobante);

            // STATE: la venta nació en PENDIENTE; el estado concreto decide cada paso.
            PedidoTienda ctx = TiendaRepository.contexto(Map.of("estado", "PENDIENTE", "entrega", entrega, "pago", "PENDIENTE"));
            if (metodo.pagaAlRecibir()) ctx.confirmarContraEntrega(); else ctx.aprobarPago();
            if (entregarAhora) {
                ctx.avanzar(Map.of());   // Confirmado  → Preparando
                ctx.avanzar(Map.of());   // Preparando  → Listo para recoger
                ctx.avanzar(Map.of());   // Listo       → Entregado (cobra el efectivo)
            }
            TiendaRepository.guardar(c, id, ctx);
            return new Venta(id, numero, ctx.getEstado(), subtotal.add(envio).setScale(2, RoundingMode.HALF_UP));
        });
        // OBSERVER: tras el commit, igual que en la compra web.
        for (var v : vendidos) InventarioTienda.getInstance().stockActualizado(v.get("id"), v.get("modelo"), Integer.parseInt(v.get("stock")));
        System.out.printf("[venta] %s registró la venta %s por USD %s (%s)%n", vendedor, venta.numero(), venta.total(), venta.estado());
        return venta;
    }

    // =====================================================================
    //  DOCUMENTOS (BUILDER): comprobante de venta y proforma
    // =====================================================================

    private static final List<String> COLUMNAS = List.of("Equipo", "Unid.", "Precio USD", "Subtotal USD");

    /** El director: siempre los mismos pasos, sea cual sea el documento. */
    private static String construir(ReporteBuilder builder, String titulo, List<Map<String, String>> lineas, BigDecimal envio, String campana) {
        builder.iniciar(titulo, COLUMNAS);
        for (var l : lineas) {
            BigDecimal precio = new BigDecimal(l.get("precio"));
            int n = Integer.parseInt(l.get("cantidad"));
            // Línea con oferta: el modelo lleva la campaña y el precio de lista, como en una boleta real.
            String equipo = l.get("descuento") == null || "0".equals(l.get("descuento")) ? l.get("modelo")
                : l.get("modelo") + " — " + campana + " −" + l.get("descuento") + " % (precio regular USD " + new BigDecimal(l.get("precio_lista")).setScale(2, RoundingMode.HALF_UP).toPlainString() + ")";
            builder.agregarFila(List.of(equipo, String.valueOf(n), precio.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                precio.multiply(BigDecimal.valueOf(n)).setScale(2, RoundingMode.HALF_UP).toPlainString()));
        }
        if (envio != null && envio.signum() > 0) builder.agregarFila(List.of("Envío", "1", envio.toPlainString(), envio.toPlainString()));
        return builder.finalizar();
    }

    /** Comprobante (HTML imprimible) de cualquier pedido de la tienda. null si no existe. */
    public String comprobante(String id) throws SQLException {
        return tienda.transaccion(c -> {
            var p = filas(c, "SELECT p.*, COALESCE(u.nombre, p.vendedor) nombre_vendedor FROM tienda_pedidos p LEFT JOIN usuarios u ON u.usuario=p.vendedor WHERE p.id=?", id);
            if (p.isEmpty()) return null;
            var d = p.get(0);
            var lineas = filas(c, "SELECT modelo, cantidad, precio, precio_lista, descuento FROM tienda_lineas WHERE pedido_id=? ORDER BY modelo", id);
            BigDecimal ahorro = new BigDecimal(d.get("ahorro"));
            boolean factura = "FACTURA".equals(d.get("comprobante"));
            String numeroPedido = d.get("numero") == null ? d.get("id").substring(0, 8).toUpperCase() : d.get("numero");
            // Antes del pago todavía no hay boleta ni factura: se muestra la nota de pedido.
            String emitido = d.get("comprobante_numero");
            // Los pedidos antiguos conservan su boleta o factura de prueba; los nuevos llevan el comprobante de compra de GameLab.
            String tipo = emitido == null ? "NOTA DE PEDIDO" : emitido.startsWith("CP-") ? "COMPROBANTE DE COMPRA" : factura ? "FACTURA (PRUEBA)" : "BOLETA (PRUEBA)";
            String documento = factura ? "RUC " + d.get("ruc") : "DNI " + (d.get("dni") == null ? "—" : d.get("dni"));
            String entrega = "RECOJO".equals(d.get("entrega")) ? "Recojo en tienda · Av. Arequipa 2450, Lince, Lima"
                : d.get("direccion") + " · " + d.get("ciudad") + (d.get("transportista").isEmpty() ? "" : " · " + d.get("transportista") + ", guía " + d.get("seguimiento"));
            if (d.get("entrega_hasta") != null) entrega += " · Fecha estimada: " + LocalDate.parse(d.get("entrega_hasta")).format(FECHA);
            var enc = new DocumentoVentaBuilder.Encabezado(tipo, emitido == null ? numeroPedido : emitido, d.get("creado"), "",
                factura ? d.get("razon_social") : d.get("nombre"), documento,
                d.get("vendedor") == null ? "Tienda web (compra del cliente)" : d.get("nombre_vendedor") + " (" + d.get("vendedor") + ")",
                entrega,
                "Pedido " + numeroPedido + ". Pago: " + java.util.Map.of("QR", "Tarjeta (Mercado Pago)", "YAPE", "Yape", "PLIN", "Plin", "TARJETA", "Tarjeta", "TRANSFERENCIA", "Transferencia", "EFECTIVO", "Efectivo").getOrDefault(d.get("metodo"), d.get("metodo")) + " · " + d.get("metodo_detalle") + ". Estado del pedido: " + d.get("estado").replace('_', ' ') + ". "
                    + (emitido == null ? "El comprobante se emite al confirmarse el pago. " : "")
                    + (ahorro.signum() > 0 ? d.get("campana") + ": ahorro de USD " + ahorro.setScale(2, RoundingMode.HALF_UP).toPlainString() + " sobre el precio regular. " : "")
                    + "Precios finales en dólares (USD).",
                false);
            return construir(new DocumentoVentaBuilder(enc), (emitido == null ? "Pedido " + numeroPedido : emitido) + " — GameLab", lineas, new BigDecimal(d.get("envio")), d.get("campana") == null ? "Oferta" : d.get("campana"));
        });
    }

    /** Guarda una cotización con los precios de hoy. No toca el stock. Devuelve su número. */
    public long cotizar(String vendedor, Map<String, String> f) throws SQLException {
        var items = leerItems(f.get("items"));
        return tienda.transaccion(c -> {
            var cli = cliente(c, f.get("dni"));
            List<Linea> lineas = new ArrayList<>();
            List<Map<String, String>> filasCot = new ArrayList<>();
            for (var it : items.entrySet()) {
                var l = filas(c, "SELECT l.id, l.modelo, l.precio, " + Campanas.COLUMNAS + " FROM laptops l WHERE l.id=?", it.getKey());
                if (l.isEmpty()) throw new IllegalArgumentException("El equipo " + it.getKey() + " no está en el catálogo.");
                l.get(0).put("cantidad", String.valueOf(it.getValue()));
                filasCot.add(l.get(0));
            }
            Campanas.aplicar(c, filasCot);   // precio de campaña si la hay; la proforma no reserva unidades
            for (var l : filasCot)
                lineas.add(new Linea(l.get("id"), l.get("modelo"), Integer.parseInt(l.get("cantidad")), new BigDecimal(l.get("precio"))));
            BigDecimal total = lineas.stream().map(Linea::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
            long id;
            try (var st = c.prepareStatement("INSERT INTO cotizaciones (vendedor, dni, cliente, vence, total) VALUES (?,?,?,?,?)", Statement.RETURN_GENERATED_KEYS)) {
                st.setString(1, vendedor);
                st.setString(2, cli.get("dni"));
                st.setString(3, (cli.get("nombres") + " " + cli.get("apellidos")).strip());
                st.setObject(4, LocalDate.now().plusDays(VALIDEZ_COTIZACION));
                st.setBigDecimal(5, total);
                st.executeUpdate();
                try (var rs = st.getGeneratedKeys()) { rs.next(); id = rs.getLong(1); }
            }
            for (var l : filasCot) {
                boolean oferta = !"0".equals(l.get("descuento"));
                ejecutar(c, "INSERT INTO cotizacion_lineas (cotizacion_id, laptop_id, modelo, cantidad, precio, precio_lista, descuento) VALUES (?,?,?,?,?,?,?)",
                    id, l.get("id"), l.get("modelo"), l.get("cantidad"), l.get("precio"), oferta ? l.get("precio_lista") : null, oferta ? Integer.valueOf(l.get("descuento")) : null);
            }
            System.out.printf("[cotización] %s emitió la proforma %d para DNI %s (USD %s)%n", vendedor, id, cli.get("dni"), total);
            return id;
        });
    }

    public List<Map<String, String>> cotizaciones(String vendedor, boolean todas) throws SQLException {
        return tienda.transaccion(c -> todas
            ? filas(c, "SELECT id, vendedor, dni, cliente, creado, vence, total, vence>=CURDATE() vigente FROM cotizaciones ORDER BY id DESC LIMIT 50")
            : filas(c, "SELECT id, vendedor, dni, cliente, creado, vence, total, vence>=CURDATE() vigente FROM cotizaciones WHERE vendedor=? ORDER BY id DESC LIMIT 50", vendedor));
    }

    /** Proforma imprimible (HTML), construida con el mismo director que el comprobante. null si no existe. */
    public String proforma(long id) throws SQLException {
        return tienda.transaccion(c -> {
            var q = filas(c, "SELECT q.*, COALESCE(u.nombre, q.vendedor) nombre_vendedor FROM cotizaciones q LEFT JOIN usuarios u ON u.usuario=q.vendedor WHERE q.id=?", id);
            if (q.isEmpty()) return null;
            var d = q.get(0);
            var lineas = filas(c, "SELECT modelo, cantidad, precio, precio_lista, descuento FROM cotizacion_lineas WHERE cotizacion_id=? ORDER BY modelo", id);
            boolean conOferta = lineas.stream().anyMatch(l -> l.get("descuento") != null);
            var enc = new DocumentoVentaBuilder.Encabezado("PROFORMA / COTIZACIÓN", String.format("COT-%06d", id), d.get("creado"),
                LocalDate.parse(d.get("vence")).format(FECHA), d.get("cliente"), "DNI " + d.get("dni"), d.get("nombre_vendedor") + " (" + d.get("vendedor") + ")", "",
                "Precios en dólares (USD) con IGV incluido, válidos por " + VALIDEZ_COTIZACION + " días. La cotización NO reserva unidades: el stock se descuenta solo al vender."
                    + (conOferta ? " Los precios de Black Friday valen solo mientras dure la campaña y queden unidades en oferta." : ""), false);
            return construir(new DocumentoVentaBuilder(enc), "Proforma COT-" + id + " — GameLab", lineas, null, "Oferta");
        });
    }

    /** Escapa para JSON (atajo para los handlers). */
    public static String esc(String s) { return Json.esc(s); }

    /** Para el handler: el error de DNI duplicado se distingue del resto. */
    public static boolean esDuplicado(SQLException e) { return e instanceof SQLIntegrityConstraintViolationException; }
}
