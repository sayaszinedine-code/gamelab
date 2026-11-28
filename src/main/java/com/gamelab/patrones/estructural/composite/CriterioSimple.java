package com.gamelab.patrones.estructural.composite;

import java.util.List;

/**
 * COMPOSITE — hoja: una sola condición, por ejemplo  marca = ?  o  precio <= ?
 *
 * El nombre de la columna y el operador NUNCA vienen del usuario (son constantes
 * escritas en el código); el valor siempre viaja como parámetro «?», así que no
 * hay forma de inyectar SQL.
 */
public final class CriterioSimple implements Criterio {

    private final String columna;
    private final String operador;
    private final Object valor;

    private CriterioSimple(String columna, String operador, Object valor) {
        this.columna = columna;
        this.operador = operador;
        this.valor = valor;
    }

    /** Si el valor no viene, devuelve el criterio neutro en vez de null. */
    public static Criterio igual(String columna, Object valor) {
        return valor == null || String.valueOf(valor).isBlank() ? ninguno() : new CriterioSimple(columna, "=", valor);
    }

    public static Criterio menorIgual(String columna, Object valor) {
        return valor == null ? ninguno() : new CriterioSimple(columna, "<=", valor);
    }

    public static Criterio mayorIgual(String columna, Object valor) {
        return valor == null ? ninguno() : new CriterioSimple(columna, ">=", valor);
    }

    /**
     * columna IN (?, ?, …). null no filtra; una lista vacía no deja pasar nada
     * (por ejemplo, «solo Black Friday» cuando no hay ninguna oferta activa).
     */
    public static Criterio en(String columna, java.util.Collection<?> valores) {
        if (valores == null) return ninguno();
        List<Object> lista = List.copyOf(valores);
        return new Criterio() {
            public String sql() { return lista.isEmpty() ? "1 = 0" : columna + " IN (" + String.join(", ", java.util.Collections.nCopies(lista.size(), "?")) + ")"; }
            public void parametros(List<Object> destino) { destino.addAll(lista); }
            public boolean vacio() { return false; }
        };
    }

    /** Criterio neutro: no filtra nada. Evita tener que comprobar null en el cliente. */
    public static Criterio ninguno() {
        return new Criterio() {
            public String sql() { return ""; }
            public void parametros(List<Object> destino) { }
            public boolean vacio() { return true; }
        };
    }

    @Override
    public String sql() {
        return columna + " " + operador + " ?";
    }

    @Override
    public void parametros(List<Object> destino) {
        destino.add(valor);
    }

    @Override
    public boolean vacio() {
        return false;
    }
}
