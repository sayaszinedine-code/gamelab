package com.gamelab.patrones.comportamiento.state;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * STATE — contexto: guarda el estado actual y delega en él cada acción. No decide
 * nada por sí mismo ni conoce MySQL; TiendaRepository lo carga, le pide la acción
 * y guarda lo que haya cambiado.
 */
public class PedidoTienda {

    private EstadoPedido estado;
    private final String entrega;
    private String pago;
    private String transportista = "";
    private String seguimiento = "";
    private boolean unidadesLiberadas;
    private final List<String> eventos = new ArrayList<>();

    public PedidoTienda(String estado, String entrega, String pago) {
        this.estado = EstadoPedido.desde(estado);
        this.entrega = entrega;
        this.pago = pago;
    }

    public void aprobarPago() { estado.aprobarPago(this); }
    public void rechazarPago() { estado.rechazarPago(this); }
    public void confirmarContraEntrega() { estado.confirmarContraEntrega(this); }
    public void avanzar(Map<String, String> datos) { estado.avanzar(this, datos); }
    public void cancelar() { estado.cancelar(this); }
    public void reportarPago(String detalle) { estado.reportarPago(this, detalle); }
    public void verificarPago(boolean aprobado, String motivo) { estado.verificarPago(this, aprobado, motivo); }
    public void confirmarPagoPasarela(String detalle) { estado.confirmarPagoPasarela(this, detalle); }

    public String getEstado() { return estado.nombre(); }
    public String siguiente() { return estado.siguiente(this); }
    public boolean admitePago() { return estado.admitePago(); }
    public boolean admiteCancelacion() { return estado.admiteCancelacion(); }
    public String getPago() { return pago; }
    public String getTransportista() { return transportista; }
    public String getSeguimiento() { return seguimiento; }
    public boolean isUnidadesLiberadas() { return unidadesLiberadas; }
    public List<String> getEventos() { return eventos; }

    boolean esRecojo() { return "RECOJO".equals(entrega); }
    void cambiarEstado(EstadoPedido nuevo) { estado = nuevo; }
    void registrarPago(String nuevoPago) { pago = nuevoPago; }
    void registrarEnvio(String empresa, String guia) { transportista = empresa; seguimiento = guia; }
    /** Al entregar se cobra lo que quedó pendiente de pago contra entrega. */
    void cobrarContraEntrega() {
        if ("CONTRA_ENTREGA".equals(pago)) {
            pago = "COBRADO_PRUEBA";
            anotar("Efectivo de prueba cobrado al entregar. No se realizó ningún cobro.");
        }
    }
    void liberarUnidades() { unidadesLiberadas = true; }
    void anotar(String mensaje) { eventos.add(mensaje); }

    /** Una operación no permitida se rechaza y el estado actual no cambia. */
    void rechazar(String accion) {
        throw new IllegalArgumentException("No se puede " + accion + " un pedido en estado " + getEstado());
    }
}
