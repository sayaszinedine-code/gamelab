package com.gamelab.server;

import com.sun.net.httpserver.HttpServer;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

/**
 * Demostración de la cookie de sesión: lleva Secure solo cuando el visitante llegó por HTTPS
 * (nginx avisa con X-Forwarded-Proto desde loopback). No necesita MySQL.
 * Ejecutar desde IntelliJ: clic derecho → Run 'CookieSeguraDemo.main()'.
 */
public class CookieSeguraDemo {

    private static int fallos = 0;

    static void check(String msg, boolean ok) {
        System.out.println((ok ? "[OK] " : "[FALLA] ") + msg);
        if (!ok) fallos++;
    }

    public static void main(String[] args) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", ex -> { Http.setSessionCookie(ex, "abc", 60); ex.sendResponseHeaders(204, -1); ex.close(); });
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/";
            HttpClient c = HttpClient.newHttpClient();
            String sinProxy = cookie(c, url, null);
            String conHttps = cookie(c, url, "https");
            String conHttp = cookie(c, url, "http");
            check("Mantiene HttpOnly y SameSite=Lax", sinProxy.contains("HttpOnly") && sinProxy.contains("SameSite=Lax"));
            check("En local (http directo) va sin Secure", !sinProxy.contains("Secure"));
            check("Detrás de nginx con HTTPS lleva Secure", conHttps.endsWith("; Secure"));
            check("Detrás de nginx con HTTP va sin Secure", !conHttp.contains("Secure"));
        } finally {
            server.stop(0);
        }
        System.out.println();
        System.out.println(fallos == 0 ? "TODO CORRECTO" : "FALLARON " + fallos + " comprobaciones");
        if (fallos > 0) System.exit(1);
    }

    static String cookie(HttpClient c, String url, String proto) throws Exception {
        var b = HttpRequest.newBuilder(URI.create(url)).GET();
        if (proto != null) b.header("X-Forwarded-Proto", proto);
        return c.send(b.build(), HttpResponse.BodyHandlers.discarding()).headers().firstValue("Set-Cookie").orElse("");
    }
}
