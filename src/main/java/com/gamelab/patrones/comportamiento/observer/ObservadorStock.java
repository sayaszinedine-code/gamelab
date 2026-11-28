package com.gamelab.patrones.comportamiento.observer;

/**
 * PATRÓN OBSERVER  (familia: comportamiento)
 *
 * Contrato común de quienes quieren enterarse de que una laptop quedó con poco
 * stock. InventarioTienda (el sujeto) solo conoce esta interfaz, nunca las clases
 * concretas, así que un destinatario nuevo no obliga a modificar el inventario.
 */
public interface ObservadorStock {

    void actualizar(String idLaptop, String modelo, int stock);
}
