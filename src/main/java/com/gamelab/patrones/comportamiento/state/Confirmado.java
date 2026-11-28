package com.gamelab.patrones.comportamiento.state;

import java.util.Map;

/** STATE — pago aprobado: el pedido pasa a preparación. */
class Confirmado implements EstadoPedido {

    @Override public String nombre() { return "CONFIRMADO"; }
    @Override public String siguiente(PedidoTienda p) { return new Preparando().nombre(); }

    @Override
    public void avanzar(PedidoTienda p, Map<String, String> datos) {
        EstadoPedido nuevo = new Preparando();
        p.cambiarEstado(nuevo);
        p.anotar("Estado: " + nuevo.nombre().replace('_', ' '));
    }
}
