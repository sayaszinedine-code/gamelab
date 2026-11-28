package com.gamelab.validation;

import com.gamelab.ModoPrueba;
import com.gamelab.identidad.VerificacionIdentidad;
import com.gamelab.patrones.creacional.singleton.DatabaseConnection;
import com.gamelab.patrones.creacional.singleton.UserRepository;
import com.gamelab.patrones.estructural.decorator.ConBitacora;
import com.gamelab.server.AuthHandler;
import com.gamelab.tienda.TiendaRepository;
import com.sun.net.httpserver.HttpServer;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/**
 * Los tres fallos altos de la revisión del 2026-11-28, con el modo prueba APAGADO (producción):
 *   1. Una cuenta web no ve una venta de mostrador solo por tener el mismo DNI: hace falta que
 *      el vendedor la haya vinculado (cliente_usuario).
 *   2. Si RENIEC no está configurado o no responde, el DNI NO se da por verificado (antes se
 *      usaba la simulación), y el registro valida usuario y contraseña ANTES de gastar una consulta.
 *   3. Las cuentas demo (gamer, prof) no pueden iniciar sesión.
 * Con el modo prueba encendido (exposición) la simulación y las cuentas demo siguen funcionando.
 * Necesita MySQL; crea datos temporales y los borra al final.
 */
public class CuentasIdentidadDemo {

    private static int fallos = 0;

    static void check(String msg, boolean ok) {
        System.out.println((ok ? "[OK] " : "[FALLA] ") + msg);
        if (!ok) fallos++;
    }

    static void sql(Connection c, String q, Object... a) throws Exception {
        try (var s = c.prepareStatement(q)) { for (int i = 0; i < a.length; i++) s.setObject(i + 1, a[i]); s.executeUpdate(); }
    }

    static void modoPrueba(boolean activo) { System.setProperty("gamelab.modoPrueba", String.valueOf(activo)); }

