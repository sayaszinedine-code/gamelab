package com.gamelab.server;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Límite de eventos por clave (IP, usuario…) en una ventana deslizante: como mucho {@code maximo}
 * eventos cada {@code ventanaMs}. Vive en memoria: se reinicia con el servidor, que basta para frenar
 * la fuerza bruta. El mapa se poda solo para que no crezca sin límite.
 */
public final class Limitador {

    private static final int MAX_CLAVES = 50_000;

    private final int maximo;
    private final long ventanaMs;
    private final Map<String, Deque<Long>> eventos = new ConcurrentHashMap<>();

    public Limitador(int maximo, long ventanaMs) {
        if (maximo < 1 || ventanaMs < 1) throw new IllegalArgumentException("Límite inválido");
        this.maximo = maximo;
        this.ventanaMs = ventanaMs;
    }

    /** ¿Se permite otro evento ahora? No lo registra. */
    public boolean permitido(String clave) {
        Deque<Long> d = eventos.get(clave);
        if (d == null) return true;
        synchronized (d) {
            podar(d, System.currentTimeMillis());
            return d.size() < maximo;
        }
    }

    /** Registra un evento. Devuelve false (y no lo cuenta) si ya se llegó al máximo. */
    public boolean registrar(String clave) {
        if (eventos.size() > MAX_CLAVES) limpiar();
        Deque<Long> d = eventos.computeIfAbsent(clave, k -> new ArrayDeque<>());
        synchronized (d) {
            long ahora = System.currentTimeMillis();
            podar(d, ahora);
            if (d.size() >= maximo) return false;
            d.addLast(ahora);
            return true;
        }
    }

    public void olvidar(String clave) {
        eventos.remove(clave);
    }

    private void podar(Deque<Long> d, long ahora) {
        while (!d.isEmpty() && ahora - d.peekFirst() >= ventanaMs) d.pollFirst();
    }

    private void limpiar() {
        long ahora = System.currentTimeMillis();
        eventos.entrySet().removeIf(e -> { synchronized (e.getValue()) { podar(e.getValue(), ahora); return e.getValue().isEmpty(); } });
    }
}
