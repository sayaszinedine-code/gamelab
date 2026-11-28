package com.gamelab.patrones.comportamiento.strategy;

/**
 * PATRÓN STRATEGY  (familia: comportamiento)
 *
 * Cada forma de ordenar el catálogo (por precio, por peso, por refresco…) es un
 * algoritmo intercambiable. En vez de un switch gigante dentro del repositorio,
 * cada estrategia es un objeto con su propio fragmento de ORDER BY, y el
 * repositorio solo pide "dame el ORDER BY de esta estrategia".
 *
 * Añadir un orden nuevo = registrar una estrategia más; no se toca el repositorio.
 */
public interface CriterioDeOrden {

    /** Clave que llega por la URL: ?orden=precio-asc */
    String clave();

    /** Texto para mostrar en la interfaz. */
    String etiqueta();

    /**
     * Fragmento que va detrás de ORDER BY. Nunca se construye con datos del
     * usuario: solo se elige entre las estrategias registradas (lista blanca).
     */
    String orderBy();
}
