package com.gamelab.server;

import com.gamelab.model.Json;
import com.gamelab.model.Session;
import com.gamelab.tienda.TiendaRepository;
import com.gamelab.tienda.VentasRepository;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;

/**
 * Puesto de trabajo del personal de tienda. En App.java toda la ruta va envuelta en
 * ConRol(…, "ADMIN", "VENDEDOR"); editar o borrar clientes lleva además
 * ConRol.enMetodos(PUT, DELETE → "ADMIN").
 *
 *   GET  /api/ventas/resumen                       → tarjetas del inicio
 *   GET  /api/ventas/pedidos?estado&desde&hasta&q&mias&origen
 *   GET  /api/ventas/clientes?q=                   → búsqueda por DNI o nombre
 *   GET  /api/ventas/cliente?dni=                  → ficha + compras + cotizaciones
 *   POST /api/ventas/clientes                      → alta de cliente (DNI verificado)
 *   POST /api/ventas/clientes/dni                  → verificar un DNI (RENIEC o SIMULACIÓN)
 *   POST /api/ventas/mostrador                     → venta en mostrador
 *   GET  /api/ventas/comprobante?id=               → comprobante HTML (Builder)
 *   GET  /api/ventas/cotizaciones                  → cotizaciones emitidas
 *   POST /api/ventas/cotizaciones                  → nueva cotización (no descuenta stock)
 *   GET  /api/ventas/proforma?id=                  → proforma HTML (Builder)
 */
public final class VentasHandler implements HttpHandler {

    private final VentasRepository ventas = VentasRepository.getInstance();

    @Override
    public void handle(HttpExchange ex) throws IOException {
        Session sesion = Http.currentSession(ex).orElse(null);
        if (sesion == null) { Http.json(ex, 401, Json.error("Debes iniciar sesión")); return; }
        String u = sesion.user().username(), path = ex.getRequestURI().getPath(), m = ex.getRequestMethod();
        boolean admin = "ADMIN".equals(sesion.user().role());
        try {
            if (!"GET".equals(m)) {
                // Mismo freno que la tienda: solo formularios del propio sitio.
                String origin = ex.getRequestHeaders().getFirst("Origin"), host = ex.getRequestHeaders().getFirst("Host");
                if (origin != null && !origin.equals("http://" + host) && !origin.equals("https://" + host)) { Http.json(ex, 403, Json.error("Origen no permitido")); return; }
            }
            switch (m + " " + path) {
                case "GET /api/ventas/resumen" -> Http.json(ex, 200, ventas.resumen(u));
                case "GET /api/ventas/pedidos" -> Http.json(ex, 200, "{\"ok\":true,\"items\":" + TiendaRepository.json(ventas.pedidos(Http.query(ex), u)) + "}");
                case "GET /api/ventas/clientes" -> Http.json(ex, 200, "{\"ok\":true,\"items\":" + TiendaRepository.json(ventas.buscarClientes(Http.query(ex).get("q"))) + "}");
                case "GET /api/ventas/cliente" -> {
                    String ficha = ventas.ficha(Http.query(ex).getOrDefault("dni", ""));
                    if (ficha == null) Http.json(ex, 404, Json.error("No hay ningún cliente con ese DNI. Puedes registrarlo."));
                    else Http.json(ex, 200, ficha);
                }
                case "POST /api/ventas/clientes" -> {
                    var nuevo = ventas.crearCliente(Http.readForm(ex));
                    System.out.printf("[clientes] %s registró el cliente %d (DNI verificado por %s)%n", u, nuevo.id(), nuevo.fuente());
                    Http.json(ex, 201, "{\"ok\":true,\"id\":" + nuevo.id() + ",\"fuente\":\"" + Json.esc(nuevo.fuente()) + "\",\"simulada\":" + nuevo.simulada() + "}");
                }
                case "POST /api/ventas/clientes/dni" -> DniHandler.consultar(ex);
                case "POST /api/ventas/mostrador" -> {
                    var v = ventas.venderEnMostrador(u, Http.readForm(ex));
                    Http.json(ex, 201, "{\"ok\":true,\"id\":\"" + v.id() + "\",\"numero\":\"" + v.numero() + "\",\"estado\":\"" + v.estado() + "\",\"total\":\"" + v.total() + "\"}");
                }
                case "GET /api/ventas/comprobante" -> html(ex, ventas.comprobante(Http.query(ex).getOrDefault("id", "")), "Pedido no encontrado");
                case "GET /api/ventas/cotizaciones" -> Http.json(ex, 200, "{\"ok\":true,\"items\":" + TiendaRepository.json(ventas.cotizaciones(u, admin)) + "}");
                case "POST /api/ventas/cotizaciones" -> Http.json(ex, 201, "{\"ok\":true,\"id\":" + ventas.cotizar(u, Http.readForm(ex)) + "}");
                case "GET /api/ventas/proforma" -> {
                    long id;
                    try { id = Long.parseLong(Http.query(ex).getOrDefault("id", "")); } catch (NumberFormatException e) { Http.json(ex, 400, Json.error("Número de cotización no válido")); return; }
                    html(ex, ventas.proforma(id), "Cotización no encontrada");
                }
                default -> {
                    if (path.startsWith("/api/ventas/clientes/") && ("PUT".equals(m) || "DELETE".equals(m))) {
                        // Solo llega el ADMIN (ConRol.enMetodos ya frenó al vendedor con 403).
                        Http.json(ex, 405, Json.error("Edita o borra clientes desde la sección Clientes del administrador."));
                        return;
                    }
                    Http.json(ex, 404, Json.error("Ruta no encontrada"));
                }
            }
        } catch (IllegalArgumentException e) {
            Http.json(ex, 400, Json.error(e.getMessage()));
        } catch (SQLException e) {
            if (VentasRepository.esDuplicado(e)) Http.json(ex, 409, Json.error("Ya existe un cliente con ese DNI. Búscalo en la lista."));
            else { System.err.println("[ventas] " + e.getMessage()); Http.json(ex, 500, Json.error("No se pudo completar la operación. Vuelve a intentarlo.")); }
        } catch (Exception e) {
            System.err.println("[ventas] " + e);
            Http.json(ex, 500, Json.error("No se pudo completar la operación. Vuelve a intentarlo."));
        }
    }

    private static void html(HttpExchange ex, String documento, String noEncontrado) throws IOException {
        if (documento == null) { Http.send(ex, 404, "text/plain; charset=utf-8", noEncontrado.getBytes(StandardCharsets.UTF_8)); return; }
        ex.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        Http.send(ex, 200, "text/html; charset=utf-8", documento.getBytes(StandardCharsets.UTF_8));
    }
}
