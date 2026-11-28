package com.gamelab.patrones.estructural.facade;
import com.gamelab.patrones.creacional.abstractfactory.FabricaReporte;
import com.gamelab.patrones.creacional.builder.*;
import com.gamelab.patrones.creacional.singleton.DatabaseConnection;
import com.gamelab.patrones.estructural.adapter.FilaCatalogoAdapter;
import java.sql.SQLException;
import java.util.List;
/** Facade y director del Builder: una operación coordina consulta, adaptación y documento. */
public final class ReportesFacade {
 public record Reporte(String contenido,String tipo,String extension){}
 public Reporte catalogo(String formato) throws SQLException {
  var fabrica=FabricaReporte.para(formato);
  ReporteBuilder builder=new ReporteTextoBuilder(fabrica);
  builder.iniciar("GameLab — Reporte de catálogo",List.of("ID","Marca","Modelo","GPU","RAM (GB)","Precio referencial (USD)"));
  var adapter=new FilaCatalogoAdapter();var db=DatabaseConnection.getInstance();
  synchronized(db){try(var s=db.getConnection().prepareStatement("SELECT id,marca,modelo,gpu,ram,precio FROM laptops ORDER BY marca,modelo");var r=s.executeQuery()){while(r.next())builder.agregarFila(adapter.adaptar(r));}}
  return new Reporte(builder.finalizar(),fabrica.documento().tipo(),fabrica.documento().extension());
 }
}
