package com.gamelab.tienda;

import com.gamelab.model.Json;
import com.gamelab.patrones.estructural.decorator.DescuentoCampana;
import com.gamelab.patrones.estructural.decorator.PrecioDeLista;
import com.gamelab.patrones.estructural.decorator.PrecioVenta;
import com.gamelab.patrones.estructural.decorator.RedondeoAlDolar;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;

import static com.gamelab.tienda.TiendaRepository.ejecutar;
import static com.gamelab.tienda.TiendaRepository.filas;

/**
 * Campañas de descuento (Black Friday). El administrador fija fechas y reglas; la campaña
 * se activa y vence sola según la hora de Lima, sin que nadie pulse nada.
 *
 * Cada regla tiene un alcance: TODO (toda la tienda), CATEGORIA, MARCA o LAPTOP. Si a una
 * laptop le tocan varias, gana la más específica (LAPTOP &gt; MARCA &gt; CATEGORIA &gt; TODO) y,
 * a igual alcance, el mayor porcentaje. Una regla puede tener un tope de unidades en oferta;
 * al agotarse, el equipo vuelve a su precio de lista.
 *
 * El precio con descuento se arma con el DECORATOR de patrones/estructural/decorator.
 * Carrito, checkout, venta de mostrador, proforma y comprobante usan esta misma clase,
 * así que el precio nunca se calcula en la página.
 */
public final class Campanas {

    private static final Campanas INSTANCE = new Campanas();
    public static Campanas getInstance() { return INSTANCE; }
    private Campanas() {}

    public static final ZoneId LIMA = ZoneId.of("America/Lima");
    private static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    private static final List<String> ALCANCES = List.of("LAPTOP", "MARCA", "CATEGORIA", "TODO");   // de más a menos específico

    /** Categorías de la tienda: clave → nombre visible. Se deducen de la ficha técnica. */
    public static final Map<String, String> CATEGORIAS = new LinkedHashMap<>();
    static {
        CATEGORIAS.put("GAMING", "Gaming (GeForce)");
        CATEGORIAS.put("ECONOMICA", "Hasta USD 1000");
        CATEGORIAS.put("ULTRALIGERA", "Ultraligeras (hasta 1,5 kg)");
        CATEGORIAS.put("CREADOR", "Creadores (32 GB o más)");
    }

    private static boolean enCategoria(String categoria, Map<String, String> l) {
        return switch (categoria) {
            case "GAMING" -> l.get("gpu").contains("GeForce");
            case "ECONOMICA" -> new BigDecimal(l.get("precio")).compareTo(BigDecimal.valueOf(1000)) <= 0;
            case "ULTRALIGERA" -> new BigDecimal(l.get("peso")).compareTo(new BigDecimal("1.5")) <= 0;
            case "CREADOR" -> Integer.parseInt(l.get("ram")) >= 32;
            default -> false;
        };
    }

    /** Columnas de laptops que necesita el cálculo (las consultas del carrito y la venta las traen). */
    static final String COLUMNAS = "l.marca, l.gpu, l.peso, l.ram";

    public record Regla(int id, String alcance, String valor, int porcentaje, Integer limite, int vendidas) {
        /** Unidades que quedan en oferta; null = sin tope. */
        Integer restantes() { return limite == null ? null : Math.max(0, limite - vendidas); }

        boolean aplicaA(Map<String, String> l) {
            return switch (alcance) {
                case "TODO" -> true;
                case "MARCA" -> valor.equalsIgnoreCase(l.get("marca"));
                case "CATEGORIA" -> enCategoria(valor, l);
                case "LAPTOP" -> valor.equals(l.get("id"));
                default -> false;
            };
        }
    }

    public record Campana(int id, String nombre, LocalDateTime inicio, LocalDateTime fin, boolean habilitada, List<Regla> reglas) {
        /** PROGRAMADA, ACTIVA, FINALIZADA o PAUSADA, según la hora de Lima. */
        public String estado(LocalDateTime ahora) {
            if (!habilitada) return "PAUSADA";
            if (ahora.isBefore(inicio)) return "PROGRAMADA";
            return ahora.isAfter(fin) ? "FINALIZADA" : "ACTIVA";
        }

