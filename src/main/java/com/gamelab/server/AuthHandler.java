package com.gamelab.server;

import com.gamelab.identidad.VerificacionIdentidad;
import com.gamelab.model.Json;
import com.gamelab.validation.AuthValidation;
import com.gamelab.model.Session;
import com.gamelab.model.User;
import com.gamelab.notificaciones.CodigosDesbloqueo;
import com.gamelab.patrones.creacional.singleton.ClienteRepository;
import com.gamelab.patrones.creacional.singleton.ControlDeIntentos;
import com.gamelab.patrones.creacional.singleton.GeneradorDniSintetico;
import com.gamelab.patrones.creacional.singleton.SessionManager;
import com.gamelab.patrones.creacional.singleton.UserRepository;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Endpoints de autenticación. El identificador principal es el DNI (8 dígitos):
 *   POST /api/login          (dni, password) → sesión de cliente   (rol USER)
 *   POST /api/login/admin    (dni, password) → sesión de personal  (rol ADMIN)
 *   POST /api/login/vendedor (dni, password) → sesión de vendedor  (rol VENDEDOR)
 *     Cada acceso exige SU rol: entrar por la puerta equivocada cuenta como fallo.
 *     Las cuentas antiguas que aún no tienen DNI pueden enviar (usuario, password).
 *   POST /api/register/dni      (dni)             → verifica el DNI (RENIEC o SIMULACIÓN rotulada)
 *   POST /api/register (dni, usuario, correo, password, password2, acepto) → crea la cuenta y abre sesión
 *   POST /api/login/codigo      (cuenta)          → reenvía el código de desbloqueo
 *   POST /api/login/desbloquear (cuenta, codigo)  → desbloquea la cuenta con el código
 *   POST /api/logout                              → invalida la sesión
 *   GET  /api/me                                  → usuario actual o 401
 *   GET  /api/cuenta                              → datos de la propia cuenta (con DNI)
 *   POST /api/cuenta/clave (actual, nueva, nueva2) → cambia la propia contraseña
 *
 * Observa que NUNCA se hace "new": siempre se usa getInstance() de los Singletons.
 */
public class AuthHandler implements HttpHandler {

    private final UserRepository users = UserRepository.getInstance();
    private final SessionManager sessions = SessionManager.getInstance();
    private final ControlDeIntentos intentos = ControlDeIntentos.getInstance();
    /** Última verificación de DNI por IP: frena el uso del registro para consultar DNI en masa. */
    private static final Map<String, Long> ULTIMA_VERIFICACION = new ConcurrentHashMap<>();
    /** Logins fallidos por IP (10 min): frena probar una contraseña en miles de DNI distintos. */
    private static final Limitador FALLOS_POR_IP = new Limitador(Integer.getInteger("login.maxFallosIp", 20), 10 * 60_000L);
    /** Contraseña actual incorrecta al cambiarla, por cuenta (15 min). */
    private static final Limitador FALLOS_CAMBIO_CLAVE = new Limitador(5, 15 * 60_000L);
    /** Hash de relleno: si la cuenta no existe se calcula igual un PBKDF2, así el tiempo de respuesta no delata qué DNI tienen cuenta. */
    private static final String HASH_RELLENO = com.gamelab.patrones.creacional.singleton.ClaveSegura.crear("relleno-" + System.nanoTime());
    /** Último intento de registro por IP: el registro también consulta RENIEC. */
    private static final Map<String, Long> ULTIMO_REGISTRO = new ConcurrentHashMap<>();

    @Override
    public void handle(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        String method = ex.getRequestMethod();
        try {
            switch (path) {
                case "/api/login", "/api/login/admin", "/api/login/vendedor" -> { if (post(ex, method)) login(ex); }
                case "/api/login/codigo"      -> { if (post(ex, method)) reenviarCodigo(ex); }
                case "/api/login/desbloquear" -> { if (post(ex, method)) desbloquear(ex); }
                case "/api/register/dni" -> { if (post(ex, method)) verificarDni(ex); }
                case "/api/register" -> { if (post(ex, method)) register(ex); }
                case "/api/logout" -> { if (post(ex, method)) logout(ex); }
                case "/api/me"     -> me(ex);
                case "/api/cuenta" -> cuenta(ex);
                case "/api/cuenta/clave" -> { if (post(ex, method)) cambiarClave(ex); }
                default            -> Http.json(ex, 404, Json.error("No encontrado"));
            }
        } catch (IllegalArgumentException e) {
            Http.json(ex, 400, Json.error("Formulario inválido o demasiado grande."));
        } catch (Exception e) {
            Http.json(ex, 500, Json.error("No se pudo procesar la solicitud. Inténtalo nuevamente."));
        }
    }

