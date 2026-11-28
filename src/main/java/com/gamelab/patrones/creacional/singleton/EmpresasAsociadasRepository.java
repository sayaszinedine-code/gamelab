package com.gamelab.patrones.creacional.singleton;
import java.sql.*;
import java.util.*;
import java.util.stream.Collectors;
/** Registro independiente por empresa; RUC único evita reemplazos accidentales. */
public final class EmpresasAsociadasRepository {
 private static final EmpresasAsociadasRepository INSTANCE=new EmpresasAsociadasRepository();
 private EmpresasAsociadasRepository(){}
 public static EmpresasAsociadasRepository getInstance(){return INSTANCE;}
 public static Map<String,String> validar(Map<String,String> entrada){
  var d=EmpresaRepository.validar(entrada);
  if(!d.get("ruc").matches("[0-9]{11}"))throw new IllegalArgumentException("El RUC es obligatorio y debe contener 11 dígitos");
  if(d.get("razon").length()<2)throw new IllegalArgumentException("Completa la razón social");
  return d;
 }
 public List<Map<String,String>> listar()throws SQLException{
  var db=DatabaseConnection.getInstance();synchronized(db){
   try(var s=db.getConnection().prepareStatement("SELECT * FROM empresas_asociadas ORDER BY id DESC");var r=s.executeQuery()){
    var lista=new ArrayList<Map<String,String>>();while(r.next()){var d=new LinkedHashMap<String,String>();d.put("id",r.getString("id"));for(String campo:EmpresaRepository.CAMPOS)d.put(campo,r.getString(campo));lista.add(d);}return lista;
   }
  }
 }
 public Map<String,String> guardar(Long id,Map<String,String> entrada)throws SQLException{
  var d=validar(entrada);var campos=EmpresaRepository.CAMPOS;
  String sql=id==null ? "INSERT INTO empresas_asociadas ("+String.join(",",campos)+") VALUES ("+campos.stream().map(c->"?").collect(Collectors.joining(","))+")" : "UPDATE empresas_asociadas SET "+campos.stream().map(c->c+"=?").collect(Collectors.joining(","))+" WHERE id=?";
  var db=DatabaseConnection.getInstance();synchronized(db){try(var s=db.getConnection().prepareStatement(sql,Statement.RETURN_GENERATED_KEYS)){
   int i=1;for(String campo:campos)s.setString(i++,d.get(campo));if(id!=null)s.setLong(i,id);
   if(s.executeUpdate()==0){try(var existe=db.getConnection().prepareStatement("SELECT id FROM empresas_asociadas WHERE id=?")){existe.setLong(1,id);try(var r=existe.executeQuery()){if(!r.next())return null;}}}
   if(id==null){try(var r=s.getGeneratedKeys()){if(!r.next())throw new SQLException("No se generó ID");id=r.getLong(1);}}
   d.put("id",id.toString());return d;
  }}
 }
 public static String json(Map<String,String> d){if(d==null)return "null";return "{\"id\":\""+d.get("id")+"\","+EmpresaRepository.json(d).substring(1);}
}
