package com.gamelab.patrones.comportamiento.observer;

/**
 * OBSERVER — observador concreto: cuando el catálogo cambia, borra la caché de
 * filtros para que los contadores y los rangos vuelvan a calcularse.
 *
 * Antes esta llamada estaba metida a mano dentro de cada método de escritura del
 * repositorio; ahora el repositorio solo anuncia el cambio y esto reacciona.
 */
public class InvalidadorDeCache implements CatalogoObservador {

    /** Qué hacer para invalidar (lo inyecta el repositorio al registrarse). */
    private final Runnable invalidar;

    public InvalidadorDeCache(Runnable invalidar) {
        this.invalidar = invalidar;
    }

    @Override
    public void alCambiarElCatalogo(Accion accion, String idLaptop) {
        invalidar.run();
    }
}
