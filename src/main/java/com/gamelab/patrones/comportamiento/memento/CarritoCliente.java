package com.gamelab.patrones.comportamiento.memento;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * MEMENTO — originador: el carrito de un cliente. Solo él sabe crear una
 * instantánea de su contenido y volver a ella. El historial (GestorComandos)
 * guarda los Mementos sin poder leerlos.
 */
public class CarritoCliente {

    /** Dónde vive el carrito. En la aplicación es MySQL; en la demo, un mapa en memoria. */
    public interface Almacen {
        Map<String, Integer> leer(String usuario) throws Exception;
        void cambiar(String usuario, String idLaptop, int cantidad) throws Exception;
        void reemplazar(String usuario, Map<String, Integer> lineas) throws Exception;
    }

    private final String usuario;
    private final Almacen almacen;

    public CarritoCliente(String usuario, Almacen almacen) {
        this.usuario = usuario;
        this.almacen = almacen;
    }

    public void cambiar(String idLaptop, int cantidad) throws Exception {
        almacen.cambiar(usuario, idLaptop, cantidad);
    }

    public void vaciar() throws Exception {
        almacen.reemplazar(usuario, Map.of());
    }

    public int unidades(String idLaptop) throws Exception {
        return almacen.leer(usuario).getOrDefault(idLaptop, 0);
    }

    public boolean estaVacio() throws Exception {
        return almacen.leer(usuario).isEmpty();
    }

    /** Crea la instantánea ANTES de modificar el carrito. */
    public Memento guardar() throws Exception {
        return new Memento(almacen.leer(usuario));
    }

    public void restaurar(Memento anterior) throws Exception {
        // Copia defensiva también al restaurar: el Memento sigue intacto.
        almacen.reemplazar(usuario, new LinkedHashMap<>(anterior.lineas));
    }

    /** Instantánea inmutable. Constructor privado: solo CarritoCliente la crea y la lee. */
    public static final class Memento {
        private final Map<String, Integer> lineas;

        private Memento(Map<String, Integer> lineas) {
            // El estado es un Map mutable: copiar solo la referencia no bastaría.
            this.lineas = Map.copyOf(lineas);
        }
    }
}
