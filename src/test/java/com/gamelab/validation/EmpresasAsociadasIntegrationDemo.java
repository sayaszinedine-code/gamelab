package com.gamelab.validation;
import com.gamelab.patrones.creacional.singleton.*;
import java.util.*;
/** Prueba transaccional: se revierte todo al terminar. Requiere MySQL. */
public class EmpresasAsociadasIntegrationDemo {
 public static void main(String[]args)throws Exception{
  var c=DatabaseConnection.getInstance().getConnection();var repo=EmpresasAsociadasRepository.getInstance();c.setAutoCommit(false);
  try{
   var d=new HashMap<String,String>(Map.of("nombre","Empresa de prueba A","razon","Prueba SA","ruc","00000000001","ciudad","Lima","descripcion","Empresa ficticia para prueba de integración.","actividad","Venta y comparación de laptops","publico","Público general","modalidad","Tienda virtual","correo","test@example.com","telefono","900000000"));
   var a=repo.guardar(null,d);d.put("ruc","00000000002");d.put("nombre","Empresa de prueba B");var b=repo.guardar(null,d);
   if(a.get("id").equals(b.get("id")))throw new AssertionError("IDs separados");
   try{repo.guardar(null,d);throw new AssertionError("RUC duplicado admitido");}catch(java.sql.SQLIntegrityConstraintViolationException ok){}
   d.put("nombre","Empresa B editada");repo.guardar(Long.valueOf(b.get("id")),d);
   var lista=repo.listar();if(lista.stream().noneMatch(x->x.get("id").equals(a.get("id")) && x.get("nombre").equals(a.get("nombre"))))throw new AssertionError("Se modificó otra ficha");
   if(lista.stream().noneMatch(x->x.get("id").equals(b.get("id")) && x.get("nombre").equals("Empresa B editada")))throw new AssertionError("No se editó B");
   d.put("ruc","");try{repo.guardar(null,d);throw new AssertionError("RUC obligatorio");}catch(IllegalArgumentException ok){}
   System.out.println("OK: múltiples empresas, RUC único, edición independiente y RUC obligatorio. Transacción revertida.");
  }finally{c.rollback();c.setAutoCommit(true);}
 }
}
