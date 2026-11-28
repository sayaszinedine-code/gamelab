package com.gamelab.patrones.comportamiento.observer;

import com.gamelab.tienda.TiendaRepository;

/**
 * OBSERVER — observador concreto: deja constancia en consola y en la base de datos.
 * Se añadió sin modificar InventarioTienda, que es justo lo que busca el patrón.
 */
public class AuditoriaStock implements ObservadorStock {

    @Override
    public void actualizar(String idLaptop, String modelo, int stock) {
        String mensaje = modelo + " quedó con stock " + stock;
        System.out.println("[Auditoria stock] " + mensaje);
        TiendaRepository.getInstance().registrarAlerta("AUDITORIA", idLaptop, modelo, stock, mensaje);
    }
}
