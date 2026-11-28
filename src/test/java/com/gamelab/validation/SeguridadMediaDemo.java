package com.gamelab.validation;

import com.gamelab.identidad.VerificacionIdentidad;
import com.gamelab.model.User;
import com.gamelab.patrones.creacional.singleton.DatabaseConnection;
import com.gamelab.patrones.creacional.singleton.SessionManager;
import com.gamelab.patrones.creacional.singleton.UserRepository;
import com.gamelab.patrones.estructural.decorator.ConBitacora;
import com.gamelab.server.AuthHandler;
import com.gamelab.server.Limitador;
import com.gamelab.tienda.TiendaRepository;
import com.sun.net.httpserver.HttpServer;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.util.*;

/**
 * Fallos medios de la revisión del 2026-11-28:
 *   1. Limitador por clave (ventana deslizante) y freno de logins fallidos por IP.
 *   2. Sesiones: cambiar la contraseña cierra las demás; borrar la cuenta, cambiarle el rol o
 *      dejarla inactiva también la cierra.
 *   3. Pedidos sin pagar: caducan y liberan el stock; tope de pedidos pendientes por cliente.
 *   4. La consulta pública de DNI (registro) devuelve el nombre enmascarado.
 * Necesita MySQL; crea datos temporales y los borra al final.
 */
public class SeguridadMediaDemo {

    private static int fallos = 0;

    static void check(String msg, boolean ok) {
        System.out.println((ok ? "[OK] " : "[FALLA] ") + msg);
        if (!ok) fallos++;
    }

    static void sql(Connection c, String q, Object... a) throws Exception {
        try (var s = c.prepareStatement(q)) { for (int i = 0; i < a.length; i++) s.setObject(i + 1, a[i]); s.executeUpdate(); }
    }

    static Map<String, String> form() {
        var m = new HashMap<>(Map.of("nombre", "Cliente Prueba", "correo", "prueba@example.test", "telefono", "900000000",
            "envio", "LIMA", "direccion", "Direccion de prueba 123", "metodo", "TRANSFERENCIA", "clave", UUID.randomUUID().toString()));
        m.putAll(Map.of("departamento", "Lima", "provincia", "Lima", "distrito", "Miraflores", "transferenciaBanco", "BCP", "transferenciaOperacion", "123456"));
        return m;
    }

    public static void main(String[] args) throws Exception {
        // ---------- 1. Limitador ----------
        var lim = new Limitador(3, 60_000);
        boolean tres = lim.registrar("a") && lim.registrar("a") && lim.registrar("a");
        check("Limitador: deja pasar 3 en la ventana", tres);
        check("Limitador: el 4.º queda frenado", !lim.permitido("a") && !lim.registrar("a"));
        check("Limitador: otra clave no se ve afectada", lim.permitido("b"));
        var corto = new Limitador(1, 200);
        corto.registrar("x");
        Thread.sleep(300);
        check("Limitador: al pasar la ventana vuelve a permitir", corto.permitido("x"));

        // Login: tras N fallos desde la misma IP responde 429 sin mirar la contraseña.
        System.setProperty("login.maxFallosIp", "5");
        HttpServer app = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        app.createContext("/api/login", new ConBitacora(new AuthHandler()));
        app.start();
        var http = HttpClient.newHttpClient();
        String base = "http://127.0.0.1:" + app.getAddress().getPort();
        var dnisPrueba = new ArrayList<String>();
        int ultimo = 0;
        for (int i = 0; i < 7; i++) {
            String dni = "79" + String.format("%06d", (int) (Math.random() * 999_999));
            dnisPrueba.add(dni);
            ultimo = http.send(HttpRequest.newBuilder(URI.create(base + "/api/login")).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("dni=" + dni + "&password=Nada1234!")).build(), HttpResponse.BodyHandlers.discarding()).statusCode();
        }
        check("Login: tras 5 fallos desde la misma IP responde 429", ultimo == 429);
        app.stop(0);

