package com.gamelab.server;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;

/**
 * Sirve los archivos de src/main/resources/static.
 * Todo excepto /login.html y sus recursos exige sesión: sin login, redirige a /login.html.
 */
public class StaticHandler implements HttpHandler {

    private static final Map<String, String> MIME = Map.ofEntries(
        Map.entry("html", "text/html; charset=utf-8"),
        Map.entry("css",  "text/css; charset=utf-8"),
        Map.entry("js",   "application/javascript; charset=utf-8"),
        Map.entry("json", "application/json; charset=utf-8"),
        Map.entry("webmanifest", "application/manifest+json; charset=utf-8"),
        Map.entry("svg",  "image/svg+xml"),
        Map.entry("png",  "image/png"),
        Map.entry("jpg",  "image/jpeg"),
        Map.entry("jpeg", "image/jpeg"),
        Map.entry("webp", "image/webp"),
        Map.entry("ico",  "image/x-icon")
    );

    static final String CSP = String.join("; ",
        "default-src 'self'",
        "script-src 'self'",
        "style-src 'self' 'unsafe-inline' https://fonts.googleapis.com",
        "font-src 'self' https://fonts.gstatic.com",
        "img-src 'self' data: blob: https:",
        "connect-src 'self'",
        "object-src 'none'",
        "base-uri 'self'",
        "form-action 'self'",
        "frame-ancestors 'none'");

    @Override
    public void handle(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        if (path.equals("/")) path = "/index.html";
        if (path.contains("..")) { Http.send(ex, 400, "text/plain", "Ruta inválida".getBytes()); return; }

        boolean login = path.equals("/login.html") || path.equals("/admin-login.html") || path.equals("/vendedor-login.html");
        // La app instalable (PWA y APK) necesita el manifiesto, el service worker y la página sin conexión sin sesión.
        boolean pwa = path.equals("/manifest.webmanifest") || path.equals("/sw.js") || path.equals("/offline.html");
        boolean publico = login || pwa || path.equals("/pago-qr.html") || path.startsWith("/css/") || path.startsWith("/js/") || path.startsWith("/img/");
        String rol = Http.currentSession(ex).map(s -> s.user().role()).orElse(null);
        boolean autenticado = rol != null;
        boolean vendedor = "VENDEDOR".equals(rol);

        // Páginas protegidas → al login. Login con sesión ya iniciada → al comparador.
        if (!publico && !autenticado) { Http.redirect(ex, "/login.html"); return; }
        if (login && autenticado) { Http.redirect(ex, vendedor ? "/vendedor.html" : "/"); return; }
        // El vendedor tiene su propia página; las demás vistas (cliente y admin) no son para él, y al revés.
        if (vendedor && (path.equals("/index.html") || path.equals("/tienda.html"))) { Http.redirect(ex, "/vendedor.html"); return; }
        if (autenticado && !vendedor && path.equals("/vendedor.html")) { Http.redirect(ex, "/"); return; }

        try (InputStream in = StaticHandler.class.getResourceAsStream("/static" + path)) {
            if (in == null) { Http.send(ex, 404, "text/plain; charset=utf-8", "404 - No encontrado".getBytes()); return; }
            String ext = path.substring(path.lastIndexOf('.') + 1);
            var h = ex.getResponseHeaders();
            h.set("X-Content-Type-Options", "nosniff");
            if (ext.equals("html")) {
                // Solo scripts propios (nada inline ni de terceros): un XSS no podría cargar código ajeno.
                // Las fotos de los fabricantes vienen de muchos dominios: imágenes por https.
                h.set("Content-Security-Policy", CSP);
                h.set("X-Frame-Options", "DENY");
                h.set("Referrer-Policy", "strict-origin-when-cross-origin");
            }
            Http.send(ex, 200, MIME.getOrDefault(ext, "application/octet-stream"), in.readAllBytes());
        }
    }
}
