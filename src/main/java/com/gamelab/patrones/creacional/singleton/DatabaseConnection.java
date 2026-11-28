package com.gamelab.patrones.creacional.singleton;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * SINGLETON — el ejemplo clásico: la conexión a la base de datos.
 *
 * Variante "lazy" con doble verificación (double-checked locking):
 *  - constructor privado                     → nadie puede hacer "new DatabaseConnection()"
 *  - campo estático volatile "instance"      → la única instancia
 *  - getInstance() sincronizado solo la 1ª vez → thread-safe y rápido
 *
 * ¿Por qué Singleton? Abrir una conexión a MySQL es costoso (socket, autenticación,
 * handshake). Si cada petición HTTP abriera la suya, el servidor se quedaría sin
 * conexiones. Con una única instancia, toda la aplicación comparte la misma conexión
 * y el mismo punto de configuración (db.properties).
 */
public final class DatabaseConnection {

    private static volatile DatabaseConnection instance;

    private final String url;
    private final String user;
    private final String password;
    private Connection connection;

    private DatabaseConnection() {
        if (instance != null) throw new IllegalStateException("Use DatabaseConnection.getInstance()");
        Properties p = new Properties();
        try (InputStream in = DatabaseConnection.class.getResourceAsStream("/db.properties")) {
            if (in != null) p.load(in);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo leer db.properties", e);
        }
        // Las variables de entorno tienen prioridad (útil para otro PC o para el profesor)
        url      = env("DB_URL",      p.getProperty("db.url"));
        user     = env("DB_USER",     p.getProperty("db.user"));
        password = env("DB_PASSWORD", p.getProperty("db.password"));
        connect();
        inicializarEsquema();
    }

    /** Punto de acceso global. Doble verificación: rápido cuando ya existe, seguro cuando no. */
    public static DatabaseConnection getInstance() {
        if (instance == null) {
            synchronized (DatabaseConnection.class) {
                if (instance == null) {
                    instance = new DatabaseConnection();
                }
            }
        }
        return instance;
    }

    /**
     * Devuelve la conexión compartida. Si MySQL la cerró (timeout, reinicio), la vuelve a abrir.
     * Es synchronized porque una misma java.sql.Connection no debe usarse desde varios hilos a la vez;
     * los repositorios también sincronizan sus consultas sobre esta instancia.
     */
    public synchronized Connection getConnection() {
        try {
            if (connection == null || connection.isClosed() || !connection.isValid(2)) {
                System.out.println("[DatabaseConnection] reconectando a MySQL…");
                connect();
            }
        } catch (SQLException e) {
            connect();
        }
        return connection;
    }

    public String getUrl() {
        return url;
    }

    private void connect() {
        try {
            connection = DriverManager.getConnection(url, user, password);
        } catch (SQLException e) {
            throw new IllegalStateException(
                "No se pudo conectar a MySQL (" + url + ", usuario '" + user + "').\n" +
                "  ¿Está corriendo MySQL? ¿Ejecutaste  sudo mysql < src/main/resources/db/setup.sql ?\n" +
                "  Detalle: " + e.getMessage(), e);
        }
    }

    /**
     * Ejecuta db/schema.sql (tablas + datos iniciales) y después db/catalogo_extendido.sql
     * (catálogo ampliado generado desde Icecat). Ambos usan INSERT IGNORE.
     */
    private void inicializarEsquema() {
        ejecutarScript("/db/schema.sql", true);
        ejecutarScript("/db/catalogo_extendido.sql", false);
    }

    private void ejecutarScript(String recurso, boolean obligatorio) {
        String sql;
        try (InputStream in = DatabaseConnection.class.getResourceAsStream(recurso)) {
            if (in == null) {
                if (obligatorio) throw new IllegalStateException("No se encontró " + recurso);
                return;
            }
            sql = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo leer " + recurso, e);
        }
        try (Statement st = connection.createStatement()) {
            for (String sentencia : dividir(sql)) st.execute(sentencia);
        } catch (SQLException e) {
            throw new IllegalStateException("Error al ejecutar " + recurso + ": " + e.getMessage(), e);
        }
    }

    /** Separa el script en sentencias: cada una termina con ';' al final de línea. Ignora comentarios. */
    private static List<String> dividir(String script) {
        List<String> out = new ArrayList<>();
        StringBuilder actual = new StringBuilder();
        for (String linea : script.split("\n")) {
            String l = linea.strip();
            if (l.isEmpty() || l.startsWith("--")) continue;
            actual.append(linea).append('\n');
            if (l.endsWith(";")) {
                out.add(actual.toString().strip());
                actual.setLength(0);
            }
        }
        return out;
    }

    private static String env(String nombre, String porDefecto) {
        String v = System.getenv(nombre);
        return (v == null || v.isBlank()) ? porDefecto : v;
    }
}
