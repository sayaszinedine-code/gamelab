package com.gamelab.patrones.creacional.singleton;

import com.gamelab.model.Session;
import com.gamelab.model.User;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Demostración (sin frameworks) de que cada Singleton devuelve siempre la misma instancia,
 * incluso cuando 50 hilos piden la instancia al mismo tiempo.
 *
 * Ejecutar desde IntelliJ: clic derecho → Run 'SingletonDemo.main()'.
 */
public class SingletonDemo {

    public static void main(String[] args) throws Exception {
        // 1) Misma referencia en llamadas sucesivas
        check("DatabaseConnection (lazy DCL)", DatabaseConnection.getInstance() == DatabaseConnection.getInstance());
        check("UserRepository (holder)",   UserRepository.getInstance()   == UserRepository.getInstance());
        check("SessionManager (lazy DCL)", SessionManager.getInstance()   == SessionManager.getInstance());
        check("LaptopRepository (enum)",   LaptopRepository.getInstance() == LaptopRepository.getInstance());

        // 2) Misma referencia desde muchos hilos concurrentes
        ExecutorService pool = Executors.newFixedThreadPool(50);
        List<Future<SessionManager>> futures = new ArrayList<>();
        for (int i = 0; i < 50; i++) futures.add(pool.submit(SessionManager::getInstance));
        List<Future<DatabaseConnection>> fdb = new ArrayList<>();
        for (int i = 0; i < 50; i++) fdb.add(pool.submit(DatabaseConnection::getInstance));
        Set<DatabaseConnection> conexiones = new HashSet<>();
        for (Future<DatabaseConnection> f : fdb) conexiones.add(f.get());
        check("50 hilos comparten 1 sola DatabaseConnection", conexiones.size() == 1);
        Set<SessionManager> distintas = new HashSet<>();
        for (Future<SessionManager> f : futures) distintas.add(f.get());
        pool.shutdown();
        check("50 hilos obtienen 1 sola instancia de SessionManager", distintas.size() == 1);

        // 3) El estado es compartido: una sesión creada "aquí" se ve "allá".
        //    Se usa una cuenta temporal (las del personal no tienen contraseñas conocidas por las demos);
        //    al final se borran todas las cuentas que creó esta demo.
        String sufijo = Long.toString(System.nanoTime() % 1_000_000_000L, 36);
        String temporal = "tses_" + sufijo, nuevo = "demo_" + sufijo;
        try {
        check("Cuenta temporal creada", UserRepository.getInstance().register(temporal, "Prueba Sesion", "Clave123!").ok());
        User u = UserRepository.getInstance().authenticate(temporal, "Clave123!").orElseThrow();
        Session s = SessionManager.getInstance().create(u);
        check("La sesión creada es visible desde otra referencia", SessionManager.getInstance().validate(s.token()).isPresent());
        check("Contraseña incorrecta es rechazada", UserRepository.getInstance().authenticate(temporal, "Otra1234!").isEmpty());
        check("Catálogo cargado desde MySQL (≥40 laptops)", LaptopRepository.getInstance().count() >= 40);

        // La API del catálogo: búsqueda, filtro y paginación resueltos en SQL
        var pag = LaptopRepository.getInstance().buscar(
            new LaptopRepository.Consulta(null, "MSI", null, null, null, null, null, "precio-asc", 1, 3));
        check("Filtro por marca + paginación", pag.items().size() == 3 && pag.total() >= 5);
        check("Orden por precio ascendente", pag.items().get(0).precio() <= pag.items().get(1).precio());
        var busq = LaptopRepository.getInstance().buscar(
            new LaptopRepository.Consulta("zephyrus", null, null, null, null, null, null, "destacado", 1, 20));
        check("Búsqueda de texto en SQL", busq.total() >= 2);
        check("Detalle por id", LaptopRepository.getInstance().findById("msi-stealth-16-ai").isPresent());

        // 4) Registro: el usuario creado por UNA referencia puede iniciar sesión desde OTRA.
        //    La contraseña debe cumplir las reglas de AuthValidation.newPassword():
        //    8-64 caracteres con mayúscula, minúscula, número y símbolo.
        String clave = "Clave123!";
        UserRepository repo = UserRepository.getInstance();

        UserRepository.Resultado r = repo.register(nuevo, "Usuario Demo", clave);
        check("Registro de usuario nuevo", r.ok());
        check("Registro duplicado es rechazado", !repo.register(nuevo, "Otro Nombre", clave).ok());
        check("Usuario inválido es rechazado", !repo.register("A!", "Otro Nombre", clave).ok());
        check("Nombre con números es rechazado", !repo.register("valido1", "Otro 123", clave).ok());
        check("Contraseña corta es rechazada", !repo.register("valido2", "Otro Nombre", "Ab1!").ok());
        check("Contraseña sin símbolo es rechazada", !repo.register("valido3", "Otro Nombre", "Clave1234").ok());
        check("El usuario registrado puede iniciar sesión", repo.authenticate(nuevo, clave).isPresent());
        } finally {
            var db = DatabaseConnection.getInstance();
            synchronized (db) {
                try (var ps = db.getConnection().prepareStatement("DELETE FROM usuarios WHERE usuario IN (?, ?)")) {
                    ps.setString(1, temporal);
                    ps.setString(2, nuevo);
                    ps.executeUpdate();
                }
            }
        }

        System.out.println("\nTodas las comprobaciones pasaron ✔");
    }

    private static void check(String nombre, boolean ok) {
        System.out.printf("[%s] %s%n", ok ? " OK " : "FALLA", nombre);
        if (!ok) throw new AssertionError(nombre);
    }
}
