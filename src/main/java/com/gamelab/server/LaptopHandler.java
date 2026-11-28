package com.gamelab.server;

import com.gamelab.model.Json;
import com.gamelab.model.Laptop;
import com.gamelab.model.Session;
import com.gamelab.patrones.creacional.factory.FabricaDesdeFormulario;
import com.gamelab.patrones.creacional.singleton.LaptopRepository;
import com.gamelab.patrones.estructural.decorator.ConSesion;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * API REST del catálogo. Todo requiere sesión iniciada; escribir requiere además rol ADMIN.
 *
 *   GET    /api/laptops?q=&marca=&gpu=&panel=&pantalla=&precioMin=&precioMax=&orden=&pagina=&tam=&oferta=1
 *   GET    /api/laptops/filtros            → valores de los desplegables + rangos mín/máx
 *   GET    /api/laptops/comparar?ids=a,b,c → varias laptops en el orden pedido
 *   GET    /api/laptops/{id}               → una laptop
 *   POST   /api/laptops                    → alta          (ADMIN)
 *   PUT    /api/laptops/{id}               → modificación  (ADMIN)
 *   DELETE /api/laptops/{id}               → baja          (ADMIN)
 *   POST   /api/laptops/comparaciones      → registra que un cliente añadió una laptop al comparador
 *
 * El filtrado, el orden y la paginación se resuelven en SQL dentro del Singleton
 * LaptopRepository: la interfaz nunca descarga el catálogo completo.
 */
public class LaptopHandler implements HttpHandler {

    private static final int TAM_POR_DEFECTO = 12;

    private final LaptopRepository laptops = LaptopRepository.getInstance();

    @Override
    public void handle(HttpExchange ex) throws IOException {
        try {
            // La sesion ya la validó el DECORATOR ConSesion y la dejó aquí;
            // si alguien usara este handler sin decorar, se vuelve a comprobar.
            Session sesion = (Session) ex.getAttribute(ConSesion.ATRIBUTO);
            if (sesion == null) {
                sesion = Http.currentSession(ex).orElse(null);
                if (sesion == null) {
                    Http.json(ex, 401, Json.error("Debes iniciar sesión"));
                    return;
                }
            }
            boolean admin = "ADMIN".equals(sesion.user().role());

            // /api/laptops            → resto = ""
            // /api/laptops/filtros    → resto = "filtros"
            // /api/laptops/msi-titan  → resto = "msi-titan"
            String path = ex.getRequestURI().getPath();
            String resto = path.length() > "/api/laptops".length() ? path.substring("/api/laptops".length() + 1) : "";
            String metodo = ex.getRequestMethod().toUpperCase();

            switch (metodo) {
                case "GET" -> {
                    switch (resto) {
                        case ""         -> listar(ex);
                        case "filtros"  -> Http.json(ex, 200, laptops.getFiltrosJson());
                        case "comparar" -> comparar(ex);
                        case "prototipo" -> { if(exigirAdmin(ex,admin)) prototipo(ex); }
                        default         -> detalle(ex, resto);
                    }
                }
                case "POST"   -> {
                    if (resto.equals("comparaciones")) registrarComparacion(ex, sesion, admin);
                    else if (exigirAdmin(ex, admin)) crear(ex);
                }
                case "PUT"    -> { if (exigirAdmin(ex, admin)) actualizar(ex, resto); }
                case "DELETE" -> { if (exigirAdmin(ex, admin)) eliminar(ex, resto); }
                default       -> Http.json(ex, 405, Json.error("Método no permitido"));
            }
        } catch (Exception e) {
            Http.json(ex, 500, Json.error("Error interno: " + e.getMessage()));
        }
    }

    // ---------------------------------------------------------------- lectura

    private void listar(HttpExchange ex) throws IOException {
        Map<String, String> p = Http.query(ex);
        LaptopRepository.Consulta c = new LaptopRepository.Consulta(
            p.get("q"), p.get("marca"), p.get("gpu"), p.get("panel"), p.get("pantalla"),
            Http.intOrNull(p, "precioMin"), Http.intOrNull(p, "precioMax"),
            Http.str(p, "orden", "destacado"),
            Http.intOr(p, "pagina", 1), Http.intOr(p, "tam", TAM_POR_DEFECTO),
            Http.intOrNull(p, "ramMin"), "1".equals(p.get("gaming")),
            "1".equals(p.get("oferta")) ? com.gamelab.tienda.Campanas.getInstance().idsEnOferta() : null);
        Http.json(ex, 200, laptops.buscar(c).toJson());
    }

