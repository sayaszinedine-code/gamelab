package com.gamelab.tienda;

import com.gamelab.model.Json;
import com.gamelab.patrones.estructural.adapter.MercadoPagoAdapter;
import com.gamelab.patrones.estructural.adapter.ProveedorQr;
import com.gamelab.patrones.estructural.adapter.QrLocalAdapter;
import com.gamelab.patrones.comportamiento.strategy.MetodosPago;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cliente del ADAPTER: crea y consulta cobros con QR sin saber qué pasarela hay detrás.
 *
 * Con Access Token de Mercado Pago en config/pagos.properties (o MP_ACCESS_TOKEN) usa
 * MercadoPagoAdapter; sin credenciales, o si Mercado Pago no responde, usa QrLocalAdapter.
 */
public final class PagosQr {

    private static final PagosQr INSTANCE = new PagosQr();
    public static PagosQr getInstance() { return INSTANCE; }
    private PagosQr() {}

    /** QR en pantalla, por pedido. Si el servidor se reinicia, el cliente genera otro QR. */
    private record Sesion(String usuario, ProveedorQr proveedor, ProveedorQr.Cobro cobro) {}
    private final Map<String, Sesion> sesiones = new ConcurrentHashMap<>();

    // Se lee en cada cobro: guardar un token nuevo no requiere reiniciar el servidor.
    private static Properties config() throws IOException {
        Properties config = new Properties();
        Path archivo = Path.of(System.getProperty("pagos.config", "config/pagos.properties"));
        if (Files.exists(archivo)) {
            try (var reader = Files.newBufferedReader(archivo)) { config.load(reader); }
        }
        return config;
    }

    private static String valor(String entorno, Properties config, String clave, String defecto) {
        String v = System.getenv(entorno);
        if (v == null || v.isBlank()) v = config.getProperty(clave, defecto);
        return v.strip();
    }

    /** ¿Hay Mercado Pago con un Access Token de producción? (los TEST- no cobran dinero real) */
    public boolean pasarelaReal() {
        try {
            String token = valor("MP_ACCESS_TOKEN", config(), "mercadopago.accessToken", "");
            return !token.isEmpty() && !token.startsWith("TEST-");
        } catch (IOException e) {
            return false;
        }
    }

    public String crear(String pedidoId, String usuario, String host) throws SQLException, IOException {
        var pedido = TiendaRepository.getInstance().datosCobro(pedidoId, usuario);
        if (!MetodosPago.esQr(pedido.get("metodo"))) throw new IllegalArgumentException("Este pedido no se paga con QR");
        if (!"true".equals(pedido.get("admitePago"))) throw new IllegalArgumentException("Este pedido ya no admite pagos");

        Properties config = config();
        BigDecimal tipoCambio;
        // El tipo de cambio que fija el dueño en «Cobros Yape» vale para toda la tienda (Yape y tarjeta).
        String tcTienda = CobroYape.getInstance().tipoCambio();
        try { tipoCambio = new BigDecimal(tcTienda != null ? tcTienda : valor("MP_TIPO_CAMBIO", config, "mercadopago.tipoCambio", "3.75")); }
        catch (NumberFormatException e) { throw new IllegalArgumentException("Revisa mercadopago.tipoCambio en config/pagos.properties"); }
        BigDecimal soles = new BigDecimal(pedido.get("total")).multiply(tipoCambio).setScale(2, RoundingMode.HALF_UP);
        String numero = pedido.get("numero");
        String descripcion = "GameLab · Pedido " + (numero != null ? numero : pedidoId.substring(0, 8).toUpperCase());

        // El celular debe poder abrir el enlace del QR local: por defecto, la misma dirección del navegador.
        String urlBase = valor("QR_URL_PUBLICA", config, "qr.urlPublica", "");
        if (!urlBase.matches("https?://[A-Za-z0-9.:\\[\\]-]+")) {
            if (host == null || !host.matches("[A-Za-z0-9.:\\[\\]-]+")) throw new IllegalArgumentException("Dirección del servidor inválida");
            urlBase = "http://" + host;
        }

        String token = valor("MP_ACCESS_TOKEN", config, "mercadopago.accessToken", "");
        // Producción: sin Mercado Pago real no hay pago con QR (el QR local lo aprobaría el propio cliente).
        boolean simulados = ModoPagos.simulados();
        if (!simulados && (token.isEmpty() || token.startsWith("TEST-")))
            throw new IllegalArgumentException("El pago con tarjeta no está disponible por ahora. Elige otro método.");
        ProveedorQr proveedor = token.isEmpty() ? QrLocalAdapter.getInstance() : new MercadoPagoAdapter(token);
        String aviso = token.isEmpty() ? "Sin credenciales de Mercado Pago: se usa el QR local de prueba." : "";
        ProveedorQr.Cobro cobro;
        try {
            cobro = proveedor.crear(pedidoId, descripcion, soles, urlBase);
        } catch (IOException e) {
            if (!simulados) throw new IllegalArgumentException("Mercado Pago no responde en este momento. Inténtalo en unos minutos.");
            proveedor = QrLocalAdapter.getInstance();
            aviso = e.getMessage() + " Se usa el QR local de prueba.";
            cobro = proveedor.crear(pedidoId, descripcion, soles, urlBase);
        }
        sesiones.put(pedidoId, new Sesion(usuario, proveedor, cobro));
        return "{\"ok\":true,\"proveedor\":\"" + Json.esc(proveedor.nombre()) + "\",\"pasarela\":" + proveedor.esPasarela()
            + ",\"enlace\":\"" + Json.esc(cobro.enlace()) + "\",\"monto\":\"" + soles.toPlainString()
            + "\",\"tipoCambio\":\"" + tipoCambio.toPlainString() + "\",\"aviso\":\"" + Json.esc(aviso) + "\"}";
    }

