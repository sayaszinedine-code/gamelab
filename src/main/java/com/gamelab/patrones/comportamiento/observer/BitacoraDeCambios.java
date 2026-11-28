package com.gamelab.patrones.comportamiento.observer;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * OBSERVER — observador concreto: anota en consola y en memoria cada cambio del
 * catálogo, para poder mostrar un historial y para depurar.
 */
public class BitacoraDeCambios implements CatalogoObservador {

    private static final DateTimeFormatter RELOJ = DateTimeFormatter.ofPattern("HH:mm:ss");
    private final List<String> entradas = Collections.synchronizedList(new ArrayList<>());

    @Override
    public void alCambiarElCatalogo(Accion accion, String idLaptop) {
        String linea = String.format("%s  %-12s  %s", LocalDateTime.now().format(RELOJ), accion, idLaptop);
        entradas.add(linea);
        System.out.println("[Bitacora] " + linea);
    }

    public List<String> entradas() {
        synchronized (entradas) {
            return new ArrayList<>(entradas);
        }
    }
}
