package com.gamelab.patrones.estructural.decorator;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;

/**
 * DECORATOR concreto: registra en consola el método, la ruta, el código de
 * respuesta y lo que tardó cada petición. No cambia nada del comportamiento.
 */
public class ConBitacora extends ManejadorDecorador {

    public ConBitacora(HttpHandler envuelto) {
        super(envuelto);
    }

    @Override
    public void handle(HttpExchange ex) throws IOException {
        long t0 = System.nanoTime();
        try {
            delegar(ex);
        } finally {
            long ms = (System.nanoTime() - t0) / 1_000_000;
            System.out.printf("[HTTP] %-6s %-42s → %d  (%d ms)%n",
                    ex.getRequestMethod(), ex.getRequestURI(), ex.getResponseCode(), ms);
        }
    }
}
