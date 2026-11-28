package com.gamelab.patrones.comportamiento.strategy;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Estrategia real: envía el código desde una cuenta de Gmail por SMTP seguro
 * (smtp.gmail.com, puerto 465, TLS). Se habla SMTP directamente con el socket para
 * no añadir librerías al proyecto: son unas pocas órdenes de texto (EHLO, AUTH,
 * MAIL FROM, RCPT TO, DATA, QUIT).
 *
 * Gmail exige una "contraseña de aplicación" de 16 letras, no la contraseña normal.
 * Ambas se leen de config/correo.properties; nunca están en el código.
 */
public final class EnvioPorGmail implements EnvioDeCodigo {

    private static final String SERVIDOR = "smtp.gmail.com";
    private static final int PUERTO = 465;
    private static final int ESPERA_MS = 15_000;
    /** Formato de correo sencillo, sin saltos de línea (evita inyectar cabeceras). */
    private static final String PATRON_CORREO = "[A-Za-z0-9._%+-]{1,64}@[A-Za-z0-9.-]{1,180}\\.[A-Za-z]{2,24}";

    private final String cuenta;
    private final String claveApp;

    public EnvioPorGmail(String cuenta, String claveApp) {
        this.cuenta = cuenta.trim();
        this.claveApp = claveApp.replace(" ", "");   // Google la muestra en 4 grupos con espacios
    }

    @Override public String nombre() { return "Gmail"; }

    @Override
    public void enviar(String correo, String usuario, String codigo) throws IOException {
        if (correo == null || !correo.matches(PATRON_CORREO)) throw new IOException("La cuenta no tiene un correo válido");
        if (!cuenta.matches(PATRON_CORREO)) throw new IOException("gmail.usuario no es un correo válido");

        long minutos = com.gamelab.patrones.creacional.singleton.ControlDeIntentos.VIDA_CODIGO.toMinutes();
        String asunto = "GameLab: código para desbloquear tu cuenta";
        String cuerpo = "Hola " + usuario + ":\r\n\r\n"
            + "Tu cuenta de GameLab se bloqueó tras 5 intentos fallidos de contraseña.\r\n"
            + "Tu código de desbloqueo es:\r\n\r\n    " + codigo + "\r\n\r\n"
            + "Vale " + minutos + " minutos y admite 5 intentos. Escríbelo en la pantalla de inicio de sesión.\r\n\r\n"
            + "Si no fuiste tú, alguien intentó entrar con tu usuario: no compartas este código\r\n"
            + "y, al entrar, cambia tu contraseña.\r\n\r\n— GameLab";
        enviarTexto(correo, asunto, cuerpo);
    }

    /** Correo de texto simple (también lo usan los avisos de pago verificado o rechazado). */
    public void enviarTexto(String correo, String asunto, String cuerpo) throws IOException {
        if (correo == null || !correo.matches(PATRON_CORREO)) throw new IOException("La cuenta no tiene un correo válido");
        if (!cuenta.matches(PATRON_CORREO)) throw new IOException("gmail.usuario no es un correo válido");
        String mensaje = "From: GameLab <" + cuenta + ">\r\n"
            + "To: <" + correo + ">\r\n"
            + "Subject: =?UTF-8?B?" + b64(asunto) + "?=\r\n"
            + "MIME-Version: 1.0\r\n"
            + "Content-Type: text/plain; charset=UTF-8\r\n"
            + "Content-Transfer-Encoding: base64\r\n\r\n"
            + Base64.getMimeEncoder().encodeToString(cuerpo.getBytes(StandardCharsets.UTF_8)) + "\r\n.\r\n";

        try (SSLSocket s = (SSLSocket) SSLSocketFactory.getDefault().createSocket(SERVIDOR, PUERTO)) {
            s.setSoTimeout(ESPERA_MS);
            BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.US_ASCII));
            OutputStream out = s.getOutputStream();
            esperar(in, 220);
            orden(out, in, "EHLO gamelab.local", 250);
            orden(out, in, "AUTH LOGIN", 334);
            orden(out, in, b64(cuenta), 334);
            orden(out, in, b64(claveApp), 235);   // 535 aquí = contraseña de aplicación incorrecta
            orden(out, in, "MAIL FROM:<" + cuenta + ">", 250);
            orden(out, in, "RCPT TO:<" + correo + ">", 250);
            orden(out, in, "DATA", 354);
            out.write(mensaje.getBytes(StandardCharsets.US_ASCII));
            out.flush();
            esperar(in, 250);
            orden(out, in, "QUIT", 221);
        }
    }

    private static void orden(OutputStream out, BufferedReader in, String linea, int esperado) throws IOException {
        out.write((linea + "\r\n").getBytes(StandardCharsets.US_ASCII));
        out.flush();
        esperar(in, esperado);
    }

    /** Lee la respuesta (puede ocupar varias líneas "250-...") y comprueba su código. */
    private static void esperar(BufferedReader in, int esperado) throws IOException {
        String linea;
        do {
            linea = in.readLine();
            if (linea == null) throw new IOException("Gmail cerró la conexión");
        } while (linea.length() > 3 && linea.charAt(3) == '-');
        if (!linea.startsWith(String.valueOf(esperado))) {
            // Solo el número: el texto de Gmail puede incluir datos de la cuenta.
            throw new IOException("Gmail respondió " + linea.substring(0, Math.min(3, linea.length())) + " (se esperaba " + esperado + ")");
        }
    }

    private static String b64(String s) {
        return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }
}
