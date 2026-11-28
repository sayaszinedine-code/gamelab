package com.gamelab.patrones.estructural.composite;

import java.util.List;

/**
 * COMPOSITE — hoja especializada: busca el mismo texto en varias columnas.
 *     (marca LIKE ? OR modelo LIKE ? OR cpu LIKE ? …)
 */
public final class CriterioTexto implements Criterio {

    private final String[] columnas;
    private final String texto;

    private CriterioTexto(String texto, String... columnas) {
        this.texto = texto;
        this.columnas = columnas;
    }

    public static Criterio contiene(String texto, String... columnas) {
        return (texto == null || texto.isBlank())
                ? CriterioSimple.ninguno()
                : new CriterioTexto(texto.trim(), columnas);
    }

    @Override
    public String sql() {
        StringBuilder sb = new StringBuilder("(");
        for (int i = 0; i < columnas.length; i++) {
            if (i > 0) sb.append(" OR ");
            sb.append(columnas[i]).append(" LIKE ?");
        }
        return sb.append(")").toString();
    }

    @Override
    public void parametros(List<Object> destino) {
        for (int i = 0; i < columnas.length; i++) destino.add("%" + texto + "%");
    }

    @Override
    public boolean vacio() {
        return false;
    }
}