    public static void main(String[] args) throws Exception {
        // ---------- interruptor general ----------
        System.clearProperty("gamelab.modoPrueba");
        System.clearProperty("gamelab.pagosPrueba");
        boolean entornoDefinido = System.getenv("GAMELAB_MODO_PRUEBA") != null || System.getenv("GAMELAB_PAGOS_PRUEBA") != null;
        check("Modo prueba apagado por defecto", entornoDefinido || !ModoPrueba.activo());
        System.setProperty("gamelab.pagosPrueba", "true");
        check("El nombre antiguo (gamelab.pagosPrueba) sigue encendiéndolo", ModoPrueba.activo());
        System.clearProperty("gamelab.pagosPrueba");

        // ---------- 2. RENIEC sin simulación en producción ----------
        Path dir = Files.createTempDirectory("gamelab-reniec");
        Path sinToken = dir.resolve("sin-token.properties");
        Files.writeString(sinToken, "reniec.token=\n");
        System.setProperty("reniec.config", sinToken.toString());
        modoPrueba(false);
        var r1 = VerificacionIdentidad.verificar("45678912");
        check("Producción sin token: el DNI no queda verificado", !r1.ok() && !r1.simulada());
        check("…y el estado es NO_DISPONIBLE", r1.estado() == VerificacionIdentidad.Estado.NO_DISPONIBLE);

        Path caido = dir.resolve("caido.properties");
        Files.writeString(caido, "reniec.token=prueba\nreniec.url=http://127.0.0.1:1/dni\n");
        System.setProperty("reniec.config", caido.toString());
        var r2 = VerificacionIdentidad.verificar("45678913");
        check("Producción con RENIEC caído: no se usa la simulación", !r2.ok() && !r2.simulada());

        modoPrueba(true);
        System.setProperty("reniec.config", sinToken.toString());
        var r3 = VerificacionIdentidad.verificar("45678914");
        check("Modo prueba sin token: verificación SIMULADA rotulada", r3.ok() && r3.simulada());

        // Registro: valida usuario y contraseña antes de consultar RENIEC (falso RENIEC que cuenta llamadas).
        modoPrueba(false);
        AtomicInteger consultas = new AtomicInteger();
        HttpServer reniecFalso = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        reniecFalso.createContext("/", ex -> { consultas.incrementAndGet(); ex.sendResponseHeaders(500, -1); ex.close(); });
        reniecFalso.start();
        Path falso = dir.resolve("falso.properties");
        Files.writeString(falso, "reniec.token=prueba\nreniec.url=http://127.0.0.1:" + reniecFalso.getAddress().getPort() + "/dni\n");
        System.setProperty("reniec.config", falso.toString());
        HttpServer app = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        app.createContext("/api/register", new ConBitacora(new AuthHandler()));
        app.start();
        var http = HttpClient.newHttpClient();
        String base = "http://127.0.0.1:" + app.getAddress().getPort();
        Map<String, String> malo = Map.of("dni", "45678915", "usuario", "A!", "correo", "x@example.test",
            "password", "Clave123!", "password2", "Clave123!", "acepto", "true");
        int st = http.send(HttpRequest.newBuilder(URI.create(base + "/api/register")).header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(malo.entrySet().stream().map(e -> e.getKey() + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8)).collect(Collectors.joining("&"))))
            .build(), HttpResponse.BodyHandlers.discarding()).statusCode();
        check("Registro con usuario inválido: 400 sin consultar RENIEC", st == 400 && consultas.get() == 0);
        app.stop(0);
        reniecFalso.stop(0);
        System.clearProperty("reniec.config");

        // ---------- 3. Cuentas demo ----------
        var users = UserRepository.getInstance();
        boolean gamerExiste = users.exists("gamer");
        modoPrueba(false);
        check("Producción: la cuenta demo gamer no inicia sesión", users.authenticate("gamer", "gamer123").isEmpty());
        modoPrueba(true);
        check("Modo prueba: gamer sí inicia sesión" + (gamerExiste ? "" : " (omitido: no existe)"), !gamerExiste || users.authenticate("gamer", "gamer123").isPresent());

        // ---------- 1. Ventas de mostrador por DNI ----------
        modoPrueba(false);
        var c = DatabaseConnection.getInstance().getConnection();
        var tienda = TiendaRepository.getInstance();
        String suf = UUID.randomUUID().toString().substring(0, 8), atacante = "tatac_" + suf, vendedor = "tvend_" + suf, pedido = UUID.randomUUID().toString();
        String dni = "7" + String.format("%07d", (long) (Math.random() * 9_999_999));
        try {
            sql(c, "INSERT INTO usuarios(usuario,nombre,rol,password_hash,dni) VALUES(?,?,'USER',?,?)", atacante, "Prueba temporal", "0".repeat(64), dni);
            sql(c, "INSERT INTO usuarios(usuario,nombre,rol,password_hash) VALUES(?,?,'VENDEDOR',?)", vendedor, "Prueba temporal", "0".repeat(64));
            sql(c, "INSERT INTO tienda_pedidos(id,usuario,vendedor,dni,clave,metodo,metodo_detalle,subtotal,envio,total,nombre,correo,telefono,direccion,ciudad,entrega) "
                + "VALUES(?,?,?,?,?,'EFECTIVO','',100,0,100,'Victima Real','victima@example.test','999999999','Venta en tienda (mostrador)','Lima','RECOJO')",
                pedido, vendedor, vendedor, dni, UUID.randomUUID().toString());
            check("Mismo DNI sin vínculo: la venta NO aparece en sus pedidos",
                tienda.pedidos(atacante, false).stream().noneMatch(p -> p.get("id").equals(pedido)));
            boolean bloqueado;
            try { tienda.verificarAcceso(pedido, atacante, false); bloqueado = false; } catch (SecurityException e) { bloqueado = true; }
            check("Mismo DNI sin vínculo: no puede abrir el comprobante", bloqueado);
            try { tienda.detalle(pedido, atacante, false); bloqueado = false; } catch (SecurityException e) { bloqueado = true; }
            check("Mismo DNI sin vínculo: no puede ver el detalle", bloqueado);

            sql(c, "UPDATE tienda_pedidos SET cliente_usuario=? WHERE id=?", atacante, pedido);
            check("Vinculada por el vendedor: la venta aparece en su cuenta",
                tienda.pedidos(atacante, false).stream().anyMatch(p -> p.get("id").equals(pedido)));
            String detalle = tienda.detalle(pedido, atacante, false);
            check("Vinculada: puede ver el detalle, pero no pagar ni cancelar",
                detalle.contains("\"pagar\":false") && detalle.contains("\"cancelar\":false"));
        } finally {
            sql(c, "DELETE FROM tienda_eventos WHERE pedido_id=?", pedido);
            sql(c, "DELETE FROM tienda_pedidos WHERE id=?", pedido);
            sql(c, "DELETE FROM usuarios WHERE usuario IN (?, ?)", atacante, vendedor);
            System.clearProperty("gamelab.modoPrueba");
        }

        System.out.println();
        System.out.println(fallos == 0 ? "TODO CORRECTO" : "FALLARON " + fallos + " comprobaciones");
        if (fallos > 0) System.exit(1);
    }
}
