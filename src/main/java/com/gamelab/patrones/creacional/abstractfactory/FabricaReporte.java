package com.gamelab.patrones.creacional.abstractfactory;
import java.util.List;
/** Abstract Factory: crea la familia compatible de documento y filas HTML o CSV. */
public interface FabricaReporte {
 interface Documento { String inicio(String titulo); String fin(); String tipo(); String extension(); }
 interface Filas { String cabecera(List<String> c); String datos(List<String> c); }
 Documento documento();
 Filas filas();
 static FabricaReporte para(String formato) {
  return switch(formato){case "html" -> new ReporteHtml(); case "csv" -> new ReporteCsv(); default -> throw new IllegalArgumentException("Formato permitido: html o csv");};
 }
 static String escapar(String s){return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&#39;");}
}
