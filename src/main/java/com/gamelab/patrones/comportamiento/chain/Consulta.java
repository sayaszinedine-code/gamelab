package com.gamelab.patrones.comportamiento.chain;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lo que escribió el cliente, ya normalizado (minúsculas, sin tildes) para que cada
 * eslabón de la cadena compare palabras sin preocuparse por mayúsculas o acentos.
 */
public record Consulta(String texto, String normal, String usuario) {

    public static final int MAXIMO = 300;
    private static final Pattern NUMERO_PEDIDO = Pattern.compile("\\bgl-?\\s*0*(\\d{1,6})\\b");
    private static final Pattern MONTO = Pattern.compile("(?:\\$|usd|us\\$|dolares?|presupuesto|hasta|maximo|menos de|tengo)\\s*(?:de\\s*)?\\$?\\s*(\\d[\\d.,]*)\\s*(k|mil)?|(\\d[\\d.,]*)\\s*(k|mil)?\\s*(?:\\$|usd|dolares?)");

    public static Consulta de(String texto, String usuario) {
        String t = texto == null ? "" : texto.strip();
        if (t.length() > MAXIMO) t = t.substring(0, MAXIMO);
        return new Consulta(t, normalizar(t), usuario);
    }

    public static String normalizar(String s) {
        String sinTildes = Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return sinTildes.toLowerCase(Locale.ROOT).replaceAll("[¿?¡!;:\"()]+", " ").replaceAll("[.,]+(?=\\s|$)", " ").replaceAll("\\s+", " ").strip();
    }

    /** true si aparece alguna de las palabras (o raíces) dadas. */
    public boolean menciona(String... palabras) {
        for (String p : palabras) if (normal.contains(p)) return true;
        return false;
    }

    /** Número de pedido escrito como GL-000123 o gl 123, ya con formato GL-000123. */
    public String numeroPedido() {
        Matcher m = NUMERO_PEDIDO.matcher(normal);
        return m.find() ? String.format("GL-%06d", Integer.parseInt(m.group(1))) : null;
    }

    /** Presupuesto en USD si el cliente lo dio («hasta $1500», «1.2k», «2000 dólares»); null si no. */
    public Integer presupuesto() {
        Matcher m = MONTO.matcher(normal);
        if (!m.find()) return null;
        String cifra = m.group(1) != null ? m.group(1) : m.group(3);
        String mil = m.group(1) != null ? m.group(2) : m.group(4);
        try {
            double v = Double.parseDouble(cifra.replace(",", "").replaceAll("\\.(?=\\d{3}\\b)", ""));
            if (mil != null) v *= 1000;
            return v >= 100 && v <= 20000 ? (int) Math.round(v) : null;
        } catch (NumberFormatException e) { return null; }
    }
}
