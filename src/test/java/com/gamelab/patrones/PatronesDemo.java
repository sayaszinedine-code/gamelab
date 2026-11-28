package com.gamelab.patrones;

import com.gamelab.model.Laptop;
import com.gamelab.patrones.comportamiento.observer.CatalogoObservador;
import com.gamelab.patrones.comportamiento.strategy.CriterioDeOrden;
import com.gamelab.patrones.comportamiento.strategy.Ordenes;
import com.gamelab.patrones.creacional.builder.LaptopBuilder;
import com.gamelab.patrones.creacional.factory.FabricaDesdeFormulario;
import com.gamelab.patrones.creacional.singleton.DatabaseConnection;
import com.gamelab.patrones.creacional.singleton.LaptopRepository;
import com.gamelab.patrones.creacional.singleton.SessionManager;
import com.gamelab.patrones.creacional.singleton.UserRepository;
import com.gamelab.patrones.estructural.composite.Criterio;
import com.gamelab.patrones.estructural.composite.CriterioCompuesto;
import com.gamelab.patrones.estructural.composite.CriterioSimple;
import com.gamelab.patrones.estructural.composite.CriterioTexto;
import com.gamelab.patrones.estructural.decorator.ConBitacora;
import com.gamelab.patrones.estructural.decorator.ManejadorDecorador;

import com.sun.net.httpserver.HttpHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Comprueba que los patrones de las TRES familias GoF están realmente
 * implementados y funcionando. No necesita servidor web; algunas pruebas sí
 * necesitan MySQL (las del Singleton de datos).
 *
 * Ejecutar en IntelliJ: clic derecho → Run 'PatronesDemo.main()'.
 */
public class PatronesDemo {

    private static int correctas = 0;

    public static void main(String[] args) {
        System.out.println("========== PATRONES CREACIONALES ==========");
        singleton();
        builder();
        factoryMethod();

        System.out.println("\n========== PATRONES ESTRUCTURALES ==========");
        composite();
        decorator();

        System.out.println("\n========== PATRONES DE COMPORTAMIENTO ==========");
        strategy();
        observer();

        System.out.printf("%n%d comprobaciones correctas ✔%n", correctas);
    }

    // ------------------------------------------------------ CREACIONALES

    private static void singleton() {
        check("Singleton · DatabaseConnection devuelve siempre la misma instancia",
                DatabaseConnection.getInstance() == DatabaseConnection.getInstance());
        check("Singleton · SessionManager devuelve siempre la misma instancia",
                SessionManager.getInstance() == SessionManager.getInstance());
        check("Singleton · UserRepository (holder de Bill Pugh)",
                UserRepository.getInstance() == UserRepository.getInstance());
        check("Singleton · LaptopRepository (enum)",
                LaptopRepository.getInstance() == LaptopRepository.getInstance());
    }

    private static void builder() {
        Laptop l = LaptopBuilder.nueva()
                .id("prueba-builder").marca("MSI").modelo("Katana 15").precio(1299)
                .cpu("Intel Core i7-13620H", 10, 4.9, 0)
                .gpu("NVIDIA GeForce RTX 5060 Laptop", 8, 115)
                .memoria(16, "DDR5-5600", 1)
                .build();
        check("Builder · construye la Laptop paso a paso", "Katana 15".equals(l.modelo()) && l.precio() == 1299);
        check("Builder · rellena valores por defecto sensatos",
                l.so().startsWith("Windows") && l.panel() != null && !l.panel().isBlank());

        Laptop minima = LaptopBuilder.nueva().id("x").marca("Y").modelo("Z").build();
        check("Builder · una Laptop mínima sigue siendo válida", minima.hz() > 0 && minima.pantalla() > 0);
    }

    private static void factoryMethod() {
        FabricaDesdeFormulario fabrica = new FabricaDesdeFormulario();
        Laptop l = fabrica.crearDesdeMapa(Map.of(
                "id", "Desde-Formulario", "marca", "ASUS", "modelo", "TUF F16",
                "precio", "1499", "ram", "32", "hz", "165"));
        check("Factory Method · crea la Laptop desde un formulario", "TUF F16".equals(l.modelo()));
        check("Factory Method · normaliza el id a minúsculas", "desde-formulario".equals(l.id()));
        check("Factory Method · convierte los textos a números", l.precio() == 1499 && l.ram() == 32 && l.hz() == 165);

        Laptop conIdDeLaUrl = new FabricaDesdeFormulario("id-de-la-url")
                .crearDesdeMapa(Map.of("marca", "HP", "modelo", "Victus", "precio", "999"));
        check("Factory Method · respeta el id que viene en la URL (PUT)",
                "id-de-la-url".equals(conIdDeLaUrl.id()));
    }

    // ------------------------------------------------------ ESTRUCTURALES

