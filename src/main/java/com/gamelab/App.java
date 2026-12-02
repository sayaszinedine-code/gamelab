package com.gamelab;

import com.gamelab.server.AuthHandler;
import com.gamelab.notificaciones.Notificaciones;
import com.gamelab.server.EmpresaHandler;
import com.gamelab.server.PreferenciasHandler;
import com.gamelab.server.ClienteHandler;
import com.gamelab.server.LaptopHandler;
import com.gamelab.server.StaticHandler;
import com.gamelab.patrones.creacional.singleton.DatabaseConnection;
import com.gamelab.patrones.creacional.singleton.LaptopRepository;
import com.gamelab.patrones.creacional.singleton.SessionManager;
import com.gamelab.patrones.creacional.singleton.UserRepository;

import com.gamelab.patrones.estructural.decorator.ConBitacora;
import com.gamelab.patrones.estructural.decorator.ConRol;
import com.gamelab.patrones.estructural.decorator.ConSesion;
import com.gamelab.server.TiendaHandler;
import com.sun.net.httpserver.HttpHandler;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.Executors;

/**
 * GameLab — Comparador de laptops gaming.
 * Punto de entrada: levanta un servidor HTTP embebido (JDK) en el puerto 8080.
 *
 * Ejecutar desde IntelliJ: clic derecho en App → Run 'App.main()'.
 * Luego abrir http://localhost:8080
 */
public class App {

    /** Puerto por defecto 8080; se puede cambiar con -Dport=9090 o pasando el número como argumento. */
    public static final int PORT = Integer.getInteger("port", 8080);

