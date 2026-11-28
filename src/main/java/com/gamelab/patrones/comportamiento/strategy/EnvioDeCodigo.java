package com.gamelab.patrones.comportamiento.strategy;

/**
 * PATRÓN STRATEGY  (familia: comportamiento)
 *
 * Cómo le llega al dueño de una cuenta bloqueada su código de desbloqueo.
 * Hay dos estrategias: EnvioPorGmail (el correo real) y EnvioPorConsola (respaldo
 * para la demostración cuando Gmail aún no está configurado o falla).
 * Quien bloquea la cuenta (CodigosDesbloqueo) solo dice "envía este código"; no sabe
 * si sale por internet o por la consola. Añadir SMS sería escribir otra estrategia.
 */
public interface EnvioDeCodigo {

    /** Nombre corto para la bitácora del servidor. */
    String nombre();

    /**
     * Entrega el código. correo puede venir vacío si la cuenta no tiene correo registrado.
     *
     * @throws Exception si no se pudo entregar; quien llama decide el respaldo
     */
    void enviar(String correo, String usuario, String codigo) throws Exception;
}
