package com.gamelab.patrones.estructural.adapter;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ADAPTER — "pasarela" local de respaldo, para cuando no hay credenciales de Mercado Pago
 * o no hay internet. El QR lleva a /pago-qr.html?ref=… en este mismo servidor, donde se
 * aprueba o rechaza el pago de prueba (desde el celular o desde otra pestaña).
 *
 * Para la tienda es idéntico a una pasarela real: misma interfaz, mismos estados.
 */
public final class QrLocalAdapter implements ProveedorQr {

    private static final QrLocalAdapter INSTANCE = new QrLocalAdapter();
    private static final Duration VIGENCIA = Duration.ofMinutes(15);
    public static QrLocalAdapter getInstance() { return INSTANCE; }

    /** Cobro pendiente de confirmar en la página del QR. La referencia es secreta y de un solo uso. */
    public record CobroLocal(String pedidoId, BigDecimal monto, String descripcion, Instant vence, Resultado resultado) {}
    private final Map<String, CobroLocal> cobros = new ConcurrentHashMap<>();

    private QrLocalAdapter() {}

    @Override public String nombre() { return "QR local de prueba (sin pasarela)"; }
    @Override public boolean esPasarela() { return false; }

    @Override
    public Cobro crear(String pedidoId, String descripcion, BigDecimal montoSoles, String urlBase) {
        cobros.values().removeIf(c -> c.vence().isBefore(Instant.now()));
        String ref = UUID.randomUUID().toString();
        cobros.put(ref, new CobroLocal(pedidoId, montoSoles, descripcion, Instant.now().plus(VIGENCIA), Resultado.PENDIENTE));
        return new Cobro(pedidoId, ref, urlBase + "/pago-qr.html?ref=" + ref, montoSoles, Instant.now());
    }

    @Override
    public Resultado consultar(Cobro cobro) {
        CobroLocal c = cobros.get(cobro.referencia());
        if (c == null) return Resultado.PENDIENTE;
        if (c.resultado().estado() != Estado.PENDIENTE) cobros.remove(cobro.referencia());
        return c.resultado();
    }

    /** Datos que muestra la página del QR; null si la referencia no existe o venció. */
    public CobroLocal buscar(String ref) {
        CobroLocal c = ref == null ? null : cobros.get(ref);
        return c == null || c.vence().isBefore(Instant.now()) ? null : c;
    }

    /** El "cliente" aprueba o rechaza en la página del QR. Solo una vez por referencia. */
    public boolean responder(String ref, boolean aprobar) {
        CobroLocal c = buscar(ref);
        if (c == null || c.resultado().estado() != Estado.PENDIENTE) return false;
        String operacion = String.valueOf(100000 + (long) (Math.random() * 900000));
        return cobros.replace(ref, c, new CobroLocal(c.pedidoId(), c.monto(), c.descripcion(), c.vence(),
            new Resultado(aprobar ? Estado.APROBADO : Estado.RECHAZADO, operacion)));
    }
}
