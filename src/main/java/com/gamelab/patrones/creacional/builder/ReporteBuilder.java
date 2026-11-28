package com.gamelab.patrones.creacional.builder;
import java.util.List;
/** Abstract Builder: contrato de construcción por etapas independiente del formato. */
public abstract class ReporteBuilder {
 public abstract void iniciar(String titulo,List<String> columnas);
 public abstract void agregarFila(List<String> valores);
 public abstract String finalizar();
}