    /** Para la página «Cobros» del admin: SIN_CONFIGURAR, PRUEBA (TEST-) o PRODUCCION. Nunca devuelve el token. */
    public String estadoPasarela() throws IOException {
        String token = valor("MP_ACCESS_TOKEN", config(), "mercadopago.accessToken", "");
        return "{\"mercadoPago\":\"" + (token.isEmpty() ? "SIN_CONFIGURAR" : token.startsWith("TEST-") ? "PRUEBA" : "PRODUCCION") + "\"}";
    }

    public String consultar(String pedidoId, String usuario) throws SQLException {
        Sesion sesion = sesiones.get(pedidoId);
        if (sesion == null || !sesion.usuario().equals(usuario)) {
            // Otra pestaña ya registró el resultado, o el QR se perdió al reiniciar el servidor.
            var pedido = TiendaRepository.getInstance().datosCobro(pedidoId, usuario);
            return estado(switch (pedido.get("pago")) { case "PENDIENTE" -> "SIN_QR"; case "APROBADO_PRUEBA", "APROBADO" -> "APROBADO"; default -> "CERRADO"; });
        }
        synchronized (sesion) {
            if (sesiones.get(pedidoId) != sesion) return consultar(pedidoId, usuario);
            ProveedorQr.Resultado r;
            try { r = sesion.proveedor().consultar(sesion.cobro()); }
            catch (IOException e) { return estado("PENDIENTE"); }// Sin conexión: se vuelve a consultar en unos segundos.
            if (r.estado() == ProveedorQr.Estado.PENDIENTE) return estado("PENDIENTE");
            boolean aprobado = r.estado() == ProveedorQr.Estado.APROBADO;
            String op = r.operacion().length() > 4 ? r.operacion().substring(r.operacion().length() - 4) : r.operacion();
            String quien = sesion.proveedor().esPasarela() ? "Mercado Pago" : "QR local";
            boolean real = sesion.proveedor() instanceof com.gamelab.patrones.estructural.adapter.MercadoPagoAdapter mp && !mp.esPrueba();
            TiendaRepository.getInstance().pagarQr(pedidoId, usuario, aprobado,
                (aprobado ? "Pago aprobado por " : "Pago rechazado por ") + sesion.proveedor().nombre()
                    + " · S/ " + sesion.cobro().monto().toPlainString() + (op.isEmpty() ? "" : " · operación ••" + op) + ".",
                quien + " · S/ " + sesion.cobro().monto().toPlainString() + (op.isEmpty() ? "" : " · operación ••" + op), real);
            sesiones.remove(pedidoId, sesion);
            return estado(aprobado ? "APROBADO" : "RECHAZADO");
        }
    }

    private static String estado(String e) { return "{\"ok\":true,\"estado\":\"" + e + "\"}"; }
}
