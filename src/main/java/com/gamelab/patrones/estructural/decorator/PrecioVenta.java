package com.gamelab.patrones.estructural.decorator;

import java.math.BigDecimal;

/**
 * PATRÓN DECORATOR  (familia: estructural) — precio de venta de una laptop.
 *
 * Problema: el precio que paga el cliente ya no es siempre el de lista. En Black Friday
 * se le resta un porcentaje y luego se redondea al dólar; otra campaña podría sumar un
 * cupón o un recargo. Meter cada caso como un if dentro del carrito, del checkout, de la
 * venta de mostrador y del comprobante repite la misma cuenta en cuatro lugares.
 *
 * Solución: el precio es un objeto. PrecioDeLista es el componente concreto y cada regla
 * de precio es un decorador que envuelve a otro PrecioVenta y ajusta su monto:
 *
 *     new RedondeoAlDolar( new DescuentoCampana( new PrecioDeLista(1299), 20, "Black Friday 2026" ) )
 *     → 1299,00 → 1039,20 → 1039,00
 *
 * Quien usa el precio (tienda/Campanas) solo llama a monto() y detalle(), sin saber
 * cuántas capas tiene. Los decoradores de HTTP (ConSesion, ConRol, ConBitacora) usan la
 * misma idea con HttpHandler.
 */
public interface PrecioVenta {

    /** Monto final en USD (IGV incluido), con 2 decimales. */
    BigDecimal monto();

    /** Cómo se llegó al monto, para el comprobante: "Precio de lista · Black Friday 2026 −20 %". */
    String detalle();
}
