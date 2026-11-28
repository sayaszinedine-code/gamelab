package com.gamelab.patrones.estructural.decorator;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;

/**
 * PATRÓN DECORATOR  (familia: estructural)
 *
 * Problema: hay tareas que se repiten en TODAS las rutas — dejar constancia de la
 * petición, exigir sesión iniciada, exigir rol de administrador. Copiarlas dentro
 * de cada handler duplica código y es fácil olvidarse en una ruta nueva.
 *
 * Solución: un decorador implementa la misma interfaz que el objeto decorado
 * (HttpHandler), guarda una referencia a él y añade su comportamiento antes o
 * después de delegarle el trabajo. Como todos comparten interfaz, se pueden
 * apilar en cualquier orden:
 *
 *     new ConBitacora( new ConSesion( new LaptopHandler() ) )
 *
 * Ventaja sobre la herencia: se añaden responsabilidades en tiempo de ejecución
 * y sin crear una clase por cada combinación posible.
 */
public abstract class ManejadorDecorador implements HttpHandler {

    /** El manejador decorado (puede ser otro decorador). */
    protected final HttpHandler envuelto;

    protected ManejadorDecorador(HttpHandler envuelto) {
        this.envuelto = envuelto;
    }

    @Override
    public abstract void handle(HttpExchange ex) throws IOException;

    /** Pasa el control al siguiente de la pila. */
    protected void delegar(HttpExchange ex) throws IOException {
        envuelto.handle(ex);
    }
}
