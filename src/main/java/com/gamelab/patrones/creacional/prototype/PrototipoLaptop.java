package com.gamelab.patrones.creacional.prototype;
import com.gamelab.model.Laptop;
import com.gamelab.patrones.creacional.builder.LaptopBuilder;
/** Prototype: copia independiente de una configuración existente; no persiste el borrador. */
public record PrototipoLaptop(Laptop original) {
 public Laptop copiar(String nuevoId) {
  if(nuevoId==null || nuevoId.isBlank() || nuevoId.equals(original.id())) throw new IllegalArgumentException("La copia necesita un ID diferente");
  var l=original;
  return LaptopBuilder.nueva().id(nuevoId).marca(l.marca()).modelo(l.modelo()+" (copia)").serie(l.serie()).precio(l.precio())
   .cpu(l.cpu(),l.nucleos(),l.turbo(),l.npu()).gpu(l.gpu(),l.vram(),l.tgp()).memoria(l.ram(),l.ramTipo(),l.ssd())
   .pantalla(l.pantalla(),l.resolucion(),l.panel(),l.hz(),l.brillo()).chasis(l.peso(),l.grosor(),l.chasis(),l.color())
   .bateria(l.bateria()).so(l.so()).puertos(l.puertos()).refrigeracion(l.refrigeracion()).teclado(l.teclado()).wifi(l.wifi())
   .tema(l.temaA(),l.temaB()).destacado(false).lanzamiento(l.lanzamiento()).build();
 }
}
