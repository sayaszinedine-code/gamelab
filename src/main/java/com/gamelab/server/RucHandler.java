package com.gamelab.server;

import com.gamelab.model.Json;
import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;

/** Consulta RUC de Decolecta. El token permanece en el servidor. */
final class RucHandler {
    private static final HttpClient CLIENT=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NEVER).build();
    private static long ultima;
    static void consultar(HttpExchange ex) throws IOException {
        var sesion=Http.currentSession(ex).orElse(null);
        if(sesion==null){Http.json(ex,401,Json.error("Debes iniciar sesión"));return;}
        if(!"ADMIN".equals(sesion.user().role())){Http.json(ex,403,Json.error("Solo el administrador puede consultar RUC"));return;}
        if(!"POST".equals(ex.getRequestMethod())){ex.getResponseHeaders().set("Allow","POST");Http.json(ex,405,Json.error("Método no permitido"));return;}
        try {
            String ruc=Http.readForm(ex).getOrDefault("ruc","");
            if(!ruc.matches("[0-9]{11}")){Http.json(ex,400,Json.error("El RUC debe contener exactamente 11 dígitos, sin espacios"));return;}
            var config=com.gamelab.identidad.VerificacionIdentidad.configuracion();
            String token=com.gamelab.identidad.VerificacionIdentidad.valor("RUC_API_TOKEN",config,"ruc.token","");
            if(token.isBlank())token=com.gamelab.identidad.VerificacionIdentidad.valor("RENIEC_API_TOKEN",config,"reniec.token","");
            if(token.isBlank()){Http.json(ex,503,Json.error("Falta configurar el token de Decolecta para consultar RUC. Puedes completar la ficha manualmente."));return;}
            synchronized(RucHandler.class){long ahora=System.nanoTime();if(ahora-ultima<2_000_000_000L){Http.json(ex,429,Json.error("Espera 2 segundos antes de consultar otro RUC"));return;}ultima=ahora;}
            var req=HttpRequest.newBuilder(URI.create("https://api.decolecta.com/v1/sunat/ruc?numero="+ruc)).timeout(Duration.ofSeconds(12)).header("Accept","application/json").header("Authorization","Bearer "+token).GET().build();
            var res=CLIENT.send(req,HttpResponse.BodyHandlers.ofString());
            switch(res.statusCode()){
                case 200 -> {if(res.body().length()>32768 || !res.headers().firstValue("Content-Type").orElse("").contains("json")){Http.json(ex,502,Json.error("El proveedor devolvió una respuesta inesperada"));return;}Http.json(ex,200,res.body());}
                case 404 -> Http.json(ex,404,Json.error("No se encontró una empresa con ese RUC"));
                case 400,422 -> Http.json(ex,400,Json.error("El proveedor indica que el RUC no es válido"));
                case 401,403 -> Http.json(ex,502,Json.error("El token no tiene acceso a la consulta RUC. Revisa el servicio SUNAT en Decolecta."));
                case 429 -> Http.json(ex,429,Json.error("Se alcanzó el límite de consultas de Decolecta. Intenta más tarde."));
                default -> Http.json(ex,502,Json.error("No se pudo consultar el RUC. Intenta nuevamente."));
            }
        }catch(IllegalArgumentException e){Http.json(ex,400,Json.error("Revisa los 11 dígitos del RUC"));}
        catch(InterruptedException e){Thread.currentThread().interrupt();Http.json(ex,503,Json.error("Consulta interrumpida"));}
        catch(IOException e){Http.json(ex,502,Json.error("No se pudo conectar con el proveedor de RUC. Tus datos no se modificaron."));}
    }
}
