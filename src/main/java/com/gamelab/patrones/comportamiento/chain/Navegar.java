package com.gamelab.patrones.comportamiento.chain;

import java.util.LinkedHashMap;
import java.util.Map;

/** Eslabón: «llévame al carrito», «quiero comparar», «abrir mi cuenta»… responde con el botón a esa sección. */
public final class Navegar extends ManejadorChat {

    private record Seccion(String nombre, String href, String explicacion) {}

    private static final Map<String, Seccion> SECCIONES = new LinkedHashMap<>();
    static {
        SECCIONES.put("carrito", new Seccion("Carrito", "#/carrito", "Ahí ves tus productos, cambias cantidades y pasas al pago."));
        SECCIONES.put("compar", new Seccion("Comparador", "#/comparar", "Elige varias laptops y compara sus especificaciones lado a lado."));
        SECCIONES.put("catalogo", new Seccion("Catálogo", "#/catalogo", "Filtra por marca, GPU, RAM y precio."));
        SECCIONES.put("oferta", new Seccion("Catálogo", "#/catalogo", "Las laptops en campaña muestran el precio tachado y el descuento."));
        SECCIONES.put("guia", new Seccion("Guía de compra", "#/guia", "Te explica qué mirar en CPU, GPU, pantalla y RAM."));
        SECCIONES.put("soporte", new Seccion("Soporte", "#/soporte", "Para garantía, dudas o problemas con tu compra."));
        SECCIONES.put("garantia", new Seccion("Soporte", "#/soporte", "Para garantía, dudas o problemas con tu compra."));
        SECCIONES.put("inicio", new Seccion("Inicio", "#/inicio", "Destacados y novedades de la tienda."));
    }

    private static Seccion buscar(Consulta c) {
        for (var e : SECCIONES.entrySet()) if (c.normal().contains(e.getKey())) return e.getValue();
        return null;
    }

    @Override protected boolean puedeAtender(Consulta c) { return buscar(c) != null; }

    @Override protected RespuestaChat responder(Consulta c) {
        Seccion s = buscar(c);
        return new RespuestaChat("navegar", s.nombre() + ": " + s.explicacion()).enlace("Ir a " + s.nombre(), s.href());
    }
}
