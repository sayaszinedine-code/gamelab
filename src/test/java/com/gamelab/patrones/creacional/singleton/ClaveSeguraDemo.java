package com.gamelab.patrones.creacional.singleton;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.PreparedStatement;
import java.util.HexFormat;

/**
 * Demostración de las contraseñas con PBKDF2 + sal (ClaveSegura) y de la migración
 * automática de los hashes SHA-256 antiguos al iniciar sesión.
 *
 *   1. Sin MySQL: formato, sal distinta en cada hash, verificación correcta e incorrecta,
 *      compatibilidad con SHA-256 antiguo y entradas corruptas.
 *   2. Con MySQL: una cuenta temporal con hash SHA-256 antiguo inicia sesión, queda
 *      migrada a PBKDF2 y sigue entrando. Al final se borra la cuenta.
 *
 * Ejecutar desde IntelliJ: clic derecho → Run 'ClaveSeguraDemo.main()'.
 */
public class ClaveSeguraDemo {

    private static int fallos = 0;

    static void check(String msg, boolean ok) {
        System.out.println((ok ? "[OK] " : "[FALLA] ") + msg);
        if (!ok) fallos++;
    }

    static String sha256(String s) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
    }

    public static void main(String[] args) throws Exception {
        String clave = "Prueba#2026Aa";

        // ---------- 1) Sin MySQL ----------
        String h1 = ClaveSegura.crear(clave), h2 = ClaveSegura.crear(clave);
        check("El hash nuevo usa PBKDF2 y guarda las iteraciones", h1.startsWith("pbkdf2-sha256$") && h1.split("\\$").length == 4);
        check("Cabe en la columna password_hash (≤ 160)", h1.length() <= 160);
        check("Dos hashes de la misma clave son distintos (sal aleatoria)", !h1.equals(h2));
        check("No contiene la contraseña en texto plano", !h1.contains(clave));
        check("La clave correcta coincide", ClaveSegura.coincide(clave, h1) && ClaveSegura.coincide(clave, h2));
        check("Una clave incorrecta no coincide", !ClaveSegura.coincide("Prueba#2026Ab", h1));
        check("Un hash PBKDF2 no necesita migrar", !ClaveSegura.necesitaMigrar(h1));

        String antiguo = sha256(clave);
        check("Acepta el hash SHA-256 antiguo con la clave correcta", ClaveSegura.coincide(clave, antiguo));
        check("Rechaza el hash SHA-256 antiguo con otra clave", !ClaveSegura.coincide("otra", antiguo));
        check("El hash SHA-256 antiguo necesita migrar", ClaveSegura.necesitaMigrar(antiguo));

        check("Hash vacío o nulo no coincide", !ClaveSegura.coincide(clave, "") && !ClaveSegura.coincide(clave, null));
        check("Clave nula no coincide", !ClaveSegura.coincide(null, h1));
        check("Hash corrupto no coincide ni lanza error",
            !ClaveSegura.coincide(clave, "pbkdf2-sha256$abc$$") && !ClaveSegura.coincide(clave, "pbkdf2-sha256$1$!!$!!"));
        check("Rechaza iteraciones absurdas (evita bloquear el servidor)",
            !ClaveSegura.coincide(clave, "pbkdf2-sha256$999999999$" + h1.split("\\$")[2] + "$" + h1.split("\\$")[3]));

        // ---------- 2) Con MySQL: migración al iniciar sesión ----------
        var db = DatabaseConnection.getInstance();
        String usuario = "tclave" + Long.toString(System.nanoTime(), 36).substring(0, 8);
        try {
            synchronized (db) {
                try (PreparedStatement ps = db.getConnection().prepareStatement(
                        "INSERT INTO usuarios (usuario, nombre, rol, password_hash) VALUES (?, 'Prueba Clave', 'USER', ?)")) {
                    ps.setString(1, usuario);
                    ps.setString(2, antiguo);
                    ps.executeUpdate();
                }
            }
            var repo = UserRepository.getInstance();
            check("Cuenta con hash antiguo: la clave incorrecta no entra", repo.authenticate(usuario, "Otra#2026Aa").isEmpty());
            check("La clave incorrecta no migra el hash", repo.findByUsername(usuario).get().passwordHash().equals(antiguo));
            check("Cuenta con hash antiguo: la clave correcta entra", repo.authenticate(usuario, clave).isPresent());
            String guardado = repo.findByUsername(usuario).get().passwordHash();
            check("Tras entrar, el hash quedó migrado a PBKDF2", guardado.startsWith("pbkdf2-sha256$"));
            check("Con el hash migrado sigue entrando", repo.authenticate(usuario, clave).isPresent());
            check("Con el hash migrado la clave incorrecta no entra", repo.authenticate(usuario, "Otra#2026Aa").isEmpty());
            check("Cambiar la clave guarda PBKDF2", repo.cambiarClave(usuario, clave, "Nueva#2026Bb") == null
                && repo.findByUsername(usuario).get().passwordHash().startsWith("pbkdf2-sha256$")
                && repo.authenticate(usuario, "Nueva#2026Bb").isPresent());
        } finally {
            synchronized (db) {
                try (PreparedStatement ps = db.getConnection().prepareStatement("DELETE FROM usuarios WHERE usuario=?")) {
                    ps.setString(1, usuario);
                    ps.executeUpdate();
                }
            }
        }

        System.out.println();
        System.out.println(fallos == 0 ? "TODO CORRECTO" : "FALLARON " + fallos + " comprobaciones");
        if (fallos > 0) System.exit(1);
    }
}
