package com.gamelab.patrones.comportamiento.strategy;

import com.gamelab.model.Json;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;

/**
 * STRATEGY concreta: consulta autorizada a RENIEC a través de Decolecta.
 *
 * Recibe el token y la URL ya leídos (config/reniec.properties o variables de entorno);
 * no los guarda en ningún otro sitio. Si el servicio no responde lanza IOException y el
 * cliente pasa a la verificación simulada.
 */
public final class VerificacionReniec implements VerificadorDni {

    public static final String FUENTE = "RENIEC/Decolecta";
    private static final HttpClient CLIENTE = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NEVER).build();

    private final String endpoint;
    private final String token;

    public VerificacionReniec(String endpoint, String token) {
        URI uri = URI.create(endpoint);
        if (!"https".equals(uri.getScheme()) || uri.getRawQuery() != null || uri.getFragment() != null || uri.getUserInfo() != null)
            throw new IllegalArgumentException("Configuración de proveedor inválida");
        this.endpoint = endpoint;
        this.token = token;
    }

    @Override public String fuente() { return FUENTE; }
    @Override public boolean simulada() { return false; }

    @Override
    public Optional<Persona> verificar(String dni) throws IOException, InterruptedException {
        var pedido = HttpRequest.newBuilder(URI.create(endpoint + "?numero=" + dni)).timeout(Duration.ofSeconds(12))
            .header("Accept", "application/json").header("Authorization", "Bearer " + token).GET().build();
        var respuesta = CLIENTE.send(pedido, HttpResponse.BodyHandlers.ofString());
        if (respuesta.statusCode() == 404) return Optional.empty();
        if (respuesta.statusCode() != 200) throw new IOException("El proveedor respondió " + respuesta.statusCode());
        if (respuesta.body().length() > 16384 || !respuesta.headers().firstValue("Content-Type").orElse("").contains("application/json"))
            throw new IOException("Respuesta inesperada del proveedor");
        if (!(Json.parse(respuesta.body()) instanceof Map<?, ?> d)) throw new IOException("Respuesta inesperada del proveedor");
        String nombres = texto(d, "first_name", "nombres");
        if (nombres.isEmpty()) return Optional.empty();
        return Optional.of(new Persona(dni, nombres, texto(d, "first_last_name", "apellidoPaterno"), texto(d, "second_last_name", "apellidoMaterno")));
    }

    /** Decolecta usa claves en inglés; otros proveedores, en español. */
    private static String texto(Map<?, ?> d, String clave, String alternativa) {
        Object v = d.get(clave);
        if (v == null) v = d.get(alternativa);
        return v instanceof String s ? s.strip() : "";
    }
}
