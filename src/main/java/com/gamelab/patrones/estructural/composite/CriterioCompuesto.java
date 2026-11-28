package com.gamelab.patrones.estructural.composite;

import java.util.ArrayList;
import java.util.List;

/**
 * COMPOSITE — compuesto: agrupa otros criterios (hojas u otros compuestos) y los
 * une con AND o con OR. Como implementa la misma interfaz Criterio, un grupo puede
 * meterse dentro de otro grupo sin que el cliente note la diferencia.
 */
public final class CriterioCompuesto implements Criterio {

    private final String conector;
    private final List<Criterio> hijos = new ArrayList<>();

    private CriterioCompuesto(String conector) {
        this.conector = conector;
    }

    public static CriterioCompuesto y()  { return new CriterioCompuesto("AND"); }
    public static CriterioCompuesto o()  { return new CriterioCompuesto("OR"); }

    /** Añade un hijo. Los criterios vacíos se descartan aquí mismo. */
    public CriterioCompuesto con(Criterio hijo) {
        if (hijo != null && !hijo.vacio()) hijos.add(hijo);
        return this;
    }

    @Override
    public String sql() {
        if (hijos.isEmpty()) return "";
        List<String> partes = new ArrayList<>();
        for (Criterio h : hijos) partes.add(h.sql());
        return "(" + String.join(" " + conector + " ", partes) + ")";
    }

    @Override
    public void parametros(List<Object> destino) {
        for (Criterio h : hijos) h.parametros(destino);
    }

    @Override
    public boolean vacio() {
        return hijos.isEmpty();
    }

    /** Fragmento listo para pegar tras FROM: " WHERE (…)" o cadena vacía. */
    public String where() {
        return vacio() ? "" : " WHERE " + sql();
    }

    public int numeroDeCriterios() {
        return hijos.size();
    }
}
