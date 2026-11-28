package com.gamelab.patrones.estructural.decorator;

/** DECORATOR — decorador abstracto: guarda el precio envuelto (puede ser otro decorador). */
public abstract class PrecioDecorador implements PrecioVenta {

    protected final PrecioVenta envuelto;

    protected PrecioDecorador(PrecioVenta envuelto) {
        this.envuelto = envuelto;
    }

    @Override public String detalle() { return envuelto.detalle(); }
}
