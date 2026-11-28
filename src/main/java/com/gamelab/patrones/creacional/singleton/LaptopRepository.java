package com.gamelab.patrones.creacional.singleton;

import com.gamelab.model.Json;
import com.gamelab.model.Laptop;
import com.gamelab.patrones.comportamiento.observer.BitacoraDeCambios;
import com.gamelab.patrones.comportamiento.observer.CatalogoObservador;
import com.gamelab.patrones.comportamiento.observer.InvalidadorDeCache;
import com.gamelab.patrones.comportamiento.strategy.CriterioDeOrden;
import com.gamelab.patrones.comportamiento.strategy.Ordenes;
import com.gamelab.patrones.creacional.factory.FabricaDesdeBD;
import com.gamelab.patrones.estructural.composite.Criterio;
import com.gamelab.patrones.estructural.composite.CriterioCompuesto;
import com.gamelab.patrones.estructural.composite.CriterioSimple;
import com.gamelab.patrones.estructural.composite.CriterioTexto;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * SINGLETON — variante "enum" (recomendada por Joshua Bloch en Effective Java).
 *
 * Un enum con un único valor es, por definición del lenguaje, una instancia única:
 * es thread-safe, serializable y no se puede duplicar por reflexión.
 *
 * Responsabilidad: toda la lógica de datos del catálogo contra la tabla `laptops`:
 * búsqueda con filtros, orden y paginación en SQL, detalle por id, valores para los
 * filtros de la interfaz y altas/bajas/modificaciones del administrador.
 *
 * Los filtros se cachean (cambian poco) y la caché se invalida al escribir.
 */
public enum LaptopRepository {

    INSTANCE;

    private volatile String filtrosCache;

    /** FACTORY METHOD: convierte cada fila de MySQL en una Laptop (usa el BUILDER). */
    private final FabricaDesdeBD fabrica = new FabricaDesdeBD();

    /** OBSERVER: quienes reaccionan cuando el catalogo cambia. */
    private final List<CatalogoObservador> observadores = new CopyOnWriteArrayList<>();
    private final BitacoraDeCambios bitacora = new BitacoraDeCambios();

    LaptopRepository() {
        // OBSERVER: se suscriben los interesados en los cambios del catalogo.
        agregarObservador(new InvalidadorDeCache(this::invalidar));
        agregarObservador(bitacora);
    }

    public static LaptopRepository getInstance() {
        return INSTANCE;
    }

    // ---- OBSERVER: sujeto observado -------------------------------------

    public void agregarObservador(CatalogoObservador o) {
        observadores.add(o);
    }

    public void quitarObservador(CatalogoObservador o) {
        observadores.remove(o);
    }

    /** Anuncia un cambio; cada observador decide que hacer. */
    private void notificar(CatalogoObservador.Accion accion, String idLaptop) {
        for (CatalogoObservador o : observadores) o.alCambiarElCatalogo(accion, idLaptop);
    }

    public List<String> historialDeCambios() {
        return bitacora.entradas();
    }

    // ================================================================= consultas

    /** Criterios de búsqueda que llegan como parámetros de la URL. */
    public record Consulta(String q, String marca, String gpu, String panel, String pantalla,
                           Integer precioMin, Integer precioMax, String orden, int pagina, int tam,
                           Integer ramMin, boolean soloGaming, java.util.Collection<String> soloIds) {
        /** Sin el filtro de ofertas (soloIds = null: no restringe). */
        public Consulta(String q, String marca, String gpu, String panel, String pantalla,
                        Integer precioMin, Integer precioMax, String orden, int pagina, int tam,
                        Integer ramMin, boolean soloGaming) {
            this(q, marca, gpu, panel, pantalla, precioMin, precioMax, orden, pagina, tam, ramMin, soloGaming, null);
        }
        /** Forma original (sin RAM mínima ni filtro gaming). */
        public Consulta(String q, String marca, String gpu, String panel, String pantalla,
                        Integer precioMin, Integer precioMax, String orden, int pagina, int tam) {
            this(q, marca, gpu, panel, pantalla, precioMin, precioMax, orden, pagina, tam, null, false);
        }
    }

