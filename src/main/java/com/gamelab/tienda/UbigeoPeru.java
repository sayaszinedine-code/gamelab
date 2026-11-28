package com.gamelab.tienda;

import com.gamelab.model.Json;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Departamentos y provincias del Perú (INEI: 24 departamentos + Callao, 196 provincias) y
 * los distritos de Lima Metropolitana y del Callao, donde reparte el delivery propio.
 * En las demás provincias el distrito se escribe a mano: el courier solo necesita la provincia
 * para cotizar.
 *
 * Es la única fuente de estos datos: la página los pide a /api/tienda/ubigeo y el servidor
 * los usa para validar la dirección y saber la zona (Lima, costa, sierra o selva) que cotiza el envío.
 */
public final class UbigeoPeru {

    /** Zona de reparto: decide qué transportistas llegan, cuánto cuesta y cuántos días tarda. */
    public enum Zona { LIMA, COSTA, SIERRA, SELVA }

    private record Departamento(Zona zona, List<String> provincias) {}

    private static final Map<String, Departamento> DEPARTAMENTOS = new LinkedHashMap<>();
    private static final Map<String, List<String>> DISTRITOS = new LinkedHashMap<>();

    private static void dep(String nombre, Zona zona, String... provincias) { DEPARTAMENTOS.put(nombre, new Departamento(zona, List.of(provincias))); }

    static {
        dep("Amazonas", Zona.SELVA, "Chachapoyas", "Bagua", "Bongará", "Condorcanqui", "Luya", "Rodríguez de Mendoza", "Utcubamba");
        dep("Áncash", Zona.COSTA, "Huaraz", "Aija", "Antonio Raymondi", "Asunción", "Bolognesi", "Carhuaz", "Carlos Fermín Fitzcarrald", "Casma", "Corongo", "Huari", "Huarmey", "Huaylas", "Mariscal Luzuriaga", "Ocros", "Pallasca", "Pomabamba", "Recuay", "Santa", "Sihuas", "Yungay");
        dep("Apurímac", Zona.SIERRA, "Abancay", "Andahuaylas", "Antabamba", "Aymaraes", "Cotabambas", "Chincheros", "Grau");
        dep("Arequipa", Zona.COSTA, "Arequipa", "Camaná", "Caravelí", "Castilla", "Caylloma", "Condesuyos", "Islay", "La Unión");
        dep("Ayacucho", Zona.SIERRA, "Huamanga", "Cangallo", "Huanca Sancos", "Huanta", "La Mar", "Lucanas", "Parinacochas", "Páucar del Sara Sara", "Sucre", "Víctor Fajardo", "Vilcas Huamán");
        dep("Cajamarca", Zona.SIERRA, "Cajamarca", "Cajabamba", "Celendín", "Chota", "Contumazá", "Cutervo", "Hualgayoc", "Jaén", "San Ignacio", "San Marcos", "San Miguel", "San Pablo", "Santa Cruz");
        dep("Callao", Zona.LIMA, "Callao");
        dep("Cusco", Zona.SIERRA, "Cusco", "Acomayo", "Anta", "Calca", "Canas", "Canchis", "Chumbivilcas", "Espinar", "La Convención", "Paruro", "Paucartambo", "Quispicanchi", "Urubamba");
        dep("Huancavelica", Zona.SIERRA, "Huancavelica", "Acobamba", "Angaraes", "Castrovirreyna", "Churcampa", "Huaytará", "Tayacaja");
        dep("Huánuco", Zona.SIERRA, "Huánuco", "Ambo", "Dos de Mayo", "Huacaybamba", "Huamalíes", "Leoncio Prado", "Marañón", "Pachitea", "Puerto Inca", "Lauricocha", "Yarowilca");
        dep("Ica", Zona.COSTA, "Ica", "Chincha", "Nasca", "Palpa", "Pisco");
        dep("Junín", Zona.SIERRA, "Huancayo", "Concepción", "Chanchamayo", "Jauja", "Junín", "Satipo", "Tarma", "Yauli", "Chupaca");
        dep("La Libertad", Zona.COSTA, "Trujillo", "Ascope", "Bolívar", "Chepén", "Julcán", "Otuzco", "Pacasmayo", "Pataz", "Sánchez Carrión", "Santiago de Chuco", "Gran Chimú", "Virú");
        dep("Lambayeque", Zona.COSTA, "Chiclayo", "Ferreñafe", "Lambayeque");
        dep("Lima", Zona.COSTA, "Lima", "Barranca", "Cajatambo", "Canta", "Cañete", "Huaral", "Huarochirí", "Huaura", "Oyón", "Yauyos");
        dep("Loreto", Zona.SELVA, "Maynas", "Alto Amazonas", "Loreto", "Mariscal Ramón Castilla", "Requena", "Ucayali", "Datem del Marañón", "Putumayo");
        dep("Madre de Dios", Zona.SELVA, "Tambopata", "Manu", "Tahuamanu");
        dep("Moquegua", Zona.COSTA, "Mariscal Nieto", "General Sánchez Cerro", "Ilo");
        dep("Pasco", Zona.SIERRA, "Pasco", "Daniel Alcides Carrión", "Oxapampa");
        dep("Piura", Zona.COSTA, "Piura", "Ayabaca", "Huancabamba", "Morropón", "Paita", "Sullana", "Talara", "Sechura");
        dep("Puno", Zona.SIERRA, "Puno", "Azángaro", "Carabaya", "Chucuito", "El Collao", "Huancané", "Lampa", "Melgar", "Moho", "San Antonio de Putina", "San Román", "Sandia", "Yunguyo");
        dep("San Martín", Zona.SELVA, "Moyobamba", "Bellavista", "El Dorado", "Huallaga", "Lamas", "Mariscal Cáceres", "Picota", "Rioja", "San Martín", "Tocache");
        dep("Tacna", Zona.COSTA, "Tacna", "Candarave", "Jorge Basadre", "Tarata");
        dep("Tumbes", Zona.COSTA, "Tumbes", "Contralmirante Villar", "Zarumilla");
        dep("Ucayali", Zona.SELVA, "Coronel Portillo", "Atalaya", "Padre Abad", "Purús");

        DISTRITOS.put("Lima|Lima", List.of("Ancón", "Ate", "Barranco", "Breña", "Carabayllo", "Cercado de Lima", "Chaclacayo", "Chorrillos", "Cieneguilla", "Comas",
            "El Agustino", "Independencia", "Jesús María", "La Molina", "La Victoria", "Lince", "Los Olivos", "Lurigancho", "Lurín", "Magdalena del Mar", "Miraflores",
            "Pachacámac", "Pucusana", "Pueblo Libre", "Puente Piedra", "Punta Hermosa", "Punta Negra", "Rímac", "San Bartolo", "San Borja", "San Isidro",
            "San Juan de Lurigancho", "San Juan de Miraflores", "San Luis", "San Martín de Porres", "San Miguel", "Santa Anita", "Santa María del Mar", "Santa Rosa",
            "Santiago de Surco", "Surquillo", "Villa El Salvador", "Villa María del Triunfo"));
        DISTRITOS.put("Callao|Callao", List.of("Bellavista", "Callao", "Carmen de la Legua Reynoso", "La Perla", "La Punta", "Mi Perú", "Ventanilla"));
    }