    private boolean post(HttpExchange ex, String method) throws IOException {
        if (!"POST".equalsIgnoreCase(method)) {
            Http.json(ex, 405, Json.error("Método no permitido"));
            return false;
        }
        return true;
    }

    // ------------------------------------------------------------------ login

    /** Con quién se intenta entrar: la cuenta (si existe) y la clave del contador de intentos. */
    private record Identificacion(Optional<User> cuenta, String claveBloqueo) {}

    /**
     * Resuelve el DNI (o el usuario, en cuentas antiguas) a su cuenta. Si la cuenta existe,
     * los intentos se cuentan sobre ella; si no existe, sobre "dni:12345678". Así entrar por
     * DNI o por usuario suma en el MISMO contador, y un DNI inexistente se bloquea igual que
     * uno real (no se revela cuál existe).
     */
    private Identificacion identificar(String identificador) {
        if (identificador.matches("[0-9]{8}")) {
            Optional<User> u = users.findByDni(identificador);
            return new Identificacion(u, u.map(User::username).orElse("dni:" + identificador));
        }
        Optional<User> u = users.findByUsername(identificador);
        return new Identificacion(u, u.map(User::username).orElse(identificador.trim().toLowerCase(Locale.ROOT)));
    }

    /** null si el identificador tiene formato válido (DNI de 8 dígitos o usuario antiguo). */
    private static String errorIdentificador(String id, boolean esDni) {
        if (esDni) return id.matches("[0-9]{8}") ? null : "El DNI debe tener exactamente 8 dígitos, solo números.";
        return AuthValidation.username(id);
    }

    private void login(HttpExchange ex) throws IOException {
        Map<String, String> form = Http.readForm(ex);
        String dni = form.getOrDefault("dni", "").strip();
        boolean porDni = !dni.isEmpty() || !form.containsKey("usuario");
        String identificador = porDni ? dni : form.getOrDefault("usuario", "");
        String password = form.getOrDefault("password", "");

        String error = errorIdentificador(identificador, porDni);
        if (error == null) error = AuthValidation.loginPassword(password);
        if (error != null) {
            Http.json(ex, 400, Json.error(error));
            return;
        }
        String ip = Http.ipCliente(ex);
        if (!FALLOS_POR_IP.permitido(ip)) {
            Http.json(ex, 429, Json.error("Demasiados intentos fallidos desde este equipo. Espera unos minutos e inténtalo de nuevo."));
            return;
        }
        Identificacion id = identificar(identificador);
        // Freno a la fuerza bruta: si la cuenta está bloqueada, ni se consulta la contraseña.
        if (intentos.estaBloqueada(id.claveBloqueo())) {
            Http.json(ex, 423, bloqueada(
                "Tu cuenta está bloqueada por intentos fallidos. Escribe el código que enviamos a tu correo."));
            return;
        }

        if (id.cuenta().isEmpty()) com.gamelab.patrones.creacional.singleton.ClaveSegura.coincide(password, HASH_RELLENO);
        Optional<User> user = id.cuenta().flatMap(c -> users.authenticate(c.username(), password));
        if (user.isEmpty() || !rolDelAcceso(ex).equals(user.get().role())) {
            FALLOS_POR_IP.registrar(ip);
            if (intentos.registrarFallo(id.claveBloqueo())) {
                // Cuarto fallo seguido: se bloquea y se envía el primer código (si la cuenta existe).
                CodigosDesbloqueo.enviar(id.claveBloqueo(), intentos.nuevoCodigo(id.claveBloqueo()));
                Http.json(ex, 423, bloqueada(
                    "Demasiados intentos fallidos: tu cuenta quedó bloqueada. Si tiene un correo registrado, te enviamos un código de 6 dígitos para desbloquearla."));
                return;
            }
            int quedan = intentos.intentosRestantes(id.claveBloqueo());
            // Mismo mensaje exista o no la cuenta: no se revela qué DNI están registrados.
            Http.json(ex, 401, Json.error((porDni ? "DNI" : "Usuario") + " o contraseña incorrectos. Te "
                + (quedan == 1 ? "queda 1 intento" : "quedan " + quedan + " intentos") + " antes de que se bloquee la cuenta."));
            return;
        }

        intentos.limpiar(id.claveBloqueo());            // login correcto: se borra el contador
        Session s = sessions.create(user.get());
        Http.setSessionCookie(ex, s.token(), 8 * 3600);
        System.out.printf("[login] %s inició sesión con %s (sesiones activas: %d)%n", user.get().username(),
            porDni ? "DNI" : "usuario", sessions.activeCount());
        Http.json(ex, 200, "{\"ok\":true,\"usuario\":" + conIdentidad(user.get()) + "}");
    }

