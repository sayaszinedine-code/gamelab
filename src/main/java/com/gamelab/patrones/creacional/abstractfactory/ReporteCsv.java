package com.gamelab.patrones.creacional.abstractfactory;
import java.util.List;
import java.util.stream.Collectors;
public final class ReporteCsv implements FabricaReporte {
 public Documento documento(){return new Documento(){
  public String inicio(String t){return "\ufeff";}public String fin(){return "";}public String tipo(){return "text/csv; charset=utf-8";}public String extension(){return "csv";}
 };}
 public Filas filas(){return new Filas(){
  public String cabecera(List<String> c){return datos(c);}public String datos(List<String> c){return c.stream().map(s->{String v=s; if(v.stripLeading().matches("^[=+@-].*") || v.startsWith("\t") || v.startsWith("\r") || v.startsWith("\n"))v="'"+v;return "\""+v.replace("\"","\"\"")+"\"";}).collect(Collectors.joining(","))+"\r\n";}
 };}
}
