package com.gamelab.server;

import com.gamelab.model.Session;
import com.gamelab.patrones.creacional.singleton.SessionManager;

import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Utilidades comunes para los handlers HTTP. */
final class Http {
    private Http() {}

    static void send(HttpExchange ex, int status, String contentType, byte[] body) throws IOException {
        ex.getResponseHeaders().set("Content-Type", contentType);
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(status, body.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(body);
        }
    }

    static void json(HttpExchange ex, int status, String json) throws IOException {
        send(ex, status, "application/json; charset=utf-8", json.getBytes(StandardCharsets.UTF_8));
    }

    static void redirect(HttpExchange ex, String location) throws IOException {
        ex.getResponseHeaders().set("Location", location);
        ex.sendResponseHeaders(302, -1);
        ex.close();
    }

    /**
     * IP del visitante. En el servidor publicado nginx atiende delante de la app, así que la
     * conexión llega desde 127.0.0.1 y la IP real viene en la cabecera X-Real-IP. Solo se
     * confía en esa cabecera si la conexión es local; desde fuera nadie puede falsificarla.
     */
    static String ipCliente(HttpExchange ex) {
        var origen = ex.getRemoteAddress().getAddress();
        String real = ex.getRequestHeaders().getFirst("X-Real-IP");
        if (origen.isLoopbackAddress() && real != null && real.matches("[0-9A-Fa-f.:]{2,45}")) return real;
        // Azure App Service: su proxy (no loopback) es el único que puede llegar a la app y agrega la IP
        // real como último valor de X-Forwarded-For (lo que mande el cliente queda antes). Solo con
        // GAMELAB_PROXY=azure; sin eso, la cabecera se ignora porque cualquiera podría inventarla.
        if (detrasDeAzure()) {
            String xff = ex.getRequestHeaders().getFirst("X-Forwarded-For");
            if (xff != null) {
                String[] partes = xff.split(",");
                String ultima = partes[partes.length - 1].strip().replaceFirst(":\\d+$", "");
                if (ultima.matches("[0-9A-Fa-f.:]{2,45}")) return ultima;
            }
        }
        return origen.getHostAddress();
    }

    static boolean detrasDeAzure() {
        return "azure".equalsIgnoreCase(System.getenv("GAMELAB_PROXY"));
    }

    /** Lee el cuerpo de un formulario application/x-www-form-urlencoded. */
    static Map<String, String> readForm(HttpExchange ex) throws IOException { return readForm(ex, 16_384); }

    /** Igual, con otro tope: las imágenes (QR de Yape, captura del voucher) llegan como data URL. */
    static Map<String, String> readForm(HttpExchange ex, int max) throws IOException {
        byte[] body = ex.getRequestBody().readNBytes(max + 1);
        if (body.length > max) throw new IllegalArgumentException("Formulario demasiado grande");
        return parseUrlEncoded(new String(body, StandardCharsets.UTF_8));
    }

    /** Parámetros de la URL: /api/laptops?marca=MSI&pagina=2 */
    static Map<String, String> query(HttpExchange ex) {
        return parseUrlEncoded(ex.getRequestURI().getRawQuery());
    }

    private static Map<String, String> parseUrlEncoded(String texto) {
        Map<String, String> map = new HashMap<>();
        if (texto == null || texto.isBlank()) return map;
        for (String pair : texto.split("&")) {
            if (pair.isBlank()) continue;
            int i = pair.indexOf('=');
            String k = URLDecoder.decode(i < 0 ? pair : pair.substring(0, i), StandardCharsets.UTF_8);
            String v = i < 0 ? "" : URLDecoder.decode(pair.substring(i + 1), StandardCharsets.UTF_8);
            map.put(k, v);
        }
        return map;
    }

    /** Lee un entero de un mapa de parámetros; devuelve null si falta o no es válido. */
    static Integer intOrNull(Map<String, String> m, String clave) {
        String v = m.get(clave);
        if (v == null || v.isBlank()) return null;
        try { return Integer.valueOf(v.trim()); } catch (NumberFormatException e) { return null; }
    }

    static int intOr(Map<String, String> m, String clave, int porDefecto) {
        Integer v = intOrNull(m, clave);
        return v == null ? porDefecto : v;
    }

    static double doubleOr(Map<String, String> m, String clave, double porDefecto) {
        String v = m.get(clave);
        if (v == null || v.isBlank()) return porDefecto;
        try { return Double.parseDouble(v.trim()); } catch (NumberFormatException e) { return porDefecto; }
    }

    static String str(Map<String, String> m, String clave, String porDefecto) {
        String v = m.get(clave);
        return (v == null || v.isBlank()) ? porDefecto : v.trim();
    }

    /** Extrae el token de sesión de la cookie. */
    static String sessionToken(HttpExchange ex) {
        List<String> cookies = ex.getRequestHeaders().get("Cookie");
        if (cookies == null) return null;
        for (String header : cookies) {
            for (String c : header.split(";")) {
                String[] kv = c.trim().split("=", 2);
                if (kv.length == 2 && kv[0].equals(SessionManager.COOKIE_NAME)) return kv[1];
            }
        }
        return null;
    }

    /** Sesión válida asociada a la petición, si existe. */
    static Optional<Session> currentSession(HttpExchange ex) {
        return SessionManager.getInstance().validate(sessionToken(ex));
    }

    static void setSessionCookie(HttpExchange ex, String token, long maxAgeSeconds) {
        ex.getResponseHeaders().add("Set-Cookie",
            SessionManager.COOKIE_NAME + "=" + token + "; Path=/; HttpOnly; SameSite=Lax; Max-Age=" + maxAgeSeconds
            + (conexionSegura(ex) ? "; Secure" : ""));
    }

    /**
     * ¿El visitante llegó por HTTPS? En el servidor, nginx termina el TLS y avisa con
     * X-Forwarded-Proto (solo se le cree si la conexión viene de loopback, igual que X-Real-IP).
     * GAMELAB_COOKIE_SEGURA=true lo fuerza. En local (http://localhost) la cookie va sin Secure.
     */
    static boolean conexionSegura(HttpExchange ex) {
        if ("true".equalsIgnoreCase(System.getenv("GAMELAB_COOKIE_SEGURA"))) return true;
        String proto = ex.getRequestHeaders().getFirst("X-Forwarded-Proto");
        return ex.getRemoteAddress().getAddress().isLoopbackAddress() && "https".equalsIgnoreCase(proto);
    }
}
