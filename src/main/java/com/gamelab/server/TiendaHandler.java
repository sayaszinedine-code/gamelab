package com.gamelab.server;
import com.gamelab.model.Json;
import com.gamelab.patrones.comportamiento.command.GestorComandos;
import com.gamelab.tienda.TiendaRepository;
import com.sun.net.httpserver.*;
import java.io.IOException;

/** Fachada HTTP de tienda. Modo de pruebas: no acepta tarjetas ni realiza cargos. */
public final class TiendaHandler implements HttpHandler {
 public void handle(HttpExchange ex)throws IOException{
  var sesion=Http.currentSession(ex).orElse(null);if(sesion==null){Http.json(ex,401,Json.error("Inicia sesión"));return;}
  var repo=TiendaRepository.getInstance();String u=sesion.user().username(),path=ex.getRequestURI().getPath(),m=ex.getRequestMethod();String rol=sesion.user().role();
  // ADMIN gestiona todo; VENDEDOR atiende pedidos; USER compra. ConRol ya filtró la ruta; esto es la segunda línea de defensa.
  boolean admin="ADMIN".equals(rol),personal=admin||"VENDEDOR".equals(rol),cliente="USER".equals(rol);
  try{
   String respuesta="{\"ok\":true}";
   if(m.equals("GET")){
    respuesta=switch(path){
     case "/api/tienda/catalogo"->"{\"items\":"+TiendaRepository.json(repo.catalogo())+",\"modo\":\""+(com.gamelab.tienda.ModoPagos.simulados()?"PRUEBA":"REAL")+"\",\"metodos\":"+com.gamelab.tienda.ModoPagos.json()+",\"envio\":10,\"moneda\":\"USD\",\"deshacer\":\""+(admin?Json.esc(GestorComandos.inventario().siguienteDeshacer()):"")+"\"}";
     case "/api/tienda/carrito"->{if(!cliente)throw new SecurityException("El carrito es solo para cuentas de cliente");yield "{\"items\":"+TiendaRepository.json(repo.carrito(u))+",\"deshacer\":\""+Json.esc(GestorComandos.carrito(u).siguienteDeshacer())+"\"}";}
     case "/api/tienda/pedidos"->"{\"items\":"+TiendaRepository.json(repo.pedidos(u,personal))+"}";
     case "/api/tienda/pedido"->repo.detalle(Http.query(ex).getOrDefault("id",""),u,personal);
     // STRATEGY de envío: la página manda el destino; el servidor cotiza costo y fechas.
     case "/api/tienda/ubigeo"->com.gamelab.tienda.UbigeoPeru.json();
     case "/api/tienda/envio"->{var q=Http.query(ex);yield repo.opcionesEnvio(q.get("departamento"),q.get("provincia"),q.get("subtotal"));}
     case "/api/tienda/comprobante"->{String id=Http.query(ex).getOrDefault("id","");repo.verificarAcceso(id,u,personal);String doc=com.gamelab.tienda.VentasRepository.getInstance().comprobante(id);
      ex.getResponseHeaders().set("X-Content-Type-Options","nosniff");Http.send(ex,200,"text/html; charset=utf-8",doc.getBytes(java.nio.charset.StandardCharsets.UTF_8));yield "";}
     case "/api/tienda/alertas"->{if(!admin)throw new SecurityException("Solo administración puede ver las alertas");yield repo.alertas();}
     // Black Friday: todos ven la campaña y sus precios; solo administración ve y edita las campañas.
     case "/api/tienda/campana"->com.gamelab.tienda.Campanas.getInstance().publico();
     case "/api/tienda/campanas"->{if(!admin)throw new SecurityException("Solo administración gestiona campañas");yield com.gamelab.tienda.Campanas.getInstance().listado();}
     // ADAPTER: la página pregunta cada pocos segundos; la pasarela real responde detrás.
     case "/api/tienda/pago-qr"->com.gamelab.tienda.PagosQr.getInstance().consultar(Http.query(ex).getOrDefault("id",""),u);
     default->null;
    };
   }else if(m.equals("POST")){
    // SameSite y formulario del mismo origen. No se aceptan llamadas de otro sitio.
    String origin=ex.getRequestHeaders().getFirst("Origin"),host=ex.getRequestHeaders().getFirst("Host");
    if(origin!=null&&!origin.equals("http://"+host)&&!origin.equals("https://"+host)){Http.json(ex,403,Json.error("Origen no permitido"));return;}
    var f=Http.readForm(ex);
    if(path.startsWith("/api/tienda/carrito")&&!cliente)throw new SecurityException("El carrito es solo para cuentas de cliente");
    switch(path){
     // COMMAND: cada cambio del carrito o del stock entra al historial para poder deshacerlo.
     case "/api/tienda/carrito"->repo.cambiarCarrito(u,f.getOrDefault("id",""),Integer.parseInt(f.getOrDefault("cantidad","-1")));
     case "/api/tienda/carrito/vaciar"->repo.vaciarCarrito(u);
     case "/api/tienda/carrito/deshacer"->respuesta="{\"ok\":true,\"deshecho\":\""+Json.esc(repo.deshacerCarrito(u))+"\"}";
     case "/api/tienda/stock"->{if(!admin)throw new SecurityException("Solo administración puede modificar existencias");repo.ajustarStock(f.getOrDefault("id",""),Integer.parseInt(f.getOrDefault("stock","-1")));}
     case "/api/tienda/stock/deshacer"->{if(!admin)throw new SecurityException("Solo administración puede modificar existencias");respuesta="{\"ok\":true,\"deshecho\":\""+Json.esc(repo.deshacerStock())+"\"}";}
     case "/api/tienda/pedidos"->{if(!cliente)throw new IllegalArgumentException("Compra con una cuenta de cliente");String id=repo.crear(u,f);respuesta="{\"ok\":true,\"id\":\""+id+"\"}";}
     case "/api/tienda/pago-prueba"->{if(!cliente)throw new IllegalArgumentException("Compra con una cuenta de cliente");String r=f.get("resultado");if(!"aprobar".equals(r)&&!"rechazar".equals(r))throw new IllegalArgumentException("Resultado inválido");repo.pagar(f.getOrDefault("id",""),u,"aprobar".equals(r));}
     case "/api/tienda/pago-qr"->{if(!cliente)throw new IllegalArgumentException("Compra con una cuenta de cliente");respuesta=com.gamelab.tienda.PagosQr.getInstance().crear(f.getOrDefault("id",""),u,host);}
     case "/api/tienda/estado"->repo.estado(f.getOrDefault("id",""),u,personal,f);
     case "/api/tienda/campanas"->{if(!admin)throw new SecurityException("Solo administración gestiona campañas");respuesta="{\"ok\":true,\"id\":"+com.gamelab.tienda.Campanas.getInstance().guardar(f)+"}";}
     case "/api/tienda/campanas/eliminar"->{if(!admin)throw new SecurityException("Solo administración gestiona campañas");com.gamelab.tienda.Campanas.getInstance().eliminar(f.getOrDefault("id",""));}
     case "/api/tienda/campanas/regla"->{if(!admin)throw new SecurityException("Solo administración gestiona campañas");com.gamelab.tienda.Campanas.getInstance().guardarRegla(f);}
     case "/api/tienda/campanas/regla/quitar"->{if(!admin)throw new SecurityException("Solo administración gestiona campañas");com.gamelab.tienda.Campanas.getInstance().quitarRegla(f.getOrDefault("id",""));}
     case "/api/tienda/alertas"->{if(!admin)throw new SecurityException("Solo administración puede configurar las alertas");var activos=new java.util.HashSet<String>();for(String k:new String[]{"COMPRAS","PANEL","AUDITORIA"})if(f.containsKey(k))activos.add(k);repo.configurarAlertas(Integer.parseInt(f.getOrDefault("minimo","-1")),activos);}
     default->respuesta=null;
    }
   }else{Http.json(ex,405,Json.error("Método no permitido"));return;}
   if("".equals(respuesta))return;// ya se envió el comprobante en HTML
   Http.json(ex,respuesta==null?404:200,respuesta==null?Json.error("Ruta no encontrada"):respuesta);
  }catch(SecurityException e){Http.json(ex,403,Json.error(e.getMessage()));}
  catch(IllegalArgumentException e){Http.json(ex,400,Json.error(e instanceof NumberFormatException?"Cantidad inválida":e.getMessage()));}
  catch(Exception e){Http.json(ex,500,Json.error("No se pudo completar la operación. Vuelve a intentarlo."));}
 }
}
