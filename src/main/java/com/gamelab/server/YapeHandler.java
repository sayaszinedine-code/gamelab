package com.gamelab.server;
import com.gamelab.model.Json;
import com.gamelab.tienda.CobroYape;
import com.sun.net.httpserver.*;
import java.io.IOException;

/**
 * Cobro real con Yape o Plin (verificación manual). Rutas:
 *  GET  /api/yape            datos del cobro (todos)          POST /api/yape/ajustes   QR, titular y número (admin)
 *  GET  /api/yape/qr         imagen del QR (todos)            POST /api/yape/reportar  nuevo n.º de operación (cliente)
 *  GET  /api/yape/pendientes pagos por verificar (personal)   POST /api/yape/captura   captura del voucher (cliente)
 *  GET  /api/yape/captura?id ver la captura (dueño o personal) POST /api/yape/verificar aprobar o rechazar (personal)
 */
public final class YapeHandler implements HttpHandler {
 private static final int MAX_IMAGEN=2_200_000;// la imagen llega en base64 (1,5 MB → ~2 MB)
 public void handle(HttpExchange ex)throws IOException{
  var sesion=Http.currentSession(ex).orElse(null);if(sesion==null){Http.json(ex,401,Json.error("Inicia sesión"));return;}
  var yape=CobroYape.getInstance();String u=sesion.user().username(),rol=sesion.user().role(),path=ex.getRequestURI().getPath(),m=ex.getRequestMethod();
  boolean admin="ADMIN".equals(rol),personal=admin||"VENDEDOR".equals(rol),cliente="USER".equals(rol);
  try{
   String respuesta=null;
   if(m.equals("GET")){
    switch(path){
     case "/api/yape"->{String mp=com.gamelab.tienda.PagosQr.getInstance().estadoPasarela();String pub=yape.publico();respuesta=pub.substring(0,pub.length()-1)+",\"tarjeta\":"+mp.substring(mp.indexOf(':')+1,mp.length()-1)+",\"simulados\":"+com.gamelab.tienda.ModoPagos.simulados()+"}";}
     case "/api/yape/pendientes"->{if(!personal)throw new SecurityException("Solo el personal verifica pagos");respuesta=yape.pendientes();}
     case "/api/yape/mercadopago"->{if(!admin)throw new SecurityException("Solo administración");respuesta=com.gamelab.tienda.PagosQr.getInstance().estadoPasarela();}
     case "/api/yape/contador"->{if(!personal)throw new SecurityException("Solo el personal verifica pagos");respuesta="{\"pendientes\":"+yape.contarPendientes()+"}";}
     case "/api/yape/qr"->{imagen(ex,yape.qr());return;}
     case "/api/yape/captura"->{int id;try{id=Integer.parseInt(Http.query(ex).getOrDefault("id",""));}catch(NumberFormatException e){throw new IllegalArgumentException("Captura no encontrada");}imagen(ex,yape.verCaptura(id,u,personal));return;}
     default->{}
    }
   }else if(m.equals("POST")){
    String origin=ex.getRequestHeaders().getFirst("Origin"),host=ex.getRequestHeaders().getFirst("Host");
    if(origin!=null&&!origin.equals("http://"+host)&&!origin.equals("https://"+host)){Http.json(ex,403,Json.error("Origen no permitido"));return;}
    var f=Http.readForm(ex,MAX_IMAGEN);
    switch(path){
     case "/api/yape/ajustes"->{if(!admin)throw new SecurityException("Solo administración configura el cobro");yape.guardarAjustes(f);respuesta=yape.publico();}
     case "/api/yape/reportar"->{if(!cliente)throw new SecurityException("Solo el cliente reporta su pago");yape.reportar(f.getOrDefault("id",""),u,f.getOrDefault("app",""),f.getOrDefault("operacion",""));respuesta="{\"ok\":true}";}
     case "/api/yape/captura"->{if(!cliente)throw new SecurityException("Solo el cliente sube su captura");yape.captura(f.getOrDefault("id",""),u,f.getOrDefault("imagen",""));respuesta="{\"ok\":true}";}
     case "/api/yape/verificar"->{if(!personal)throw new SecurityException("Solo el personal verifica pagos");String d=f.getOrDefault("decision","");if(!d.equals("aprobar")&&!d.equals("rechazar"))throw new IllegalArgumentException("Decisión inválida");yape.verificar(f.getOrDefault("id",""),u,d.equals("aprobar"),f.get("motivo"));respuesta="{\"ok\":true,\"pendientes\":"+yape.contarPendientes()+"}";}
     default->{}
    }
   }else{Http.json(ex,405,Json.error("Método no permitido"));return;}
   Http.json(ex,respuesta==null?404:200,respuesta==null?Json.error("Ruta no encontrada"):respuesta);
  }catch(SecurityException e){Http.json(ex,403,Json.error(e.getMessage()));}
  catch(IllegalArgumentException e){Http.json(ex,400,Json.error(e.getMessage()));}
  catch(Exception e){Http.json(ex,500,Json.error("No se pudo completar la operación. Vuelve a intentarlo."));}
 }
 /** Las imágenes las subió alguien: se sirven con su tipo exacto, sin adivinar y sin caché pública. */
 private static void imagen(HttpExchange ex,CobroYape.Imagen img)throws IOException{
  ex.getResponseHeaders().set("X-Content-Type-Options","nosniff");ex.getResponseHeaders().set("Cache-Control","private, max-age=300");
  ex.getResponseHeaders().set("Content-Security-Policy","default-src 'none'");
  Http.send(ex,200,img.tipo(),img.datos());
 }
}
