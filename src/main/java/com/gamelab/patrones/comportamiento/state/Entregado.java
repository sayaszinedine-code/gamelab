package com.gamelab.patrones.comportamiento.state;

/** STATE — terminal: hereda los rechazos del contrato. */
class Entregado implements EstadoPedido {

    @Override public String nombre() { return "ENTREGADO"; }
}
