package com.gamelab.server;
import com.gamelab.model.Json;
import com.gamelab.patrones.creacional.singleton.*;
import com.sun.net.httpserver.*;
import java.io.IOException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.stream.Collectors;
/** Registro de empresas asociadas, exclusivamente para administradores. */
public final class EmpresaHandler implements HttpHandler {
 public void handle(HttpExchange ex)throws IOException{
  var sesion=Http.currentSession(ex).orElse(null);
  if(sesion==null){Http.json(ex,401,Json.error("Debes iniciar sesión"));return;}
  if(!"ADMIN".equals(sesion.user().role())){Http.json(ex,403,Json.error("Solo el administrador puede acceder a Empresas"));return;}
  String path=ex.getRequestURI().getPath(),method=ex.getRequestMethod();
  if(path.equals("/api/empresa/ruc")){RucHandler.consultar(ex);return;}
  boolean raiz=path.equals("/api/empresa");
  if(!raiz && !path.matches("/api/empresa/[1-9][0-9]*")){Http.json(ex,404,Json.error("Ruta no encontrada"));return;}
  try{
   var repo=EmpresasAsociadasRepository.getInstance();
   if(raiz && method.equals("GET")){
    String items=repo.listar().stream().map(EmpresasAsociadasRepository::json).collect(Collectors.joining(","));
    Http.json(ex,200,"{\"ok\":true,\"puedeEditar\":true,\"items\":["+items+"],\"fichaAnterior\":"+EmpresaRepository.json(EmpresaRepository.getInstance().obtener())+"}");
   }else if((raiz && method.equals("POST")) || (!raiz && method.equals("PUT"))){
    Long id=raiz?null:Long.valueOf(path.substring("/api/empresa/".length()));
    var d=repo.guardar(id,Http.readForm(ex));if(d==null){Http.json(ex,404,Json.error("Empresa no encontrada"));return;}
    Http.json(ex,raiz?201:200,"{\"ok\":true,\"empresa\":"+EmpresasAsociadasRepository.json(d)+"}");
   }else{ex.getResponseHeaders().set("Allow",raiz?"GET, POST":"PUT");Http.json(ex,405,Json.error("Método no permitido"));}
  }catch(SQLIntegrityConstraintViolationException e){Http.json(ex,409,Json.error("Ya existe una empresa con ese RUC. Usa Editar en la lista; no se reemplazaron datos."));}
  catch(IllegalArgumentException e){Http.json(ex,400,Json.error(e.getMessage()));}
  catch(Exception e){Http.json(ex,500,Json.error("No se pudo acceder al registro de empresas. Intenta nuevamente."));}
 }
}
