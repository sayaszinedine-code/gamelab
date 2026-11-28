package com.gamelab.notificaciones;

import com.gamelab.patrones.comportamiento.strategy.EnvioPorGmail;
import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Avisa al cliente por correo cuando GameLab verifica o rechaza su pago con Yape o Plin.
 * Usa la misma cuenta de Gmail que los códigos de desbloqueo (config/correo.properties);
 * sin Gmail configurado, el aviso queda en la consola. El seguimiento del pedido siempre
 * muestra el resultado, así que el correo es un extra.
 */
public final class AvisosDePago {

    private static final ExecutorService ENVIOS = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "avisos-pago");
        t.setDaemon(true);
        return t;
    });

    private AvisosDePago() {}

    public static void pagoRevisado(String correo, String nombre, String numero, boolean aprobado, String motivo) {
        String asunto = aprobado ? "GameLab: confirmamos tu pago del pedido " + numero
                                 : "GameLab: no pudimos verificar el pago del pedido " + numero;
        String cuerpo = "Hola " + nombre + ":\r\n\r\n"
            + (aprobado
                ? "Recibimos tu pago y tu pedido " + numero + " está confirmado. Ya lo estamos preparando.\r\n"
                : "Revisamos tu pago del pedido " + numero + " y no lo encontramos: " + motivo + ".\r\n"
                  + "Entra a «Mis pedidos» para enviar otra vez el número de operación o cancelar el pedido.\r\n")
            + "\r\nPuedes ver el seguimiento en «Mis pedidos» de GameLab.\r\n\r\n— GameLab";
        ENVIOS.submit(() -> {
            Properties p = CodigosDesbloqueo.config();
            boolean gmail = !p.getProperty("gmail.usuario", "").isBlank() && !p.getProperty("gmail.clave_app", "").isBlank();
            // Los dominios reservados para pruebas (example.com, .test, .invalid) nunca salen a internet.
            boolean dePrueba = correo == null || correo.matches("(?i).*@(.+\\.)?(example\\.(com|org|net)|[^@]+\\.(test|invalid|localhost))$");
            if (gmail && !dePrueba) {
                try {
                    new EnvioPorGmail(p.getProperty("gmail.usuario"), p.getProperty("gmail.clave_app")).enviarTexto(correo.trim(), asunto, cuerpo);
                    System.out.printf("[Pagos] Aviso de pago enviado por Gmail a %s%n", CodigosDesbloqueo.ocultar(correo));
                    return;
                } catch (Exception e) {
                    System.err.println("[Pagos] No se pudo enviar el aviso por Gmail: " + e.getMessage());
                }
            }
            System.out.printf("[Pagos] Aviso para %s: %s%n", dePrueba ? "correo de prueba" : CodigosDesbloqueo.ocultar(correo), asunto);
        });
    }
}
