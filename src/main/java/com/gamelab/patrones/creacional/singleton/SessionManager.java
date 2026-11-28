package com.gamelab.patrones.creacional.singleton;

import com.gamelab.model.Session;
import com.gamelab.model.User;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * SINGLETON — variante "lazy" con doble verificación (double-checked locking).
 *
 * getInstance() crea la instancia solo la primera vez que se necesita. La palabra
 * clave volatile y el bloque synchronized garantizan que, aunque varios hilos del
 * servidor HTTP llamen a getInstance() a la vez, solo exista UNA instancia.
 *
 * Responsabilidad: crear, validar y cerrar sesiones de usuario (tokens).
 * Tiene sentido que sea único porque todas las peticiones deben consultar
 * el MISMO registro de sesiones activas.
 */
public final class SessionManager {

    private static volatile SessionManager instance;

    public static final String COOKIE_NAME = "GAMELAB_SESSION";
    private static final Duration TTL = Duration.ofHours(8);

    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();

    private SessionManager() {
        // Protección extra contra reflexión: si ya existe, no permitir otra.
        if (instance != null) {
            throw new IllegalStateException("Use SessionManager.getInstance()");
        }
    }

    public static SessionManager getInstance() {
        if (instance == null) {                         // 1ª verificación (sin bloqueo, rápida)
            synchronized (SessionManager.class) {
                if (instance == null) {                 // 2ª verificación (con bloqueo)
                    instance = new SessionManager();
                }
            }
        }
        return instance;
    }

    /** Crea una sesión nueva para el usuario y devuelve su token. */
    public Session create(User user) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Session s = new Session(token, user, Instant.now().plus(TTL));
        sessions.put(token, s);
        return s;
    }

    /** Devuelve la sesión si el token existe y no ha expirado. */
    public Optional<Session> validate(String token) {
        if (token == null) return Optional.empty();
        Session s = sessions.get(token);
        if (s == null) return Optional.empty();
        if (s.isExpired()) {
            sessions.remove(token);
            return Optional.empty();
        }
        return Optional.of(s);
    }

    public void invalidate(String token) {
        if (token != null) sessions.remove(token);
    }

    public int activeCount() {
        sessions.values().removeIf(Session::isExpired);
        return sessions.size();
    }
}