    /** Rol que exige cada pantalla de acceso. */
    private static String rolDelAcceso(HttpExchange ex) {
        return switch (ex.getRequestURI().getPath()) {
            case "/api/login/admin"    -> "ADMIN";
            case "/api/login/vendedor" -> "VENDEDOR";
            default                    -> "USER";
        };
    }

    /** Respuesta de cuenta bloqueada: la página muestra la pantalla para escribir el código. */
    private static String bloqueada(String msg) {
        return "{\"ok\":false,\"bloqueada\":true,\"error\":\"" + Json.esc(msg) + "\"}";
    }

    /** La cuenta del formulario de desbloqueo: "cuenta" (DNI o usuario); "usuario" por compatibilidad. */
    private String claveDelFormulario(Map<String, String> form) {
        String cuenta = form.getOrDefault("cuenta", form.getOrDefault("usuario", "")).strip();
        boolean esDni = cuenta.matches("[0-9]+");
        if (errorIdentificador(cuenta, esDni) != null) return null;
        return identificar(cuenta).claveBloqueo();
    }

    private void reenviarCodigo(HttpExchange ex) throws IOException {
        String clave = claveDelFormulario(Http.readForm(ex));
        if (clave == null) {
            Http.json(ex, 400, Json.error("DNI o usuario no válido."));
            return;
        }
        long espera = intentos.segundosParaReenviar(clave);
        if (espera > 0) {
            Http.json(ex, 429, "{\"ok\":false,\"espera\":" + espera + ",\"error\":\"Espera " + espera + " s para pedir otro código.\"}");
            return;
        }
        String codigo = intentos.nuevoCodigo(clave);
        if (codigo != null) CodigosDesbloqueo.enviar(clave, codigo);
        // Misma respuesta aunque la cuenta no esté bloqueada o no exista.
        Http.json(ex, 200, "{\"ok\":true,\"mensaje\":\"Si la cuenta está bloqueada y tiene correo, te enviamos un código nuevo. El anterior ya no sirve.\"}");
    }

    private void desbloquear(HttpExchange ex) throws IOException {
        Map<String, String> form = Http.readForm(ex);
        String clave = claveDelFormulario(form);
        String codigo = form.getOrDefault("codigo", "").trim();
        if (clave == null || !codigo.matches("\\d{6}")) {
            Http.json(ex, 400, Json.error("Escribe el código de 6 dígitos que recibiste."));
            return;
        }
        switch (intentos.verificarCodigo(clave, codigo)) {
            case DESBLOQUEADA -> {
                System.out.printf("[Desbloqueo] La cuenta '%s' se desbloqueó con su código%n", clave);
                Http.json(ex, 200, "{\"ok\":true,\"mensaje\":\"Cuenta desbloqueada. Ya puedes iniciar sesión con tu contraseña.\"}");
            }
            case INCORRECTO -> {
                int quedan = intentos.intentosDeCodigoRestantes(clave);
                Http.json(ex, 400, Json.error("Código incorrecto. Te " + (quedan == 1 ? "queda 1 intento" : "quedan " + quedan + " intentos") + " con este código."));
            }
            case AGOTADO -> Http.json(ex, 400, Json.error("Agotaste los intentos de este código. Pide uno nuevo."));
            case CADUCADO -> Http.json(ex, 400, Json.error("El código caducó o ya no es válido. Pide uno nuevo."));
        }
    }

    // ------------------------------------------------------------------ registro

    /** Paso 1 del registro: verifica el DNI y devuelve el nombre (real o SIMULADO, rotulado). */
    private void verificarDni(HttpExchange ex) throws IOException {
        String dni = Http.readForm(ex).getOrDefault("dni", "").strip();
        if (!dni.matches("[0-9]{8}")) {
            Http.json(ex, 400, Json.error("El DNI debe tener exactamente 8 dígitos, solo números."));
            return;
        }
        String ip = Http.ipCliente(ex);
        long ahora = System.currentTimeMillis();
        Long antes = ULTIMA_VERIFICACION.put(ip, ahora);
        if (antes != null && ahora - antes < 3000) {
            Http.json(ex, 429, Json.error("Espera unos segundos antes de verificar otro DNI."));
            return;
        }
        if (users.dniEnUso(dni)) {
            Http.json(ex, 409, Json.error("Ya existe una cuenta con ese DNI. Inicia sesión con él."));
            return;
        }
        var r = VerificacionIdentidad.verificar(dni);
        Http.json(ex, r.codigoHttp(), r.jsonPublico());
    }

