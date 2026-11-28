package com.gamelab.patrones.comportamiento.chain;

import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * Cuida la cuota de la IA (gratuita en Groq, saldo en DeepSeek): cada cliente puede hacer {@code porUsuario} consultas a la IA
 * en {@code ventanaMs}, y toda la tienda {@code global} en ese tiempo. Pasado el límite,
 * el chat sigue respondiendo con las reglas. Si la IA falla, se pausa 30 s para que
 * el cliente no espere dos veces el tiempo límite (la IA está en dos puntos de la cadena).
 */
public final class LimiteIA {

    private final int porUsuario, global;
    private final long ventanaMs;
    private final Clock reloj;
    private final Map<String, Deque<Long>> usos = new HashMap<>();
    private final Deque<Long> todos = new ArrayDeque<>();

    public LimiteIA(int porUsuario, int global, long ventanaMs, Clock reloj) {
        this.porUsuario = porUsuario; this.global = global; this.ventanaMs = ventanaMs; this.reloj = reloj;
    }

    public static LimiteIA porDefecto() { return new LimiteIA(15, 300, 10 * 60_000L, Clock.systemUTC()); }

    private static final long PAUSA_TRAS_FALLO_MS = 30_000;
    private volatile long pausaHasta = 0;

    /** La IA falló (caída, sin cuota, lenta): durante 30 s el chat responde solo con reglas. */
    public void pausarTrasFallo() { pausaHasta = reloj.millis() + PAUSA_TRAS_FALLO_MS; }

    public boolean enPausa() { return reloj.millis() < pausaHasta; }

    /** Registra un uso si todavía hay cupo. */
    public synchronized boolean consumir(String usuario) {
        long ahora = reloj.millis();
        Deque<Long> mios = usos.computeIfAbsent(String.valueOf(usuario), u -> new ArrayDeque<>());
        while (!mios.isEmpty() && ahora - mios.peekFirst() >= ventanaMs) mios.removeFirst();
        while (!todos.isEmpty() && ahora - todos.peekFirst() >= ventanaMs) todos.removeFirst();
        if (mios.size() >= porUsuario || todos.size() >= global) return false;
        mios.addLast(ahora); todos.addLast(ahora);
        if (usos.size() > 2000) usos.values().removeIf(Deque::isEmpty);
        return true;
    }
}
