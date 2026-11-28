package com.gamelab.notificaciones;

import com.gamelab.model.Json;
import com.gamelab.patrones.creacional.singleton.DatabaseConnection;
import com.gamelab.patrones.creacional.singleton.LaptopRepository;
import com.gamelab.patrones.comportamiento.observer.CatalogoObservador;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

/** Bandeja persistente. No envía hasta activar explícitamente el archivo privado. */
public final class Notificaciones implements CatalogoObservador {
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private static final ScheduledExecutorService WORKER = Executors.newSingleThreadScheduledExecutor(r -> { Thread t=new Thread(r,"avisos");t.setDaemon(true);return t; });
    private static Properties config() throws java.io.IOException {
        Properties p=new Properties(); Path ruta=Path.of(System.getProperty("avisos.config","config/notificaciones.properties"));
        if(Files.exists(ruta))try(var reader=Files.newBufferedReader(ruta)){p.load(reader);}return p;
    }
    public static boolean activo() { try {return "true".equals(config().getProperty("envio.activo"));}catch(Exception e){return false;} }
    private static boolean disponible(Properties p,String canal) {
        return switch(canal) {
            case "correo" -> tiene(p,"resend.token","correo.remitente","sitio.url");
            case "sms" -> tiene(p,"twilio.sid","twilio.token","sms.remitente");
            case "whatsapp" -> tiene(p,"twilio.sid","twilio.token","whatsapp.remitente","whatsapp.plantilla");
            default -> false;
        };
    }
    private static boolean tiene(Properties p,String... claves) {return Arrays.stream(claves).allMatch(k -> !p.getProperty(k,"").isBlank());}
    public static void iniciar() {
        WORKER.scheduleWithFixedDelay(() -> {try {procesar();}catch(Exception e){System.err.println("[Avisos] No se pudo procesar la bandeja; se revisará en el próximo ciclo.");}},10,3,TimeUnit.SECONDS);
    }
    @Override public void alCambiarElCatalogo(Accion accion,String id) {if(accion==Accion.ALTA)encolar(id,"novedades");}
    public static void encolar(String id,String tipo) {
        if(!List.of("novedades","ofertas").contains(tipo))throw new IllegalArgumentException("Tipo inválido");
        var db=DatabaseConnection.getInstance();
        synchronized(db){
            try(var st=db.getConnection().prepareStatement("INSERT INTO notificaciones_salida (usuario,laptop_id,tipo,canal) SELECT usuario,?,?, 'correo' FROM preferencias_clientes WHERE por_correo=TRUE AND "+tipo+"=TRUE UNION ALL SELECT usuario,?,?,canal_telefono FROM preferencias_clientes WHERE por_telefono=TRUE AND "+tipo+"=TRUE")) {
                st.setString(1,id);st.setString(2,tipo);st.setString(3,id);st.setString(4,tipo);st.executeUpdate();
            }catch(Exception e){System.err.println("[Avisos] No se pudo registrar el aviso del catálogo.");}
        }
    }
    private static void estado(long id,String estado,String detalle)throws Exception{
        var db=DatabaseConnection.getInstance();synchronized(db){try(var st=db.getConnection().prepareStatement("UPDATE notificaciones_salida SET estado=?,detalle=? WHERE id=?")){st.setString(1,estado);st.setString(2,detalle);st.setLong(3,id);st.executeUpdate();}}
    }
    private static void procesar()throws Exception{
        Properties p=config();if(!"true".equals(p.getProperty("envio.activo")))return;
        long id=0;String usuario="",laptop="",tipo="",canal="";
        var db=DatabaseConnection.getInstance();
        synchronized(db){try(var st=db.getConnection().prepareStatement("SELECT * FROM notificaciones_salida WHERE estado='PENDIENTE' ORDER BY id LIMIT 100");var rs=st.executeQuery()){
            while(rs.next()){if(!disponible(p,rs.getString("canal")))continue;id=rs.getLong("id");usuario=rs.getString("usuario");laptop=rs.getString("laptop_id");tipo=rs.getString("tipo");canal=rs.getString("canal");break;}
        }}
        if(id==0)return;
        String destino="";boolean autorizado=false;
        synchronized(db){try(var st=db.getConnection().prepareStatement("SELECT * FROM preferencias_clientes WHERE usuario=?")){st.setString(1,usuario);try(var rs=st.executeQuery()){
            if(rs.next()) {autorizado=rs.getBoolean(tipo)&&(canal.equals("correo")?rs.getBoolean("por_correo"):rs.getBoolean("por_telefono")&&canal.equals(rs.getString("canal_telefono")));destino=rs.getString(canal.equals("correo")?"correo":"telefono");}
        }}}
        if(!autorizado){estado(id,"CANCELADO","Preferencia desactivada");return;}
        var equipo=LaptopRepository.getInstance().findById(laptop);
        if(equipo.isEmpty()){estado(id,"CANCELADO","Laptop retirada");return;}
        String titulo=(tipo.equals("ofertas")?"Bajó de precio: ":"Nueva laptop: ")+equipo.get().marca()+" "+equipo.get().modelo();
        String texto=titulo+". Consulta el catálogo de GameLab. Cambia tus preferencias en Mis avisos.";
        // Reclamo atómico: varios procesos no pueden enviar el mismo registro.
        synchronized(db){try(var st=db.getConnection().prepareStatement("UPDATE notificaciones_salida SET estado='PROCESANDO',detalle='Envío iniciado; revisar si el proceso se interrumpe' WHERE id=? AND estado='PENDIENTE'")){st.setLong(1,id);if(st.executeUpdate()!=1)return;}}
        try{
            HttpRequest request;
            if(canal.equals("correo")){
                String url=p.getProperty("sitio.url");
                String body="{\"from\":\""+Json.esc(p.getProperty("correo.remitente"))+"\",\"to\":[\""+Json.esc(destino)+"\"],\"subject\":\""+Json.esc(titulo)+"\",\"text\":\""+Json.esc(texto+"\n"+url)+"\"}";
                request=HttpRequest.newBuilder(URI.create("https://api.resend.com/emails")).header("Authorization","Bearer "+p.getProperty("resend.token")).header("Content-Type","application/json").header("Idempotency-Key","gamelab-aviso-"+id).timeout(Duration.ofSeconds(15)).POST(HttpRequest.BodyPublishers.ofString(body)).build();
            }else{
                String sid=p.getProperty("twilio.sid");if(!sid.matches("AC[a-fA-F0-9]{32}"))throw new IllegalArgumentException("SID inválido");
                Map<String,String> body=new LinkedHashMap<>();boolean whatsapp=canal.equals("whatsapp");
                body.put("To",(whatsapp?"whatsapp:":"")+"+51"+destino);body.put("From",p.getProperty(whatsapp?"whatsapp.remitente":"sms.remitente"));
                if(whatsapp){body.put("ContentSid",p.getProperty("whatsapp.plantilla"));body.put("ContentVariables","{\"1\":\""+Json.esc(titulo)+"\"}");}else body.put("Body",texto);
                String encoded=body.entrySet().stream().map(e->URLEncoder.encode(e.getKey(),StandardCharsets.UTF_8)+"="+URLEncoder.encode(e.getValue(),StandardCharsets.UTF_8)).collect(java.util.stream.Collectors.joining("&"));
                String auth=Base64.getEncoder().encodeToString((sid+":"+p.getProperty("twilio.token")).getBytes(StandardCharsets.UTF_8));
                request=HttpRequest.newBuilder(URI.create("https://api.twilio.com/2010-04-01/Accounts/"+sid+"/Messages.json")).header("Authorization","Basic "+auth).header("Content-Type","application/x-www-form-urlencoded").timeout(Duration.ofSeconds(15)).POST(HttpRequest.BodyPublishers.ofString(encoded)).build();
            }
            var respuesta=HTTP.send(request,HttpResponse.BodyHandlers.discarding());
            estado(id,respuesta.statusCode()>=200&&respuesta.statusCode()<300?"ACEPTADO_PROVEEDOR":"ERROR","HTTP "+respuesta.statusCode());
        }catch(Exception e){estado(id,"REVISAR","No se confirmó el resultado. No se reintenta automáticamente para evitar duplicados.");}
    }
    public static String resumen()throws Exception {
        Properties p=config();List<String> estados=new ArrayList<>();var db=DatabaseConnection.getInstance();
        synchronized(db){try(var st=db.getConnection().prepareStatement("SELECT estado,COUNT(*) AS total FROM notificaciones_salida GROUP BY estado");var rs=st.executeQuery()){while(rs.next())estados.add("\""+Json.esc(rs.getString("estado"))+"\":"+rs.getInt("total"));}}
        return "{\"ok\":true,\"activo\":"+activo()+",\"correoConfigurado\":"+disponible(p,"correo")+",\"smsConfigurado\":"+disponible(p,"sms")+",\"whatsappConfigurado\":"+disponible(p,"whatsapp")+",\"estados\":{"+String.join(",",estados)+"}}";
    }
}
