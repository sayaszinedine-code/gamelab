package com.gamelab.patrones.creacional.singleton;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * SINGLETON — control de intentos fallidos de inicio de sesión.
 *
 * Sin esto, cualquiera puede probar contraseñas sin límite (ataque de fuerza
 * bruta). Tras 4 contraseñas incorrectas seguidas la cuenta queda BLOQUEADA y solo se
 * abre con un código de 6 dígitos que se envía al correo del dueño.
 *
 * El bloqueo y el código se guardan en MySQL (tabla bloqueos_cuenta), así que
 * reiniciar el servidor no desbloquea a nadie. Del código solo se guarda su
 * hash: quien lea la base no puede copiarlo. El código caduca a los 10 minutos
 * y admite 5 intentos; después hay que pedir otro.
 *
 * Es un Singleton por la misma razón que SessionManager: el contador debe ser
 * ÚNICO para todo el servidor. Si cada petición tuviera su propio contador,
 * el atacante empezaría de cero en cada intento y el bloqueo no serviría de nada.
 */
public final class ControlDeIntentos {

    private static volatile ControlDeIntentos instance;

    /** Fallos permitidos antes de bloquear. */
    public static final int MAX_INTENTOS = 4;
    /** Los fallos viejos caducan: un error de hace una hora no cuenta. */
    private static final Duration VENTANA = Duration.ofMinutes(15);
    /** Vida del código de desbloqueo. */
    public static final Duration VIDA_CODIGO = Duration.ofMinutes(10);
    /** Intentos para escribir bien un mismo código. */
    public static final int MAX_INTENTOS_CODIGO = 5;
    /** Espera mínima entre dos envíos de código. */
    public static final Duration ESPERA_REENVIO = Duration.ofSeconds(60);

    private static final SecureRandom AZAR = new SecureRandom();
    private final DatabaseConnection db = DatabaseConnection.getInstance();

    /** Resultado de comprobar un código de desbloqueo. */
    public enum Verificacion { DESBLOQUEADA, INCORRECTO, CADUCADO, AGOTADO }

    /** Fila de bloqueos_cuenta; null en los campos que aún no tienen valor. */
    private record Registro(int fallos, Instant ultimoFallo, boolean bloqueada, String codigoHash,
                            Instant codigoExpira, int intentosCodigo, Instant ultimoEnvio) {}

    /** Altas de cuenta por dirección IP, para que nadie cree cuentas en masa. */
    public static final int MAX_ALTAS = 3;
    private static final Duration VENTANA_ALTAS = Duration.ofMinutes(10);
    private final Map<String, List<Instant>> altas = new ConcurrentHashMap<>();

    private ControlDeIntentos() {
        if (instance != null) throw new IllegalStateException("Use ControlDeIntentos.getInstance()");
    }

    public static ControlDeIntentos getInstance() {
        if (instance == null) {
            synchronized (ControlDeIntentos.class) {
                if (instance == null) instance = new ControlDeIntentos();
            }
        }
        return instance;
    }

    /** ¿La cuenta está bloqueada a la espera del código? */
    public boolean estaBloqueada(String usuario) {
        Registro r = leer(clave(usuario));
        return r != null && r.bloqueada();
    }

    /** Intentos que le quedan antes del bloqueo. */
    public int intentosRestantes(String usuario) {
        Registro r = vigente(clave(usuario));
        return r == null ? MAX_INTENTOS : Math.max(0, MAX_INTENTOS - r.fallos());
    }

    /** Anota un intento fallido. Devuelve true si con este fallo la cuenta queda bloqueada. */
    public synchronized boolean registrarFallo(String usuario) {
        String k = clave(usuario);
        Registro previo = vigente(k);
        int fallos = (previo == null ? 0 : previo.fallos()) + 1;
        boolean bloquear = fallos >= MAX_INTENTOS;
        ejecutar("INSERT INTO bloqueos_cuenta (usuario, fallos, ultimo_fallo, bloqueada) VALUES (?,?,?,?) "
               + "ON DUPLICATE KEY UPDATE fallos=VALUES(fallos), ultimo_fallo=VALUES(ultimo_fallo), bloqueada=VALUES(bloqueada)",
                 k, fallos, Timestamp.from(Instant.now()), bloquear);
        return bloquear;
    }

    /** Login correcto: se borra el historial de ese usuario. */
    public void limpiar(String usuario) {
        ejecutar("DELETE FROM bloqueos_cuenta WHERE usuario=?", clave(usuario));
    }

    /** Segundos que faltan para poder pedir otro código. 0 = puede pedirlo ya. */
    public long segundosParaReenviar(String usuario) {
        Registro r = leer(clave(usuario));
        if (r == null || r.ultimoEnvio() == null) return 0;
        long s = Duration.between(Instant.now(), r.ultimoEnvio().plus(ESPERA_REENVIO)).toSeconds();
        return Math.max(0, s);
    }

    /**
     * Genera un código nuevo de 6 dígitos para una cuenta bloqueada y guarda su hash.
     * El anterior deja de valer. Devuelve null si la cuenta no está bloqueada.
     */
    public synchronized String nuevoCodigo(String usuario) {
        String k = clave(usuario);
        Registro r = leer(k);
        if (r == null || !r.bloqueada()) return null;
        String codigo = String.format("%06d", AZAR.nextInt(1_000_000));
        Instant ahora = Instant.now();
        ejecutar("UPDATE bloqueos_cuenta SET codigo_hash=?, codigo_expira=?, intentos_codigo=0, ultimo_envio=? WHERE usuario=?",
                 hash(k, codigo), Timestamp.from(ahora.plus(VIDA_CODIGO)), Timestamp.from(ahora), k);
        return codigo;
    }

