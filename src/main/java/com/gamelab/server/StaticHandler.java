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

    private static final Map<String, String> MIME = Map.of(
        "html", "text/html; charset=utf-8",
        "css",  "text/css; charset=utf-8",
        "js",   "application/javascript; charset=utf-8",
        "json", "application/json; charset=utf-8",
        "svg",  "image/svg+xml",
        "png",  "image/png",
        "jpg",  "image/jpeg",
        "jpeg", "image/jpeg",
        "webp", "image/webp",
        "ico",  "image/x-icon"
    );

    @Override
    public void handle(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        if (path.equals("/")) path = "/index.html";
        if (path.contains("..")) { Http.send(ex, 400, "text/plain", "Ruta inválida".getBytes()); return; }

        boolean login = path.equals("/login.html") || path.equals("/admin-login.html") || path.equals("/vendedor-login.html");
        boolean publico = login || path.equals("/pago-qr.html") || path.startsWith("/css/") || path.startsWith("/js/") || path.startsWith("/img/");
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
            Http.send(ex, 200, MIME.getOrDefault(ext, "application/octet-stream"), in.readAllBytes());
        }
    }
}
