package com.gamelab.patrones.comportamiento.chain;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Eslabón: «¿dónde está mi pedido?», «seguimiento GL-000123». Solo lee los pedidos
 * del propio cliente (la fuente se inyecta: MySQL en la app, una lista en la Demo).
 */
public final class SeguirPedido extends ManejadorChat {

    private static final Map<String, String> ESTADOS = Map.of(
        "PENDIENTE", "está pendiente de pago",
        "POR_VERIFICAR", "tiene el pago por verificar (revisamos tu Yape/Plin a mano)",
        "CONFIRMADO", "está confirmado",
        "PREPARANDO", "se está preparando en almacén",
        "ENVIADO", "va en camino",
        "LISTO_RECOJO", "está listo para recoger",
        "ENTREGADO", "ya fue entregado",
        "CANCELADO", "fue cancelado");

    private final Function<String, List<Map<String, String>>> pedidosDe;

    public SeguirPedido(Function<String, List<Map<String, String>>> pedidosDe) { this.pedidosDe = pedidosDe; }

    @Override protected boolean puedeAtender(Consulta c) {
        return c.numeroPedido() != null || c.menciona("pedido", "seguimiento", "rastre", "mi compra", "mi orden", "cuando llega", "donde esta mi", "numero de guia");
    }

    @Override protected RespuestaChat responder(Consulta c) {
        List<Map<String, String>> pedidos = pedidosDe.apply(c.usuario());
        if (pedidos == null || pedidos.isEmpty())
            return new RespuestaChat("pedido", "Aún no tienes pedidos. Cuando compres, aquí te diré en qué estado va y te llevaré a su seguimiento.")
                .enlace("Ver catálogo", "#/catalogo").sugerir("Recomiéndame una laptop");
        String numero = c.numeroPedido();
        Map<String, String> p = numero == null ? pedidos.get(0)
            : pedidos.stream().filter(x -> numero.equals(x.get("numero"))).findFirst().orElse(null);
        if (p == null)
            return new RespuestaChat("pedido", "No encuentro el pedido " + numero + " en tu cuenta. Revisa el número en «Mis pedidos».")
                .enlace("Mis pedidos", "#/pedidos");
        String nro = p.getOrDefault("numero", "");
        String estado = ESTADOS.getOrDefault(p.getOrDefault("estado", ""), "está en proceso");
        String guia = p.getOrDefault("seguimiento", "");
        String texto = "Tu pedido " + (nro.isBlank() ? "más reciente" : nro) + " " + estado + "."
            + (guia.isBlank() ? "" : " Número de guía: " + guia + ".")
            + (numero == null && pedidos.size() > 1 ? " Tienes " + pedidos.size() + " pedidos; escribe su número (GL-…) para ver otro." : "");
        return new RespuestaChat("pedido", texto)
            .enlace("Ver seguimiento", "#/pedido/" + p.getOrDefault("id", ""))
            .enlace("Mis pedidos", "#/pedidos");
    }
}
