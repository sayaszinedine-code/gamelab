package com.gamelab.validation;
import com.gamelab.tienda.TiendaRepository;
import com.gamelab.patrones.creacional.singleton.DatabaseConnection;
import java.util.*;
import java.sql.*;
import java.util.concurrent.*;

/** Fixtures exclusivos. Limpieza limitada a identificadores aleatorios creados por esta prueba. */
public class TiendaIntegrationDemo {
 static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
 static void sql(Connection c,String q,Object...a)throws Exception{try(var s=c.prepareStatement(q)){for(int i=0;i<a.length;i++)s.setObject(i+1,a[i]);s.executeUpdate();}}
 static Map<String,String> form(){var m=new HashMap<>(Map.of("nombre","Cliente Prueba","correo","prueba@example.test","telefono","900000000","envio","LIMA","direccion","Direccion de prueba 123","metodo","YAPE","clave",UUID.randomUUID().toString(),"billeteraCelular","987654321"));m.putAll(Map.of("departamento","Lima","provincia","Lima","distrito","Miraflores"));return m;}
 static Map<String,String> yape(){var f=form();f.put("billeteraCodigo","123456");return f;}
 /** Transferencia: pago simulado que se aprueba o rechaza con pagar(), sirva o no el cobro real de Yape. */
 static Map<String,String> simulado(){var f=form();f.put("metodo","TRANSFERENCIA");f.put("transferenciaBanco","BCP");f.put("transferenciaOperacion","123456");return f;}
 /** Número de operación de Yape único por prueba (un voucher no puede pagar dos pedidos). */
 static String operacion(){return String.valueOf(100000000000L+(long)(Math.random()*899999999999L));}
 public static void main(String[]args)throws Exception{
  System.setProperty("gamelab.pagosPrueba","true");// esta demo recorre los pagos simulados (exposición)
  var db=DatabaseConnection.getInstance();var c=db.getConnection();var r=TiendaRepository.getInstance();String suffix=UUID.randomUUID().toString().substring(0,8),a="test_"+suffix,b="testb_"+suffix,id="test-shop-"+suffix;
  try{
   for(String u:List.of(a,b))sql(c,"INSERT INTO usuarios(usuario,nombre,rol,password_hash) VALUES(?,?,'USER',?)",u,"Prueba temporal","0".repeat(64));
   var columns=new ArrayList<String>();try(var s=c.createStatement();var rs=s.executeQuery("SELECT * FROM laptops LIMIT 1")){check(rs.next(),"Se necesita catálogo");var meta=rs.getMetaData();for(int i=1;i<=meta.getColumnCount();i++)columns.add(meta.getColumnName(i));}
   sql(c,"INSERT INTO laptops ("+String.join(",",columns)+") SELECT "+columns.stream().map(k->k.equals("id")?"?":k).collect(java.util.stream.Collectors.joining(","))+" FROM laptops LIMIT 1",id);
   r.stock(id,2);r.cantidad(a,id,2);var f=simulado();f.put("total","0.01");String order=r.crear(a,f);check(order.equals(r.crear(a,f)),"Pedido idempotente");check(r.carrito(a).isEmpty(),"Carrito vaciado");check(r.detalle(order,a,false).contains("PENDIENTE"),"Persistencia");
   var saved=r.pedidos(a,false).get(0);java.math.BigDecimal sub=new java.math.BigDecimal(saved.get("subtotal")),envio=new java.math.BigDecimal(saved.get("envio"));check(envio.compareTo(sub.compareTo(new java.math.BigDecimal("1500"))>=0?java.math.BigDecimal.ZERO:new java.math.BigDecimal("6.00"))==0&&new java.math.BigDecimal(saved.get("total")).compareTo(sub.add(envio))==0,"Total y envío calculados en servidor");check(saved.get("numero").matches("GL-[0-9]{6}")&&"LIMA".equals(saved.get("envio_tipo"))&&saved.get("entrega_hasta")!=null,"Número de pedido y fecha estimada");
   try{r.detalle(order,b,false);throw new AssertionError("Acceso ajeno permitido");}catch(SecurityException expected){}
   try{r.estado(order,b,false,Map.of("estado","ENVIADO"));throw new AssertionError("Cambio ajeno permitido");}catch(SecurityException expected){}
   r.pagar(order,a,false);check(r.pedidos(a,false).get(0).get("estado").equals("PENDIENTE"),"Rechazo no paga");r.pagar(order,a,true);
   try{r.estado(order,a,false,Map.of("estado","PREPARANDO"));throw new AssertionError("Cliente puede despachar");}catch(SecurityException expected){}
   r.estado(order,a,true,Map.of("estado","PREPARANDO"));
   try{r.estado(order,a,true,Map.of("estado","ENVIADO"));throw new AssertionError("Envío sin guía");}catch(IllegalArgumentException expected){}
   r.estado(order,a,true,Map.of("estado","ENVIADO","transportista","Prueba","seguimiento","TEST-123"));r.estado(order,a,true,Map.of("estado","ENTREGADO"));
   // Dos clientes intentan comprar la última unidad. Solo uno puede reservarla.
   r.stock(id,1);r.cantidad(a,id,1);r.cantidad(b,id,1);var pool=Executors.newFixedThreadPool(2);
   try{var results=pool.invokeAll(List.of(()->{try{return r.crear(a,simulado());}catch(IllegalArgumentException e){return "sin stock";}},()->{try{return r.crear(b,simulado());}catch(IllegalArgumentException e){return "sin stock";}}));int winners=0;for(var result:results)if(!result.get().equals("sin stock"))winners++;check(winners==1,"No debe sobrevendirse");}finally{pool.shutdown();}
   for(String u:List.of(a,b))for(var p:r.pedidos(u,false))if(p.get("estado").equals("PENDIENTE")){r.estado(p.get("id"),u,false,Map.of("estado","CANCELADO"));try{r.estado(p.get("id"),u,false,Map.of("estado","CANCELADO"));throw new AssertionError("Doble restitución");}catch(SecurityException|IllegalArgumentException expected){}}
   check(r.catalogo().stream().filter(p->p.get("id").equals(id)).findFirst().get().get("stock").equals("1"),"Cancelar restituye stock una vez");
   var bad=simulado();bad.put("telefono","123");try{TiendaRepository.validar(bad);throw new AssertionError("Teléfono inválido aceptado");}catch(IllegalArgumentException expected){}
   // Tarjeta: solo se guardan marca, tipo y últimos 4 dígitos.
   r.stock(id,2);r.cantidad(a,id,1);var t=form();t.put("metodo","TARJETA");t.put("tarjetaTipo","DEBITO");t.put("tarjetaTitular","Cliente Prueba");t.put("tarjetaNumero","4242 4242 4242 4242");t.put("tarjetaVencimiento","12/40");t.put("tarjetaCvv","987");String conTarjeta=r.crear(a,t);String ticket=r.detalle(conTarjeta,a,false);check(ticket.contains("Visa débito •••• 4242")&&!ticket.contains("42424242"),"Solo últimos 4 dígitos en el ticket");
   t.put("tarjetaNumero","4242424242424241");try{TiendaRepository.validar(t);throw new AssertionError("Tarjeta inválida aceptada");}catch(IllegalArgumentException expected){}
   // Efectivo: se confirma sin cobrar y queda cobrado al entregar.
   r.cantidad(a,id,1);var ef=form();ef.put("metodo","EFECTIVO");ef.put("envio","RECOJO");String efectivo=r.crear(a,ef);try{r.pagar(efectivo,a,false);throw new AssertionError("Efectivo rechazado");}catch(IllegalArgumentException expected){}r.pagar(efectivo,a,true);r.estado(efectivo,a,true,Map.of("estado","PREPARANDO"));r.estado(efectivo,a,true,Map.of("estado","LISTO_RECOJO"));check(r.detalle(efectivo,a,false).contains("CONTRA_ENTREGA"),"Efectivo aún sin cobrar");r.estado(efectivo,a,true,Map.of("estado","ENTREGADO"));check(r.detalle(efectivo,a,false).contains("COBRADO_PRUEBA"),"Efectivo cobrado al entregar");
   // Yape/Plin: con el cobro real activo, el cliente manda su número de operación y el pedido queda POR_VERIFICAR.
   if(com.gamelab.tienda.CobroYape.getInstance().activo()){
    r.stock(id,3);r.cantidad(a,id,1);try{r.crear(a,yape());throw new AssertionError("Yape sin número de operación aceptado");}catch(IllegalArgumentException expected){check(expected.getMessage().contains("número de operación"),"Pide el número de operación");}
    var y=yape();String op=operacion();y.put("billeteraOperacion",op);String conYape=r.crear(a,y);check(r.detalle(conYape,a,false).contains("POR_VERIFICAR"),"Yape real queda por verificar");
    try{r.pagar(conYape,a,true);throw new AssertionError("El cliente aprobó su propio Yape");}catch(IllegalArgumentException expected){}
    try{r.estado(conYape,a,false,Map.of("estado","CANCELADO"));throw new AssertionError("Cliente canceló un pago en verificación");}catch(IllegalArgumentException expected){}
    r.cantidad(b,id,1);var repetido=yape();repetido.put("billeteraOperacion",op);try{r.crear(b,repetido);throw new AssertionError("Voucher reutilizado");}catch(IllegalArgumentException expected){check(expected.getMessage().contains("ya se usó"),"Un voucher no paga dos pedidos");}
    r.cantidad(b,id,0);
   }else{
    r.cantidad(a,id,1);String simuladoYape=r.crear(a,yape());r.pagar(simuladoYape,a,true);check(!r.detalle(simuladoYape,a,false).contains("POR_VERIFICAR"),"Yape simulado se aprueba con código");
   }
   System.out.println("OK: persistencia, importes, idempotencia, aislamiento, stock concurrente, cancelación, pago y envío.");
  }finally{
   for(String u:List.of(a,b)){
    sql(c,"DELETE y FROM tienda_pagos_yape y JOIN tienda_pedidos p ON y.pedido_id=p.id WHERE p.usuario=?",u);
    sql(c,"DELETE e FROM tienda_eventos e JOIN tienda_pedidos p ON e.pedido_id=p.id WHERE p.usuario=?",u);
    sql(c,"DELETE l FROM tienda_lineas l JOIN tienda_pedidos p ON l.pedido_id=p.id WHERE p.usuario=?",u);
    sql(c,"DELETE FROM tienda_pedidos WHERE usuario=?",u);sql(c,"DELETE FROM tienda_carrito WHERE usuario=?",u);sql(c,"DELETE FROM usuarios WHERE usuario=?",u);
   }sql(c,"DELETE FROM tienda_stock WHERE laptop_id=?",id);sql(c,"DELETE FROM laptops WHERE id=?",id);
  }
 }
}
