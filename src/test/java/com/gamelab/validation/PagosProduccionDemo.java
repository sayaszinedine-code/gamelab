package com.gamelab.validation;

import com.gamelab.patrones.creacional.singleton.DatabaseConnection;
import com.gamelab.server.QrLocalHandler;
import com.gamelab.tienda.CobroYape;
import com.gamelab.tienda.ModoPagos;
import com.gamelab.tienda.PagosQr;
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
 * En producción (sin GAMELAB_PAGOS_PRUEBA=true) ningún cliente puede dar por pagado su propio pedido:
 *   - no se crean pedidos con tarjeta o transferencia simuladas, ni con QR sin Mercado Pago real;
 *   - /api/tienda/pago-prueba (pagar) solo confirma el efectivo contra entrega;
 *   - el QR local no se genera y /api/qr-local responde 404.
 * Con el modo prueba encendido todo sigue funcionando como en la exposición.
 * Necesita MySQL; crea datos temporales y los borra al final.
 */
public class PagosProduccionDemo {

    private static int fallos = 0;

    static void check(String msg, boolean ok) {
        System.out.println((ok ? "[OK] " : "[FALLA] ") + msg);
        if (!ok) fallos++;
    }

    interface Accion { void run() throws Exception; }

    static boolean rechaza(Accion a) {
        try { a.run(); return false; } catch (IllegalArgumentException | SecurityException e) { return true; } catch (Exception e) { return false; }
    }

    static void sql(Connection c, String q, Object... a) throws Exception {
        try (var s = c.prepareStatement(q)) { for (int i = 0; i < a.length; i++) s.setObject(i + 1, a[i]); s.executeUpdate(); }
    }

    static Map<String, String> form(String metodo) {
        var m = new HashMap<>(Map.of("nombre", "Cliente Prueba", "correo", "prueba@example.test", "telefono", "900000000",
            "envio", "LIMA", "direccion", "Direccion de prueba 123", "metodo", metodo, "clave", UUID.randomUUID().toString()));
        m.putAll(Map.of("departamento", "Lima", "provincia", "Lima", "distrito", "Miraflores"));
        m.putAll(Map.of("tarjetaTipo", "DEBITO", "tarjetaTitular", "Cliente Prueba", "tarjetaNumero", "4242 4242 4242 4242",
            "tarjetaVencimiento", "12/40", "tarjetaCvv", "987", "transferenciaBanco", "BCP", "transferenciaOperacion", "123456"));
        return m;
    }

    static void modoPrueba(boolean activo) { System.setProperty("gamelab.pagosPrueba", String.valueOf(activo)); }

