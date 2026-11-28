package com.gamelab.patrones.estructural.decorator;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** DECORATOR concreto: resta el porcentaje de una campaña (Black Friday) al precio envuelto. */
public final class DescuentoCampana extends PrecioDecorador {

    private final int porcentaje;
    private final String campana;

    public DescuentoCampana(PrecioVenta envuelto, int porcentaje, String campana) {
        super(envuelto);
        if (porcentaje < 1 || porcentaje > 90) throw new IllegalArgumentException("Descuento inválido");
        this.porcentaje = porcentaje;
        this.campana = campana;
    }

    @Override
    public BigDecimal monto() {
        BigDecimal factor = BigDecimal.valueOf(100 - porcentaje).movePointLeft(2);
        return envuelto.monto().multiply(factor).setScale(2, RoundingMode.HALF_UP);
    }

    @Override public String detalle() { return envuelto.detalle() + " · " + campana + " −" + porcentaje + " %"; }
}
