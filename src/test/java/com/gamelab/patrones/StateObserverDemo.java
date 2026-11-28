package com.gamelab.patrones;

import com.gamelab.patrones.comportamiento.observer.InventarioTienda;
import com.gamelab.patrones.comportamiento.observer.ObservadorStock;
import com.gamelab.patrones.comportamiento.state.PedidoTienda;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Demostración de State y Observer para la exposición. No necesita MySQL. */
public class StateObserverDemo {

    static void intentar(String accion, Runnable r) {
        try {
            r.run();
            System.out.println(accion + ": correcto");
        } catch (IllegalArgumentException e) {
            System.out.println(accion + ": " + e.getMessage());
        }
    }

    static void check(boolean v, String m) {
        if (!v) throw new AssertionError(m);
    }

    public static void main(String[] args) {
        System.out.println("--- STATE ---");
        PedidoTienda pedido = new PedidoTienda("PENDIENTE", "DOMICILIO", "PENDIENTE");
        intentar("Avanzar sin pagar", () -> pedido.avanzar(Map.of()));
        check(pedido.getEstado().equals("PENDIENTE"), "El rechazo conserva el estado");
        intentar("Pagar", pedido::aprobarPago);
        intentar("Pagar otra vez", pedido::aprobarPago);
        intentar("Preparar", () -> pedido.avanzar(Map.of()));
        intentar("Enviar sin guía", () -> pedido.avanzar(Map.of()));
        check(pedido.getEstado().equals("PREPARANDO"), "Sin guía no se envía");
        intentar("Enviar", () -> pedido.avanzar(Map.of("transportista", "Olva", "seguimiento", "G-123")));
        intentar("Entregar", () -> pedido.avanzar(Map.of()));
        intentar("Cancelar entregado", pedido::cancelar);
        System.out.println("Estado final: " + pedido.getEstado());
        check(pedido.getEstado().equals("ENTREGADO"), "Flujo de domicilio");

        PedidoTienda recojo = new PedidoTienda("PREPARANDO", "RECOJO", "APROBADO_PRUEBA");
        check(recojo.siguiente().equals("LISTO_RECOJO"), "El recojo no pasa por envío");
        PedidoTienda otro = new PedidoTienda("PENDIENTE", "DOMICILIO", "PENDIENTE");
        otro.cancelar();
        check(otro.isUnidadesLiberadas() && otro.getEstado().equals("CANCELADO"), "Cancelar libera unidades");
        intentar("Pagar cancelado", otro::aprobarPago);

        PedidoTienda efectivo = new PedidoTienda("PENDIENTE", "RECOJO", "PENDIENTE");
        efectivo.confirmarContraEntrega();
        check(efectivo.getEstado().equals("CONFIRMADO") && efectivo.getPago().equals("CONTRA_ENTREGA"), "Efectivo se confirma sin cobrar");
        efectivo.avanzar(Map.of());
        efectivo.avanzar(Map.of());
        efectivo.avanzar(Map.of());
        check(efectivo.getPago().equals("COBRADO_PRUEBA"), "Efectivo se cobra al entregar");
        PedidoTienda cobrado = new PedidoTienda("CONFIRMADO", "RECOJO", "CONTRA_ENTREGA");
        intentar("Confirmar otra vez", cobrado::confirmarContraEntrega);

        System.out.println("--- OBSERVER ---");
        List<String> recibidos = new ArrayList<>();
        ObservadorStock compras = (id, modelo, stock) -> recibidos.add("Compras " + stock);
        ObservadorStock panel = (id, modelo, stock) -> recibidos.add("Panel " + stock);
        InventarioTienda inventario = InventarioTienda.getInstance();
        inventario.setMinimo(5);
        inventario.suscribir(compras);
        inventario.suscribir(panel);
        inventario.suscribir(panel);
        inventario.stockActualizado("x", "Demo", 6);
        check(recibidos.isEmpty(), "Sobre el mínimo no se avisa");
        inventario.stockActualizado("x", "Demo", 4);
        inventario.desuscribir(panel);
        inventario.stockActualizado("x", "Demo", 3);
        inventario.desuscribir(compras);
        System.out.println(recibidos);
        check(recibidos.equals(List.of("Compras 4", "Panel 4", "Compras 3")), "Avisos a suscriptores");
        System.out.println("OK: State y Observer");
    }
}
