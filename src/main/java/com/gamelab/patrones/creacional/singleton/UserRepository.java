package com.gamelab.patrones.creacional.singleton;

import com.gamelab.model.User;
import com.gamelab.validation.AuthValidation;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * SINGLETON — variante "Initialization-on-demand holder" (Bill Pugh).
 *
 * La instancia se crea de forma perezosa y thread-safe sin usar synchronized:
 * la JVM garantiza que la clase interna Holder se inicializa una sola vez,
 * justo la primera vez que alguien llama a getInstance().
 *
 * Responsabilidad: registrar usuarios y validar credenciales contra la tabla
 * `usuarios` de MySQL, a través del Singleton DatabaseConnection.
 * Nunca guarda contraseñas en texto plano: solo su hash PBKDF2 con sal (ClaveSegura).
 * Los hashes SHA-256 antiguos se migran solos en el siguiente login correcto.
 */
public final class UserRepository {

    /** Clase interna que contiene la única instancia. */
    private static final class Holder {
        private static final UserRepository INSTANCE = new UserRepository();
    }

    private static final Pattern USUARIO_VALIDO = Pattern.compile("^[a-z0-9_.]{3,20}$");

    private final DatabaseConnection db = DatabaseConnection.getInstance();

    /** Constructor privado: nadie fuera de la clase puede hacer "new UserRepository()". */
    private UserRepository() {
        System.out.printf("[UserRepository] instancia creada · %d usuarios en MySQL%n", count());
    }

    /** Punto de acceso global a la única instancia. */
    public static UserRepository getInstance() {
        return Holder.INSTANCE;
    }

    // ------------------------------------------------------------------ consultas