    /** Una página de resultados. */
    public record Pagina(List<Laptop> items, int total, int pagina, int paginas) {
        public String toJson() {
            return "{\"ok\":true,\"total\":" + total + ",\"pagina\":" + pagina + ",\"paginas\":" + paginas
                 + ",\"items\":[" + items.stream().map(Laptop::toJson).collect(Collectors.joining(",")) + "]}";
        }
    }

    /** Búsqueda con filtros, orden y paginación resueltos en SQL (no en memoria). */
    public Pagina buscar(Consulta c) {
        // COMPOSITE: el filtro se arma como un arbol de criterios que se sabe
        // convertir solo en SQL. Los criterios vacios se descartan al agregarlos.
        CriterioCompuesto filtro = CriterioCompuesto.y()
            .con(CriterioTexto.contiene(c.q(), "marca", "modelo", "serie", "cpu", "gpu", "panel"))
            .con(CriterioSimple.igual("marca", c.marca()))
            .con(CriterioSimple.igual("gpu", c.gpu()))
            .con(CriterioSimple.igual("panel", c.panel()))
            .con(noVacio(c.pantalla()) ? CriterioSimple.igual("pantalla", Double.parseDouble(c.pantalla()))
                                       : CriterioSimple.ninguno())
            .con(CriterioSimple.mayorIgual("precio", c.precioMin()))
            .con(CriterioSimple.menorIgual("precio", c.precioMax()))
            .con(CriterioSimple.mayorIgual("ram", c.ramMin()))
            .con(c.soloGaming() ? CriterioTexto.contiene("GeForce", "gpu") : CriterioSimple.ninguno())
            .con(CriterioSimple.en("id", c.soloIds()));   // «Solo Black Friday»: ids con oferta vigente

        String where = filtro.where();
        List<Object> args = new ArrayList<>();
        filtro.parametros(args);

        // STRATEGY: la forma de ordenar se elige entre las estrategias registradas.
        CriterioDeOrden estrategia = Ordenes.por(c.orden());
        String orderBy = estrategia.orderBy();
        int tam = Math.max(1, Math.min(1000, c.tam()));
        int pagina = Math.max(1, c.pagina());

        DatabaseConnection db = DatabaseConnection.getInstance();
        synchronized (db) {
            try {
                int total;
                try (PreparedStatement ps = db.getConnection().prepareStatement("SELECT COUNT(*) FROM laptops" + where)) {
                    aplicar(ps, args);
                    try (ResultSet rs = ps.executeQuery()) { rs.next(); total = rs.getInt(1); }
                }
                int paginas = Math.max(1, (int) Math.ceil(total / (double) tam));
                pagina = Math.min(pagina, paginas);

                List<Laptop> items = new ArrayList<>();
                try (PreparedStatement ps = db.getConnection().prepareStatement(
                        "SELECT * FROM laptops" + where + " ORDER BY " + orderBy + " LIMIT ? OFFSET ?")) {
                    aplicar(ps, args);
                    ps.setInt(args.size() + 1, tam);
                    ps.setInt(args.size() + 2, (pagina - 1) * tam);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) items.add(fabrica.crear(rs));   // FACTORY METHOD + BUILDER
                    }
                }
                return new Pagina(items, total, pagina, paginas);
            } catch (SQLException e) {
                throw new IllegalStateException("Error al buscar laptops: " + e.getMessage(), e);
            }
        }
    }

    /** Una laptop por su id. */
    public Optional<Laptop> findById(String id) {
        if (id == null || id.isBlank()) return Optional.empty();
        DatabaseConnection db = DatabaseConnection.getInstance();
        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement("SELECT * FROM laptops WHERE id = ?")) {
                ps.setString(1, id.trim());
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(fabrica.crear(rs)) : Optional.empty();
                }
            } catch (SQLException e) {
                throw new IllegalStateException("Error al buscar la laptop " + id + ": " + e.getMessage(), e);
            }
        }
    }

    /** Varias laptops por id, devueltas en el mismo orden en que se pidieron (para el comparador). */
    public List<Laptop> findByIds(List<String> ids) {
        List<Laptop> out = new ArrayList<>();
        for (String id : ids) findById(id).ifPresent(out::add);
        return out;
    }

    public int count() {
        DatabaseConnection db = DatabaseConnection.getInstance();
        synchronized (db) {
            try (Statement st = db.getConnection().createStatement();
                 ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM laptops")) {
                return rs.next() ? rs.getInt(1) : 0;
            } catch (SQLException e) {
                throw new IllegalStateException("Error al contar laptops: " + e.getMessage(), e);
            }
        }
    }

    // ================================================================= filtros

    /**
     * Valores disponibles para los desplegables de la interfaz y rangos mín/máx de cada
     * característica numérica (el frontend los usa para normalizar las puntuaciones de 0 a 10).
     */
    public String getFiltrosJson() {
        if (filtrosCache != null) return filtrosCache;
        DatabaseConnection db = DatabaseConnection.getInstance();
        synchronized (db) {
            try (Statement st = db.getConnection().createStatement()) {
                StringBuilder sb = new StringBuilder("{\"ok\":true");
                sb.append(",\"marcas\":").append(conteo(st, "marca"));
                sb.append(",\"gpus\":").append(conteo(st, "gpu"));
                sb.append(",\"paneles\":").append(conteo(st, "panel"));
                sb.append(",\"pantallas\":").append(conteo(st, "pantalla"));
                sb.append(",\"series\":").append(conteo(st, "serie"));

                String[] campos = {"precio", "tgp", "vram", "nucleos", "turbo", "ram", "ssd", "hz", "brillo", "peso", "grosor", "bateria", "npu", "lanzamiento"};
                StringBuilder sel = new StringBuilder("SELECT COUNT(*)");
                // En peso/grosor/batería/brillo/turbo un 0 significa "dato no publicado": no cuenta como mínimo.
                java.util.Set<String> opcionales = java.util.Set.of("peso", "grosor", "bateria", "brillo", "turbo");
                for (String c : campos) {
                    String min = opcionales.contains(c) ? "NULLIF(" + c + ", 0)" : c;
                    sel.append(", MIN(").append(min).append("), MAX(").append(c).append(")");
                }
                sel.append(" FROM laptops");
                try (ResultSet rs = st.executeQuery(sel.toString())) {
                    rs.next();
                    sb.append(",\"total\":").append(rs.getInt(1));
                    sb.append(",\"rangos\":{");
                    for (int i = 0; i < campos.length; i++) {
                        if (i > 0) sb.append(',');
                        sb.append('"').append(campos[i]).append("\":[")
                          .append(num(rs.getDouble(2 + i * 2))).append(',').append(num(rs.getDouble(3 + i * 2))).append(']');
                    }
                    sb.append('}');
                }
                sb.append('}');
                filtrosCache = sb.toString();
                return filtrosCache;
            } catch (SQLException e) {
                throw new IllegalStateException("Error al leer los filtros: " + e.getMessage(), e);
            }
        }
    }

    /** [{"valor":"MSI","n":7}, …] ordenado por número de modelos. */
    private static String conteo(Statement st, String columna) throws SQLException {
        List<String> out = new ArrayList<>();
        try (ResultSet rs = st.executeQuery(
                "SELECT " + columna + " v, COUNT(*) n FROM laptops GROUP BY " + columna + " ORDER BY n DESC, v ASC")) {
            while (rs.next()) out.add("{\"valor\":\"" + Json.esc(rs.getString(1)) + "\",\"n\":" + rs.getInt(2) + "}");
        }
        return "[" + String.join(",", out) + "]";
    }

    // ================================================================= escritura (administrador)

    /** Alta o modificación. Devuelve null si todo fue bien, o el mensaje de error. */
    public synchronized String guardar(Laptop l, boolean nueva) {
        if (l.id() == null || !l.id().matches("^[a-z0-9-]{3,40}$"))
            return "El identificador debe tener 3 a 40 caracteres: minúsculas, números o guiones.";
        if (l.modelo() == null || l.modelo().isBlank()) return "Escribe el modelo.";
        if (l.marca() == null || l.marca().isBlank()) return "Escribe la marca.";
        if (l.precio() <= 0) return "El precio debe ser mayor que cero.";
        if (nueva && findById(l.id()).isPresent()) return "Ya existe una laptop con el id «" + l.id() + "».";
        if (!nueva && findById(l.id()).isEmpty()) return "No existe la laptop «" + l.id() + "».";

        String sql = nueva
            ? "INSERT INTO laptops (id, marca, modelo, serie, precio, cpu, nucleos, turbo, npu, gpu, vram, tgp, ram, ram_tipo, ssd, "
              + "pantalla, resolucion, panel, hz, brillo, peso, grosor, bateria, so, puertos, refrigeracion, teclado, color, chasis, wifi, "
              + "tema_a, tema_b, destacado, lanzamiento) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"
            : "UPDATE laptops SET marca=?, modelo=?, serie=?, precio=?, cpu=?, nucleos=?, turbo=?, npu=?, gpu=?, vram=?, tgp=?, ram=?, "
              + "ram_tipo=?, ssd=?, pantalla=?, resolucion=?, panel=?, hz=?, brillo=?, peso=?, grosor=?, bateria=?, so=?, puertos=?, "
              + "refrigeracion=?, teclado=?, color=?, chasis=?, wifi=?, tema_a=?, tema_b=?, destacado=?, lanzamiento=? WHERE id=?";

        DatabaseConnection db = DatabaseConnection.getInstance();
        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
                int i = 1;
                if (nueva) ps.setString(i++, l.id());
                ps.setString(i++, l.marca());       ps.setString(i++, l.modelo());    ps.setString(i++, l.serie());
                ps.setInt(i++, l.precio());         ps.setString(i++, l.cpu());       ps.setInt(i++, l.nucleos());
                ps.setDouble(i++, l.turbo());       ps.setInt(i++, l.npu());          ps.setString(i++, l.gpu());
                ps.setInt(i++, l.vram());           ps.setInt(i++, l.tgp());          ps.setInt(i++, l.ram());
                ps.setString(i++, l.ramTipo());     ps.setDouble(i++, l.ssd());       ps.setDouble(i++, l.pantalla());
                ps.setString(i++, l.resolucion());  ps.setString(i++, l.panel());     ps.setInt(i++, l.hz());
                ps.setInt(i++, l.brillo());         ps.setDouble(i++, l.peso());      ps.setDouble(i++, l.grosor());
                ps.setDouble(i++, l.bateria());     ps.setString(i++, l.so());        ps.setString(i++, l.puertos());
                ps.setString(i++, l.refrigeracion()); ps.setString(i++, l.teclado()); ps.setString(i++, l.color());
                ps.setString(i++, l.chasis());      ps.setString(i++, l.wifi());      ps.setString(i++, l.temaA());
                ps.setString(i++, l.temaB());       ps.setBoolean(i++, l.destacado()); ps.setInt(i++, l.lanzamiento());
                if (!nueva) ps.setString(i, l.id());
                ps.executeUpdate();
            } catch (SQLException e) {
                return "No se pudo guardar: " + e.getMessage();
            }
        }
        // OBSERVER: en vez de llamar a invalidar() a mano, se anuncia el cambio.
        notificar(nueva ? CatalogoObservador.Accion.ALTA : CatalogoObservador.Accion.MODIFICACION, l.id());
        return null;
    }

    public synchronized boolean eliminar(String id) {
        DatabaseConnection db = DatabaseConnection.getInstance();
        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement("DELETE FROM laptops WHERE id = ?")) {
                ps.setString(1, id);
                if (ps.executeUpdate() == 0) return false;
            } catch (SQLException e) {
                throw new IllegalStateException("Error al eliminar: " + e.getMessage(), e);
            }
        }
        notificar(CatalogoObservador.Accion.BAJA, id);
        return true;
    }

    /** Borra la caché de filtros: la siguiente petición la vuelve a calcular. */
    public void invalidar() {
        filtrosCache = null;
    }

    // ================================================================= utilidades

    private static void aplicar(PreparedStatement ps, List<Object> args) throws SQLException {
        for (int i = 0; i < args.size(); i++) ps.setObject(i + 1, args.get(i));
    }

    private static boolean noVacio(String s) {
        return s != null && !s.isBlank();
    }

    private static String num(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }
}