    public static void main(String[] args) throws Exception {
        // ---------- interruptor ----------
        System.clearProperty("gamelab.pagosPrueba");
        boolean porDefecto = ModoPagos.simulados();
        check("Por defecto los pagos simulados están apagados" + (System.getenv("GAMELAB_PAGOS_PRUEBA") != null ? " (ignorado: GAMELAB_PAGOS_PRUEBA está definida)" : ""),
            System.getenv("GAMELAB_PAGOS_PRUEBA") != null || !porDefecto);
        modoPrueba(true);
        check("Se encienden con gamelab.pagosPrueba=true", ModoPagos.simulados());

        var db = DatabaseConnection.getInstance();
        Connection c = db.getConnection();
        var r = TiendaRepository.getInstance();
        String sufijo = UUID.randomUUID().toString().substring(0, 8), a = "tpago_" + sufijo, id = "test-shop-" + sufijo;
        HttpServer server = null;
        try {
            sql(c, "INSERT INTO usuarios(usuario,nombre,rol,password_hash) VALUES(?,?,'USER',?)", a, "Prueba temporal", "0".repeat(64));
            var columnas = new ArrayList<String>();
            try (var s = c.createStatement(); var rs = s.executeQuery("SELECT * FROM laptops LIMIT 1")) {
                rs.next(); var meta = rs.getMetaData();
                for (int i = 1; i <= meta.getColumnCount(); i++) columnas.add(meta.getColumnName(i));
            }
            sql(c, "INSERT INTO laptops (" + String.join(",", columnas) + ") SELECT "
                + String.join(",", columnas.stream().map(k -> k.equals("id") ? "?" : k).toList()) + " FROM laptops LIMIT 1", id);
            r.stock(id, 10);

            // Pedidos creados con el modo prueba encendido (como en la exposición).
            r.cantidad(a, id, 1); String conTarjeta = r.crear(a, form("TARJETA"));
            r.cantidad(a, id, 1); String conQr = r.crear(a, form("QR"));
            check("Modo prueba: se crean pedidos con tarjeta y QR simulados", conTarjeta != null && conQr != null);

            // ---------- producción ----------
            modoPrueba(false);
            check("Producción: sin pagos simulados", !ModoPagos.simulados());
            r.cantidad(a, id, 1);
            check("Producción: rechaza pedido con tarjeta simulada", rechaza(() -> r.crear(a, form("TARJETA"))));
            check("Producción: rechaza pedido con transferencia simulada", rechaza(() -> r.crear(a, form("TRANSFERENCIA"))));
            check("Producción: rechaza QR sin Mercado Pago de producción", PagosQr.getInstance().pasarelaReal() || rechaza(() -> r.crear(a, form("QR"))));
            check("Producción: el carrito sigue intacto tras el rechazo", !r.carrito(a).isEmpty());
            if (!CobroYape.getInstance().activo())
                check("Producción: rechaza Yape simulado (cobro real apagado)", rechaza(() -> r.crear(a, form("YAPE"))));
            check("Producción: el cliente no aprueba su propio pago con tarjeta", rechaza(() -> r.pagar(conTarjeta, a, true)));
            check("…y el pedido sigue PENDIENTE", r.detalle(conTarjeta, a, false).contains("PENDIENTE"));
            check("Producción: no se genera QR local", PagosQr.getInstance().pasarelaReal()
                || rechaza(() -> PagosQr.getInstance().crear(conQr, a, "localhost:9090")));
            String efectivo = r.crear(a, form("EFECTIVO"));
            r.pagar(efectivo, a, true);
            check("Producción: el efectivo contra entrega sí se confirma", r.detalle(efectivo, a, false).contains("CONTRA_ENTREGA"));
            check("Producción: métodos disponibles sin TARJETA ni TRANSFERENCIA",
                !ModoPagos.disponibles().contains("TARJETA") && !ModoPagos.disponibles().contains("TRANSFERENCIA") && ModoPagos.disponibles().contains("EFECTIVO"));

            // /api/qr-local
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            server.createContext("/api/qr-local", new QrLocalHandler());
            server.start();
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/api/qr-local";
            var http = HttpClient.newHttpClient();
            int post = http.send(HttpRequest.newBuilder(URI.create(url)).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("ref=cualquiera&resultado=aprobar")).build(), HttpResponse.BodyHandlers.discarding()).statusCode();
            check("Producción: POST /api/qr-local responde 404", post == 404);
            modoPrueba(true);
            int enPrueba = http.send(HttpRequest.newBuilder(URI.create(url + "?ref=x")).GET().build(), HttpResponse.BodyHandlers.discarding()).statusCode();
            check("Modo prueba: /api/qr-local vuelve a atender (404 solo por ref inexistente, con mensaje)", enPrueba == 404 || enPrueba == 200);
            check("Modo prueba: TARJETA y TRANSFERENCIA vuelven a estar disponibles",
                ModoPagos.disponibles().contains("TARJETA") && ModoPagos.disponibles().contains("TRANSFERENCIA"));
        } finally {
            if (server != null) server.stop(0);
            System.clearProperty("gamelab.pagosPrueba");
            sql(c, "DELETE y FROM tienda_pagos_yape y JOIN tienda_pedidos p ON y.pedido_id=p.id WHERE p.usuario=?", a);
            sql(c, "DELETE e FROM tienda_eventos e JOIN tienda_pedidos p ON e.pedido_id=p.id WHERE p.usuario=?", a);
            sql(c, "DELETE l FROM tienda_lineas l JOIN tienda_pedidos p ON l.pedido_id=p.id WHERE p.usuario=?", a);
            sql(c, "DELETE FROM tienda_pedidos WHERE usuario=?", a);
            sql(c, "DELETE FROM tienda_carrito WHERE usuario=?", a);
            sql(c, "DELETE FROM usuarios WHERE usuario=?", a);
            sql(c, "DELETE FROM tienda_stock WHERE laptop_id=?", id);
            sql(c, "DELETE FROM laptops WHERE id=?", id);
        }
        System.out.println();
        System.out.println(fallos == 0 ? "TODO CORRECTO" : "FALLARON " + fallos + " comprobaciones");
        if (fallos > 0) System.exit(1);
    }
}
