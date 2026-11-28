package com.gamelab.patrones.comportamiento.chain;

import com.gamelab.model.Json;

/** Lo que el asistente necesita saber de una laptop del catálogo (precio ya con campaña). */
public record ProductoChat(String id, String marca, String modelo, double precio, int stock,
                           String gpu, int vram, int ram, double peso, int hz, double pantalla, String cpu) {

    public String nombre() { return marca + " " + modelo; }

    /** Algunas fichas no traen el peso (0): para ordenar por liviandad van al final. */
    public double pesoParaOrdenar() { return peso > 0 ? peso : Double.MAX_VALUE; }

    public String toJson() {
        return "{\"id\":\"" + Json.esc(id) + "\",\"nombre\":\"" + Json.esc(nombre()) + "\",\"precio\":" + Math.round(precio)
            + ",\"gpu\":\"" + Json.esc(gpu) + "\",\"ram\":" + ram + ",\"peso\":" + peso + "}";
    }
}
