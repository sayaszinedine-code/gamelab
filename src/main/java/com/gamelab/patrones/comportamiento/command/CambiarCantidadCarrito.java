package com.gamelab.patrones.comportamiento.command;

import com.gamelab.patrones.comportamiento.memento.CarritoCliente;

/** COMMAND concreto: añadir, cambiar la cantidad o quitar (cantidad 0) un equipo del carrito. */
public class CambiarCantidadCarrito implements Comando {

    private final CarritoCliente carrito;
    private final String idLaptop;
    private final String modelo;
    private final int cantidad;
    private CarritoCliente.Memento previo;
    private String descripcion;

    public CambiarCantidadCarrito(CarritoCliente carrito, String idLaptop, String modelo, int cantidad) {
        this.carrito = carrito;
        this.idLaptop = idLaptop;
        this.modelo = modelo;
        this.cantidad = cantidad;
    }

    @Override
    public void ejecutar() throws Exception {
        int antes = carrito.unidades(idLaptop);
        previo = carrito.guardar();      // MEMENTO capturado antes de mutar
        carrito.cambiar(idLaptop, cantidad);
        descripcion = cantidad == 0 ? "quitar " + modelo
                : antes == 0 ? "añadir " + modelo
                : "cambiar " + modelo + " de " + antes + " a " + cantidad;
    }

    @Override
    public void deshacer() throws Exception {
        if (previo == null) throw new IllegalStateException("El comando no se ha ejecutado");
        carrito.restaurar(previo);
    }

    @Override
    public String descripcion() {
        return descripcion;
    }
}
