package com.gamelab.notificaciones;

import com.gamelab.model.User;
import com.gamelab.patrones.comportamiento.strategy.EnvioDeCodigo;
import com.gamelab.patrones.comportamiento.strategy.EnvioPorConsola;
import com.gamelab.patrones.comportamiento.strategy.EnvioPorGmail;
import com.gamelab.patrones.creacional.singleton.DatabaseConnection;
import com.gamelab.patrones.creacional.singleton.UserRepository;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Optional;
import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Envía el código de desbloqueo al dueño de la cuenta. Es el "cliente" de Strategy:
 * elige EnvioPorGmail si config/correo.properties está completo y, si no (o si Gmail
 * falla), usa EnvioPorConsola para que la demostración siga funcionando.
 *
 * El envío corre en segundo plano: la respuesta del login tarda lo mismo exista o no
 * la cuenta, y así no se puede adivinar qué usuarios están registrados.
 */
public final class CodigosDesbloqueo {

    private static final ExecutorService ENVIOS = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "codigos-desbloqueo");
        t.setDaemon(true);
        return t;
    });
    private static final EnvioDeCodigo CONSOLA = new EnvioPorConsola();

    private CodigosDesbloqueo() {}

    /** Programa el envío del código. Si la cuenta no existe, no se envía nada. */
    public static void enviar(String usuario, String codigo) {
        ENVIOS.submit(() -> {
            Optional<User> cuenta = UserRepository.getInstance().findByUsername(usuario);
            if (cuenta.isEmpty()) return;
            Properties p = config();
            // El personal (administrador y vendedor) no tiene ficha de cliente: su código va a su
            // propio correo y, si la cuenta no tiene uno, a admin.correo.
            String correo = !"USER".equals(cuenta.get().role())
                ? correoDelPersonal(cuenta.get().username(), p)
                : correoDelCliente(cuenta.get().username());
            EnvioDeCodigo estrategia = elegir(p, correo);
            try {
                estrategia.enviar(correo.trim(), cuenta.get().username(), codigo);
                if (estrategia != CONSOLA) System.out.printf("[Desbloqueo] Código enviado por %s a %s%n", estrategia.nombre(), ocultar(correo));
            } catch (Exception e) {
                System.err.println("[Desbloqueo] No se pudo enviar por " + estrategia.nombre() + ": " + e.getMessage() + ". Se usa la consola.");
                try { CONSOLA.enviar(correo, cuenta.get().username(), codigo); } catch (Exception ignorada) { }
            }
        });
    }

    /** ¿Está listo el envío real por Gmail? (para la documentación y la consola). */
    public static boolean gmailConfigurado() {
        Properties p = config();
        return !p.getProperty("gmail.usuario", "").isBlank() && !p.getProperty("gmail.clave_app", "").isBlank();
    }

    private static EnvioDeCodigo elegir(Properties p, String correo) {
        boolean listo = !p.getProperty("gmail.usuario", "").isBlank() && !p.getProperty("gmail.clave_app", "").isBlank();
        if (!listo || correo == null || correo.isBlank()) {
            if (correo == null || correo.isBlank()) System.out.println("[Desbloqueo] La cuenta no tiene correo registrado.");
            return CONSOLA;
        }
        return new EnvioPorGmail(p.getProperty("gmail.usuario"), p.getProperty("gmail.clave_app"));
    }

    /** Correo de la cuenta (registro o «Mis avisos»); las cuentas antiguas usan el de «Mis avisos» o el de su ficha. */
    private static String correoDelPersonal(String usuario, Properties p) {
        String propio = UserRepository.getInstance().correoDe(usuario);
        if (propio != null && !propio.isBlank()) return propio;
        return p.getProperty("admin.correo", "").isBlank() ? p.getProperty("gmail.usuario", "") : p.getProperty("admin.correo");
    }

    private static String correoDelCliente(String usuario) {
        String deCuenta = UserRepository.getInstance().correoDe(usuario);
        if (deCuenta != null && !deCuenta.isBlank()) return deCuenta;
        var db = DatabaseConnection.getInstance();
        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement(
                     "SELECT COALESCE(NULLIF((SELECT correo FROM preferencias_clientes WHERE usuario=?),''), "
                   + "(SELECT c.correo FROM clientes c JOIN cliente_cuentas v ON v.cliente_id=c.id WHERE v.usuario=?), '')")) {
                ps.setString(1, usuario);
                ps.setString(2, usuario);
                try (ResultSet rs = ps.executeQuery()) { return rs.next() ? rs.getString(1) : ""; }
            } catch (Exception e) {
                return "";
            }
        }
    }

    static Properties config() {
        Properties p = new Properties();
        Path ruta = Path.of(System.getProperty("correo.config", "config/correo.properties"));
        if (Files.exists(ruta)) {
            try (var r = Files.newBufferedReader(ruta)) { p.load(r); } catch (Exception ignorada) { }
        }
        return p;
    }

    /** t*****@gmail.com: para la bitácora, sin mostrar la dirección completa. */
    static String ocultar(String correo) {
        int at = correo.indexOf('@');
        return at <= 1 ? "***" + correo.substring(Math.max(at, 0)) : correo.charAt(0) + "*****" + correo.substring(at);
    }
}