    /** "QUISPE ROJAS, ANA LUCÍA" → "Ana Lucía Quispe" (máx. 40 letras, como exige AuthValidation.name). */
    private static String nombreParaCuenta(VerificacionIdentidad.Resultado r) {
        String completo = (r.persona().nombres() + " " + r.persona().apellidoPaterno()).replaceAll("[^\\p{L}\\p{M} ]", " ");
        StringBuilder out = new StringBuilder();
        for (String palabra : AuthValidation.normalizeName(completo).split(" ")) {
            if (palabra.isEmpty()) continue;
            String p = palabra.substring(0, 1).toUpperCase(Locale.ROOT) + palabra.substring(1).toLowerCase(Locale.ROOT);
            if (out.length() + p.length() + 1 > 40) break;
            if (out.length() > 0) out.append(' ');
            out.append(p);
        }
        return out.toString();
    }

    private void register(HttpExchange ex) throws IOException {
        Map<String, String> form = Http.readForm(ex);
        String dni      = form.getOrDefault("dni", "").strip();
        String usuario  = form.getOrDefault("usuario", "");
        String correo   = form.getOrDefault("correo", "");
        String password = form.getOrDefault("password", "");
        String password2 = form.getOrDefault("password2", "");

        if (!"true".equals(form.get("acepto"))) {
            Http.json(ex, 400, Json.error("Debes aceptar los términos de uso."));
            return;
        }
        if (!dni.matches("[0-9]{8}")) {
            Http.json(ex, 400, Json.error("El DNI debe tener exactamente 8 dígitos, solo números."));
            return;
        }
        if (!password.equals(password2)) {
            Http.json(ex, 400, Json.error("Las contraseñas no coinciden"));
            return;
        }

        // Freno al alta masiva de cuentas desde la misma máquina.
        String ip = Http.ipCliente(ex);
        long esperaAlta = intentos.segundosParaOtraAlta(ip);
        if (esperaAlta > 0) {
            Http.json(ex, 429, Json.error(
                "Se han creado varias cuentas desde este equipo. Espera "
                + (esperaAlta / 60 + 1) + " min antes de crear otra."));
            return;
        }
        // Todo lo que se puede revisar sin RENIEC va ANTES: una consulta a RENIEC cuesta dinero y
        // un formulario inválido repetido en bucle agotaría la cuota.
        String errorDatos = AuthValidation.username(usuario);
        if (errorDatos == null) errorDatos = AuthValidation.newPassword(password);
        if (errorDatos == null && (correo.isBlank() || correo.strip().length() > 150 || !ClienteRepository.correoValido(correo.strip())))
            errorDatos = "Escribe un correo válido (ej.: tunombre@gmail.com). Ahí te llegará el código si tu cuenta se bloquea.";
        if (errorDatos == null && users.exists(usuario)) errorDatos = "El usuario «" + usuario + "» ya existe. Elige otro.";
        if (errorDatos == null && users.dniEnUso(dni)) errorDatos = "Ya existe una cuenta con ese DNI. Inicia sesión o pide ayuda al administrador.";
        if (errorDatos != null) {
            Http.json(ex, 400, Json.error(errorDatos));
            return;
        }
        // Una consulta a RENIEC cada 3 s por equipo (la misma regla que el paso «Verificar DNI»).
        long ahora = System.currentTimeMillis();
        Long antes = ULTIMO_REGISTRO.put(ip, ahora);
        if (antes != null && ahora - antes < 3000) {
            Http.json(ex, 429, Json.error("Espera unos segundos e inténtalo de nuevo."));
            return;
        }
        // El servidor vuelve a verificar el DNI: nunca confía en lo que dijo el navegador.
        var verificacion = VerificacionIdentidad.verificar(dni);
        if (!verificacion.ok()) {
            Http.json(ex, 400, Json.error(verificacion.aviso()));
            return;
        }
        // El registro pasa SIEMPRE por la única instancia del repositorio
        UserRepository.Resultado r = users.register(usuario, nombreParaCuenta(verificacion), password, correo, dni, verificacion.fuente());
        if (!r.ok()) {
            Http.json(ex, 400, Json.error(r.error()));
            return;
        }
        if (GeneradorDniSintetico.getInstance().esSintetico(dni)) GeneradorDniSintetico.getInstance().marcarUso(dni, "cuenta " + usuario);
        // La ficha hace que el cliente aparezca en Clientes del admin y del vendedor.
        try {
            ClienteRepository.getInstance().crearDeRegistro(r.user().username(), dni, verificacion.persona().nombres(),
                verificacion.persona().apellidos(), correo);
        } catch (Exception e) {
            System.err.println("[registro] la cuenta " + usuario + " se creó, pero no su ficha de cliente: " + e.getMessage());
        }
        // Registro correcto → se anota el alta y se inicia sesión automáticamente
        intentos.anotarAlta(ip);
        Session s = sessions.create(r.user());
        Http.setSessionCookie(ex, s.token(), 8 * 3600);
        Http.json(ex, 201, "{\"ok\":true,\"usuario\":" + conIdentidad(r.user())
            + ",\"verificacion\":{\"fuente\":\"" + Json.esc(verificacion.fuente()) + "\",\"simulada\":" + verificacion.simulada() + "}}");
    }