    public static void main(String[] args) throws IOException {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : PORT;
        // Los Singletons se inicializan aquí (o de forma perezosa la primera vez que se usan).
        // DatabaseConnection es el primero: abre la conexión a MySQL y crea las tablas si no existen.
        DatabaseConnection db;
        try {
            db = DatabaseConnection.getInstance();
        } catch (IllegalStateException e) {
            System.err.println("ERROR: " + e.getMessage());
            System.exit(1);
            return;
        }
        UserRepository users = UserRepository.getInstance();
        LaptopRepository laptops = LaptopRepository.getInstance();
        SessionManager sessions = SessionManager.getInstance();

        // Demostración: getInstance() siempre devuelve el MISMO objeto
        System.out.println("¿Misma instancia de DatabaseConnection? " + (db == DatabaseConnection.getInstance()));
        System.out.println("¿Misma instancia de SessionManager? " + (sessions == SessionManager.getInstance()));
        System.out.println("¿Misma instancia de UserRepository? " + (users == UserRepository.getInstance()));
        System.out.println("¿Misma instancia de LaptopRepository? " + (laptops == LaptopRepository.getInstance()));

        // Producción: solo escucha en 127.0.0.1 (entra por nginx con HTTPS; el 8080 no queda expuesto aunque
        // la Security List de Oracle lo abra). En modo prueba escucha en todas las interfaces para que el celular
        // pueda abrir el QR local por la red. GAMELAB_HOST lo fuerza.
        String host = System.getenv().getOrDefault("GAMELAB_HOST", com.gamelab.ModoPrueba.activo() ? "0.0.0.0" : "127.0.0.1");
        HttpServer server = HttpServer.create(new InetSocketAddress(host, port), 0);
        // DECORATOR: cada ruta se envuelve con las responsabilidades que necesita.
        //   ConBitacora  → deja constancia de la petición (todas las rutas)
        //   ConSesion    → rechaza con 401 si no hay sesión válida
        //   ConRol       → rechaza con 403 si el rol no está permitido
        // Se apilan de fuera hacia dentro: bitácora → sesión → rol → manejador real.
        // El servidor elige el contexto con el prefijo MÁS LARGO: /api/tienda/stock
        // gana a /api/tienda, así cada subruta lleva sus propios permisos.
        server.createContext("/api/tienda", conSesion(new TiendaHandler()));                          // catálogo, pedido, estado: los tres roles
        server.createContext("/api/tienda/pedidos", conSesion(ConRol.alEscribir(new TiendaHandler(), "USER")));  // GET todos; comprar solo cliente
        server.createContext("/api/tienda/carrito", conSesion(new ConRol(new TiendaHandler(), "USER")));
        server.createContext("/api/tienda/pago-prueba", conSesion(new ConRol(new TiendaHandler(), "USER")));
        server.createContext("/api/tienda/pago-qr", conSesion(new ConRol(new TiendaHandler(), "USER")));
        server.createContext("/api/tienda/stock", conSesion(new ConRol(new TiendaHandler(), "ADMIN")));  // ajuste y deshacer de inventario
        server.createContext("/api/tienda/alertas", conSesion(new ConRol(new TiendaHandler(), "ADMIN")));
        server.createContext("/api/tienda/campanas", conSesion(new ConRol(new TiendaHandler(), "ADMIN")));  // Black Friday: crear y editar campañas
        server.createContext("/api/yape", conSesion(new com.gamelab.server.YapeHandler()));   // cobro real con Yape/Plin: cada ruta revisa su rol
        server.createContext("/api/reportes", conSesion(new ConRol(new com.gamelab.server.ReportesHandler(), "ADMIN")));  // reportes y panel
        server.createContext("/api/login",    new ConBitacora(new AuthHandler()));
        server.createContext("/api/register", new ConBitacora(new AuthHandler()));
        server.createContext("/api/logout",   new ConBitacora(new AuthHandler()));
        server.createContext("/api/me",       new ConBitacora(new AuthHandler()));
        server.createContext("/api/laptops",  conSesion(ConRol.alEscribir(new LaptopHandler(), "ADMIN")));    // consultar todos; CRUD solo admin
        server.createContext("/api/laptops/prototipo", conSesion(new ConRol(new LaptopHandler(), "ADMIN")));
        server.createContext("/api/laptops/comparaciones", conSesion(new LaptopHandler()));               // estadística del comparador
        server.createContext("/api/clientes", conSesion(new ConRol(new ClienteHandler(), "ADMIN")));
        server.createContext("/api/chat", conSesion(new ConRol(new com.gamelab.server.ChatHandler(), "USER")));   // chatbot de la mascota (Chain of Responsibility)
        server.createContext("/api/preferencias", conSesion(new ConRol(new PreferenciasHandler(), "USER")));
        server.createContext("/api/empresa", conSesion(new ConRol(new EmpresaHandler(), "ADMIN")));
        // Personal de tienda (vendedor y admin): ventas, clientes del mostrador, cotizaciones.
        server.createContext("/api/ventas", conSesion(new ConRol(new com.gamelab.server.VentasHandler(), "ADMIN", "VENDEDOR")));
        // Editar o borrar un cliente: el vendedor no puede (403); se apilan dos ConRol.
        server.createContext("/api/ventas/clientes", conSesion(new ConRol(
                ConRol.enMetodos(new com.gamelab.server.VentasHandler(), java.util.Set.of("PUT", "DELETE"), "ADMIN"), "ADMIN", "VENDEDOR")));
        server.createContext("/api/dni-sintetico", conSesion(new ConRol(new com.gamelab.server.DniSinteticoHandler(), "ADMIN", "VENDEDOR")));
        server.createContext("/api/cuenta",   conSesion(new AuthHandler()));                                    // Mi cuenta y cambio de contraseña
        server.createContext("/api/modo",     new ConBitacora(new com.gamelab.server.ModoHandler()));   // ¿mostrar avisos de modo prueba?
        server.createContext("/api/qr-local", new ConBitacora(new com.gamelab.server.QrLocalHandler()));
        server.createContext("/",             new ConBitacora(new StaticHandler()));
        // Las llamadas a RENIEC, Mercado Pago o la IA pueden tardar segundos: con 8 hilos unas pocas bastaban para frenar la tienda.
        server.setExecutor(Executors.newFixedThreadPool(Integer.getInteger("http.hilos", 32)));
        laptops.agregarObservador(new Notificaciones());
        Notificaciones.iniciar();
        try {
            com.gamelab.tienda.TiendaRepository.getInstance().cargarAlertas();
            com.gamelab.tienda.TiendaRepository.getInstance().iniciarCaducidad();   // pedidos sin pagar liberan stock
        } catch (java.sql.SQLException e) {
            System.err.println("No se pudieron cargar las alertas de stock: " + e.getMessage());
        }
        server.start();

        System.out.println("=====================================================");
        System.out.println("  GameLab listo en http://localhost:" + port);
        System.out.println("  MySQL: " + db.getUrl().replaceAll("\\?.*", ""));
        System.out.println("  Usuarios: " + users.count() + " | Laptops: " + laptops.count());
        if (com.gamelab.ModoPrueba.activo()) System.out.println("  MODO PRUEBA → pagos simulados y cuenta demo gamer (ver README). No usar en producción.");
        else System.out.println("  Producción  → sin pagos simulados ni cuentas demo");
        System.out.println("  Accesos    → /login.html · /admin-login.html · /vendedor-login.html");
        System.out.println("  Registro   → pestaña \"Crear cuenta\" en /login.html");
        System.out.println("=====================================================");
    }

    /** Pila habitual de una ruta privada: bitácora → sesión → manejador. */
    private static HttpHandler conSesion(HttpHandler manejador) {
        return new ConBitacora(new ConSesion(manejador));
    }
}
