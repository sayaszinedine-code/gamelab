package com.gamelab.patrones.creacional.singleton;

import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * SINGLETON — generador de DNI SINTÉTICOS (ficticios, solo para pruebas).
 *
 * Genera 8 dígitos al azar con SecureRandom, comprueba en MySQL que el número no exista
 * en dni_sinteticos, usuarios ni clientes (si se repite, vuelve a sortear), lo inserta en
 * dni_sinteticos y lo devuelve. La comprobación y el INSERT van en la misma transacción
 * y dentro del monitor de la conexión, así dos peticiones a la vez nunca reciben el mismo.
 *
 * Es Singleton porque la regla "no repetir" necesita UN solo punto que reparta números:
 * dos generadores sueltos podrían sortear el mismo DNI entre la comprobación y el INSERT.
 *
 * Los DNI generados empiezan por 9 (rango 90000000–99999999): así se distinguen de un
 * vistazo de los DNI de demostración (1000000x) y quedan rotulados como FICTICIOS.
 */
public final class GeneradorDniSintetico {

    private static final GeneradorDniSintetico INSTANCE = new GeneradorDniSintetico();
    /** Intentos antes de rendirse (con 10 millones de números posibles, nunca debería pasar). */
    public static final int MAX_SORTEOS = 50;

    private final SecureRandom azar = new SecureRandom();
    private final DatabaseConnection db = DatabaseConnection.getInstance();

    private GeneradorDniSintetico() {}

    public static GeneradorDniSintetico getInstance() { return INSTANCE; }

    /** Resultado de una generación: el DNI y cuántas veces hubo que sortear. */
    public record Generado(String dni, int sorteos) {}

    /** Genera, comprueba que no se repita, inserta y devuelve un DNI ficticio. */
    public Generado generar(String creadoPor) throws SQLException {
        synchronized (db) {
            Connection c = db.getConnection();
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                for (int sorteo = 1; sorteo <= MAX_SORTEOS; sorteo++) {
                    String dni = sortear();
                    if (existe(c, dni)) {
                        System.out.printf("[DNI sintético] %s ya existe; se sortea otro%n", dni);
                        continue;
                    }
                    try (PreparedStatement ps = c.prepareStatement("INSERT INTO dni_sinteticos (dni, creado_por) VALUES (?, ?)")) {
                        ps.setString(1, dni);
                        ps.setString(2, creadoPor);
                        ps.executeUpdate();
                    }
                    c.commit();
                    System.out.printf("[DNI sintético] %s insertado por %s (sorteos: %d)%n", dni, creadoPor, sorteo);
                    return new Generado(dni, sorteo);
                }
                throw new IllegalStateException("No se encontró un DNI libre tras " + MAX_SORTEOS + " sorteos");
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(auto);
            }
        }
    }

    /** 8 dígitos, el primero un 9 (ver comentario de la clase). Visible para la demo. */
    String sortear() {
        return "9" + String.format("%07d", azar.nextInt(10_000_000));
    }

    /** ¿El número ya está en uso como DNI sintético, de una cuenta o de un cliente? */
    private static boolean existe(Connection c, String dni) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT (SELECT COUNT(*) FROM dni_sinteticos WHERE dni=?) + (SELECT COUNT(*) FROM usuarios WHERE dni=?) + (SELECT COUNT(*) FROM clientes WHERE dni=?)")) {
            ps.setString(1, dni);
            ps.setString(2, dni);
            ps.setString(3, dni);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() && rs.getInt(1) > 0; }
        }
    }

    /** ¿Lo creó este generador? (la verificación de identidad lo trata como simulado). */
    public boolean esSintetico(String dni) {
        return consultar(dni).isPresent();
    }

    /** SELECT de la fila, para demostrar que quedó guardado en la base. */
    public Optional<Map<String, String>> consultar(String dni) {
        if (dni == null || !dni.matches("[0-9]{8}")) return Optional.empty();
        List<Map<String, String>> filas = filas("SELECT dni, creado, creado_por, COALESCE(usado_en,'') usado_en FROM dni_sinteticos WHERE dni=?", dni);
        return filas.isEmpty() ? Optional.empty() : Optional.of(filas.get(0));
    }

    /** Últimos generados, del más nuevo al más viejo. */
    public List<Map<String, String>> ultimos(int cuantos) {
        return filas("SELECT dni, creado, creado_por, COALESCE(usado_en,'') usado_en FROM dni_sinteticos ORDER BY creado DESC, dni DESC LIMIT " + Math.max(1, Math.min(cuantos, 100)));
    }

    /** Anota dónde se usó (por ejemplo "cliente 57" o "cuenta ana_23"). Solo la primera vez. */
    public void marcarUso(String dni, String usadoEn) {
        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement("UPDATE dni_sinteticos SET usado_en=? WHERE dni=? AND usado_en IS NULL")) {
                ps.setString(1, usadoEn);
                ps.setString(2, dni);
                ps.executeUpdate();
            } catch (SQLException e) {
                System.err.println("[DNI sintético] No se pudo anotar el uso: " + e.getMessage());
            }
        }
    }

    public long total() {
        List<Map<String, String>> f = filas("SELECT COUNT(*) n FROM dni_sinteticos");
        return f.isEmpty() ? 0 : Long.parseLong(f.get(0).get("n"));
    }

    private List<Map<String, String>> filas(String sql, Object... args) {
        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
                for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]);
                try (ResultSet rs = ps.executeQuery()) {
                    List<Map<String, String>> out = new ArrayList<>();
                    var meta = rs.getMetaData();
                    while (rs.next()) {
                        Map<String, String> fila = new LinkedHashMap<>();
                        for (int i = 1; i <= meta.getColumnCount(); i++) fila.put(meta.getColumnLabel(i), rs.getString(i));
                        out.add(fila);
                    }
                    return out;
                }
            } catch (SQLException e) {
                throw new IllegalStateException("No se pudo consultar dni_sinteticos: " + e.getMessage(), e);
            }
        }
    }
}
