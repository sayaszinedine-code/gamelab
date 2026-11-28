package com.gamelab.patrones.comportamiento.state;

import java.util.Map;

/** STATE — esperando el recojo: solo puede entregarse. */
class ListoRecojo implements EstadoPedido {

    @Override public String nombre() { return "LISTO_RECOJO"; }
    @Override public String siguiente(PedidoTienda p) { return new Entregado().nombre(); }

    @Override
    public void avanzar(PedidoTienda p, Map<String, String> datos) {
        EstadoPedido nuevo = new Entregado();
        p.cambiarEstado(nuevo);
        p.cobrarContraEntrega();
        p.anotar("Estado: " + nuevo.nombre().replace('_', ' '));
    }
}
