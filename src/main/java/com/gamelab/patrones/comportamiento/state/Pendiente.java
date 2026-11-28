package com.gamelab.patrones.comportamiento.state;

/** STATE — el pedido espera el pago: puede pagarse o cancelarse. */
class Pendiente implements EstadoPedido {

    @Override public String nombre() { return "PENDIENTE"; }
    @Override public boolean admitePago() { return true; }
    @Override public boolean admiteCancelacion() { return true; }

    @Override
    public void aprobarPago(PedidoTienda p) {
        p.registrarPago("APROBADO_PRUEBA");
        p.cambiarEstado(new Confirmado());
        p.anotar("Pago de prueba aprobado. No se realizó ningún cobro.");
    }

    @Override
    public void confirmarContraEntrega(PedidoTienda p) {
        p.registrarPago("CONTRA_ENTREGA");
        p.cambiarEstado(new Confirmado());
        p.anotar("Pedido confirmado. El pago en efectivo se hará al recibirlo.");
    }

    @Override
    public void rechazarPago(PedidoTienda p) {
        p.anotar("Pago de prueba rechazado. Puedes reintentar o cancelar el pedido.");
    }

    @Override
    public void confirmarPagoPasarela(PedidoTienda p, String detalle) {
        p.registrarPago("APROBADO");
        p.cambiarEstado(new Confirmado());
        p.anotar("Pago aprobado por " + detalle + ".");
    }

    /** Yape o Plin real: el cliente pagó desde su app y manda el número de operación. */
    @Override
    public void reportarPago(PedidoTienda p, String detalle) {
        p.registrarPago("POR_VERIFICAR");
        p.cambiarEstado(new PorVerificar());
        p.anotar("Pago reportado: " + detalle + ". GameLab lo está verificando.");
    }

    @Override
    public void cancelar(PedidoTienda p) {
        p.registrarPago("CANCELADO");
        p.liberarUnidades();
        p.cambiarEstado(new Cancelado());
        p.anotar("Pedido cancelado. Unidades liberadas.");
    }
}
