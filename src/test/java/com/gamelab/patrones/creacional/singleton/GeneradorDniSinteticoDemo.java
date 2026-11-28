package com.gamelab.patrones.creacional.singleton;

import com.gamelab.identidad.VerificacionIdentidad;

import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Demostración por consola del generador de DNI SINTÉTICOS (criterio 02).
 *
 *   1. Es Singleton: siempre la misma instancia.
 *   2. 20 hilos generan a la vez: los 20 DNI son distintos, tienen 8 dígitos y quedan
 *      insertados en dni_sinteticos (se comprueba con un SELECT de cada uno).
 *   3. Ninguno choca con un DNI de usuarios ni de clientes.
 *   4. Un DNI sintético se verifica con la estrategia SIMULADA (rotulada).
 * Al final borra solo los DNI que creó esta demo (creado_por = 'demo').
 *
 * Necesita MySQL (usa la misma conexión que la aplicación).
 * Ejecutar desde IntelliJ: clic derecho → Run 'GeneradorDniSinteticoDemo.main()'.
 */
public class GeneradorDniSinteticoDemo {

    private static int fallos = 0;

    public static void main(String[] args) throws Exception {
        GeneradorDniSintetico g = GeneradorDniSintetico.getInstance();
        check("Singleton: getInstance() devuelve siempre el mismo objeto", g == GeneradorDniSintetico.getInstance());

        long antes = g.total();
        ExecutorService pool = Executors.newFixedThreadPool(20);
        List<Future<GeneradorDniSintetico.Generado>> futuros = new ArrayList<>();
        for (int i = 0; i < 20; i++) futuros.add(pool.submit(() -> g.generar("demo")));
        Set<String> dnis = new HashSet<>();
        for (var f : futuros) dnis.add(f.get().dni());
        pool.shutdown();

        System.out.println("  Generados: " + dnis);
        check("20 hilos a la vez → 20 DNI distintos (sin repetidos)", dnis.size() == 20);
        check("Todos tienen exactamente 8 dígitos", dnis.stream().allMatch(d -> d.matches("[0-9]{8}")));
        check("Todos empiezan por 9 (rango reservado a los FICTICIOS)", dnis.stream().allMatch(d -> d.startsWith("9")));
        check("Cada uno se encuentra con SELECT en dni_sinteticos", dnis.stream().allMatch(d -> g.consultar(d).isPresent()));
        check("La tabla creció en 20 filas", g.total() == antes + 20);
        check("Ninguno es el DNI de una cuenta (usuarios)", dnis.stream().noneMatch(d -> UserRepository.getInstance().dniEnUso(d)));

        String uno = dnis.iterator().next();
        System.out.println("  SELECT dni, creado, creado_por, usado_en FROM dni_sinteticos WHERE dni='" + uno + "' → " + g.consultar(uno).orElseThrow());

        var v = VerificacionIdentidad.verificar(uno);
        System.out.println("  Verificación de " + uno + ": fuente=" + v.fuente() + " · " + v.aviso());
        check("Un DNI sintético se verifica con la estrategia SIMULADA", v.ok() && v.simulada());
        check("Un DNI con letras se rechaza por formato", !VerificacionIdentidad.verificar("12ab5678").ok());

        // El INSERT respeta la clave primaria: un DNI repetido nunca entra dos veces.
        boolean rechazado;
        var db = DatabaseConnection.getInstance();
        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement("INSERT INTO dni_sinteticos (dni, creado_por) VALUES (?, 'demo')")) {
                ps.setString(1, uno);
                ps.executeUpdate();
                rechazado = false;
            } catch (java.sql.SQLIntegrityConstraintViolationException e) {
                rechazado = true;
            }
        }
        check("MySQL rechaza insertar dos veces el mismo DNI (clave primaria)", rechazado);

        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement("DELETE FROM dni_sinteticos WHERE creado_por='demo'")) {
                System.out.println("  Limpieza: " + ps.executeUpdate() + " DNI de la demo borrados.");
            }
        }
        System.out.println(fallos == 0 ? "\nTODO CORRECTO" : "\nFALLARON " + fallos + " comprobaciones");
        System.exit(fallos == 0 ? 0 : 1);
    }

    private static void check(String que, boolean ok) {
        System.out.printf("[%s] %s%n", ok ? "OK" : "FALLA", que);
        if (!ok) fallos++;
    }
}
