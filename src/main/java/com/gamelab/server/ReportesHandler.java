package com.gamelab.server;
import com.gamelab.model.Json;
import com.gamelab.patrones.estructural.facade.ReportesFacade;
import com.sun.net.httpserver.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
public final class ReportesHandler implements HttpHandler {
 public void handle(HttpExchange ex)throws IOException{
  var sesion=Http.currentSession(ex).orElse(null);
  if(sesion==null){Http.json(ex,401,Json.error("Debes iniciar sesión"));return;}
  if(!"ADMIN".equals(sesion.user().role())){Http.json(ex,403,Json.error("Solo el administrador puede consultar reportes"));return;}
  if("/api/reportes/panel".equals(ex.getRequestURI().getPath())&&"GET".equals(ex.getRequestMethod())){
   try{Http.json(ex,200,com.gamelab.reportes.PanelRepository.getInstance().panelJson());}
   catch(java.sql.SQLException e){Http.json(ex,500,Json.error("No se pudo cargar el panel"));}
   return;
  }
  if(!"/api/reportes/catalogo".equals(ex.getRequestURI().getPath())){Http.json(ex,404,Json.error("Reporte no encontrado"));return;}
  if(!"GET".equals(ex.getRequestMethod())){Http.json(ex,405,Json.error("Método no permitido"));return;}
  try{
   var r=new ReportesFacade().catalogo(Http.query(ex).getOrDefault("formato","html"));
   ex.getResponseHeaders().set("Content-Disposition",(r.extension().equals("csv")?"attachment":"inline")+"; filename=\"catalogo."+r.extension()+"\"");
   ex.getResponseHeaders().set("X-Content-Type-Options","nosniff");
   Http.send(ex,200,r.tipo(),r.contenido().getBytes(StandardCharsets.UTF_8));
  }catch(IllegalArgumentException e){Http.json(ex,400,Json.error(e.getMessage()));}catch(java.sql.SQLException e){Http.json(ex,500,Json.error("No se pudo generar el reporte"));}
 }
}
