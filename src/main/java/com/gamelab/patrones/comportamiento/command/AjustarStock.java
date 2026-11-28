package com.gamelab.patrones.comportamiento.command;

import com.gamelab.patrones.comportamiento.memento.ExistenciaLaptop;

/** COMMAND concreto: el administrador fija las unidades de una laptop. */
public class AjustarStock implements Comando {

    private final ExistenciaLaptop existencia;
    private final String modelo;
    private final int unidades;
    private ExistenciaLaptop.Memento previo;
    private int antes;

    public AjustarStock(ExistenciaLaptop existencia, String modelo, int unidades) {
        this.existencia = existencia;
        this.modelo = modelo;
        this.unidades = unidades;
    }

    @Override
    public void ejecutar() throws Exception {
        antes = existencia.unidades();
        previo = existencia.guardar();
        existencia.fijar(unidades);
    }

    @Override
    public void deshacer() throws Exception {
        if (previo == null) throw new IllegalStateException("El comando no se ha ejecutado");
        existencia.restaurar(previo, unidades);
    }

    @Override
    public String descripcion() {
        return "stock de " + modelo + " (" + antes + " → " + unidades + ")";
    }
}
