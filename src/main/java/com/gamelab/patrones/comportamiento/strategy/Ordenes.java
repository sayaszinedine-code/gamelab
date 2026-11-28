package com.gamelab.patrones.comportamiento.strategy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * STRATEGY — registro de las estrategias disponibles y selector.
 *
 * Funciona además como lista blanca de seguridad: si la clave que llega por la URL
 * no está registrada, se usa la estrategia por defecto. Así el ORDER BY jamás se
 * arma con texto que venga del usuario.
 */
public final class Ordenes {

    /** Estrategia concreta, definida de forma compacta con un record. */
    private record Orden(String clave, String etiqueta, String orderBy) implements CriterioDeOrden {}

    private static final Map<String, CriterioDeOrden> REGISTRO = new LinkedHashMap<>();
    public static final CriterioDeOrden POR_DEFECTO;

    static {
        registrar(new Orden("destacado",   "Destacados",                "destacado DESC, precio DESC"));
        registrar(new Orden("nuevo",       "Más recientes",             "lanzamiento DESC, precio DESC"));
        registrar(new Orden("precio-asc",  "Precio: menor a mayor",     "precio ASC"));
        registrar(new Orden("precio-desc", "Precio: mayor a menor",     "precio DESC"));
        registrar(new Orden("peso-asc",    "Más ligera",                "peso ASC"));
        registrar(new Orden("hz-desc",     "Mayor tasa de refresco",    "hz DESC, precio DESC"));
        registrar(new Orden("ram-desc",    "Más RAM",                   "ram DESC, precio DESC"));
        registrar(new Orden("marca",       "Marca (A-Z)",               "marca ASC, precio DESC"));
        POR_DEFECTO = REGISTRO.get("destacado");
    }

    private Ordenes() {}

    /** Permite añadir estrategias nuevas sin tocar el repositorio. */
    public static void registrar(CriterioDeOrden estrategia) {
        REGISTRO.put(estrategia.clave(), estrategia);
    }

    /** Elige la estrategia pedida; si no existe, la de por defecto. */
    public static CriterioDeOrden por(String clave) {
        return REGISTRO.getOrDefault(clave, POR_DEFECTO);
    }

    public static List<CriterioDeOrden> disponibles() {
        return new ArrayList<>(REGISTRO.values());
    }
}
