package com.gamelab.patrones.creacional.singleton;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Hash de contraseñas con PBKDF2-HMAC-SHA256 y sal aleatoria (solo JDK, sin dependencias).
 *
 * Formato guardado en usuarios.password_hash:
 *   pbkdf2-sha256$<iteraciones>$<sal base64>$<hash base64>
 *
 * También acepta el formato antiguo (SHA-256 en hexadecimal, 64 caracteres, sin sal)
 * para que las cuentas existentes sigan entrando; UserRepository lo reemplaza por
 * PBKDF2 la primera vez que la cuenta inicia sesión con la clave correcta.
 */
public final class ClaveSegura {

    static final String PREFIJO = "pbkdf2-sha256";
    /** Recomendación OWASP 2023 para PBKDF2-HMAC-SHA256. */
    static final int ITERACIONES = 600_000;
    private static final int MAX_ITERACIONES = 5_000_000;
    private static final int BYTES_SAL = 16, BITS_HASH = 256;
    private static final SecureRandom AZAR = new SecureRandom();

    private ClaveSegura() {}

    /** Hash nuevo con sal aleatoria. */
    public static String crear(String clave) {
        byte[] sal = new byte[BYTES_SAL];
        AZAR.nextBytes(sal);
        Base64.Encoder b64 = Base64.getEncoder().withoutPadding();
        return PREFIJO + "$" + ITERACIONES + "$" + b64.encodeToString(sal) + "$" + b64.encodeToString(pbkdf2(clave, sal, ITERACIONES));
    }

    /** ¿La clave corresponde al hash guardado? Comparación en tiempo constante. Nunca lanza por datos corruptos. */
    public static boolean coincide(String clave, String guardado) {
        if (clave == null || guardado == null) return false;
        String g = guardado.strip();
        try {
            if (esAntiguo(g)) {
                byte[] esperado = HexFormat.of().parseHex(g.toLowerCase());
                return MessageDigest.isEqual(esperado, sha256(clave));
            }
            String[] partes = g.split("\\$");
            if (partes.length != 4 || !partes[0].equals(PREFIJO)) return false;
            int iteraciones = Integer.parseInt(partes[1]);
            if (iteraciones < 1 || iteraciones > MAX_ITERACIONES) return false;
            byte[] sal = Base64.getDecoder().decode(partes[2]);
            byte[] esperado = Base64.getDecoder().decode(partes[3]);
            if (sal.length == 0 || esperado.length == 0) return false;
            return MessageDigest.isEqual(esperado, pbkdf2(clave, sal, iteraciones));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** ¿Conviene rehacer el hash? (formato antiguo o menos iteraciones que las actuales) */
    public static boolean necesitaMigrar(String guardado) {
        if (guardado == null) return false;
        String g = guardado.strip();
        if (esAntiguo(g)) return true;
        String[] partes = g.split("\\$");
        try {
            return partes.length == 4 && Integer.parseInt(partes[1]) < ITERACIONES;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static boolean esAntiguo(String g) {
        return g.length() == 64 && g.matches("[0-9a-fA-F]{64}");
    }

    private static byte[] pbkdf2(String clave, byte[] sal, int iteraciones) {
        PBEKeySpec spec = new PBEKeySpec(clave.toCharArray(), sal, iteraciones, BITS_HASH);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("PBKDF2 no disponible", e);
        } finally {
            spec.clearPassword();
        }
    }

    private static byte[] sha256(String s) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }
}
