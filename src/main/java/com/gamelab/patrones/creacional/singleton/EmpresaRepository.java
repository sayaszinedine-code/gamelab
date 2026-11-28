package com.gamelab.patrones.creacional.singleton;

import com.gamelab.model.Json;
import java.sql.*;
import java.util.*;
import java.util.stream.Collectors;

/** Singleton: perfil de empresa compartido, persistido mediante consultas preparadas. */
public final class EmpresaRepository {
    private EmpresaRepository() {}
    private static final EmpresaRepository INSTANCE = new EmpresaRepository();
    public static EmpresaRepository getInstance() { return INSTANCE; }
    public static final List<String> CAMPOS = List.of("nombre", "razon", "ruc", "actividad", "descripcion", "publico", "modalidad", "mision", "vision", "correo", "telefono", "ciudad", "direccion", "servicios");
    private static final int[] LIMITES = {100, 150, 11, 100, 800, 100, 100, 500, 500, 150, 20, 100, 200, 200};
    private static final Map<String, List<String>> OPCIONES = Map.of(
        "actividad", List.of("Venta y comparación de laptops", "Venta de laptops y accesorios", "Asesoría y soporte técnico"),
        "publico", List.of("Gamers y creadores de contenido", "Estudiantes y profesionales", "Empresas y emprendedores", "Público general"),
        "modalidad", List.of("Tienda virtual", "Tienda física", "Tienda física y virtual"));
    private static final List<String> SERVICIOS = List.of("Comparación de laptops", "Venta de laptops", "Asesoría de compra", "Soporte técnico");

    public static Map<String, String> validar(Map<String, String> entrada) {
        Map<String, String> datos = new LinkedHashMap<>();
        for (int i = 0; i < CAMPOS.size(); i++) {
            String campo = CAMPOS.get(i), valor = entrada.getOrDefault(campo, "").strip();
            if (valor.length() > LIMITES[i]) throw new IllegalArgumentException("El campo " + campo + " supera " + LIMITES[i] + " caracteres");
            datos.put(campo, valor);
        }
        for (String campo : List.of("nombre", "ciudad"))
            if (datos.get(campo).length() < 2) throw new IllegalArgumentException("Completa " + campo + " (mínimo 2 caracteres)");
        if (datos.get("descripcion").length() < 20) throw new IllegalArgumentException("La descripción debe tener al menos 20 caracteres");
        OPCIONES.forEach((campo, opciones) -> {
            if (!opciones.contains(datos.get(campo))) throw new IllegalArgumentException("Selecciona una opción válida para " + campo);
        });
        if (!datos.get("ruc").isEmpty() && !datos.get("ruc").matches("[0-9]{11}")) throw new IllegalArgumentException("El RUC debe tener 11 dígitos");
        if (!datos.get("correo").matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) throw new IllegalArgumentException("Ingresa un correo válido");
        if (!datos.get("telefono").matches("[+0-9 ()-]{7,20}") || datos.get("telefono").replaceAll("[^0-9]", "").length() < 7)
            throw new IllegalArgumentException("Ingresa un teléfono con al menos 7 dígitos");
        if (!datos.get("servicios").isEmpty()) {
            List<String> lista = Arrays.asList(datos.get("servicios").split("\\|", -1));
            if (!SERVICIOS.containsAll(lista)) throw new IllegalArgumentException("Servicio no válido");
            datos.put("servicios", String.join("|", new LinkedHashSet<>(lista)));
        }
        return datos;
    }

    public Map<String, String> obtener() throws SQLException {
        DatabaseConnection db = DatabaseConnection.getInstance();
        synchronized (db) {
            try (PreparedStatement st = db.getConnection().prepareStatement("SELECT * FROM empresa WHERE id=1"); ResultSet rs = st.executeQuery()) {
                if (!rs.next()) return null;
                Map<String, String> datos = new LinkedHashMap<>();
                for (String campo : CAMPOS) datos.put(campo, rs.getString(campo));
                return datos;
            }
        }
    }

    public Map<String, String> guardar(Map<String, String> entrada) throws SQLException {
        Map<String, String> datos = validar(entrada);
        String columnas = String.join(",", CAMPOS);
        String marcadores = CAMPOS.stream().map(c -> "?").collect(Collectors.joining(","));
        String actualizar = CAMPOS.stream().map(c -> c + "=?").collect(Collectors.joining(","));
        DatabaseConnection db = DatabaseConnection.getInstance();
        synchronized (db) {
            try (PreparedStatement st = db.getConnection().prepareStatement("INSERT INTO empresa (id," + columnas + ") VALUES (1," + marcadores + ") ON DUPLICATE KEY UPDATE " + actualizar)) {
                int i = 1;
                for (int copia = 0; copia < 2; copia++) for (String campo : CAMPOS) st.setString(i++, datos.get(campo));
                st.executeUpdate();
            }
        }
        return datos;
    }

    public static String json(Map<String, String> datos) {
        if (datos == null) return "null";
        return "{" + CAMPOS.stream().map(c -> "\"" + c + "\":" + (c.equals("servicios")
            ? "[" + Arrays.stream(datos.get(c).split("\\|" )).filter(s -> !s.isEmpty()).map(s -> "\"" + Json.esc(s) + "\"").collect(Collectors.joining(",")) + "]"
            : "\"" + Json.esc(datos.get(c)) + "\"")).collect(Collectors.joining(",")) + "}";
    }
}