        // ---------- 2. Sesiones ----------
        System.setProperty("sesion.revalidarSeg", "0");
        var db = DatabaseConnection.getInstance();
        Connection c = db.getConnection();
        var users = UserRepository.getInstance();
        var sm = SessionManager.getInstance();
        String suf = Long.toString(System.nanoTime() % 1_000_000_000L, 36), u = "tses_" + suf, clave = "Clave123!";
        String laptop = "test-shop-" + suf;
        try {
            check("Cuenta temporal", users.register(u, "Prueba Sesion", clave).ok());
            User user = users.authenticate(u, clave).orElseThrow();
            var actual = sm.create(user);
            var otra = sm.create(user);
            check("Cambiar la clave", users.cambiarClave(u, clave, "Nueva123!") == null);
            sm.invalidarDe(u, actual.token());
            check("Tras cambiar la clave: la otra sesión se cierra", sm.validate(otra.token()).isEmpty());
            check("…y la sesión desde la que se cambió sigue abierta", sm.validate(actual.token()).isPresent());

            sql(c, "UPDATE usuarios SET rol='VENDEDOR' WHERE usuario=?", u);
            check("Cambio de rol: la sesión con el rol viejo se cierra", sm.validate(actual.token()).isEmpty());
            sql(c, "UPDATE usuarios SET rol='USER' WHERE usuario=?", u);

            var s3 = sm.create(users.authenticate(u, "Nueva123!").orElseThrow());
            System.setProperty("sesion.inactividadSeg", "1");
            Thread.sleep(1_500);
            check("Inactividad: la sesión caduca", sm.validate(s3.token()).isEmpty());
            System.clearProperty("sesion.inactividadSeg");

            var s4 = sm.create(users.authenticate(u, "Nueva123!").orElseThrow());

            // ---------- 3. Pedidos pendientes ----------
            System.setProperty("gamelab.modoPrueba", "true");
            var r = TiendaRepository.getInstance();
            var columnas = new ArrayList<String>();
            try (var s = c.createStatement(); var rs = s.executeQuery("SELECT * FROM laptops LIMIT 1")) {
                rs.next(); var meta = rs.getMetaData();
                for (int i = 1; i <= meta.getColumnCount(); i++) columnas.add(meta.getColumnName(i));
            }
            sql(c, "INSERT INTO laptops (" + String.join(",", columnas) + ") SELECT "
                + String.join(",", columnas.stream().map(k -> k.equals("id") ? "?" : k).toList()) + " FROM laptops LIMIT 1", laptop);
            r.stock(laptop, 10);
            var pendientes = new ArrayList<String>();
            for (int i = 0; i < 3; i++) { r.cantidad(u, laptop, 1); pendientes.add(r.crear(u, form())); }
            r.cantidad(u, laptop, 1);
            boolean tope;
            try { r.crear(u, form()); tope = false; } catch (IllegalArgumentException e) { tope = e.getMessage().contains("sin pagar"); }
            check("Tope: con 3 pedidos sin pagar no se crea un 4.º", tope);
            r.cantidad(u, laptop, 0);
            check("Stock reservado por los 3 pedidos", stock(r, laptop) == 7);
            sql(c, "UPDATE tienda_pedidos SET creado = NOW() - INTERVAL 3 HOUR WHERE id=?", pendientes.get(0));
            int cancelados = r.cancelarVencidos(120);
            check("Caducidad: se cancela solo el pedido vencido", cancelados >= 1 && r.detalle(pendientes.get(0), u, false).contains("CANCELADO")
                && r.detalle(pendientes.get(1), u, false).contains("PENDIENTE"));
            check("Caducidad: el stock vuelve", stock(r, laptop) == 8);

            // Borrar la cuenta cierra su sesión (se revalida contra la base).
            sql(c, "DELETE FROM tienda_carrito WHERE usuario=?", u);
            borrarPedidos(c, u);
            sql(c, "DELETE FROM usuarios WHERE usuario=?", u);
            check("Cuenta borrada: su sesión se cierra", sm.validate(s4.token()).isEmpty());
        } finally {
            System.clearProperty("gamelab.modoPrueba");
            System.clearProperty("sesion.revalidarSeg");
            System.clearProperty("login.maxFallosIp");
            borrarPedidos(c, u);
            sql(c, "DELETE FROM tienda_carrito WHERE usuario=?", u);
            sql(c, "DELETE FROM usuarios WHERE usuario=?", u);
            sql(c, "DELETE FROM tienda_stock WHERE laptop_id=?", laptop);
            sql(c, "DELETE FROM laptops WHERE id=?", laptop);
            for (String d : dnisPrueba) sql(c, "DELETE FROM bloqueos_cuenta WHERE usuario=?", "dni:" + d);
        }

        // ---------- 4. Nombre enmascarado ----------
        check("Máscara: «ANA LUCÍA» → «ANA L.»", VerificacionIdentidad.enmascarar("ANA LUCÍA").equals("ANA L."));
        check("Máscara: «QUISPE ROJAS» → «Q. R.» (apellidos solo iniciales)", VerificacionIdentidad.iniciales("QUISPE ROJAS").equals("Q. R."));
        check("Máscara: vacío queda vacío", VerificacionIdentidad.enmascarar("").isEmpty() && VerificacionIdentidad.iniciales("").isEmpty());

        System.out.println();
        System.out.println(fallos == 0 ? "TODO CORRECTO" : "FALLARON " + fallos + " comprobaciones");
        if (fallos > 0) System.exit(1);
    }

    static int stock(TiendaRepository r, String id) throws Exception {
        return Integer.parseInt(r.catalogo().stream().filter(p -> p.get("id").equals(id)).findFirst().orElseThrow().get("stock"));
    }

    static void borrarPedidos(Connection c, String u) throws Exception {
        sql(c, "DELETE e FROM tienda_eventos e JOIN tienda_pedidos p ON e.pedido_id=p.id WHERE p.usuario=?", u);
        sql(c, "DELETE l FROM tienda_lineas l JOIN tienda_pedidos p ON l.pedido_id=p.id WHERE p.usuario=?", u);
        sql(c, "DELETE FROM tienda_pedidos WHERE usuario=?", u);
    }
}