        /** Reglas que le tocan a esta laptop, de la que gana a la que menos. */
        List<Regla> candidatas(Map<String, String> l) {
            return reglas.stream().filter(r -> r.aplicaA(l))
                .sorted(Comparator.comparingInt((Regla r) -> ALCANCES.indexOf(r.alcance())).thenComparing(Comparator.comparingInt(Regla::porcentaje).reversed()))
                .toList();
        }

        /**
         * La regla que gana y aún tiene unidades para esta cantidad. Si se agotó la oferta
         * de una laptop concreta, sigue valiendo la de su marca, categoría o toda la tienda.
         */
        Regla reglaPara(Map<String, String> l, int cantidad) {
            return candidatas(l).stream().filter(r -> r.restantes() == null || r.restantes() >= Math.max(1, cantidad)).findFirst().orElse(null);
        }

        int maximo() { return reglas.stream().mapToInt(Regla::porcentaje).max().orElse(0); }
    }

    /** Precio de una laptop dentro de la campaña. */
    public record Oferta(BigDecimal lista, BigDecimal precio, int porcentaje, int reglaId, Integer restantes) {}

    public static LocalDateTime ahora() { return LocalDateTime.now(LIMA).withNano(0); }

    /** Fechas a MySQL como texto: así el driver no las convierte de zona horaria. */
    private static String sql(LocalDateTime t) { return ISO.format(t).replace('T', ' '); }

    // =====================================================================
    //  LECTURA
    // =====================================================================

    private static List<Campana> leer(Connection c, String where, Object... args) throws SQLException {
        List<Campana> out = new ArrayList<>();
        for (var f : filas(c, "SELECT id, nombre, inicio, fin, habilitada FROM tienda_campanas " + where, args)) {
            List<Regla> reglas = new ArrayList<>();
            for (var r : filas(c, "SELECT id, alcance, valor, porcentaje, limite, vendidas FROM tienda_campana_reglas WHERE campana_id=? ORDER BY FIELD(alcance,'TODO','CATEGORIA','MARCA','LAPTOP'), valor", f.get("id")))
                reglas.add(new Regla(Integer.parseInt(r.get("id")), r.get("alcance"), r.get("valor"), Integer.parseInt(r.get("porcentaje")),
                    r.get("limite") == null ? null : Integer.valueOf(r.get("limite")), Integer.parseInt(r.get("vendidas"))));
            out.add(new Campana(Integer.parseInt(f.get("id")), f.get("nombre"), fecha(f.get("inicio")), fecha(f.get("fin")), "1".equals(f.get("habilitada")), reglas));
        }
        return out;
    }

    private static LocalDateTime fecha(String sql) { return LocalDateTime.parse(sql.replace(' ', 'T')); }

    /** La campaña que rige ahora (si se cruzan dos, la que empezó después). */
    static Campana vigente(Connection c) throws SQLException {
        String ahora = sql(ahora());
        var l = leer(c, "WHERE habilitada=1 AND inicio<=? AND fin>=? ORDER BY inicio DESC, id DESC LIMIT 1", ahora, ahora);
        return l.isEmpty() ? null : l.get(0);
    }

    private static Campana proxima(Connection c) throws SQLException {
        var l = leer(c, "WHERE habilitada=1 AND inicio>? ORDER BY inicio LIMIT 1", sql(ahora()));
        return l.isEmpty() ? null : l.get(0);
    }

    /**
     * DECORATOR en acción: lista → descuento de la campaña → redondeo al dólar.
     * Si el tope de unidades no alcanza para la cantidad pedida, se usa la siguiente regla.
     */
    static Oferta oferta(Campana campana, Map<String, String> laptop, int cantidad) {
        if (campana == null) return null;
        Regla r = campana.reglaPara(laptop, cantidad);
        if (r == null) return null;
        Integer quedan = r.restantes();
        BigDecimal lista = new BigDecimal(laptop.get("precio"));
        PrecioVenta precio = new RedondeoAlDolar(new DescuentoCampana(new PrecioDeLista(lista), r.porcentaje(), campana.nombre()));
        return new Oferta(lista, precio.monto(), r.porcentaje(), r.id(), quedan);
    }

