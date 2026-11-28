package com.gamelab.patrones.estructural.decorator;

import com.gamelab.model.Json;
import com.gamelab.model.Session;
import com.gamelab.patrones.creacional.singleton.SessionManager;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * DECORATOR concreto: "permite solo estos roles".
 *
 * Va DENTRO de ConSesion, que ya comprobó que hay sesión y la dejó en el
 * atributo "sesion". Si el rol de esa sesión no está en la lista, responde
 * 403 y el manejador decorado ni se entera de la petición:
 *
 *     new ConBitacora( new ConSesion( new ConRol(new ClienteHandler(), "ADMIN") ) )
 *
 * Con {@link #alEscribir} el rol solo se exige en POST, PUT y DELETE: así una
 * misma ruta puede ser de lectura para todos y de escritura para uno solo.
 * Con {@link #enMetodos} se elige exactamente qué métodos controla; por ejemplo,
 * el vendedor CREA clientes (POST) pero editarlos (PUT) o borrarlos (DELETE) es
 * solo del administrador. Los decoradores se apilan:
 *
 *     new ConRol( ConRol.enMetodos(h, Set.of("PUT","DELETE"), "ADMIN"), "ADMIN", "VENDEDOR")
 *
 * Es lo que separa a los dos perfiles de personal:
 *   ADMIN    → todo (catálogo, clientes, empresas, reportes, panel, stock, alertas)
 *   VENDEDOR → pedidos y consulta del catálogo; el resto devuelve 403
 */
public class ConRol extends ManejadorDecorador {

    private final Set<String> permitidos;
    /** Qué métodos HTTP controla este decorador; los demás pasan sin mirar el rol. */
    private final Predicate<String> controla;

    public ConRol(HttpHandler envuelto, String... roles) {
        this(envuelto, metodo -> true, roles);
    }

    private ConRol(HttpHandler envuelto, Predicate<String> controla, String... roles) {
        super(envuelto);
        this.permitidos = Set.of(roles);
        this.controla = controla;
    }

    /** Lectura (GET) libre para cualquier sesión; escribir exige uno de estos roles. */
    public static ConRol alEscribir(HttpHandler envuelto, String... roles) {
        return new ConRol(envuelto, metodo -> !"GET".equals(metodo), roles);
    }

    /** Solo controla los métodos indicados (en mayúsculas); el resto pasa al siguiente. */
    public static ConRol enMetodos(HttpHandler envuelto, Set<String> metodos, String... roles) {
        return new ConRol(envuelto, metodos::contains, roles);
    }

    @Override
    public void handle(HttpExchange ex) throws IOException {
        if (!controla.test(ex.getRequestMethod().toUpperCase())) {
            delegar(ex);
            return;
        }
        Session sesion = (Session) ex.getAttribute(ConSesion.ATRIBUTO);
        if (sesion == null) sesion = SessionManager.getInstance().validate(token(ex)).orElse(null);
        String rol = sesion == null ? "" : sesion.user().role();
        if (permitidos.contains(rol)) {
            delegar(ex);
            return;
        }
        System.out.printf("[Permisos] %s '%s' intentó %s %s → 403 (requiere %s)%n", rol,
                sesion == null ? "?" : sesion.user().username(), ex.getRequestMethod(), ex.getRequestURI().getPath(), permitidos);
        String requiere = permitidos.stream().sorted().map(r -> "\"" + r + "\"").collect(Collectors.joining(","));
        byte[] cuerpo = ("{\"ok\":false,\"error\":\"" + Json.esc(mensaje()) + "\",\"rol\":\"" + Json.esc(rol)
                + "\",\"requiere\":[" + requiere + "]}").getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(403, cuerpo.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(cuerpo);
        }
    }

    private String mensaje() {
        if (permitidos.equals(Set.of("ADMIN"))) return "Acceso denegado: solo el administrador";
        if (permitidos.equals(Set.of("USER"))) return "Acceso denegado: solo las cuentas de cliente";
        if (permitidos.equals(Set.of("ADMIN", "VENDEDOR"))) return "Acceso denegado: solo el personal de la tienda (administrador o vendedor)";
        return "Acceso denegado: tu rol no tiene permiso para esta acción";
    }

    private static String token(HttpExchange ex) {
        List<String> cookies = ex.getRequestHeaders().get("Cookie");
        if (cookies == null) return null;
        for (String cabecera : cookies) {
            for (String c : cabecera.split(";")) {
                String[] kv = c.trim().split("=", 2);
                if (kv.length == 2 && kv[0].equals(SessionManager.COOKIE_NAME)) return kv[1];
            }
        }
        return null;
    }
}
