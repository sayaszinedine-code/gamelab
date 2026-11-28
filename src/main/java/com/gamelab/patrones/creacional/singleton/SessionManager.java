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
    /** Último uso de cada sesión (inactividad) y última vez que se comprobó la cuenta en la base. */
    private final Map<String, Long> ultimoUso = new ConcurrentHashMap<>();
    private final Map<String, Long> ultimaRevision = new ConcurrentHashMap<>();

    /** Sin uso durante este tiempo, la sesión se cierra (por defecto 2 h). */
    private static long inactividadMs() { return Long.getLong("sesion.inactividadSeg", 2 * 3600L) * 1000; }
    /** Cada cuánto se vuelve a mirar la cuenta en MySQL: si se borró o cambió de rol, la sesión se cierra (por defecto 60 s). */
    private static long revisionMs() { return Long.getLong("sesion.revalidarSeg", 60L) * 1000; }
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
        long ahora = System.currentTimeMillis();
        ultimoUso.put(token, ahora);
        ultimaRevision.put(token, ahora);
        return s;
    }

    /** Devuelve la sesión si el token existe y no ha expirado. */
    public Optional<Session> validate(String token) {
        if (token == null) return Optional.empty();
        Session s = sessions.get(token);
        if (s == null) return Optional.empty();
        long ahora = System.currentTimeMillis();
        if (s.isExpired() || ahora - ultimoUso.getOrDefault(token, 0L) > inactividadMs()) {
            invalidate(token);
            return Optional.empty();
        }
        if (ahora - ultimaRevision.getOrDefault(token, 0L) >= revisionMs()) {
            // La cuenta pudo borrarse o cambiar de rol después del login: el rol guardado en la sesión ya no vale.
            var cuenta = UserRepository.getInstance().findByUsername(s.user().username());
            if (cuenta.isEmpty() || !cuenta.get().role().equals(s.user().role())) {
                invalidate(token);
                return Optional.empty();
            }
            ultimaRevision.put(token, ahora);
        }
        ultimoUso.put(token, ahora);
        return Optional.of(s);
    }

    public void invalidate(String token) {
        if (token == null) return;
        sessions.remove(token);
        ultimoUso.remove(token);
        ultimaRevision.remove(token);
    }

    /** Cierra todas las sesiones de la cuenta salvo {@code excepto} (p. ej. tras cambiar la contraseña). */
    public void invalidarDe(String usuario, String excepto) {
        for (var e : sessions.entrySet())
            if (e.getValue().user().username().equals(usuario) && !e.getKey().equals(excepto)) invalidate(e.getKey());
    }

    public int activeCount() {
        long ahora = System.currentTimeMillis();
        for (var e : sessions.entrySet())
            if (e.getValue().isExpired() || ahora - ultimoUso.getOrDefault(e.getKey(), 0L) > inactividadMs()) invalidate(e.getKey());
        return sessions.size();
    }
}
