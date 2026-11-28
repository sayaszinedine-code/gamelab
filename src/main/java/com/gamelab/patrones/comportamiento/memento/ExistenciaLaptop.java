package com.gamelab.patrones.comportamiento.memento;

/**
 * MEMENTO — originador: las unidades en stock de una laptop de la tienda.
 * Recuerda también el valor que dejó el ajuste, para no pisar ventas
 * posteriores al deshacer.
 */
public class ExistenciaLaptop {

    /** Dónde vive el stock. En la aplicación es MySQL; en la demo, un mapa en memoria. */
    public interface Almacen {
        int leer(String idLaptop) throws Exception;
        void fijar(String idLaptop, int unidades) throws Exception;
        /** Cambia a {@code nuevo} solo si el stock sigue en {@code esperado}; en una sola operación. */
        boolean fijarSi(String idLaptop, int esperado, int nuevo) throws Exception;
    }

    private final String idLaptop;
    private final Almacen almacen;

    public ExistenciaLaptop(String idLaptop, Almacen almacen) {
        this.idLaptop = idLaptop;
        this.almacen = almacen;
    }

    public void fijar(int unidades) throws Exception {
        almacen.fijar(idLaptop, unidades);
    }

    public int unidades() throws Exception {
        return almacen.leer(idLaptop);
    }

    public Memento guardar() throws Exception {
        return new Memento(almacen.leer(idLaptop));
    }

    /**
     * Vuelve a las unidades guardadas solo si nadie movió el stock desde
     * {@code esperado}. Si hubo una venta, restaurar crearía unidades que no existen.
     */
    public void restaurar(Memento anterior, int esperado) throws Exception {
        if (!almacen.fijarSi(idLaptop, esperado, anterior.unidades))
            throw new IllegalArgumentException("El stock cambió después del ajuste (por ejemplo, una venta). Ajústalo a mano.");
    }

    public static final class Memento {
        private final int unidades;

        private Memento(int unidades) {
            this.unidades = unidades;
        }
    }
}
