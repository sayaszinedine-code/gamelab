package com.gamelab.patrones.comportamiento.chain;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Últimos mensajes de cada cliente, en memoria (no en MySQL), para que la IA entienda
 * «¿y la segunda?» o «¿esa tiene buena batería?». Se pierde al reiniciar el servidor.
 */
public final class HistorialChat {

    private static final int TURNOS = 8;          // 4 preguntas y 4 respuestas
    private static final int USUARIOS = 500;      // los más antiguos se descartan

    private final Map<String, Deque<ModeloLenguaje.Turno>> porUsuario = new LinkedHashMap<>(16, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Deque<ModeloLenguaje.Turno>> e) { return size() > USUARIOS; }
    };

    public synchronized void anotar(String usuario, String pregunta, String respuesta) {
        if (usuario == null) return;
        Deque<ModeloLenguaje.Turno> d = porUsuario.computeIfAbsent(usuario, u -> new ArrayDeque<>());
        d.addLast(new ModeloLenguaje.Turno("user", pregunta));
        d.addLast(new ModeloLenguaje.Turno("assistant", respuesta));
        while (d.size() > TURNOS) d.removeFirst();
    }

    public synchronized List<ModeloLenguaje.Turno> de(String usuario) {
        Deque<ModeloLenguaje.Turno> d = usuario == null ? null : porUsuario.get(usuario);
        return d == null ? List.of() : new ArrayList<>(d);
    }

    public synchronized void olvidar(String usuario) { porUsuario.remove(usuario); }
}
