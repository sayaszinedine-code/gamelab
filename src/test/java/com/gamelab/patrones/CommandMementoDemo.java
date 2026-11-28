package com.gamelab.patrones;

import com.gamelab.patrones.comportamiento.command.*;
import com.gamelab.patrones.comportamiento.memento.CarritoCliente;
import com.gamelab.patrones.comportamiento.memento.ExistenciaLaptop;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Demostración de Command y Memento para la exposición. No necesita MySQL. */
public class CommandMementoDemo {

    static void check(boolean v, String m) {
        if (!v) throw new AssertionError(m);
    }

    public static void main(String[] args) throws Exception {
        System.out.println("--- COMMAND + MEMENTO: carrito ---");
        Map<String, Integer> lineas = new LinkedHashMap<>();
        CarritoCliente carrito = new CarritoCliente("ana", new CarritoCliente.Almacen() {
            public Map<String, Integer> leer(String u) { return new LinkedHashMap<>(lineas); }
            public void cambiar(String u, String id, int n) { if (n == 0) lineas.remove(id); else lineas.put(id, n); }
            public void reemplazar(String u, Map<String, Integer> nuevas) { lineas.clear(); lineas.putAll(nuevas); }
        });
        GestorComandos gestor = new GestorComandos();   // en la app: GestorComandos.carrito(usuario)
        System.out.println("Inicial: " + lineas);
        gestor.ejecutar(new CambiarCantidadCarrito(carrito, "rog", "ROG Strix", 1));
        gestor.ejecutar(new CambiarCantidadCarrito(carrito, "tuf", "TUF A15", 2));
        gestor.ejecutar(new CambiarCantidadCarrito(carrito, "rog", "ROG Strix", 3));
        System.out.println("Después de 3 cambios: " + lineas);
        gestor.ejecutar(new VaciarCarrito(carrito));
        System.out.println("Vaciado: " + lineas);
        System.out.println("Deshacer " + gestor.deshacer() + ": " + lineas);
        check(lineas.equals(Map.of("rog", 3, "tuf", 2)), "Deshacer el vaciado devuelve todo");
        System.out.println("Deshacer " + gestor.deshacer() + ": " + lineas);
        check(lineas.get("rog") == 1, "Vuelve a 1 unidad");
        gestor.deshacer();
        gestor.deshacer();
        System.out.println("Todo deshecho: " + lineas);
        check(lineas.isEmpty(), "Carrito inicial");
        try { gestor.deshacer(); } catch (IllegalArgumentException e) { System.out.println(e.getMessage()); }

        System.out.println("--- COMMAND + MEMENTO: stock ---");
        Map<String, Integer> stock = new HashMap<>(Map.of("rog", 5));
        ExistenciaLaptop.Almacen almacen = new ExistenciaLaptop.Almacen() {
            public int leer(String id) { return stock.get(id); }
            public void fijar(String id, int n) { stock.put(id, n); }
            public boolean fijarSi(String id, int esperado, int n) { if (stock.get(id) != esperado) return false; stock.put(id, n); return true; }
        };
        GestorComandos inventario = new GestorComandos();
        inventario.ejecutar(new AjustarStock(new ExistenciaLaptop("rog", almacen), "ROG Strix", 8));
        System.out.println("Ajuste a 8, deshacer " + inventario.deshacer() + ": " + stock.get("rog"));
        check(stock.get("rog") == 5, "Vuelve a 5");
        inventario.ejecutar(new AjustarStock(new ExistenciaLaptop("rog", almacen), "ROG Strix", 8));
        stock.put("rog", 7);   // una venta después del ajuste
        try { inventario.deshacer(); } catch (IllegalArgumentException e) { System.out.println("Tras una venta: " + e.getMessage()); }
        check(stock.get("rog") == 7, "No se pisa la venta");
        System.out.println("Todo correcto.");
    }
}
