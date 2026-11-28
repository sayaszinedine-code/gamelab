package com.gamelab.patrones.estructural.adapter;

import com.gamelab.model.Json;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * ADAPTER — adapta la API REST de Mercado Pago (Checkout Pro) a ProveedorQr.
 *
 *   crear()     → POST /checkout/preferences   (devuelve el enlace de pago que va en el QR)
 *   consultar() → GET  /v1/payments/search     (busca pagos con external_reference = id del pedido)
 *
 * Traduce los estados de Mercado Pago ("approved", "rejected", "in_process"…) a los
 * tres que entiende la tienda. Solo debe usarse con credenciales de PRUEBA.
 */
public final class MercadoPagoAdapter implements ProveedorQr {

    private static final String API = "https://api.mercadopago.com";
    private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NEVER).build();
    private final String accessToken;

    public MercadoPagoAdapter(String accessToken) { this.accessToken = accessToken; }

    @Override public String nombre() { return accessToken.startsWith("TEST-") ? "Mercado Pago (modo de prueba)" : "Mercado Pago"; }
    @Override public boolean esPasarela() { return true; }
    /** Las credenciales TEST- cobran en el sandbox: no mueven dinero real. */
    public boolean esPrueba() { return accessToken.startsWith("TEST-"); }

    @Override
    public Cobro crear(String pedidoId, String descripcion, BigDecimal montoSoles, String urlBase) throws IOException {
        String retorno = urlBase + "/pago-retorno.html?pedido=" + URLEncoder.encode(pedidoId, StandardCharsets.UTF_8);
        String cuerpo = "{\"items\":[{\"id\":\"" + Json.esc(pedidoId) + "\",\"title\":\"" + Json.esc(descripcion)
            + "\",\"quantity\":1,\"currency_id\":\"PEN\",\"unit_price\":" + montoSoles.toPlainString() + "}],"
            + "\"external_reference\":\"" + Json.esc(pedidoId) + "\",\"statement_descriptor\":\"GAMELAB\","
            // Al terminar en Mercado Pago, el cliente vuelve a su pedido (pago-retorno.html lo redirige).
            + "\"back_urls\":{\"success\":\"" + Json.esc(retorno) + "\",\"failure\":\"" + Json.esc(retorno) + "\",\"pending\":\"" + Json.esc(retorno) + "\"}"
            + (urlBase.startsWith("https://") ? ",\"auto_return\":\"approved\"" : "") + "}";
        var peticion = base("/checkout/preferences").header("Content-Type", "application/json")
            .header("X-Idempotency-Key", pedidoId + "-" + montoSoles.toPlainString())
            .POST(HttpRequest.BodyPublishers.ofString(cuerpo)).build();
        Map<?, ?> r = enviar(peticion);
        // Las credenciales TEST- usan el checkout de sandbox; las de un usuario de prueba, el normal.
        Object enlace = accessToken.startsWith("TEST-") ? r.get("sandbox_init_point") : r.get("init_point");
        if (!(enlace instanceof String url) || !url.startsWith("https://")) throw new IOException("Mercado Pago no devolvió un enlace de pago");
        return new Cobro(pedidoId, String.valueOf(r.get("id")), url, montoSoles, java.time.Instant.now());
    }

    @Override
    public Resultado consultar(Cobro cobro) throws IOException {
        var peticion = base("/v1/payments/search?sort=date_created&criteria=desc&external_reference="
            + URLEncoder.encode(cobro.pedidoId(), StandardCharsets.UTF_8)).GET().build();
        Object resultados = enviar(peticion).get("results");
        if (!(resultados instanceof List<?> pagos)) return Resultado.PENDIENTE;
        Resultado ultimo = Resultado.PENDIENTE;
        for (Object o : pagos) {
            if (!(o instanceof Map<?, ?> pago)) continue;
            String estado = String.valueOf(pago.get("status"));
            String operacion = pago.get("id") instanceof Double d ? String.valueOf(d.longValue()) : String.valueOf(pago.get("id"));
            // Se aprueba solo si Mercado Pago cobró el monto completo del pedido en soles.
            if ("approved".equals(estado) && "PEN".equals(pago.get("currency_id")) && pago.get("transaction_amount") instanceof Double monto
                && BigDecimal.valueOf(monto).compareTo(cobro.monto()) >= 0) return new Resultado(Estado.APROBADO, operacion);
            // Un rechazo anterior a este QR ya se registró: no se vuelve a contar.
            if (ultimo == Resultado.PENDIENTE && ("rejected".equals(estado) || "cancelled".equals(estado)) && posterior(pago.get("date_created"), cobro.creado()))
                ultimo = new Resultado(Estado.RECHAZADO, operacion);
        }
        return ultimo;
    }

    private static boolean posterior(Object fecha, java.time.Instant desde) {
        try { return !java.time.OffsetDateTime.parse(String.valueOf(fecha)).toInstant().isBefore(desde.minusSeconds(5)); }
        catch (java.time.format.DateTimeParseException e) { return false; }
    }

    private HttpRequest.Builder base(String ruta) {
        return HttpRequest.newBuilder(URI.create(API + ruta)).timeout(Duration.ofSeconds(12))
            .header("Accept", "application/json").header("Authorization", "Bearer " + accessToken);
    }

    private static Map<?, ?> enviar(HttpRequest peticion) throws IOException {
        try {
            var respuesta = CLIENT.send(peticion, HttpResponse.BodyHandlers.ofString());
            int codigo = respuesta.statusCode();
            if (codigo == 401 || codigo == 403) throw new IOException("Mercado Pago rechazó el Access Token. Revisa config/pagos.properties.");
            if (codigo < 200 || codigo >= 300) throw new IOException("Mercado Pago respondió con el código " + codigo);
            if (respuesta.body().length() > 1_000_000 || !(Json.parse(respuesta.body()) instanceof Map<?, ?> mapa)) throw new IOException("Respuesta inesperada de Mercado Pago");
            return mapa;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Consulta a Mercado Pago interrumpida");
        } catch (RuntimeException e) {
            throw new IOException("Respuesta inesperada de Mercado Pago");
        }
    }
}
