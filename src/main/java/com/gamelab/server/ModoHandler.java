package com.gamelab.server;

import com.gamelab.ModoPrueba;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;

/** GET /api/modo → {"prueba":true|false}. Público: solo dice si se muestran los avisos de la exposición. */
public final class ModoHandler implements HttpHandler {
    @Override
    public void handle(HttpExchange ex) throws IOException {
        if (!"GET".equals(ex.getRequestMethod())) { Http.json(ex, 405, "{\"ok\":false}"); return; }
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        Http.json(ex, 200, "{\"prueba\":" + ModoPrueba.activo() + "}");
    }
}
