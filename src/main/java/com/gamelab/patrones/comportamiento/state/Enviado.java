package com.gamelab.patrones.comportamiento.state;

import java.util.Map;

/** STATE — en camino: solo puede entregarse. */
class Enviado implements EstadoPedido {

    @Override public String nombre() { return "ENVIADO"; }
    @Override public String siguiente(PedidoTienda p) { return new Entregado().nombre(); }

    @Override
    public void avanzar(PedidoTienda p, Map<String, String> datos) {
        EstadoPedido nuevo = new Entregado();
        p.cambiarEstado(nuevo);
        p.cobrarContraEntrega();
        p.anotar("Estado: " + nuevo.nombre().replace('_', ' '));
    }
}
