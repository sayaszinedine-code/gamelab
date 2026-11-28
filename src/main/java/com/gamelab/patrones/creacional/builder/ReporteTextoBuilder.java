package com.gamelab.patrones.creacional.builder;
import com.gamelab.patrones.creacional.abstractfactory.FabricaReporte;
import java.util.List;
public final class ReporteTextoBuilder extends ReporteBuilder {
 private final FabricaReporte.Documento documento; private final FabricaReporte.Filas filas;
 private StringBuilder contenido; private boolean terminado;
 public ReporteTextoBuilder(FabricaReporte fabrica){documento=fabrica.documento();filas=fabrica.filas();}
 public void iniciar(String titulo,List<String> columnas){contenido=new StringBuilder(documento.inicio(titulo)).append(filas.cabecera(columnas));terminado=false;}
 private void comprobar(){if(contenido==null || terminado)throw new IllegalStateException("Inicia un reporte antes de construirlo");}
 public void agregarFila(List<String> valores){comprobar();contenido.append(filas.datos(valores));}
 public String finalizar(){comprobar();terminado=true;return contenido.append(documento.fin()).toString();}
}
