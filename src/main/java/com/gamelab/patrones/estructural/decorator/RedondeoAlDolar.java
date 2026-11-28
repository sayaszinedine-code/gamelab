package com.gamelab.patrones.estructural.decorator;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** DECORATOR concreto: deja el precio en dólares enteros, hacia abajo (1039,20 → 1039,00). */
public final class RedondeoAlDolar extends PrecioDecorador {

    public RedondeoAlDolar(PrecioVenta envuelto) {
        super(envuelto);
    }

    @Override
    public BigDecimal monto() {
        return envuelto.monto().setScale(0, RoundingMode.FLOOR).setScale(2, RoundingMode.UNNECESSARY);
    }

    @Override public String detalle() { return envuelto.detalle() + " · redondeado al dólar"; }
}
