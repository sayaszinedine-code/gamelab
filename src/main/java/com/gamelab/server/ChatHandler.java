package com.gamelab.server;

import com.gamelab.model.Json;
import com.gamelab.model.Laptop;
import com.gamelab.patrones.comportamiento.chain.AsistenteGameLab;
import com.gamelab.patrones.comportamiento.chain.ProductoChat;
import com.gamelab.patrones.creacional.singleton.LaptopRepository;
import com.gamelab.tienda.TiendaRepository;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * POST /api/chat  (mensaje=…)  →  {"intencion","texto","enlaces","sugerencias","laptops"}
 * POST /api/chat/olvidar        →  la IA olvida la conversación de este cliente (botón ↺)
 *
 * Chatbot de la mascota, solo para clientes (ConRol "USER" en App). El motor es la cadena
 * de AsistenteGameLab (Chain of Responsibility); aquí solo se le dan los datos reales:
 * el catálogo con precio de campaña y stock, los pedidos del propio cliente y la IA
 * (ChatIAAdapter: Groq o DeepSeek, activo solo si hay clave en config/ia.properties).
 */
public final class ChatHandler implements HttpHandler {

    private static final long VIGENCIA_MS = 60_000;
    private volatile List<ProductoChat> cache = List.of();
    private volatile long leido = 0;

    private final AsistenteGameLab asistente = new AsistenteGameLab(this::catalogo, ChatHandler::pedidosDe,
        new com.gamelab.patrones.estructural.adapter.ChatIAAdapter(), com.gamelab.patrones.comportamiento.chain.LimiteIA.porDefecto());

    @Override public void handle(HttpExchange ex) throws IOException {
        var sesion = Http.currentSession(ex).orElse(null);
        if (sesion == null) { Http.json(ex, 401, Json.error("Inicia sesión")); return; }
        if (!"USER".equals(sesion.user().role())) { Http.json(ex, 403, Json.error("El asistente es para clientes")); return; }
        if (!"POST".equals(ex.getRequestMethod())) { Http.json(ex, 405, Json.error("Usa POST")); return; }
        try {
            if ("/api/chat/olvidar".equals(ex.getRequestURI().getPath())) {
                asistente.olvidar(sesion.user().username());
                Http.json(ex, 200, "{\"ok\":true}");
                return;
            }
            if (!"/api/chat".equals(ex.getRequestURI().getPath())) { Http.json(ex, 404, Json.error("Ruta no encontrada")); return; }
            String mensaje = Http.readForm(ex, 2_048).getOrDefault("mensaje", "");
            Http.json(ex, 200, asistente.responder(mensaje, sesion.user().username()).toJson());
        } catch (RuntimeException e) {
            Http.json(ex, 500, Json.error("El asistente no pudo responder ahora. Inténtalo de nuevo."));
        }
    }

    /** Catálogo de la tienda (precio con campaña y stock) unido a las especificaciones; se relee cada minuto. */
    private List<ProductoChat> catalogo() {
        if (System.currentTimeMillis() - leido < VIGENCIA_MS) return cache;
        try {
            List<Map<String, String>> tienda = TiendaRepository.getInstance().catalogo();
            Map<String, Laptop> specs = new java.util.HashMap<>();
            for (Laptop l : LaptopRepository.getInstance().findByIds(tienda.stream().map(f -> f.get("id")).toList())) specs.put(l.id(), l);
            List<ProductoChat> out = new ArrayList<>();
            for (var f : tienda) {
                Laptop l = specs.get(f.get("id"));
                if (l == null) continue;
                out.add(new ProductoChat(l.id(), l.marca(), l.modelo(), Double.parseDouble(f.get("precio")), Integer.parseInt(f.getOrDefault("stock", "0")),
                    l.gpu(), l.vram(), l.ram(), l.peso(), l.hz(), l.pantalla(), l.cpu()));
            }
            cache = List.copyOf(out); leido = System.currentTimeMillis();
        } catch (SQLException | RuntimeException e) {
            if (cache.isEmpty()) throw new IllegalStateException("Catálogo no disponible", e);
        }
        return cache;
    }

    private static List<Map<String, String>> pedidosDe(String usuario) {
        try { return TiendaRepository.getInstance().pedidos(usuario, false); }
        catch (SQLException e) { throw new IllegalStateException("Pedidos no disponibles", e); }
    }
}
