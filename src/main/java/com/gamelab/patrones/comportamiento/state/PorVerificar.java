package com.gamelab.patrones.comportamiento.state;

/**
 * STATE — el cliente dice que ya pagó con Yape o Plin y GameLab revisa el pago en su app.
 * Las unidades siguen reservadas. Si el pago se confirma, el pedido pasa a Confirmado;
 * si no llegó, vuelve a Pendiente para que el cliente corrija la operación o cancele.
 */
class PorVerificar implements EstadoPedido {

    @Override public String nombre() { return "POR_VERIFICAR"; }

    @Override
    public void verificarPago(PedidoTienda p, boolean aprobado, String motivo) {
        if (aprobado) {
            p.registrarPago("APROBADO");
            p.cambiarEstado(new Confirmado());
            p.anotar("Pago verificado por GameLab. Tu pedido está confirmado.");
        } else {
            p.registrarPago("RECHAZADO");
            p.cambiarEstado(new Pendiente());
            p.anotar("No pudimos verificar tu pago: " + motivo + ". Revisa el número de operación y vuelve a enviarlo, o cancela el pedido.");
        }
    }

    /** Solo el personal cancela aquí (por ejemplo, si el cliente pide devolución). */
    @Override
    public void cancelar(PedidoTienda p) {
        p.registrarPago("CANCELADO");
        p.liberarUnidades();
        p.cambiarEstado(new Cancelado());
        p.anotar("Pedido cancelado. Unidades liberadas.");
    }
}