    /** Comprueba el código. Si es correcto, la cuenta se desbloquea y sus fallos vuelven a cero. */
    public synchronized Verificacion verificarCodigo(String usuario, String codigo) {
        String k = clave(usuario);
        Registro r = leer(k);
        if (r == null || !r.bloqueada() || r.codigoHash() == null) return Verificacion.CADUCADO;
        if (r.intentosCodigo() >= MAX_INTENTOS_CODIGO) return Verificacion.AGOTADO;
        if (Instant.now().isAfter(r.codigoExpira())) return Verificacion.CADUCADO;
        boolean igual = MessageDigest.isEqual(
            hash(k, codigo == null ? "" : codigo.trim()).getBytes(StandardCharsets.US_ASCII),
            r.codigoHash().getBytes(StandardCharsets.US_ASCII));
        if (igual) {
            limpiar(k);
            return Verificacion.DESBLOQUEADA;
        }
        int usados = r.intentosCodigo() + 1;
        ejecutar("UPDATE bloqueos_cuenta SET intentos_codigo=? WHERE usuario=?", usados, k);
        return usados >= MAX_INTENTOS_CODIGO ? Verificacion.AGOTADO : Verificacion.INCORRECTO;
    }

    /** Intentos de código que le quedan al código actual. */
    public int intentosDeCodigoRestantes(String usuario) {
        Registro r = leer(clave(usuario));
        return r == null ? 0 : Math.max(0, MAX_INTENTOS_CODIGO - r.intentosCodigo());
    }

    // ---------------------------------------------------------- altas de cuenta

    /**
     * Segundos que faltan para poder crear otra cuenta desde esta IP.
     * 0 = puede crearla ya.
     */
    public synchronized long segundosParaOtraAlta(String ip) {
        List<Instant> recientes = altasVigentes(ip);
        if (recientes.size() < MAX_ALTAS) return 0;
        Instant masAntigua = recientes.get(0);
        long s = Duration.between(Instant.now(), masAntigua.plus(VENTANA_ALTAS)).toSeconds();
        return Math.max(1, s);
    }

    /** Anota que esta IP acaba de crear una cuenta. */
    public synchronized void anotarAlta(String ip) {
        List<Instant> recientes = altasVigentes(ip);
        recientes.add(Instant.now());
        altas.put(clave(ip), recientes);
    }

    /** Altas de esta IP dentro de la ventana; las viejas se descartan. */
    private List<Instant> altasVigentes(String ip) {
        List<Instant> previas = altas.getOrDefault(clave(ip), List.of());
        List<Instant> vivas = new ArrayList<>();
        for (Instant i : previas) {
            if (Duration.between(i, Instant.now()).compareTo(VENTANA_ALTAS) < 0) vivas.add(i);
        }
        return vivas;
    }

    /** Cuántas cuentas están bloqueadas ahora mismo (para la consola). */
    public long bloqueadas() {
        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement(
                     "SELECT COUNT(*) FROM bloqueos_cuenta WHERE bloqueada=TRUE");
                 ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0;
            } catch (SQLException e) {
                throw new IllegalStateException("No se pudo contar los bloqueos", e);
            }
        }
    }

    /** Devuelve el registro solo si sigue contando: los fallos viejos sin bloqueo se olvidan. */
    private Registro vigente(String clave) {
        Registro r = leer(clave);
        if (r == null) return null;
        boolean dentroDeVentana = r.ultimoFallo() != null
            && Duration.between(r.ultimoFallo(), Instant.now()).compareTo(VENTANA) < 0;
        if (!r.bloqueada() && !dentroDeVentana) {
            limpiar(clave);
            return null;
        }
        return r;
    }

    private Registro leer(String clave) {
        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement(
                     "SELECT * FROM bloqueos_cuenta WHERE usuario=?")) {
                ps.setString(1, clave);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) return null;
                    return new Registro(rs.getInt("fallos"), instante(rs, "ultimo_fallo"),
                        rs.getBoolean("bloqueada"), rs.getString("codigo_hash"), instante(rs, "codigo_expira"),
                        rs.getInt("intentos_codigo"), instante(rs, "ultimo_envio"));
                }
            } catch (SQLException e) {
                throw new IllegalStateException("No se pudo leer el bloqueo de la cuenta", e);
            }
        }
    }

    private void ejecutar(String sql, Object... valores) {
        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
                for (int i = 0; i < valores.length; i++) ps.setObject(i + 1, valores[i]);
                ps.executeUpdate();
            } catch (SQLException e) {
                throw new IllegalStateException("No se pudo guardar el bloqueo de la cuenta", e);
            }
        }
    }

    private static Instant instante(ResultSet rs, String columna) throws SQLException {
        Timestamp t = rs.getTimestamp(columna);
        return t == null ? null : t.toInstant();
    }

    /** SHA-256 de usuario + código: el mismo código en otra cuenta da otro hash. */
    private static String hash(String usuario, String codigo) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256")
                .digest((usuario + ":" + codigo).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(h);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String clave(String usuario) {
        return usuario == null ? "" : usuario.trim().toLowerCase();
    }
}
