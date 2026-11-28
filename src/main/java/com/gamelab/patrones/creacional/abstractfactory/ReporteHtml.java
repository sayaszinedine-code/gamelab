package com.gamelab.patrones.creacional.abstractfactory;
import java.util.List;
import java.util.stream.Collectors;
public final class ReporteHtml implements FabricaReporte {
 public Documento documento(){return new Documento(){
  public String inicio(String t){return "<!doctype html><html lang='es'><meta charset='utf-8'><meta name='viewport' content='width=device-width'><title>Reporte de catálogo</title><style>body{font:16px system-ui;margin:40px;color:#222}table{border-collapse:collapse;width:100%}th,td{padding:12px;border:1px solid #ccc;text-align:left}th{background:#eee} @media print{body{margin:0}}</style><h1>"+FabricaReporte.escapar(t)+"</h1><p>Precios de referencia en USD. Este reporte muestra el catálogo; no representa ventas ni existencias.</p><table>";}
  public String fin(){return "</tbody></table></html>";} public String tipo(){return "text/html; charset=utf-8";}public String extension(){return "html";}
 };}
 public Filas filas(){return new Filas(){
  private String fila(List<String> c,String tag){return "<tr>"+c.stream().map(s->"<"+tag+">"+FabricaReporte.escapar(s)+"</"+tag+">").collect(Collectors.joining())+"</tr>";}
  public String cabecera(List<String> c){return "<thead>"+fila(c,"th")+"</thead><tbody>";}public String datos(List<String> c){return fila(c,"td");}
 };}
}
