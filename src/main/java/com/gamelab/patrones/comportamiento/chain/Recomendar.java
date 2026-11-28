package com.gamelab.patrones.comportamiento.chain;

import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Eslabón: «laptop gaming hasta $1500», «algo liviano para la universidad», «qué me recomiendas».
 * Filtra el catálogo real con stock por presupuesto y uso, y devuelve las 3 mejores.
 */
public final class Recomendar extends ManejadorChat {

    /** Uso detectado: cómo se reconoce, qué exige y cómo se ordena. */
    enum Uso {
        GAMING("gaming", p -> p.vram() >= 6 && p.hz() >= 120, Comparator.comparingInt(ProductoChat::vram).thenComparingInt(ProductoChat::hz).reversed(),
            "gam", "jugar", "juego", "fps", "valorant", "fortnite", "warzone", "steam", "rtx"),
        DISENO("diseño y edición", p -> p.ram() >= 16 && p.vram() >= 6, Comparator.comparingInt(ProductoChat::ram).thenComparingInt(ProductoChat::vram).reversed(),
            "diseno", "edicion", "editar", "video", "render", "3d", "blender", "photoshop", "premiere", "arquitect"),
        PROGRAMAR("programar", p -> p.ram() >= 16, Comparator.comparingInt(ProductoChat::ram).reversed().thenComparingDouble(ProductoChat::pesoParaOrdenar),
            "program", "codigo", "desarroll", "ingenier", "software", "docker", "machine learning", " ia "),
        ESTUDIO("estudios y portabilidad", p -> p.peso() > 0 && p.peso() <= 2.3, Comparator.comparingDouble(ProductoChat::peso).thenComparingDouble(ProductoChat::precio),
            "estudi", "universidad", "colegio", "clases", "oficina", "trabajo", "liviana", "ligera", "portatil", "viaj", "bateria");

        final String nombre; final Predicate<ProductoChat> exige; final Comparator<ProductoChat> orden; final String[] palabras;
        Uso(String nombre, Predicate<ProductoChat> exige, Comparator<ProductoChat> orden, String... palabras) {
            this.nombre = nombre; this.exige = exige; this.orden = orden; this.palabras = palabras;
        }
        static Uso de(Consulta c) {
            String t = " " + c.normal() + " ";
            for (Uso u : values()) for (String p : u.palabras) if (t.contains(p)) return u;
            return null;
        }
    }

    private final Supplier<List<ProductoChat>> catalogo;

    public Recomendar(Supplier<List<ProductoChat>> catalogo) { this.catalogo = catalogo; }

    @Override protected boolean puedeAtender(Consulta c) {
        return c.presupuesto() != null || Uso.de(c) != null
            || c.menciona("recomien", "recomend", "sugier", "cual compro", "que laptop", "busco una", "busco laptop", "necesito una laptop", "quiero una laptop", "barata", "economica", "mejor laptop");
    }

    @Override protected RespuestaChat responder(Consulta c) {
        Integer tope = c.presupuesto();
        Uso uso = Uso.de(c);
        boolean barata = c.menciona("barat", "economic");
        List<ProductoChat> conStock = catalogo.get().stream().filter(p -> p.stock() > 0).toList();
        List<ProductoChat> candidatas = conStock.stream()
            .filter(p -> tope == null || p.precio() <= tope)
            .filter(p -> uso == null || uso.exige.test(p))
            .sorted(barata || (uso == null && tope == null) ? Comparator.comparingDouble(ProductoChat::precio)
                : uso != null ? uso.orden : Comparator.comparingDouble(ProductoChat::precio).reversed())
            .limit(3).toList();

        String para = (uso == null ? "" : " para " + uso.nombre) + (tope == null ? "" : " hasta $" + String.format(java.util.Locale.US, "%,d", tope));
        if (candidatas.isEmpty()) {
            var masBarata = conStock.stream().filter(p -> uso == null || uso.exige.test(p)).min(Comparator.comparingDouble(ProductoChat::precio));
            String extra = masBarata.map(p -> " La más económica que cumple es la " + p.nombre() + " a $" + String.format(java.util.Locale.US, "%,d", Math.round(p.precio())) + ".").orElse("");
            return new RespuestaChat("recomendar", "No encontré laptops con stock" + para + "." + extra + " Prueba subiendo un poco el presupuesto.")
                .laptops(masBarata.stream().toList()).enlace("Ver catálogo", "#/catalogo").sugerir("Laptop gaming hasta $2500");
        }
        String texto = "Te recomiendo estas " + candidatas.size() + " opciones" + (para.isBlank() ? " con stock" : para)
            + (uso == null ? (tope == null ? " (las más accesibles)." : ".") + " Dime para qué la usarás (gaming, diseño, programar o estudios) y afino la búsqueda."
                : "." + (uso == Uso.GAMING ? " Elegí GPU con 6 GB o más y pantalla de 120 Hz o más." : uso == Uso.ESTUDIO ? " Prioricé las más livianas." : ""));
        var r = new RespuestaChat("recomendar", texto).laptops(candidatas);
        for (ProductoChat p : candidatas) r.enlace(p.nombre(), "#/laptop/" + p.id());
        if (candidatas.size() >= 2) r.enlace("Compararlas", "#/comparar");
        return r.sugerir(uso == null ? "Para gaming" : "¿Cómo puedo pagar?", "¿Cuánto cuesta el envío?");
    }
}
