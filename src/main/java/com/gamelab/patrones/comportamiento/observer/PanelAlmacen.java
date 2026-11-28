package com.gamelab.patrones.comportamiento.observer;

import com.gamelab.tienda.TiendaRepository;

/** OBSERVER — observador concreto: muestra el stock bajo en el panel de almacén. */
public class PanelAlmacen implements ObservadorStock {

    @Override
    public void actualizar(String idLaptop, String modelo, int stock) {
        TiendaRepository.getInstance().registrarAlerta("PANEL", idLaptop, modelo, stock, "Stock bajo de " + modelo + " (" + stock + ")");
    }
}
