package com.gamelab.server;

import com.gamelab.model.Json;
import com.gamelab.patrones.estructural.adapter.QrLocalAdapter;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;

/**
 * Página de pago del QR local (/pago-qr.html). No pide sesión: quien escanea el QR desde
 * el celular no ha iniciado sesión. La referencia del QR es secreta, vence a los 15 minutos
 * y solo admite una respuesta, como un enlace de pago real.
 */
public final class QrLocalHandler implements HttpHandler {
    public void handle(HttpExchange ex) throws IOException {
        // Producción: el QR local no existe (lo aprobaría el propio cliente sin pagar).
        if (!com.gamelab.tienda.ModoPagos.simulados()) { Http.json(ex, 404, Json.error("No encontrado")); return; }
        var qr = QrLocalAdapter.getInstance();
        try {
            if (ex.getRequestMethod().equals("GET")) {
                var c = qr.buscar(Http.query(ex).get("ref"));
                if (c == null) { Http.json(ex, 404, Json.error("Este QR ya venció o no existe. Genera uno nuevo desde tu pedido.")); return; }
                Http.json(ex, 200, "{\"ok\":true,\"descripcion\":\"" + Json.esc(c.descripcion()) + "\",\"monto\":\"" + c.monto().toPlainString()
                    + "\",\"estado\":\"" + c.resultado().estado() + "\"}");
            } else if (ex.getRequestMethod().equals("POST")) {
                String origin = ex.getRequestHeaders().getFirst("Origin"), host = ex.getRequestHeaders().getFirst("Host");
                if (origin != null && !origin.equals("http://" + host) && !origin.equals("https://" + host)) { Http.json(ex, 403, Json.error("Origen no permitido")); return; }
                var f = Http.readForm(ex);
                String r = f.get("resultado");
                if (!"aprobar".equals(r) && !"rechazar".equals(r)) { Http.json(ex, 400, Json.error("Resultado inválido")); return; }
                if (!qr.responder(f.get("ref"), "aprobar".equals(r))) { Http.json(ex, 409, Json.error("Este QR ya se usó o venció.")); return; }
                Http.json(ex, 200, "{\"ok\":true}");
            } else {
                Http.json(ex, 405, Json.error("Método no permitido"));
            }
        } catch (IllegalArgumentException e) {
            Http.json(ex, 400, Json.error("Solicitud inválida"));
        }
    }
}
