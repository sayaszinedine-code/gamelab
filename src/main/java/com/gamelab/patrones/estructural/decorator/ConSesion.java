package com.gamelab.patrones.estructural.decorator;

import com.gamelab.model.Session;
import com.gamelab.patrones.creacional.singleton.SessionManager;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

/**
 * DECORATOR concreto: no deja pasar la petición si no hay una sesión válida.
 *
 * Si la hay, la deja disponible en el atributo "sesion" del intercambio para que
 * el manejador decorado no tenga que volver a buscarla. Así la comprobación vive
 * en UN solo sitio en vez de repetirse en cada handler.
 */
public class ConSesion extends ManejadorDecorador {

    /** Nombre del atributo donde viaja la sesión hacia el manejador decorado. */
    public static final String ATRIBUTO = "sesion";

    public ConSesion(HttpHandler envuelto) {
        super(envuelto);
    }

    @Override
    public void handle(HttpExchange ex) throws IOException {
        Optional<Session> sesion = SessionManager.getInstance().validate(token(ex));
        if (sesion.isEmpty()) {
            byte[] cuerpo = "{\"ok\":false,\"error\":\"Debes iniciar sesión\"}".getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            ex.sendResponseHeaders(401, cuerpo.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(cuerpo);
            }
            return;
        }
        ex.setAttribute(ATRIBUTO, sesion.get());
        delegar(ex);
    }

    private static String token(HttpExchange ex) {
        List<String> cookies = ex.getRequestHeaders().get("Cookie");
        if (cookies == null) return null;
        for (String cabecera : cookies) {
            for (String c : cabecera.split(";")) {
                String[] kv = c.trim().split("=", 2);
                if (kv.length == 2 && kv[0].equals(SessionManager.COOKIE_NAME)) return kv[1];
            }
        }
        return null;
    }
}
