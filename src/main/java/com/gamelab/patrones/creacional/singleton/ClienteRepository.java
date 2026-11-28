package com.gamelab.patrones.creacional.singleton;

import com.gamelab.model.Json;
import java.sql.*;
import java.util.*;
import java.util.stream.Collectors;

/** Fichas de clientes, vinculadas opcionalmente a una cuenta autenticada. */
public final class  ClienteRepository {
    private ClienteRepository() {}
    private static final ClienteRepository INSTANCE = new ClienteRepository();
    public static ClienteRepository getInstance() { return INSTANCE; }
    public static final List<String> CAMPOS = List.of("dni", "nombres", "apellidos", "correo", "telefono", "direccion");
    public static Map<String,String> validar(Map<String,String> entrada) {
        Map<String,String> datos = new LinkedHashMap<>();
        int[] limites = {8,80,100,150,9,200};
        for(int i=0;i<CAMPOS.size();i++) {
            String campo=CAMPOS.get(i), valor=entrada.getOrDefault(campo, "");
            if (!List.of("dni", "correo", "telefono").contains(campo)) valor = valor.strip();
            if(valor.length()>limites[i]) throw new IllegalArgumentException("El campo " + campo + " es demasiado largo");
            datos.put(campo,valor);
        }
        if(!datos.get("dni").matches("[0-9]{8}")) throw new IllegalArgumentException("El DNI debe tener 8 dígitos");
        for(String campo:List.of("nombres","apellidos"))
            if(datos.get(campo).length()<2 || !datos.get(campo).matches("[\\p{L}\\p{M}]+(?:[ '\u2019-][\\p{L}\\p{M}]+)*")) throw new IllegalArgumentException("Revisa " + campo + ": usa letras y separadores de nombres");
        if (!correoValido(datos.get("correo"))) throw new IllegalArgumentException("El correo debe tener usuario@dominio.ext, sin espacios ni puntos consecutivos");
        if (!datos.get("telefono").matches("[0-9]{9}")) throw new IllegalArgumentException("El teléfono debe tener exactamente 9 dígitos, sin espacios, letras ni prefijo +51");
        return datos;
    }
    public static boolean correoValido(String correo) {
        String[] partes = correo.split("@", -1);
        if (partes.length != 2 || partes[0].length() > 64
            || !partes[0].matches("[A-Za-z0-9!#$%&'*+/=?^_`{|}~.-]+")
            || partes[0].startsWith(".") || partes[0].endsWith(".") || partes[0].contains("..")) return false;
        String[] dominio = partes[1].split("\\.", -1);
        if (dominio.length < 2) return false;
        for (String etiqueta : dominio)
            if (!etiqueta.matches("[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?")) return false;
        return dominio[dominio.length - 1].matches("[A-Za-z]{2,63}");
    }
    public List<Map<String,String>> listar() throws SQLException {
        var db=DatabaseConnection.getInstance();
        synchronized(db) {
            try(var st=db.getConnection().prepareStatement("SELECT c.*,v.usuario,u.latitud,u.longitud FROM clientes c LEFT JOIN cliente_cuentas v ON v.cliente_id=c.id LEFT JOIN ubicaciones_clientes u ON u.cliente_id=c.id ORDER BY c.id DESC");var rs=st.executeQuery()) {
                List<Map<String,String>> lista=new ArrayList<>();
                while(rs.next()) {Map<String,String> d=new LinkedHashMap<>();d.put("id",rs.getString("id"));d.put("usuario",rs.getString("usuario"));for(String c:CAMPOS)d.put(c,rs.getString(c));for(String campo:List.of("latitud","longitud"))d.put(campo,rs.getString(campo));lista.add(d);}
                return lista;
            }
        }
    }
    /** Se llama dentro de la transacción de preferencias; nunca enlaza una ficha ajena por DNI. */
    public void guardarDeCuenta(Connection conexion, String usuario, Map<String,String> datos) throws SQLException {
        Long id=null;
        try(var st=conexion.prepareStatement("SELECT cliente_id FROM cliente_cuentas WHERE usuario=? FOR UPDATE")) {
            st.setString(1,usuario);try(var rs=st.executeQuery()){if(rs.next())id=rs.getLong(1);}
        }
        if(id==null) {
            try(var st=conexion.prepareStatement("INSERT INTO clientes (dni,nombres,apellidos,correo,telefono,direccion) VALUES (?,?,?,?,?,?)",Statement.RETURN_GENERATED_KEYS)) {
                int i=1;for(String c:CAMPOS)st.setString(i++,datos.get(c));st.executeUpdate();
                try(var rs=st.getGeneratedKeys()){if(!rs.next())throw new SQLException("No se generó el cliente");id=rs.getLong(1);}
            }
            try(var st=conexion.prepareStatement("INSERT INTO cliente_cuentas (usuario,cliente_id) VALUES (?,?)")){st.setString(1,usuario);st.setLong(2,id);st.executeUpdate();}
        } else {
            try(var st=conexion.prepareStatement("UPDATE clientes SET dni=?,nombres=?,apellidos=?,correo=?,telefono=?,direccion=? WHERE id=?")){
                int i=1;for(String c:CAMPOS)st.setString(i++,datos.get(c));st.setLong(i,id);st.executeUpdate();
            }
        }
    }
    /**
     * Ficha que nace con el registro web, para que el cliente aparezca en los paneles del
     * admin y del vendedor. Usa el DNI ya verificado; teléfono y dirección quedan vacíos
     * hasta que el cliente los complete en «Mis avisos». Si el mostrador ya había creado
     * una ficha con ese DNI y sin cuenta, se enlaza esa en lugar de duplicarla.
     */
    public void crearDeRegistro(String usuario,String dni,String nombres,String apellidos,String correo) throws SQLException {
        var db=DatabaseConnection.getInstance();
        synchronized(db) {
            Connection c=db.getConnection();boolean auto=c.getAutoCommit();c.setAutoCommit(false);
            try {
                Long id=null;boolean enlazada=false;
                try(var st=c.prepareStatement("SELECT c.id,v.usuario FROM clientes c LEFT JOIN cliente_cuentas v ON v.cliente_id=c.id WHERE c.dni=? FOR UPDATE")) {
                    st.setString(1,dni);try(var rs=st.executeQuery()){if(rs.next()){id=rs.getLong(1);enlazada=rs.getString(2)!=null;}}
                }
                if(id==null) {
                    try(var st=c.prepareStatement("INSERT INTO clientes (dni,nombres,apellidos,correo,telefono,direccion) VALUES (?,?,?,?,'','')",Statement.RETURN_GENERATED_KEYS)) {
                        st.setString(1,dni);st.setString(2,recortar(nombres,80));st.setString(3,recortar(apellidos,100));st.setString(4,recortar(correo,150));st.executeUpdate();
                        try(var rs=st.getGeneratedKeys()){if(!rs.next())throw new SQLException("No se generó el cliente");id=rs.getLong(1);}
                    }
                }
                if(!enlazada) try(var st=c.prepareStatement("INSERT INTO cliente_cuentas (usuario,cliente_id) VALUES (?,?)")){st.setString(1,usuario);st.setLong(2,id);st.executeUpdate();}
                c.commit();
            }catch(SQLException | RuntimeException e){c.rollback();throw e;}finally{c.setAutoCommit(auto);}
        }
    }
    private static String recortar(String s,int max){String t=s==null?"":s.strip();return t.length()>max?t.substring(0,max):t;}
    public boolean guardar(Long id,Map<String,String> entrada) throws SQLException {
        var datos=validar(entrada);var db=DatabaseConnection.getInstance();
        String sql=id==null ? "INSERT INTO clientes (dni,nombres,apellidos,correo,telefono,direccion) VALUES (?,?,?,?,?,?)" : "UPDATE clientes SET dni=?,nombres=?,apellidos=?,correo=?,telefono=?,direccion=? WHERE id=?";
        synchronized(db) {
            Connection c=db.getConnection();boolean auto=c.getAutoCommit();c.setAutoCommit(false);
            try {
                boolean actualizado;
                try(var st=c.prepareStatement(sql)) {
                    int i=1;for(String campo:CAMPOS)st.setString(i++,datos.get(campo));if(id!=null)st.setLong(i,id);
                    actualizado=st.executeUpdate()>0;
                }
                if(id!=null && actualizado) {
                    try(var st=c.prepareStatement("UPDATE preferencias_clientes p JOIN cliente_cuentas v ON p.usuario=v.usuario SET p.correo=?,p.telefono=?,p.actualizado=CURRENT_TIMESTAMP WHERE v.cliente_id=?")) {
                        st.setString(1,datos.get("correo"));st.setString(2,datos.get("telefono"));st.setLong(3,id);st.executeUpdate();
                    }
                }
                c.commit();return actualizado;
            }catch(SQLException | RuntimeException e){c.rollback();throw e;}finally{c.setAutoCommit(auto);}
        }
    }
    public boolean eliminar(long id) throws SQLException {
        var db=DatabaseConnection.getInstance();synchronized(db) {
            Connection c=db.getConnection();boolean auto=c.getAutoCommit();c.setAutoCommit(false);
            try {
                String usuario=null;
                try(var st=c.prepareStatement("SELECT usuario FROM cliente_cuentas WHERE cliente_id=? FOR UPDATE")) {
                    st.setLong(1,id);try(var rs=st.executeQuery()){if(rs.next())usuario=rs.getString(1);}
                }
                if(usuario!=null) {
                    String rol=null;
                    try(var st=c.prepareStatement("SELECT rol FROM usuarios WHERE usuario=? FOR UPDATE")) {
                        st.setString(1,usuario);try(var rs=st.executeQuery()){if(rs.next())rol=rs.getString(1);}
                    }
                    if(rol!=null&&!"USER".equals(rol)) throw new IllegalArgumentException("No se puede eliminar una cuenta de personal (administrador o vendedor) desde Clientes.");

                    // Los pedidos pendientes reservan existencias. Devuélvelas antes de eliminar
                    // las líneas y los pedidos junto con el resto de los datos de la cuenta.
                    try(var st=c.prepareStatement("SELECT li.laptop_id,li.cantidad FROM tienda_lineas li JOIN tienda_pedidos p ON p.id=li.pedido_id WHERE p.usuario=? AND p.estado='PENDIENTE' FOR UPDATE")) {
                        st.setString(1,usuario);try(var rs=st.executeQuery()) {
                            while(rs.next()) try(var stock=c.prepareStatement("UPDATE tienda_stock SET unidades=unidades+? WHERE laptop_id=?")) {
                                stock.setInt(1,rs.getInt("cantidad"));stock.setString(2,rs.getString("laptop_id"));stock.executeUpdate();
                            }
                        }
                    }
                    try(var st=c.prepareStatement("DELETE e FROM tienda_eventos e JOIN tienda_pedidos p ON p.id=e.pedido_id WHERE p.usuario=?")){st.setString(1,usuario);st.executeUpdate();}
                    try(var st=c.prepareStatement("DELETE li FROM tienda_lineas li JOIN tienda_pedidos p ON p.id=li.pedido_id WHERE p.usuario=?")){st.setString(1,usuario);st.executeUpdate();}
                    for(String tabla:List.of("tienda_pedidos","tienda_carrito","aceptaciones_terminos")) {
                        try(var st=c.prepareStatement("DELETE FROM "+tabla+" WHERE usuario=?")){st.setString(1,usuario);st.executeUpdate();}
                    }
                    // ON DELETE CASCADE elimina vinculación, preferencias y notificaciones.
                    try(var st=c.prepareStatement("DELETE FROM usuarios WHERE usuario=? AND rol='USER'")) {
                        st.setString(1,usuario);
                        if(st.executeUpdate()!=1) throw new SQLException("No se pudo eliminar la cuenta de cliente vinculada.");
                    }
                }
                boolean eliminado;
                try(var st=c.prepareStatement("DELETE FROM clientes WHERE id=?")){st.setLong(1,id);eliminado=st.executeUpdate()>0;}
                c.commit();return eliminado;
            }catch(SQLException | RuntimeException e){c.rollback();throw e;}finally{c.setAutoCommit(auto);}
        }
    }
    public static String json(Map<String,String> datos) {
        return "{"+datos.entrySet().stream().map(e->"\""+Json.esc(e.getKey())+"\":\""+Json.esc(e.getValue())+"\"").collect(Collectors.joining(","))+"}";
    }
}
