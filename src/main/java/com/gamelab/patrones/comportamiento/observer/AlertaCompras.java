package com.gamelab.patrones.comportamiento.observer;

import com.gamelab.tienda.TiendaRepository;

/** OBSERVER — observador concreto: pide reponer el equipo. */
public class AlertaCompras implements ObservadorStock {

    @Override
    public void actualizar(String idLaptop, String modelo, int stock) {
        TiendaRepository.getInstance().registrarAlerta("COMPRAS", idLaptop, modelo, stock, "Reponer " + modelo + " (stock " + stock + ")");
    }
}
