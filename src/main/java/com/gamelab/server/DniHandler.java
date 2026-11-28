package com.gamelab.server;

import com.gamelab.identidad.VerificacionIdentidad;
import com.gamelab.model.Json;
import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;

/**
 * Consulta de DNI autenticada para administración, el vendedor y el formulario de la
 * propia cuenta. La verificación la decide VerificacionIdentidad (STRATEGY): RENIEC
 * vía Decolecta o, si no hay token o el servicio falla, la SIMULACIÓN rotulada.
 */
final class DniHandler {
    private static final java.util.Map<String,Long> ULTIMA = new java.util.concurrent.ConcurrentHashMap<>();
    static void consultar(HttpExchange ex) throws IOException {
        var sesion=Http.currentSession(ex).orElse(null);
        if(sesion==null){Http.json(ex,401,Json.error("Debes iniciar sesión"));return;}
        if(!ex.getRequestMethod().equals("POST")){Http.json(ex,405,Json.error("Método no permitido"));return;}
        try {
            String dni=Http.readForm(ex).getOrDefault("dni", "").strip();
            if(!dni.matches("[0-9]{8}")){Http.json(ex,400,Json.error("El DNI debe tener 8 dígitos"));return;}
            if ("USER".equals(sesion.user().role())) {
                long ahora=System.currentTimeMillis();
                synchronized(ULTIMA) {
                    String usuario=sesion.user().username();
                    if(ahora-ULTIMA.getOrDefault(usuario,0L)<10000){Http.json(ex,429,Json.error("Espera 10 segundos antes de consultar otro DNI"));return;}
                    ULTIMA.put(usuario,ahora);
                }
            }
            var r=VerificacionIdentidad.verificar(dni);
            Http.json(ex,r.codigoHttp(),r.json());
        } catch(IllegalArgumentException e){Http.json(ex,400,Json.error("Revisa el DNI o la configuración del proveedor"));}
    }
}
