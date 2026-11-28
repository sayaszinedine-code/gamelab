package com.gamelab.patrones.comportamiento.command;

/**
 * COMMAND — contrato común. Quien invoca (GestorComandos) solo conoce estos
 * tres métodos, nunca el carrito ni el inventario que hay detrás.
 */
public interface Comando {
    void ejecutar() throws Exception;
    void deshacer() throws Exception;
    /** Texto corto para el botón "Deshacer". */
    String descripcion();
}
