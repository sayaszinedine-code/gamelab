package com.gamelab.patrones.estructural.decorator;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** DECORATOR — componente concreto: el precio del catálogo, sin ajustes. */
public final class PrecioDeLista implements PrecioVenta {

    private final BigDecimal precio;

    public PrecioDeLista(BigDecimal precio) {
        if (precio == null || precio.signum() < 0) throw new IllegalArgumentException("Precio inválido");
        this.precio = precio.setScale(2, RoundingMode.HALF_UP);
    }

    @Override public BigDecimal monto() { return precio; }

    @Override public String detalle() { return "Precio de lista"; }
}
