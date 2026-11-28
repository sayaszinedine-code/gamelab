package com.gamelab.patrones;
import com.gamelab.model.Laptop;
import com.gamelab.patrones.creacional.builder.*;
import com.gamelab.patrones.creacional.prototype.PrototipoLaptop;
import com.gamelab.patrones.creacional.abstractfactory.FabricaReporte;
import com.gamelab.patrones.estructural.adapter.FilaCatalogoAdapter;
import java.util.*;
/** Pruebas sin MySQL: no alteran el catálogo ni envían notificaciones. */
public class PatronesRequeridosDemo {
 public static void main(String[] args)throws Exception{
  var original=LaptopBuilder.nueva().id("original").modelo("Equipo").precio(1234).destacado(true).gpu("GPU",12,130).build();
  var copia=new PrototipoLaptop(original).copiar("nuevo");
  if(copia==original || !copia.id().equals("nuevo") || copia.destacado() || !original.destacado())throw new AssertionError("Copia independiente");
  for(var c:Laptop.class.getRecordComponents())if(!Set.of("id","modelo","destacado").contains(c.getName()) && !Objects.equals(c.getAccessor().invoke(original),c.getAccessor().invoke(copia)))throw new AssertionError(c.getName());
  for(String formato:List.of("html","csv")){
   ReporteBuilder b=new ReporteTextoBuilder(FabricaReporte.para(formato));
   b.iniciar("Reporte",List.of("Modelo"));b.agregarFila(List.of("<script>alert(1)</script>"));b.agregarFila(List.of("=SUM(1,2)"));b.agregarFila(List.of("Modelo \"A\", nuevo"));String r=b.finalizar();
   if(formato.equals("html") && (r.contains("<script>") || !r.contains("&lt;script&gt;")))throw new AssertionError("Escape HTML");
   if(formato.equals("csv") && (!r.contains("'=SUM") || !r.contains("\"\"A\"\"")))throw new AssertionError("Escape CSV");
   try{b.agregarFila(List.of("tarde"));throw new AssertionError("Estado builder");}catch(IllegalStateException ok){}
  }
  try{FabricaReporte.para("exe");throw new AssertionError();}catch(IllegalArgumentException ok){}
  var meta=new javax.sql.rowset.RowSetMetaDataImpl();meta.setColumnCount(6);
  String[] nombres={"id","marca","modelo","gpu","ram","precio"};
  for(int i=0;i<6;i++){meta.setColumnName(i+1,nombres[i]);meta.setColumnType(i+1,i<4?java.sql.Types.VARCHAR:java.sql.Types.INTEGER);}
  var rows=javax.sql.rowset.RowSetProvider.newFactory().createCachedRowSet();rows.setMetaData(meta);rows.moveToInsertRow();
  for(int i=1;i<=4;i++)rows.updateString(i,"valor"+i);rows.updateInt(5,32);rows.updateInt(6,1999);rows.insertRow();rows.moveToCurrentRow();rows.beforeFirst();rows.next();
  if(!new FilaCatalogoAdapter().adaptar(rows).equals(List.of("valor1","valor2","valor3","valor4","32","1999")))throw new AssertionError("Adapter");
  System.out.println("OK: Prototype conserva componentes; Abstract Factory HTML/CSV; Builder por etapas; escape HTML/CSV; Adapter JDBC.");
 }
}
