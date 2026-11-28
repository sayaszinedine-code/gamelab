package com.gamelab.patrones.comportamiento.command;

import com.gamelab.patrones.comportamiento.memento.CarritoCliente;

/**
 * COMMAND concreto añadido después: GestorComandos no cambió para admitirlo,
 * igual que la puerta del control remoto del ejemplo del curso.
 */
public class VaciarCarrito implements Comando {

    private final CarritoCliente carrito;
    private CarritoCliente.Memento previo;

    public VaciarCarrito(CarritoCliente carrito) {
        this.carrito = carrito;
    }

    @Override
    public void ejecutar() throws Exception {
        if (carrito.estaVacio()) throw new IllegalArgumentException("Tu carrito ya está vacío");
        previo = carrito.guardar();
        carrito.vaciar();
    }

    @Override
    public void deshacer() throws Exception {
        if (previo == null) throw new IllegalStateException("El comando no se ha ejecutado");
        carrito.restaurar(previo);
    }

    @Override
    public String descripcion() {
        return "vaciar el carrito";
    }
}
