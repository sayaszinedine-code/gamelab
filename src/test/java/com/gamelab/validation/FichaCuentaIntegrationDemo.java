package com.gamelab.validation;

/**
 * Prueba de la ficha de cliente por HTTP con cuentas temporales; requiere MySQL.
 * Levanta su propio servidor mínimo (login, preferencias y clientes) en un puerto libre de loopback:
 * no hace falta tener la app abierta y no arranca el envío de avisos.
 */
import java.net.*;import java.net.http.*;import java.util.*;import java.nio.charset.StandardCharsets;
import com.gamelab.patrones.creacional.singleton.*;
import com.gamelab.patrones.estructural.decorator.*;
import com.gamelab.server.*;
import com.sun.net.httpserver.*;
public class FichaCuentaIntegrationDemo {
 static String base;
 static HttpServer servidor()throws Exception{
  var s=HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(),0),0);
  s.createContext("/api/login",new ConBitacora(new AuthHandler()));
  s.createContext("/api/preferencias",new ConBitacora(new ConSesion(new ConRol(new PreferenciasHandler(),"USER"))));
  s.createContext("/api/clientes",new ConBitacora(new ConSesion(new ConRol(new ClienteHandler(),"ADMIN"))));
  s.start();base="http://127.0.0.1:"+s.getAddress().getPort();return s;}
 static HttpClient client(){return HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).build();}
 static HttpResponse<String> req(HttpClient c,String m,String p,Map<String,String> d)throws Exception{
 ((CookieManager)c.cookieHandler().get()).getCookieStore().getCookies().forEach(x->x.setVersion(0));
 String b=d.entrySet().stream().map(e->e.getKey()+"="+URLEncoder.encode(e.getValue(),StandardCharsets.UTF_8)).collect(java.util.stream.Collectors.joining("&"));
 return c.send(HttpRequest.newBuilder(URI.create(base+p)).header("Content-Type","application/x-www-form-urlencoded").method(m,HttpRequest.BodyPublishers.ofString(b)).build(),HttpResponse.BodyHandlers.ofString());}
 static void ok(boolean b,String msg){if(!b)throw new AssertionError(msg);System.out.println("OK: "+msg);}
 static long id(String u)throws Exception{var db=DatabaseConnection.getInstance();try(var st=db.getConnection().prepareStatement("SELECT cliente_id FROM cliente_cuentas WHERE usuario=?")){st.setString(1,u);try(var rs=st.executeQuery()){return rs.next()?rs.getLong(1):0;}}}
 public static void main(String[] a)throws Exception{
  var db=DatabaseConnection.getInstance();String u="test"+Long.toString(System.nanoTime(),36),v=u+"b",w=u+"a";String password="Prueba#2026Aa";
  String dni=null;
  try(var st=db.getConnection().prepareStatement("SELECT dni FROM clientes");var rs=st.executeQuery()){Set<String> usados=new HashSet<>();while(rs.next())usados.add(rs.getString(1));for(int n=0;n<100;n++){String candidato=String.format("%08d",n);if(!usados.contains(candidato)){dni=candidato;break;}}}
  ok(dni!=null,"DNI ficticio libre para la prueba");
  ok(UserRepository.getInstance().register(u,"Prueba Ficha",password).ok(),"cuenta temporal");
  ok(UserRepository.getInstance().register(v,"Prueba Ajena",password).ok(),"segunda cuenta temporal");
  ok(UserRepository.getInstance().register(w,"Prueba Admin",password).ok(),"administrador temporal");
  try(var st=db.getConnection().prepareStatement("UPDATE usuarios SET rol='ADMIN' WHERE usuario=?")){st.setString(1,w);st.executeUpdate();}
  var server=servidor();
  try {
   var c=client();var otro=client();var admin=client();
   ok(req(c,"POST","/api/login",Map.of("usuario",u,"password",password)).statusCode()==200,"login cliente");
   ok(req(otro,"POST","/api/login",Map.of("usuario",v,"password",password)).statusCode()==200,"login segunda cuenta");
   ok(req(admin,"POST","/api/login/admin",Map.of("usuario",w,"password",password)).statusCode()==200,"login administrador");
   ok(req(client(),"POST","/api/preferencias/dni",Map.of("dni","1")).statusCode()==401,"consulta DNI exige sesión");
   ok(req(c,"POST","/api/preferencias/dni",Map.of("dni","1")).statusCode()==400,"DNI inválido rechazado sin consultar proveedor");
   var d=new HashMap<String,String>();d.putAll(Map.of("dni",dni,"nombres","Prueba Cliente","apellidos","Temporal Pérez","correo","test@example.com","telefono","987654321","direccion","Calle Prueba 123"));d.putAll(Map.of("porCorreo","false","porTelefono","false","novedades","false","ofertas","false","canalTelefono","sms"));d.putAll(Map.of("aceptaTerminos","true","versionTerminos","2"));
   var respuesta=req(c,"PUT","/api/preferencias",d);ok(respuesta.statusCode()==200,"guardado de ficha y preferencias"+(respuesta.statusCode()==200?"":" → "+respuesta.statusCode()+" "+respuesta.body()));
   long id=id(u);ok(id>0,"vinculación a la cuenta autenticada");
   ok(req(admin,"GET","/api/clientes",Map.of()).body().contains("\"usuario\":\""+u+"\""),"ficha visible en Clientes del administrador");
   ok(req(c,"GET","/api/preferencias",Map.of()).body().contains("Temporal Pérez"),"recuperación de identidad");
   d.put("direccion","Dirección modificada");d.put("usuario",v);
   ok(req(c,"PUT","/api/preferencias",d).statusCode()==200&&id(u)==id&&id(v)==0,"actualización sin duplicados y sin cambiar dueño");
   ok(req(otro,"PUT","/api/preferencias",d).statusCode()==409,"DNI de otra ficha no se puede tomar");
   ok(req(otro,"GET","/api/preferencias",Map.of()).body().contains("\"preferencias\":null"),"conflicto no guarda preferencias parciales");
   d.put("correo","nuevo@example.com");ok(req(admin,"PUT","/api/clientes/"+id,d).statusCode()==200,"edición desde administrador");
   ok(req(c,"GET","/api/preferencias",Map.of()).body().contains("nuevo@example.com"),"contacto sincronizado al usuario");
   d.put("telefono","123");ok(req(c,"PUT","/api/preferencias",d).statusCode()==400,"validación antes de guardar");
   ok(req(admin,"DELETE","/api/clientes/"+id,Map.of()).statusCode()==200,"eliminación de la ficha temporal");
   ok(req(c,"GET","/api/preferencias",Map.of()).body().contains("\"preferencias\":null"),"eliminar ficha retira preferencias y vínculo");
  } finally {
   server.stop(0);
   for(String usuario:List.of(u,v,w)) {
    long id=id(usuario);if(id>0)try(var st=db.getConnection().prepareStatement("DELETE FROM clientes WHERE id=?")){st.setLong(1,id);st.executeUpdate();}
    try(var st=db.getConnection().prepareStatement("DELETE FROM usuarios WHERE usuario=?")){st.setString(1,usuario);st.executeUpdate();}
   }
  }
  System.out.println("OK: datos temporales retirados; ningún mensaje externo ni consulta real de DNI");
 }
}
