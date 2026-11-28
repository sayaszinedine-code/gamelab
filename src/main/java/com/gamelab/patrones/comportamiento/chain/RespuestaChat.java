package com.gamelab.patrones.comportamiento.chain;

import com.gamelab.model.Json;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Respuesta del asistente: un texto, botones que llevan a secciones de la tienda,
 * sugerencias para seguir conversando y, si aplica, laptops recomendadas.
 * {@code intencion} dice qué eslabón respondió (útil para la Demo y para la mascota).
 */
public final class RespuestaChat {

    public record Enlace(String texto, String href) {}

    private final String intencion;
    private final String texto;
    private String fuente = "";
    private final List<Enlace> enlaces = new ArrayList<>();
    private final List<String> sugerencias = new ArrayList<>();
    private final List<ProductoChat> laptops = new ArrayList<>();

    public RespuestaChat(String intencion, String texto) { this.intencion = intencion; this.texto = texto; }

    public RespuestaChat enlace(String texto, String href) { enlaces.add(new Enlace(texto, href)); return this; }
    public RespuestaChat sugerir(String... textos) { sugerencias.addAll(List.of(textos)); return this; }
    public RespuestaChat laptops(List<ProductoChat> lista) { laptops.addAll(lista); return this; }
    /** Qué IA generó el texto (vacío = una regla fija). */
    public RespuestaChat fuente(String nombre) { fuente = nombre == null ? "" : nombre; return this; }

    public String intencion() { return intencion; }
    public String texto() { return texto; }
    public List<Enlace> enlaces() { return List.copyOf(enlaces); }
    public List<String> sugerencias() { return List.copyOf(sugerencias); }
    public List<ProductoChat> laptops() { return List.copyOf(laptops); }

    public String toJson() {
        return "{\"intencion\":\"" + Json.esc(intencion) + "\",\"fuente\":\"" + Json.esc(fuente) + "\",\"texto\":\"" + Json.esc(texto) + "\","
            + "\"enlaces\":" + enlaces.stream().map(e -> "{\"texto\":\"" + Json.esc(e.texto()) + "\",\"href\":\"" + Json.esc(e.href()) + "\"}").collect(Collectors.joining(",", "[", "]")) + ","
            + "\"sugerencias\":" + sugerencias.stream().map(s -> "\"" + Json.esc(s) + "\"").collect(Collectors.joining(",", "[", "]")) + ","
            + "\"laptops\":" + laptops.stream().map(ProductoChat::toJson).collect(Collectors.joining(",", "[", "]")) + "}";
    }
}
