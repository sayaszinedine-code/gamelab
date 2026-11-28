package com.gamelab;

import java.util.Set;

/**
 * Modo prueba (exposición / desarrollo local). APAGADO por defecto: así es producción.
 *
 * Encendido permite lo que en producción sería un hueco:
 *   - pagos simulados (tarjeta y transferencia de prueba, QR local, Yape simulado), ver tienda.ModoPagos;
 *   - verificación de DNI SIMULADA cuando RENIEC no está configurado o no responde;
 *   - iniciar sesión con las cuentas demo (gamer, prof), cuyas contraseñas están en el README.
 *
 * Se enciende con la variable de entorno GAMELAB_MODO_PRUEBA=true o con -Dgamelab.modoPrueba=true
 * (la propiedad tiene prioridad). El nombre anterior, GAMELAB_PAGOS_PRUEBA / gamelab.pagosPrueba, sigue valiendo.
 */
public final class ModoPrueba {

    /** Cuentas de demostración con contraseña pública. */
    public static final Set<String> CUENTAS_DEMO = Set.of("gamer", "prof");

    private ModoPrueba() {}

    public static boolean activo() {
        for (String prop : new String[]{"gamelab.modoPrueba", "gamelab.pagosPrueba"}) {
            String v = System.getProperty(prop);
            if (v != null) return "true".equalsIgnoreCase(v.strip());
        }
        for (String env : new String[]{"GAMELAB_MODO_PRUEBA", "GAMELAB_PAGOS_PRUEBA"}) {
            String v = System.getenv(env);
            if (v != null && !v.isBlank()) return "true".equalsIgnoreCase(v.strip());
        }
        return false;
    }

    public static boolean esCuentaDemo(String usuario) {
        return usuario != null && CUENTAS_DEMO.contains(usuario.strip().toLowerCase());
    }
}