    /**
     * Cambia el precio de cada fila por el de la campaña vigente y añade precio_lista,
     * descuento, regla_id y oferta_restantes. Las filas traen id, precio, COLUMNAS y,
     * si se venden, cantidad. Devuelve la campaña (o null).
     */
    static Campana aplicar(Connection c, List<Map<String, String>> lineas) throws SQLException {
        Campana campana = vigente(c);
        for (var l : lineas) {
            int cantidad = l.containsKey("cantidad") ? Integer.parseInt(l.get("cantidad")) : 1;
            Oferta o = oferta(campana, l, cantidad);
            l.put("precio_lista", new BigDecimal(l.get("precio")).setScale(2).toPlainString());
            if (o == null) { l.put("descuento", "0"); l.put("regla_id", ""); }
            else {
                l.put("precio", o.precio().toPlainString());
                l.put("descuento", String.valueOf(o.porcentaje()));
                l.put("regla_id", String.valueOf(o.reglaId()));
                l.put("campana", campana.nombre());
            }
            // Para avisar «quedan N en oferta» (de la regla con tope que gana, aunque esta cantidad ya no alcance).
            Regla r = campana == null ? null : campana.candidatas(l).stream().findFirst().orElse(null);
            l.put("oferta_restantes", r == null || r.restantes() == null ? "" : String.valueOf(r.restantes()));
        }
        return campana;
    }

    /**
     * Descuenta del tope las unidades vendidas con oferta. El WHERE vuelve a mirar el tope
     * dentro de la transacción: si otra caja vendió la última unidad, la venta no pasa.
     */
    static void reservar(Connection c, List<Map<String, String>> lineas) throws SQLException {
        for (var l : lineas) {
            if (l.get("regla_id") == null || l.get("regla_id").isEmpty()) continue;
            int n = Integer.parseInt(l.get("cantidad"));
            if (ejecutar(c, "UPDATE tienda_campana_reglas SET vendidas=vendidas+? WHERE id=? AND (limite IS NULL OR vendidas+?<=limite)", n, l.get("regla_id"), n) != 1)
                throw new IllegalArgumentException("Se agotaron las unidades en oferta de " + l.get("modelo") + ". Revisa el precio antes de continuar.");
        }
    }

    /** Un pedido cancelado devuelve sus unidades al tope de la oferta. */
    static void liberar(Connection c, String pedidoId) throws SQLException {
        ejecutar(c, "UPDATE tienda_campana_reglas r JOIN tienda_lineas l ON l.regla_id=r.id SET r.vendidas=GREATEST(0, r.vendidas-l.cantidad) WHERE l.pedido_id=?", pedidoId);
    }

    private List<Map<String, String>> laptops(Connection c) throws SQLException {
        return filas(c, "SELECT l.id, l.precio, " + COLUMNAS + " FROM laptops l");
    }

    /** Ids con oferta vigente (filtro «Solo Black Friday» del catálogo). */
    public Set<String> idsEnOferta() {
        try {
            return TiendaRepository.getInstance().transaccion(c -> {
                Campana campana = vigente(c);
                if (campana == null) return Set.<String>of();
                return laptops(c).stream().filter(l -> oferta(campana, l, 1) != null).map(l -> l.get("id")).collect(Collectors.toSet());
            });
        } catch (SQLException e) { throw new IllegalStateException(e.getMessage(), e); }
    }