    // ------------------------------------------------------------------ sesión y cuenta

    private void logout(HttpExchange ex) throws IOException {
        sessions.invalidate(Http.sessionToken(ex));
        Http.setSessionCookie(ex, "", 0);
        Http.json(ex, 200, "{\"ok\":true}");
    }

    /** {usuario, nombre, rol} + dni y cómo se verificó. */
    private String conIdentidad(User u) {
        var id = users.identidad(u.username());
        String base = u.toJson();
        return base.substring(0, base.length() - 1)
            + ",\"dni\":\"" + Json.esc(id.getOrDefault("dni", "")) + "\""
            + ",\"dniFuente\":\"" + Json.esc(id.getOrDefault("dniFuente", "")) + "\"}";
    }

    private void me(HttpExchange ex) throws IOException {
        Optional<Session> s = Http.currentSession(ex);
        if (s.isEmpty()) {
            Http.json(ex, 401, Json.error("No autenticado"));
            return;
        }
        Http.json(ex, 200, "{\"ok\":true,\"usuario\":" + conIdentidad(s.get().user()) + "}");
    }

    private void cuenta(HttpExchange ex) throws IOException {
        Optional<Session> s = Http.currentSession(ex);
        if (s.isEmpty()) { Http.json(ex, 401, Json.error("Debes iniciar sesión")); return; }
        if (!"GET".equalsIgnoreCase(ex.getRequestMethod())) { Http.json(ex, 405, Json.error("Método no permitido")); return; }
        User u = s.get().user();
        var id = users.identidad(u.username());
        Http.json(ex, 200, "{\"ok\":true,\"usuario\":\"" + Json.esc(u.username()) + "\",\"nombre\":\"" + Json.esc(u.displayName())
            + "\",\"rol\":\"" + Json.esc(u.role()) + "\",\"dni\":\"" + Json.esc(id.getOrDefault("dni", ""))
            + "\",\"dniVerificado\":" + id.getOrDefault("dniVerificado", "false")
            + ",\"dniFuente\":\"" + Json.esc(id.getOrDefault("dniFuente", "")) + "\",\"correo\":\"" + Json.esc(id.getOrDefault("correo", ""))
            + "\",\"creado\":\"" + Json.esc(id.getOrDefault("creado", "")) + "\",\"sesionExpira\":\"" + s.get().expiresAt() + "\"}");
    }

    private void cambiarClave(HttpExchange ex) throws IOException {
        Optional<Session> s = Http.currentSession(ex);
        if (s.isEmpty()) { Http.json(ex, 401, Json.error("Debes iniciar sesión")); return; }
        Map<String, String> f = Http.readForm(ex);
        String nueva = f.getOrDefault("nueva", "");
        if (!nueva.equals(f.getOrDefault("nueva2", ""))) { Http.json(ex, 400, Json.error("La confirmación no coincide con la nueva contraseña.")); return; }
        String usuario = s.get().user().username();
        if (!FALLOS_CAMBIO_CLAVE.permitido(usuario)) { Http.json(ex, 429, Json.error("Demasiados intentos con una contraseña actual incorrecta. Espera 15 minutos.")); return; }
        String error = users.cambiarClave(usuario, f.getOrDefault("actual", ""), nueva);
        if (error != null) {
            if (error.startsWith("La contraseña actual")) FALLOS_CAMBIO_CLAVE.registrar(usuario);
            Http.json(ex, 400, Json.error(error));
            return;
        }
        FALLOS_CAMBIO_CLAVE.olvidar(usuario);
        // Las demás sesiones (otro equipo, una sesión robada) se cierran; esta sigue abierta.
        sessions.invalidarDe(usuario, s.get().token());
        Http.json(ex, 200, "{\"ok\":true,\"mensaje\":\"Contraseña actualizada. Úsala la próxima vez que inicies sesión.\"}");
    }
}
