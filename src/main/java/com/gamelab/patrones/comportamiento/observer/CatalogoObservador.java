package com.gamelab.patrones.comportamiento.observer;

/**
 * PATRÓN OBSERVER  (familia: comportamiento)
 *
 * Cuando el administrador da de alta, edita o elimina una laptop hay varias cosas
 * que deben reaccionar: invalidar la caché de filtros, dejar constancia en la
 * bitácora, y mañana quizá avisar a otro módulo.
 *
 * En vez de que LaptopRepository llame a mano a cada uno (y haya que modificarlo
 * cada vez que aparece un interesado nuevo), el repositorio solo anuncia "pasó
 * esto" y cada observador registrado decide qué hacer.
 */
public interface CatalogoObservador {

    /** Acciones posibles que anuncia el catálogo. */
    enum Accion { ALTA, MODIFICACION, BAJA }

    void alCambiarElCatalogo(Accion accion, String idLaptop);
}
