package com.gamelab.patrones.comportamiento.state;

/** STATE — terminal: hereda los rechazos del contrato, así el stock no se devuelve dos veces. */
class Cancelado implements EstadoPedido {

    @Override public String nombre() { return "CANCELADO"; }
}
