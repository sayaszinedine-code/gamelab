package com.gamelab.server;

import com.gamelab.model.Json;
import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;

/** Geocodificación inversa: solo puntos elegidos explícitamente, caché y límite global. */
final class DireccionHandler {
    private static final HttpClient CLIENT=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private static final Map<String,String> CACHE=new LinkedHashMap<>();
    private static long ultima;
    static void consultar(HttpExchange ex) throws IOException {
        if(!ex.getRequestMethod().equals("POST")){Http.json(ex,405,Json.error("Método no permitido"));return;}
        try {
            var datos=Http.readForm(ex); PreferenciasHandler.validarUbicacion(datos);
            double lat=Double.parseDouble(datos.getOrDefault("latitud","")), lon=Double.parseDouble(datos.getOrDefault("longitud",""));
            String endpoint=System.getProperty("mapa.reverse.url","https://nominatim.openstreetmap.org/reverse");
            URI base=URI.create(endpoint);
            if(!"https".equals(base.getScheme()) || base.getRawQuery()!=null || base.getFragment()!=null) throw new IllegalArgumentException();
            String key=String.format(Locale.ROOT,"%.6f,%.6f",lat,lon), resultado;
            synchronized(CACHE) {
                resultado=CACHE.get(key);
                if(resultado==null) {
                    long ahora=System.nanoTime();
                    if(ahora-ultima<1_100_000_000L){Http.json(ex,429,Json.error("Espera un momento y vuelve a marcar el punto."));return;}
                    ultima=ahora;
                    var uri=URI.create(endpoint+"?format=jsonv2&addressdetails=1&accept-language=es&zoom=18&lat="+lat+"&lon="+lon);
                    var req=HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10)).header("User-Agent","GameLabAcademic/1.0 (laptop-comparison; address selection)").header("Accept","application/json").GET().build();
                    var res=CLIENT.send(req,HttpResponse.BodyHandlers.ofString());
                    if(res.statusCode()!=200 || res.body().length()>32768 || !res.headers().firstValue("Content-Type").orElse("").contains("json")) {
                        Http.json(ex,502,Json.error("No se pudo encontrar la dirección. Escríbela manualmente o vuelve a marcar el punto."));return;
                    }
                    resultado=res.body();
                    if(CACHE.size()>=256)CACHE.remove(CACHE.keySet().iterator().next());
                    CACHE.put(key,resultado);
                }
            }
            Http.json(ex,200,resultado);
        } catch(IllegalArgumentException e){Http.json(ex,400,Json.error("Selecciona una ubicación válida."));}
        catch(InterruptedException e){Thread.currentThread().interrupt();Http.json(ex,503,Json.error("Consulta interrumpida. Puedes escribir la dirección."));}
        catch(IOException e){Http.json(ex,502,Json.error("No hay conexión con el servicio de direcciones. Puedes escribirla manualmente."));}
    }
}