    private UbigeoPeru() {}

    /** Nombres de los 25 departamentos (para reconocerlos en el chat). */
    public static List<String> departamentos() { return List.copyOf(DEPARTAMENTOS.keySet()); }

    /** Destino en la capital (primera provincia) del departamento, para cotizar sin dirección exacta. */
    public static Destino capital(String departamento) {
        var d = DEPARTAMENTOS.get(departamento);
        if (d == null) throw new IllegalArgumentException("Elige el departamento");
        return destino(departamento, d.provincias().get(0), "", false);
    }

    /** Dirección ya comprobada, lista para cotizar el envío. */
    public record Destino(String departamento, String provincia, String distrito, Zona zona) {
        public String texto() { return distrito + ", " + provincia + ", " + departamento; }
    }

    /**
     * Comprueba que la provincia pertenece al departamento y, en Lima y Callao, que el
     * distrito exista. El distrito puede faltar cuando solo se quiere cotizar.
     */
    public static Destino destino(String departamento, String provincia, String distrito, boolean distritoObligatorio) {
        var d = departamento == null ? null : DEPARTAMENTOS.get(departamento.strip());
        if (d == null) throw new IllegalArgumentException("Elige el departamento");
        String prov = provincia == null ? "" : provincia.strip();
        if (!d.provincias().contains(prov)) throw new IllegalArgumentException("Elige una provincia de " + departamento.strip());
        String dist = distrito == null ? "" : distrito.strip();
        var lista = DISTRITOS.get(departamento.strip() + "|" + prov);
        if (dist.isEmpty()) { if (distritoObligatorio) throw new IllegalArgumentException("Escribe el distrito"); }
        else if (lista != null ? !lista.contains(dist) : dist.length() < 2 || dist.length() > 60 || dist.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Revisa el distrito");
        // Lima Metropolitana (provincia de Lima) y el Callao forman la zona de reparto propio.
        Zona zona = "Lima".equals(departamento.strip()) && "Lima".equals(prov) ? Zona.LIMA : d.zona();
        return new Destino(departamento.strip(), prov, dist, zona);
    }

    /** {"departamentos":{"Amazonas":["Chachapoyas",…],…},"distritos":{"Lima|Lima":[…],…}} */
    public static String json() {
        return "{\"departamentos\":" + mapa(DEPARTAMENTOS.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, e -> e.getValue().provincias(), (a, b) -> a, LinkedHashMap::new)))
            + ",\"distritos\":" + mapa(DISTRITOS) + "}";
    }

    private static String mapa(Map<String, List<String>> m) {
        return m.entrySet().stream().map(e -> "\"" + Json.esc(e.getKey()) + "\":" + e.getValue().stream().map(v -> "\"" + Json.esc(v) + "\"").collect(Collectors.joining(",", "[", "]")))
            .collect(Collectors.joining(",", "{", "}"));
    }
}