    /**
     * Lo que ve cualquier página: la campaña activa con el precio de cada laptop en oferta,
     * o la próxima para la cuenta regresiva. Las fechas van con su zona para que el
     * contador del navegador no dependa de la hora del equipo.
     */
    public String publico() throws SQLException {
        return TiendaRepository.getInstance().transaccion(c -> {
            var ahora = ahora();
            Campana activa = vigente(c), cp = activa != null ? activa : proxima(c);
            if (cp == null) return "{\"estado\":\"NINGUNA\",\"ahora\":\"" + iso(ahora) + "\"}";
            StringBuilder sb = new StringBuilder("{\"estado\":\"").append(activa != null ? "ACTIVA" : "PROGRAMADA").append("\",\"id\":").append(cp.id())
                .append(",\"nombre\":\"").append(Json.esc(cp.nombre())).append("\",\"inicio\":\"").append(iso(cp.inicio()))
                .append("\",\"fin\":\"").append(iso(cp.fin())).append("\",\"ahora\":\"").append(iso(ahora)).append("\",\"maximo\":").append(cp.maximo());
            sb.append(",\"ofertas\":{");
            if (activa != null) {
                StringJoiner j = new StringJoiner(",");
                for (var l : laptops(c)) {
                    Oferta o = oferta(activa, l, 1);
                    if (o != null) j.add("\"" + Json.esc(l.get("id")) + "\":{\"precio\":" + o.precio().toPlainString() + ",\"lista\":" + o.lista().toPlainString()
                        + ",\"descuento\":" + o.porcentaje() + (o.restantes() == null ? "" : ",\"quedan\":" + o.restantes()) + "}");
                }
                sb.append(j);
            }
            return sb.append("}}").toString();
        });
    }

    private static String iso(LocalDateTime t) { return ISO.format(t) + "-05:00"; }   // Perú no usa horario de verano

    // =====================================================================
    //  ADMINISTRACIÓN
    // =====================================================================

    /** Todas las campañas con su estado y reglas, más las listas para los desplegables. */
    public String listado() throws SQLException {
        return TiendaRepository.getInstance().transaccion(c -> {
            var ahora = ahora();
            String campanas = leer(c, "ORDER BY inicio DESC, id DESC").stream().map(cp -> "{\"id\":" + cp.id() + ",\"nombre\":\"" + Json.esc(cp.nombre())
                + "\",\"inicio\":\"" + ISO.format(cp.inicio()) + "\",\"fin\":\"" + ISO.format(cp.fin()) + "\",\"habilitada\":" + cp.habilitada()
                + ",\"estado\":\"" + cp.estado(ahora) + "\",\"reglas\":" + cp.reglas().stream().map(r -> "{\"id\":" + r.id() + ",\"alcance\":\"" + r.alcance()
                    + "\",\"valor\":\"" + Json.esc(r.valor()) + "\",\"porcentaje\":" + r.porcentaje() + ",\"limite\":" + r.limite() + ",\"vendidas\":" + r.vendidas() + "}")
                    .collect(Collectors.joining(",", "[", "]")) + "}").collect(Collectors.joining(",", "[", "]"));
            String marcas = filas(c, "SELECT DISTINCT marca FROM laptops ORDER BY marca").stream().map(m -> "\"" + Json.esc(m.get("marca")) + "\"").collect(Collectors.joining(",", "[", "]"));
            String categorias = CATEGORIAS.entrySet().stream().map(e -> "{\"clave\":\"" + e.getKey() + "\",\"nombre\":\"" + Json.esc(e.getValue()) + "\"}").collect(Collectors.joining(",", "[", "]"));
            return "{\"ok\":true,\"ahora\":\"" + ISO.format(ahora) + "\",\"campanas\":" + campanas + ",\"marcas\":" + marcas + ",\"categorias\":" + categorias + "}";
        });
    }

    private static LocalDateTime leerFecha(String v, String campo) {
        try { return LocalDateTime.parse(v.length() == 16 ? v + ":00" : v); }
        catch (DateTimeParseException | NullPointerException e) { throw new IllegalArgumentException("Revisa la fecha de " + campo); }
    }

