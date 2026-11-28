package com.gamelab.patrones.comportamiento.strategy;

/**
 * Estrategia de respaldo: escribe el código en la consola del servidor (IntelliJ).
 * Sirve para la demostración sin Gmail, y para que el administrador pueda
 * dictarle el código a un cliente que no registró correo.
 */
public final class EnvioPorConsola implements EnvioDeCodigo {

    @Override public String nombre() { return "consola"; }

    @Override
    public void enviar(String correo, String usuario, String codigo) {
        System.out.printf("[Desbloqueo] Código para la cuenta '%s': %s (vale %d min)%n",
            usuario, codigo, com.gamelab.patrones.creacional.singleton.ControlDeIntentos.VIDA_CODIGO.toMinutes());
    }
}