    private static void composite() {
        Criterio hoja = CriterioSimple.igual("marca", "MSI");
        check("Composite · una hoja genera su fragmento SQL", "marca = ?".equals(hoja.sql()));

        CriterioCompuesto grupo = CriterioCompuesto.y()
                .con(CriterioSimple.igual("marca", "MSI"))
                .con(CriterioSimple.menorIgual("precio", 2000))
                .con(CriterioTexto.contiene("stealth", "modelo", "cpu"));
        List<Object> params = new ArrayList<>();
        grupo.parametros(params);
        check("Composite · el grupo une sus hijos con AND",
                grupo.sql().contains("marca = ?") && grupo.sql().contains(" AND ") && grupo.sql().contains("LIKE ?"));
        check("Composite · los parámetros salen en el mismo orden que los «?»",
                params.size() == 4 && "MSI".equals(params.get(0)) && "%stealth%".equals(params.get(2)));

        CriterioCompuesto anidado = CriterioCompuesto.y()
                .con(CriterioSimple.igual("panel", "OLED"))
                .con(CriterioCompuesto.o()
                        .con(CriterioSimple.igual("marca", "MSI"))
                        .con(CriterioSimple.igual("marca", "ASUS")));
        check("Composite · un grupo puede contener a otro grupo (árbol)",
                anidado.sql().contains(" OR ") && anidado.sql().contains(" AND "));

        check("Composite · los criterios vacíos se descartan solos",
                CriterioCompuesto.y().con(CriterioSimple.igual("marca", "")).vacio());
        check("Composite · sin criterios no se genera WHERE",
                CriterioCompuesto.y().where().isEmpty());
    }

    private static void decorator() {
        AtomicInteger llamadas = new AtomicInteger();
        HttpHandler real = ex -> llamadas.incrementAndGet();

        // Decorador de prueba: cuenta cuántas veces se pasa por él.
        AtomicInteger pasadas = new AtomicInteger();
        class Contador extends ManejadorDecorador {
            Contador(HttpHandler envuelto) { super(envuelto); }
            @Override public void handle(com.sun.net.httpserver.HttpExchange ex) {
                pasadas.incrementAndGet();
                try { delegar(ex); } catch (Exception e) { throw new RuntimeException(e); }
            }
        }

        HttpHandler apilado = new Contador(new Contador(real));
        try { apilado.handle(null); } catch (Exception e) { /* el handler de prueba ignora el intercambio */ }

        check("Decorator · los decoradores se pueden apilar", pasadas.get() == 2);
        check("Decorator · el manejador decorado se ejecuta igual", llamadas.get() == 1);
        check("Decorator · un decorador ES un HttpHandler (misma interfaz)",
                new ConBitacora(real) instanceof HttpHandler);

        // Segundo uso: precio de Black Friday (lista → −20 % → redondeo al dólar).
        var precio = new com.gamelab.patrones.estructural.decorator.RedondeoAlDolar(
            new com.gamelab.patrones.estructural.decorator.DescuentoCampana(
                new com.gamelab.patrones.estructural.decorator.PrecioDeLista(new java.math.BigDecimal("1299")), 20, "Black Friday"));
        check("Decorator · Black Friday: 1299 −20 % redondeado = 1039.00", precio.monto().toPlainString().equals("1039.00"));
        check("Decorator · el detalle acumula cada capa", precio.detalle().contains("−20 %") && precio.detalle().contains("redondeado"));
    }

    // ------------------------------------------------------ COMPORTAMIENTO

    private static void strategy() {
        CriterioDeOrden barato = Ordenes.por("precio-asc");
        CriterioDeOrden caro = Ordenes.por("precio-desc");
        check("Strategy · cada clave devuelve su estrategia",
                "precio ASC".equals(barato.orderBy()) && "precio DESC".equals(caro.orderBy()));
        check("Strategy · una clave desconocida cae en la de por defecto (lista blanca)",
                Ordenes.por("'; DROP TABLE laptops; --") == Ordenes.POR_DEFECTO);
        check("Strategy · hay varias estrategias registradas", Ordenes.disponibles().size() >= 8);

        // Se puede añadir una estrategia nueva sin tocar el repositorio.
        int antes = Ordenes.disponibles().size();
        Ordenes.registrar(new CriterioDeOrden() {
            public String clave() { return "brillo-desc"; }
            public String etiqueta() { return "Pantalla más brillante"; }
            public String orderBy() { return "brillo DESC"; }
        });
        check("Strategy · se puede registrar una estrategia nueva en caliente",
                Ordenes.disponibles().size() == antes + 1 && "brillo DESC".equals(Ordenes.por("brillo-desc").orderBy()));
    }

    private static void observer() {
        LaptopRepository repo = LaptopRepository.getInstance();
        List<String> recibidos = new ArrayList<>();
        CatalogoObservador espia = (accion, id) -> recibidos.add(accion + ":" + id);

        repo.agregarObservador(espia);
        check("Observer · se puede suscribir un observador nuevo", true);

        // Alta y baja reales: el repositorio debe avisar al observador.
        Laptop l = LaptopBuilder.nueva().id("prueba-observer").marca("Demo")
                .modelo("Observer").precio(1000).build();
        String error = repo.guardar(l, true);
        check("Observer · el alta se completa sin error", error == null);
        check("Observer · el observador recibió el aviso de ALTA",
                recibidos.contains("ALTA:prueba-observer"));

        repo.eliminar("prueba-observer");
        check("Observer · el observador recibió el aviso de BAJA",
                recibidos.contains("BAJA:prueba-observer"));

        repo.quitarObservador(espia);
        int antes = recibidos.size();
        repo.guardar(LaptopBuilder.nueva().id("prueba-observer-2").marca("Demo")
                .modelo("Sin espía").precio(1000).build(), true);
        repo.eliminar("prueba-observer-2");
        check("Observer · tras darse de baja ya no recibe avisos", recibidos.size() == antes);

        check("Observer · la bitácora guardó los cambios", repo.historialDeCambios().size() >= 2);
    }

    // ------------------------------------------------------ utilidades

    private static void check(String nombre, boolean ok) {
        System.out.printf("[%s] %s%n", ok ? " OK " : "FALLA", nombre);
        if (!ok) throw new AssertionError(nombre);
        correctas++;
    }
}