    /** Crea (sin id) o modifica una campaña. Devuelve su id. */
    public int guardar(Map<String, String> f) throws SQLException {
        String nombre = TiendaRepository.campo(f, "nombre", 3, 60);
        var inicio = leerFecha(f.get("inicio"), "inicio");
        var fin = leerFecha(f.get("fin"), "fin");
        if (!fin.isAfter(inicio)) throw new IllegalArgumentException("La campaña debe terminar después de empezar");
        boolean habilitada = !"false".equals(f.get("habilitada"));
        String id = f.getOrDefault("id", "");
        return TiendaRepository.getInstance().transaccion(c -> {
            if (id.isEmpty()) {
                ejecutar(c, "INSERT INTO tienda_campanas(nombre, inicio, fin, habilitada) VALUES(?,?,?,?)", nombre, sql(inicio), sql(fin), habilitada);
                return Integer.parseInt(filas(c, "SELECT LAST_INSERT_ID() id").get(0).get("id"));
            }
            if (ejecutar(c, "UPDATE tienda_campanas SET nombre=?, inicio=?, fin=?, habilitada=? WHERE id=?", nombre, sql(inicio), sql(fin), habilitada, id) != 1)
                throw new IllegalArgumentException("Campaña no encontrada");
            return Integer.parseInt(id);
        });
    }

    public void eliminar(String id) throws SQLException {
        TiendaRepository.getInstance().transaccion(c -> {
            if (ejecutar(c, "DELETE FROM tienda_campanas WHERE id=?", id) != 1) throw new IllegalArgumentException("Campaña no encontrada");
            return null;
        });
    }

    /** Agrega una regla o, si ya existe una con el mismo alcance y valor, cambia su porcentaje y tope. */
    public void guardarRegla(Map<String, String> f) throws SQLException {
        String alcance = f.getOrDefault("alcance", "");
        if (!ALCANCES.contains(alcance)) throw new IllegalArgumentException("Elige a qué se aplica el descuento");
        String valor = "TODO".equals(alcance) ? "" : f.getOrDefault("valor", "").strip();
        if ("CATEGORIA".equals(alcance) && !CATEGORIAS.containsKey(valor)) throw new IllegalArgumentException("Categoría no válida");
        int porcentaje;
        Integer limite;
        try {
            porcentaje = Integer.parseInt(f.getOrDefault("porcentaje", ""));
            String t = f.getOrDefault("limite", "").strip();
            limite = t.isEmpty() ? null : Integer.valueOf(t);
        } catch (NumberFormatException e) { throw new IllegalArgumentException("Escribe números enteros en descuento y unidades"); }
        if (porcentaje < 1 || porcentaje > 70) throw new IllegalArgumentException("El descuento va de 1 % a 70 %");
        if (limite != null && (limite < 1 || limite > 10000)) throw new IllegalArgumentException("Las unidades en oferta van de 1 a 10000 (o déjalo vacío)");
        String campana = f.getOrDefault("campana", "");
        TiendaRepository.getInstance().transaccion(c -> {
            if (filas(c, "SELECT id FROM tienda_campanas WHERE id=?", campana).isEmpty()) throw new IllegalArgumentException("Campaña no encontrada");
            if ("MARCA".equals(alcance) && filas(c, "SELECT 1 FROM laptops WHERE marca=? LIMIT 1", valor).isEmpty()) throw new IllegalArgumentException("Esa marca no está en el catálogo");
            if ("LAPTOP".equals(alcance) && filas(c, "SELECT 1 FROM laptops WHERE id=?", valor).isEmpty()) throw new IllegalArgumentException("Elige una laptop del catálogo");
            ejecutar(c, "INSERT INTO tienda_campana_reglas(campana_id, alcance, valor, porcentaje, limite) VALUES(?,?,?,?,?) ON DUPLICATE KEY UPDATE porcentaje=VALUES(porcentaje), limite=VALUES(limite)",
                campana, alcance, valor, porcentaje, limite);
            return null;
        });
    }

    public void quitarRegla(String id) throws SQLException {
        TiendaRepository.getInstance().transaccion(c -> {
            if (ejecutar(c, "DELETE FROM tienda_campana_reglas WHERE id=?", id) != 1) throw new IllegalArgumentException("Regla no encontrada");
            return null;
        });
    }
}
