package com.gamelab.server;

import com.gamelab.model.Json;
import com.gamelab.notificaciones.Notificaciones;
import com.gamelab.patrones.creacional.singleton.DatabaseConnection;
import com.gamelab.patrones.creacional.singleton.ClienteRepository;
import com.sun.net.httpserver.*;
import java.io.IOException;
import java.sql.*;
import java.util.Map;

/** Cada usuario solo puede leer y modificar sus propias preferencias. */
public final class PreferenciasHandler implements HttpHandler {
    public static void validarUbicacion(Map<String,String> datos) {
        String lat=datos.getOrDefault("latitud",""), lng=datos.getOrDefault("longitud","");
        if(lat.isEmpty() && lng.isEmpty()) return;
        try {
            double a=Double.parseDouble(lat), b=Double.parseDouble(lng);
            if(!Double.isFinite(a) || !Double.isFinite(b) || Math.abs(a)>90 || Math.abs(b)>180) throw new NumberFormatException();
        } catch(NumberFormatException e) { throw new IllegalArgumentException("Selecciona una ubicación válida en el mapa."); }
    }
    public static void validarTerminos(Map<String,String> datos) {
        if (!"true".equals(datos.get("aceptaTerminos")) || !"2".equals(datos.get("versionTerminos")))
            throw new IllegalArgumentException("Debes aceptar la versión actual de los términos y condiciones antes de guardar.");
    }
    public static void validar(Map<String,String> datos) {
        for (String campo : new String[]{"porCorreo", "porTelefono", "novedades", "ofertas"})
            if (!"true".equals(datos.get(campo)) && !"false".equals(datos.get(campo))) throw new IllegalArgumentException("Preferencia inválida: " + campo);
        if (!java.util.List.of("sms", "whatsapp").contains(datos.getOrDefault("canalTelefono", "sms"))) throw new IllegalArgumentException("Selecciona SMS o WhatsApp");
        String correo = datos.getOrDefault("correo", ""), telefono = datos.getOrDefault("telefono", "");
        if (!correo.isEmpty() && (correo.length() > 150 || !ClienteRepository.correoValido(correo))) throw new IllegalArgumentException("Escribe un correo válido, sin espacios");
        if (!telefono.isEmpty() && !telefono.matches("[0-9]{9}")) throw new IllegalArgumentException("El teléfono debe tener exactamente 9 dígitos");
        boolean activo = "true".equals(datos.get("porCorreo")) || "true".equals(datos.get("porTelefono"));
        if ("true".equals(datos.get("porCorreo")) && correo.isEmpty()) throw new IllegalArgumentException("Completa el correo para autorizar avisos por correo");
        if ("true".equals(datos.get("porTelefono")) && telefono.isEmpty()) throw new IllegalArgumentException("Completa el teléfono para autorizar avisos al teléfono");
        if (activo && !"true".equals(datos.get("novedades")) && !"true".equals(datos.get("ofertas"))) throw new IllegalArgumentException("Selecciona al menos un tipo de aviso");
    }
    @Override public void handle(HttpExchange ex) throws IOException {
        var sesion = Http.currentSession(ex).orElse(null);
        if (sesion == null) { Http.json(ex,401,Json.error("Debes iniciar sesión")); return; }
        if (!"USER".equals(sesion.user().role())) { Http.json(ex,403,Json.error("Esta sección es para clientes")); return; }
        if (ex.getRequestURI().getPath().equals("/api/preferencias/direccion")) { DireccionHandler.consultar(ex); return; }
        if (ex.getRequestURI().getPath().equals("/api/preferencias/dni")) { DniHandler.consultar(ex); return; }
        if (!ex.getRequestURI().getPath().equals("/api/preferencias")) { Http.json(ex,404,Json.error("Ruta no encontrada")); return; }
        try {
            String usuario = sesion.user().username();
            var db = DatabaseConnection.getInstance();
            if (ex.getRequestMethod().equals("GET")) {
                String ficha = "null";
                String correoCuenta = ",\"correoCuenta\":\"" + Json.esc(com.gamelab.patrones.creacional.singleton.UserRepository.getInstance().correoDe(usuario)) + "\"";
                synchronized (db) {
                    try (var st=db.getConnection().prepareStatement("SELECT c.*,u.latitud,u.longitud FROM clientes c JOIN cliente_cuentas v ON v.cliente_id=c.id LEFT JOIN ubicaciones_clientes u ON u.cliente_id=c.id WHERE v.usuario=?")) {
                        st.setString(1,usuario);
                        try(var rs=st.executeQuery()) { if(rs.next()) {
                            var campos=new java.util.LinkedHashMap<String,String>();
                            for(String campo:ClienteRepository.CAMPOS) campos.put(campo,rs.getString(campo));
                            for(String campo:java.util.List.of("latitud","longitud")) campos.put(campo,rs.getString(campo));
                            ficha=ClienteRepository.json(campos);
                        }}
                    }
                }
                synchronized (db) {
                    try (var st = db.getConnection().prepareStatement("SELECT * FROM preferencias_clientes WHERE usuario=?")) {
                        st.setString(1,usuario);
                        try (var rs=st.executeQuery()) {
                            if (!rs.next()) { Http.json(ex,200,"{\"ok\":true,\"envioActivo\":"+Notificaciones.activo()+correoCuenta+",\"cliente\":"+ficha+",\"preferencias\":null}"); return; }
                            Http.json(ex,200,"{\"ok\":true,\"envioActivo\":"+Notificaciones.activo()+correoCuenta+",\"cliente\":"+ficha+",\"preferencias\":{\"canalTelefono\":\""+Json.esc(rs.getString("canal_telefono"))+"\",\"correo\":\""+Json.esc(rs.getString("correo"))+"\",\"telefono\":\""+Json.esc(rs.getString("telefono"))+"\",\"porCorreo\":"+rs.getBoolean("por_correo")+",\"porTelefono\":"+rs.getBoolean("por_telefono")+",\"novedades\":"+rs.getBoolean("novedades")+",\"ofertas\":"+rs.getBoolean("ofertas")+"}}");
                        }
                    }
                }
            } else if (ex.getRequestMethod().equals("PUT")) {
                var datos=Http.readForm(ex); validarTerminos(datos); validarUbicacion(datos); validar(datos);
                var ficha=ClienteRepository.validar(datos);
                synchronized (db) {
                    Connection conexion = db.getConnection();
                    boolean autoCommit = conexion.getAutoCommit();
                    conexion.setAutoCommit(false);
                    try {
                        ClienteRepository.getInstance().guardarDeCuenta(conexion,usuario,ficha);
                    try (var st=conexion.prepareStatement("INSERT INTO preferencias_clientes (usuario,correo,telefono,por_correo,por_telefono,novedades,ofertas,canal_telefono) VALUES (?,?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE correo=?,telefono=?,por_correo=?,por_telefono=?,novedades=?,ofertas=?,canal_telefono=?,actualizado=CURRENT_TIMESTAMP")) {
                        st.setString(1,usuario);
                        int i=2;
                        for (int copia=0;copia<2;copia++) {
                            st.setString(i++,datos.getOrDefault("correo","")); st.setString(i++,datos.getOrDefault("telefono",""));
                            for (String campo:new String[]{"porCorreo","porTelefono","novedades","ofertas"}) st.setBoolean(i++,Boolean.parseBoolean(datos.get(campo)));
                            st.setString(i++,datos.getOrDefault("canalTelefono","sms"));
                        }
                        st.executeUpdate();
                    }
                        // El correo de la ficha pasa a ser el de la cuenta: ahí llega el código de desbloqueo.
                        if (!datos.getOrDefault("correo","").isEmpty()) {
                            try (var st=conexion.prepareStatement("UPDATE usuarios SET correo=? WHERE usuario=?")) {
                                st.setString(1,datos.get("correo")); st.setString(2,usuario); st.executeUpdate();
                            }
                        }
                        try (var st=conexion.prepareStatement("INSERT INTO aceptaciones_terminos (usuario,version) VALUES (?,?) ON DUPLICATE KEY UPDATE aceptado=CURRENT_TIMESTAMP")) {
                            st.setString(1,usuario); st.setString(2,"2"); st.executeUpdate();
                        }
                        if (datos.containsKey("latitud") || datos.containsKey("longitud")) {
                            if (datos.getOrDefault("latitud", "").isEmpty()) {
                                try(var st=conexion.prepareStatement("DELETE u FROM ubicaciones_clientes u JOIN cliente_cuentas v ON v.cliente_id=u.cliente_id WHERE v.usuario=?")) { st.setString(1,usuario); st.executeUpdate(); }
                            } else {
                                try(var st=conexion.prepareStatement("INSERT INTO ubicaciones_clientes (cliente_id,latitud,longitud) SELECT cliente_id,?,? FROM cliente_cuentas WHERE usuario=? ON DUPLICATE KEY UPDATE latitud=VALUES(latitud),longitud=VALUES(longitud)")) {
                                    st.setDouble(1,Double.parseDouble(datos.get("latitud"))); st.setDouble(2,Double.parseDouble(datos.get("longitud"))); st.setString(3,usuario); st.executeUpdate();
                                }
                            }
                        }
                        conexion.commit();
                    } catch (SQLException | RuntimeException e) { conexion.rollback(); throw e; }
                    finally { conexion.setAutoCommit(autoCommit); }
                }
                Http.json(ex,200,"{\"ok\":true}");
            } else { ex.getResponseHeaders().set("Allow","GET, PUT"); Http.json(ex,405,Json.error("Método no permitido")); }
        } catch (SQLIntegrityConstraintViolationException e) { Http.json(ex,409,Json.error("Ese DNI ya tiene una ficha. Contacta al administrador para revisar el registro; no se modificaron datos.")); }
        catch (IllegalArgumentException e) { Http.json(ex,400,Json.error(e.getMessage())); }
        catch (SQLException | IllegalStateException e) { Http.json(ex,500,Json.error("No se pudieron guardar o recuperar tus preferencias. Intenta nuevamente.")); }
    }
}
