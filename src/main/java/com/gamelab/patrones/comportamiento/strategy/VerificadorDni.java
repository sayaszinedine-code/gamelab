package com.gamelab.patrones.comportamiento.strategy;

/**
 * PATRÓN STRATEGY  (familia: comportamiento) — verificación de identidad por DNI.
 *
 * Problema: el DNI se verifica contra RENIEC a través de Decolecta, pero ese servicio
 * necesita un token, internet y saldo. En la exposición (o si el proveedor falla) el
 * registro no puede quedarse sin funcionar.
 *
 * Solución: dos estrategias con el mismo contrato.
 *   VerificacionReniec  → consulta real y autorizada (RENIEC/Decolecta)
 *   VerificacionSimulada → valida el formato y devuelve datos FICTICIOS, rotulados
 *                          «SIMULACIÓN — verificación de prueba» en pantalla y en la BD
 * El cliente (identidad/VerificacionIdentidad) elige cuál usar; el registro, el admin y
 * el vendedor solo piden "verifica este DNI" y no saben qué estrategia respondió.
 */
public interface VerificadorDni {

    /** Rótulo que se guarda en usuarios.dni_fuente y se muestra en pantalla. */
    String fuente();

    /** true si los datos devueltos son ficticios (simulación). */
    boolean simulada();

    /**
     * Verifica el DNI (8 dígitos ya validados).
     *
     * @return los datos de la persona, o Optional.empty() si el DNI no existe
     * @throws java.io.IOException si el servicio no responde: quien llama decide el respaldo
     */
    java.util.Optional<Persona> verificar(String dni) throws Exception;

    /** Datos que devuelve la verificación. Los apellidos pueden venir vacíos. */
    record Persona(String dni, String nombres, String apellidoPaterno, String apellidoMaterno) {
        public String apellidos() { return (apellidoPaterno + " " + apellidoMaterno).trim(); }
        public String nombreCompleto() { return (nombres + " " + apellidos()).trim(); }
    }
}
