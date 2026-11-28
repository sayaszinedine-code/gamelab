package com.gamelab.server;

import com.gamelab.model.Json;
import com.gamelab.patrones.creacional.singleton.ClienteRepository;
import com.sun.net.httpserver.*;
import java.io.IOException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.stream.Collectors;

public final class ClienteHandler implements HttpHandler {
    @Override public void handle(HttpExchange ex) throws IOException {
        var sesion=Http.currentSession(ex).orElse(null);
        if(sesion==null){Http.json(ex,401,Json.error("Debes iniciar sesión"));return;}
        if(!"ADMIN".equals(sesion.user().role())){Http.json(ex,403,Json.error("Solo el administrador puede gestionar clientes"));return;}
        String path=ex.getRequestURI().getPath();
        if(path.equals("/api/clientes/envios")) {
            if(!ex.getRequestMethod().equals("GET")){Http.json(ex,405,Json.error("Método no permitido"));return;}
            try { Http.json(ex,200,com.gamelab.notificaciones.Notificaciones.resumen()); }
            catch(Exception e){Http.json(ex,500,Json.error("No se pudo cargar el estado de envíos"));} return;
        }
        if(path.equals("/api/clientes/dni")){DniHandler.consultar(ex);return;}
        if(!path.matches("/api/clientes(?:/[1-9][0-9]*)?")){Http.json(ex,404,Json.error("Ruta no encontrada"));return;}
        try {
            Long id=path.equals("/api/clientes")?null:Long.valueOf(path.substring("/api/clientes/".length()));
            var repo=ClienteRepository.getInstance();
            switch(ex.getRequestMethod()) {
                case "GET" -> {
                    if(id!=null){Http.json(ex,404,Json.error("Ruta no encontrada"));return;}
                    Http.json(ex,200,"{\"ok\":true,\"items\":["+repo.listar().stream().map(ClienteRepository::json).collect(Collectors.joining(","))+"]}");
                }
                case "POST", "PUT" -> {
                    boolean crear=ex.getRequestMethod().equals("POST");
                    if(crear!=(id==null)){Http.json(ex,405,Json.error("Método no permitido para esta ruta"));return;}
                    if(!repo.guardar(id,Http.readForm(ex))){Http.json(ex,404,Json.error("El cliente ya no existe"));return;}
                    Http.json(ex,crear?201:200,"{\"ok\":true}");
                }
                case "DELETE" -> {
                    if(id==null){Http.json(ex,405,Json.error("Selecciona un cliente"));return;}
                    if(!repo.eliminar(id)){Http.json(ex,404,Json.error("El cliente ya no existe"));return;}
                    Http.json(ex,200,"{\"ok\":true}");
                }
                default -> Http.json(ex,405,Json.error("Método no permitido"));
            }
        }catch(SQLIntegrityConstraintViolationException e){Http.json(ex,409,Json.error("Ya existe un cliente con ese DNI"));}
        catch(IllegalArgumentException e){Http.json(ex,400,Json.error(e.getMessage()));}
        catch(Exception e){System.err.println("Error de clientes: "+e.getClass().getSimpleName());Http.json(ex,500,Json.error("No se pudo acceder a los clientes. Intenta nuevamente."));}
    }
}