    private void prototipo(HttpExchange ex) throws IOException {
        var original=laptops.findById(Http.query(ex).getOrDefault("id",""));
        if(original.isEmpty()){Http.json(ex,404,Json.error("Laptop no encontrada"));return;}
        var copia=new com.gamelab.patrones.creacional.prototype.PrototipoLaptop(original.get()).copiar("copia-"+java.util.UUID.randomUUID().toString().substring(0,8));
        Http.json(ex,200,"{\"ok\":true,\"laptop\":"+copia.toJson()+"}");
    }

    private void detalle(HttpExchange ex, String id) throws IOException {
        Optional<Laptop> l = laptops.findById(id);
        if (l.isEmpty()) { Http.json(ex, 404, Json.error("No existe la laptop «" + id + "»")); return; }
        Http.json(ex, 200, "{\"ok\":true,\"laptop\":" + l.get().toJson() + "}");
    }

    private void comparar(HttpExchange ex) throws IOException {
        String ids = Http.str(Http.query(ex), "ids", "");
        if (ids.isBlank()) { Http.json(ex, 200, "{\"ok\":true,\"items\":[]}"); return; }
        List<String> lista = Arrays.stream(ids.split(",")).map(String::trim).filter(s -> !s.isEmpty()).limit(4).toList();
        String items = laptops.findByIds(lista).stream().map(Laptop::toJson).reduce((a, b) -> a + "," + b).orElse("");
        Http.json(ex, 200, "{\"ok\":true,\"items\":[" + items + "]}");
    }

    /** Alimenta el gráfico "laptops más comparadas" del panel; solo cuentan las visitas de clientes. */
    private void registrarComparacion(HttpExchange ex, Session sesion, boolean admin) throws IOException, java.sql.SQLException {
        String id = Http.str(Http.readForm(ex), "id", "").trim();
        if (id.isEmpty() || id.length() > 40) { Http.json(ex, 400, Json.error("Falta el id de la laptop")); return; }
        if ("USER".equals(sesion.user().role())) com.gamelab.reportes.PanelRepository.getInstance().registrarComparacion(sesion.user().username(), id);
        Http.json(ex, 200, "{\"ok\":true}");
    }

    // ---------------------------------------------------------------- escritura (ADMIN)

    private boolean exigirAdmin(HttpExchange ex, boolean admin) throws IOException {
        if (!admin) {
            Http.json(ex, 403, Json.error("Solo el administrador puede modificar el catálogo"));
            return false;
        }
        return true;
    }

    private void crear(HttpExchange ex) throws IOException {
        Laptop l = desdeFormulario(Http.readForm(ex), null);
        String error = laptops.guardar(l, true);
        if (error != null) { Http.json(ex, 400, Json.error(error)); return; }
        Http.json(ex, 201, "{\"ok\":true,\"laptop\":" + l.toJson() + "}");
    }

    private void actualizar(HttpExchange ex, String id) throws IOException {
        if (id.isBlank()) { Http.json(ex, 400, Json.error("Falta el id en la URL")); return; }
        Laptop l = desdeFormulario(Http.readForm(ex), id);
        var anterior = laptops.findById(id);
        String error = laptops.guardar(l, false);
        if (error != null) { Http.json(ex, 400, Json.error(error)); return; }
        if (anterior.isPresent() && l.precio() < anterior.get().precio()) com.gamelab.notificaciones.Notificaciones.encolar(id, "ofertas");
        Http.json(ex, 200, "{\"ok\":true,\"laptop\":" + l.toJson() + "}");
    }

    private void eliminar(HttpExchange ex, String id) throws IOException {
        if (id.isBlank()) { Http.json(ex, 400, Json.error("Falta el id en la URL")); return; }
        if (!laptops.eliminar(id)) { Http.json(ex, 404, Json.error("No existe la laptop «" + id + "»")); return; }
        Http.json(ex, 200, "{\"ok\":true,\"id\":\"" + Json.esc(id) + "\"}");
    }

    /**
     * FACTORY METHOD: delega la creación en FabricaDesdeFormulario, que a su vez
     * usa el BUILDER. Este handler ya no sabe cómo se arma una Laptop.
     */
    private static Laptop desdeFormulario(Map<String, String> f, String idUrl) {
        return new FabricaDesdeFormulario(idUrl).crearDesdeMapa(f);
    }
}
