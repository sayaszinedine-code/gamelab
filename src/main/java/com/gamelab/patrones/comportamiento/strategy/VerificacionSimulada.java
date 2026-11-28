package com.gamelab.patrones.comportamiento.strategy;

import java.util.List;
import java.util.Optional;

/**
 * STRATEGY concreta: verificación SIMULADA, claramente rotulada.
 *
 * Valida el formato (8 dígitos, no todos iguales) y devuelve un nombre FICTICIO que
 * siempre es el mismo para el mismo DNI, así la demostración es repetible. No consulta
 * ningún servicio ni pretende identificar a una persona real.
 */
public final class VerificacionSimulada implements VerificadorDni {

    public static final String FUENTE = "SIMULACIÓN";

    private static final List<String> NOMBRES = List.of("ANA LUCÍA", "CARLOS", "MARÍA ELENA", "JORGE LUIS", "ROSA", "DIEGO",
        "VALERIA", "MIGUEL ÁNGEL", "CAMILA", "LUIS ALBERTO", "SOFÍA", "RENZO");
    private static final List<String> APELLIDOS = List.of("QUISPE", "MAMANI", "FLORES", "ROJAS", "HUAMÁN", "TORRES",
        "VARGAS", "CHÁVEZ", "RAMOS", "CASTILLO", "MENDOZA", "SALAZAR");

    @Override public String fuente() { return FUENTE; }
    @Override public boolean simulada() { return true; }

    @Override
    public Optional<Persona> verificar(String dni) {
        if (dni == null || !dni.matches("[0-9]{8}") || dni.chars().distinct().count() == 1) return Optional.empty();
        int n = Integer.parseInt(dni);
        return Optional.of(new Persona(dni,
            NOMBRES.get(n % NOMBRES.size()),
            APELLIDOS.get((n / 7) % APELLIDOS.size()),
            APELLIDOS.get((n / 13 + 5) % APELLIDOS.size())));
    }
}
