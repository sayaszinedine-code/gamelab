package com.gamelab.patrones.comportamiento.observer;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * OBSERVER — sujeto: mantiene la lista de suscriptores y el stock mínimo. Se le
 * informa después de confirmar cada venta o ajuste, de modo que una operación
 * rechazada nunca genera avisos. También es Singleton: hay un solo inventario.
 */
public final class InventarioTienda {

    private static final InventarioTienda INSTANCE = new InventarioTienda();

    public static InventarioTienda getInstance() { return INSTANCE; }

    private final List<ObservadorStock> observadores = new CopyOnWriteArrayList<>();
    private volatile int minimo = 2;

    private InventarioTienda() {}

    public void suscribir(ObservadorStock observador) {
        if (!observadores.contains(observador)) observadores.add(observador);
    }

    public void desuscribir(ObservadorStock observador) {
        observadores.remove(observador);
    }

    public void setMinimo(int minimo) { this.minimo = minimo; }

    /** Avisa a cada suscriptor si el stock quedó en el mínimo o por debajo. */
    public void stockActualizado(String idLaptop, String modelo, int stock) {
        if (stock > minimo) return;
        for (ObservadorStock o : observadores) {
            try {
                o.actualizar(idLaptop, modelo, stock);
            } catch (RuntimeException e) {
                // La venta ya está confirmada: un aviso fallido no debe deshacerla ni frenar a los demás.
                System.err.println("[Stock] Falló un observador: " + e.getMessage());
            }
        }
    }
}
