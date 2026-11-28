package com.gamelab.server;

import com.gamelab.model.Json;
import com.gamelab.model.Session;
import com.gamelab.patrones.creacional.singleton.GeneradorDniSintetico;
import com.gamelab.tienda.TiendaRepository;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;

/**
 * Generador de DNI SINTÉTICOS (ficticios, de prueba). En App.java va envuelto en
 * ConRol(…, "ADMIN", "VENDEDOR").
 *
 *   POST /api/dni-sintetico           → genera, comprueba que no se repita e inserta
 *   GET  /api/dni-sintetico?dni=      → SELECT de esa fila (demuestra que está en la BD)
 *   GET  /api/dni-sintetico           → últimos generados
 */
public final class DniSinteticoHandler implements HttpHandler {

    private final GeneradorDniSintetico generador = GeneradorDniSintetico.getInstance();

    @Override
    public void handle(HttpExchange ex) throws IOException {
        Session sesion = Http.currentSession(ex).orElse(null);
        if (sesion == null) { Http.json(ex, 401, Json.error("Debes iniciar sesión")); return; }
        if (!"/api/dni-sintetico".equals(ex.getRequestURI().getPath())) { Http.json(ex, 404, Json.error("Ruta no encontrada")); return; }
        try {
            switch (ex.getRequestMethod()) {
                case "POST" -> {
                    var g = generador.generar(sesion.user().username());
                    Http.json(ex, 201, "{\"ok\":true,\"dni\":\"" + g.dni() + "\",\"sorteos\":" + g.sorteos()
                        + ",\"mensaje\":\"Insertado en la BD (tabla dni_sinteticos). DNI FICTICIO, solo para pruebas.\"}");
                }
                case "GET" -> {
                    String dni = Http.query(ex).get("dni");
                    if (dni == null) {
                        Http.json(ex, 200, "{\"ok\":true,\"total\":" + generador.total() + ",\"items\":" + TiendaRepository.json(generador.ultimos(15)) + "}");
                        return;
                    }
                    if (!dni.matches("[0-9]{8}")) { Http.json(ex, 400, Json.error("El DNI debe tener 8 dígitos")); return; }
                    var fila = generador.consultar(dni);
                    if (fila.isEmpty()) Http.json(ex, 404, Json.error("Ese DNI no está en dni_sinteticos."));
                    else Http.json(ex, 200, "{\"ok\":true,\"sql\":\"SELECT dni, creado, creado_por, usado_en FROM dni_sinteticos WHERE dni='" + dni + "'\",\"fila\":" + TiendaRepository.json(fila.get()) + "}");
                }
                default -> Http.json(ex, 405, Json.error("Método no permitido"));
            }
        } catch (Exception e) {
            System.err.println("[DNI sintético] " + e.getMessage());
            Http.json(ex, 500, Json.error("No se pudo generar o consultar el DNI de prueba."));
        }
    }
}