    public Optional<User> findByUsername(String username) {
        if (username == null) return Optional.empty();
        String u = username.trim().toLowerCase();
        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement(
                    "SELECT usuario, nombre, rol, password_hash FROM usuarios WHERE usuario = ?")) {
                ps.setString(1, u);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) return Optional.empty();
                    return Optional.of(new User(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)));
                }
            } catch (SQLException e) {
                throw new IllegalStateException("Error al consultar usuarios: " + e.getMessage(), e);
            }
        }
    }

    /** Cuenta dueña de ese DNI (login con DNI). */
    public Optional<User> findByDni(String dni) {
        if (dni == null || !dni.matches("[0-9]{8}")) return Optional.empty();
        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement(
                    "SELECT usuario, nombre, rol, password_hash FROM usuarios WHERE dni = ?")) {
                ps.setString(1, dni);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) return Optional.empty();
                    return Optional.of(new User(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)));
                }
            } catch (SQLException e) {
                throw new IllegalStateException("Error al consultar usuarios: " + e.getMessage(), e);
            }
        }
    }

    /** DNI, verificación y correo de la cuenta, para /api/me y «Mi cuenta». */
    public java.util.Map<String, String> identidad(String username) {
        var datos = new java.util.LinkedHashMap<String, String>();
        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement(
                    "SELECT COALESCE(dni,'') dni, dni_verificado, dni_fuente, correo, creado FROM usuarios WHERE usuario = ?")) {
                ps.setString(1, username);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        datos.put("dni", rs.getString("dni"));
                        datos.put("dniVerificado", String.valueOf(rs.getBoolean("dni_verificado")));
                        datos.put("dniFuente", rs.getString("dni_fuente"));
                        datos.put("correo", rs.getString("correo"));
                        datos.put("creado", rs.getString("creado"));
                    }
                }
            } catch (SQLException e) {
                throw new IllegalStateException("Error al consultar usuarios: " + e.getMessage(), e);
            }
        }
        return datos;
    }

    public boolean dniEnUso(String dni) {
        return findByDni(dni).isPresent();
    }

    /**
     * Cambia la contraseña comprobando antes la actual. Devuelve null si salió bien
     * o el mensaje de error. La nueva sigue las reglas de AuthValidation.newPassword.
     */
    public String cambiarClave(String username, String actual, String nueva) {
        Optional<User> u = authenticate(username, actual);
        if (u.isEmpty()) return "La contraseña actual no es correcta.";
        String error = AuthValidation.newPassword(nueva);
        if (error != null) return error;
        if (actual.equals(nueva)) return "La nueva contraseña debe ser distinta de la actual.";
        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement("UPDATE usuarios SET password_hash=? WHERE usuario=?")) {
                ps.setString(1, hash(nueva));
                ps.setString(2, username);
                ps.executeUpdate();
            } catch (SQLException e) {
                return "No se pudo guardar la contraseña. Inténtalo nuevamente.";
            }
        }
        System.out.printf("[cuenta] %s cambió su contraseña%n", username);
        return null;
    }

    public boolean exists(String username) {
        return findByUsername(username).isPresent();
    }

    /** Devuelve el usuario si las credenciales son correctas. */
    public Optional<User> authenticate(String username, String plainPassword) {
        if (AuthValidation.username(username) != null || AuthValidation.loginPassword(plainPassword) != null) return Optional.empty();
        // Las cuentas demo tienen la contraseña publicada en el README: solo valen en modo prueba.
        if (!com.gamelab.ModoPrueba.activo() && com.gamelab.ModoPrueba.esCuentaDemo(username)) return Optional.empty();
        Optional<User> u = findByUsername(username).filter(x -> ClaveSegura.coincide(plainPassword, x.passwordHash()));
        if (u.isPresent() && ClaveSegura.necesitaMigrar(u.get().passwordHash())) return Optional.of(migrar(u.get(), plainPassword));
        return u;
    }

    /** Reemplaza un hash antiguo (SHA-256 sin sal) por PBKDF2 tras un login correcto. */
    private User migrar(User u, String plainPassword) {
        String nuevo = hash(plainPassword);
        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement(
                    "UPDATE usuarios SET password_hash=? WHERE usuario=? AND password_hash=?")) {
                ps.setString(1, nuevo);
                ps.setString(2, u.username());
                ps.setString(3, u.passwordHash());
                if (ps.executeUpdate() == 1) System.out.printf("[cuenta] %s: contraseña migrada a PBKDF2%n", u.username());
            } catch (SQLException e) {
                // El login no falla por esto: se reintenta en el próximo inicio de sesión.
                System.out.printf("[cuenta] no se pudo migrar el hash de %s: %s%n", u.username(), e.getMessage());
                return u;
            }
        }
        return new User(u.username(), u.displayName(), u.role(), nuevo);
    }

    public int count() {
        synchronized (db) {
            try (Statement st = db.getConnection().createStatement();
                 ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM usuarios")) {
                return rs.next() ? rs.getInt(1) : 0;
            } catch (SQLException e) {
                throw new IllegalStateException("Error al contar usuarios: " + e.getMessage(), e);
            }
        }
    }

    // ------------------------------------------------------------------ registro

    /** Resultado del registro: o bien el usuario creado, o bien un mensaje de error. */
    public record Resultado(User user, String error) {
        public boolean ok() { return error == null; }
        static Resultado exito(User u) { return new Resultado(u, null); }
        static Resultado fallo(String msg) { return new Resultado(null, msg); }
    }

    /**
     * Registra un usuario nuevo con rol USER. Es synchronized para que dos registros
     * simultáneos del mismo nombre no puedan colarse entre la comprobación y el INSERT
     * (además, la clave primaria de la tabla lo impide a nivel de base de datos).
     */
    /** Correo de la cuenta ("" si no tiene). */
    public String correoDe(String username) {
        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement(
                    "SELECT correo FROM usuarios WHERE usuario = ?")) {
                ps.setString(1, username);
                try (var rs = ps.executeQuery()) { return rs.next() ? rs.getString(1) : ""; }
            } catch (SQLException e) {
                return "";
            }
        }
    }

    /** Registro sin correo (lo usan las demos de prueba). */
    public Resultado register(String username, String displayName, String plainPassword) {
        return register(username, displayName, plainPassword, null);
    }

    /**
     * Registro con correo. correo == null solo desde las demos; desde la web el correo es
     * obligatorio porque ahí llega el código de desbloqueo de la cuenta.
     */
    public synchronized Resultado register(String username, String displayName, String plainPassword, String correo) {
        return register(username, displayName, plainPassword, correo, null, null);
    }

    /**
     * Registro desde la web: además del correo exige el DNI ya verificado por
     * identidad/VerificacionIdentidad. fuente es 'RENIEC/Decolecta' o 'SIMULACIÓN'.
     */
    public synchronized Resultado register(String username, String displayName, String plainPassword, String correo,
                                           String dni, String fuente) {
        String u = username;
        // Punto único de normalización: da igual quién llame a register(),
        // el nombre llega a la base sin espacios sobrantes ni dobles.
        String n = AuthValidation.normalizeName(displayName);
        String error = AuthValidation.username(u);
        if (error == null) error = AuthValidation.name(n);
        if (error == null) error = AuthValidation.newPassword(plainPassword);
        String c = correo == null ? "" : correo.trim();
        if (error == null && correo != null && (c.isEmpty() || c.length() > 150 || !ClienteRepository.correoValido(c)))
            error = "Escribe un correo válido (ej.: tunombre@gmail.com). Ahí te llegará el código si tu cuenta se bloquea.";
        if (error != null) return Resultado.fallo(error);
        if (exists(u))
            return Resultado.fallo("El usuario «" + u + "» ya existe. Elige otro.");
        if (dni != null && (!dni.matches("[0-9]{8}")))
            return Resultado.fallo("El DNI debe tener exactamente 8 dígitos.");
        if (dni != null && dniEnUso(dni))
            return Resultado.fallo("Ya existe una cuenta con ese DNI. Inicia sesión o pide ayuda al administrador.");

        User nuevo = new User(u, n, "USER", hash(plainPassword));
        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement(
                    "INSERT INTO usuarios (usuario, nombre, correo, rol, password_hash, dni, dni_verificado, dni_fuente) VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
                ps.setString(1, nuevo.username());
                ps.setString(2, nuevo.displayName());
                ps.setString(3, c);
                ps.setString(4, nuevo.role());
                ps.setString(5, nuevo.passwordHash());
                ps.setString(6, dni);
                ps.setBoolean(7, dni != null);
                ps.setString(8, fuente == null ? "" : fuente);
                ps.executeUpdate();
            } catch (SQLException e) {
                return Resultado.fallo("No se pudo guardar el usuario. Inténtalo nuevamente.");
            }
        }
        System.out.printf("[registro] nuevo usuario en MySQL: %s (%s)%s%n", u, n, dni == null ? "" : " · DNI " + dni + " verificado por " + fuente);
        return Resultado.exito(nuevo);
    }

    /** Hash PBKDF2 con sal (ver ClaveSegura). */
    static String hash(String s) {
        return ClaveSegura.crear(s);
    }
}
