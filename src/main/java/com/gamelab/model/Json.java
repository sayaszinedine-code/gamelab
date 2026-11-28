package com.gamelab.model;

/** Utilidad mínima para escapar y leer JSON (evita dependencias externas). */
public final class Json {
    private Json() {}

    public static String esc(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"'  -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default   -> { if (c < 0x20) sb.append(String.format("\\u%04x", (int) c)); else sb.append(c); }
            }
        }
        return sb.toString();
    }

    public static String error(String msg) {
        return "{\"ok\":false,\"error\":\"" + esc(msg) + "\"}";
    }

    /**
     * Lectura mínima de JSON para las respuestas de proveedores externos (Mercado Pago).
     * Devuelve Map, List, String, Double, Boolean o null.
     */
    public static Object parse(String texto) {
        Lector l = new Lector(texto);
        Object valor = l.valor();
        l.espacios();
        if (l.i != texto.length()) throw new IllegalArgumentException("JSON inválido");
        return valor;
    }

    private static final class Lector {
        private final String s;
        private int i;
        Lector(String s) { this.s = s; }

        void espacios() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }

        Object valor() {
            espacios();
            if (i >= s.length()) throw new IllegalArgumentException("JSON inválido");
            char c = s.charAt(i);
            if (c == '{') return objeto();
            if (c == '[') return lista();
            if (c == '"') return cadena();
            if (s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
            if (s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
            if (s.startsWith("null", i)) { i += 4; return null; }
            int inicio = i;
            while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
            if (inicio == i) throw new IllegalArgumentException("JSON inválido");
            return Double.valueOf(s.substring(inicio, i));
        }

        java.util.Map<String, Object> objeto() {
            var mapa = new java.util.LinkedHashMap<String, Object>();
            i++; espacios();
            if (s.charAt(i) == '}') { i++; return mapa; }
            while (true) {
                espacios(); String clave = cadena(); espacios();
                if (s.charAt(i++) != ':') throw new IllegalArgumentException("JSON inválido");
                mapa.put(clave, valor()); espacios();
                char c = s.charAt(i++);
                if (c == '}') return mapa;
                if (c != ',') throw new IllegalArgumentException("JSON inválido");
            }
        }

        java.util.List<Object> lista() {
            var lista = new java.util.ArrayList<Object>();
            i++; espacios();
            if (s.charAt(i) == ']') { i++; return lista; }
            while (true) {
                lista.add(valor()); espacios();
                char c = s.charAt(i++);
                if (c == ']') return lista;
                if (c != ',') throw new IllegalArgumentException("JSON inválido");
            }
        }

        String cadena() {
            if (s.charAt(i) != '"') throw new IllegalArgumentException("JSON inválido");
            StringBuilder sb = new StringBuilder();
            i++;
            while (true) {
                char c = s.charAt(i++);
                if (c == '"') return sb.toString();
                if (c != '\\') { sb.append(c); continue; }
                char e = s.charAt(i++);
                switch (e) {
                    case 'n' -> sb.append('\n');
                    case 't' -> sb.append('\t');
                    case 'r' -> sb.append('\r');
                    case 'b' -> sb.append('\b');
                    case 'f' -> sb.append('\f');
                    case 'u' -> { sb.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; }
                    default -> sb.append(e);
                }
            }
        }
    }
}
