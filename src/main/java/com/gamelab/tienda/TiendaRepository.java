package com.gamelab.tienda;

import com.gamelab.patrones.creacional.singleton.DatabaseConnection;
import com.gamelab.model.Json;
import com.gamelab.patrones.comportamiento.command.*;
import com.gamelab.patrones.comportamiento.memento.*;
import com.gamelab.patrones.comportamiento.observer.*;
import com.gamelab.patrones.comportamiento.state.PedidoTienda;
import com.gamelab.patrones.comportamiento.strategy.MetodosPago;
import java.sql.*;
import java.util.*;
import java.math.BigDecimal;
import java.util.stream.Collectors;

/** Precios y permisos se resuelven en el servidor. Todas las mutaciones son transaccionales. */
public final class TiendaRepository {
 private static final TiendaRepository INSTANCE=new TiendaRepository();
 public static TiendaRepository getInstance(){return INSTANCE;}
 private TiendaRepository(){}
 // Paquete: VentasRepository (ventas del personal) reutiliza la transacción, las consultas y el STATE.
 @FunctionalInterface interface Trabajo<T>{T ejecutar(Connection c)throws SQLException;}
 <T>T transaccion(Trabajo<T> t)throws SQLException{
  var db=DatabaseConnection.getInstance();synchronized(db){var c=db.getConnection();boolean auto=c.getAutoCommit();c.setAutoCommit(false);
   try{T r=t.ejecutar(c);c.commit();return r;}catch(SQLException|RuntimeException e){c.rollback();throw e;}finally{c.setAutoCommit(auto);}
  }
 }
 static List<Map<String,String>> filas(Connection c,String sql,Object...args)throws SQLException{
  try(var s=c.prepareStatement(sql)){for(int i=0;i<args.length;i++)s.setObject(i+1,args[i]);try(var r=s.executeQuery()){
   var out=new ArrayList<Map<String,String>>();var m=r.getMetaData();while(r.next()){var row=new LinkedHashMap<String,String>();for(int i=1;i<=m.getColumnCount();i++)row.put(m.getColumnLabel(i),r.getString(i));out.add(row);}return out;
  }}
 }
 static int ejecutar(Connection c,String sql,Object...args)throws SQLException{try(var s=c.prepareStatement(sql)){for(int i=0;i<args.length;i++)s.setObject(i+1,args[i]);return s.executeUpdate();}}
 public static String json(Map<String,String> d){return d.entrySet().stream().map(e->"\""+Json.esc(e.getKey())+"\":\""+Json.esc(e.getValue())+"\"").collect(Collectors.joining(",","{","}"));}
 public static String json(List<Map<String,String>> d){return d.stream().map(TiendaRepository::json).collect(Collectors.joining(",","[","]"));}
 // Campanas.aplicar: precio = el de la campaña vigente (Black Friday) y precio_lista = el del catálogo.
 public List<Map<String,String>> catalogo()throws SQLException{return transaccion(c->{var l=filas(c,"SELECT l.id,l.marca,l.modelo,l.precio,"+Campanas.COLUMNAS+",COALESCE(s.unidades,0) stock FROM laptops l LEFT JOIN tienda_stock s ON s.laptop_id=l.id ORDER BY l.marca,l.modelo");Campanas.aplicar(c,l);for(var f:l){f.remove("gpu");f.remove("peso");f.remove("ram");f.remove("regla_id");}return l;});}
 private List<Map<String,String>> carrito(Connection c,String u)throws SQLException{var l=filas(c,"SELECT l.id,l.modelo,l.precio,"+Campanas.COLUMNAS+",t.cantidad,COALESCE(s.unidades,0) stock FROM tienda_carrito t JOIN laptops l ON t.laptop_id=l.id LEFT JOIN tienda_stock s ON s.laptop_id=l.id WHERE t.usuario=? ORDER BY l.id",u);Campanas.aplicar(c,l);return l;}
 public List<Map<String,String>> carrito(String u)throws SQLException{return transaccion(c->carrito(c,u));}
 public void cantidad(String u,String id,int n)throws SQLException{
  if(n<0||n>10)throw new IllegalArgumentException("Elige entre 1 y 10 unidades por equipo");
  transaccion(c->{filas(c,"SELECT usuario FROM usuarios WHERE usuario=? FOR UPDATE",u);if(n==0){ejecutar(c,"DELETE FROM tienda_carrito WHERE usuario=? AND laptop_id=?",u,id);return null;}
   var items=filas(c,"SELECT l.id,COALESCE(s.unidades,0) stock FROM laptops l LEFT JOIN tienda_stock s ON s.laptop_id=l.id WHERE l.id=?",id);
   if(items.isEmpty()||Integer.parseInt(items.get(0).get("stock"))<n)throw new IllegalArgumentException("No hay suficientes unidades disponibles");
   ejecutar(c,"INSERT INTO tienda_carrito(usuario,laptop_id,cantidad) VALUES(?,?,?) ON DUPLICATE KEY UPDATE cantidad=?",u,id,n,n);return null;});
 }
 public void stock(String id,int n)throws SQLException{if(n<0||n>10000)throw new IllegalArgumentException("Stock inválido (0 a 10000)");String modelo=transaccion(c->{var l=filas(c,"SELECT modelo FROM laptops WHERE id=?",id);if(l.isEmpty())throw new IllegalArgumentException("Equipo no encontrado");ejecutar(c,"INSERT INTO tienda_stock(laptop_id,unidades) VALUES(?,?) ON DUPLICATE KEY UPDATE unidades=?",id,n,n);return l.get(0).get("modelo");});
  InventarioTienda.getInstance().stockActualizado(id,modelo,n);// OBSERVER: tras el commit, nunca por una operación rechazada.
 }
 // ---- COMMAND + MEMENTO: cambios del carrito y del stock que se pueden deshacer ----
 private final CarritoCliente.Almacen almacenCarrito=new CarritoCliente.Almacen(){
  public Map<String,Integer> leer(String u)throws SQLException{var m=new LinkedHashMap<String,Integer>();for(var l:carrito(u))m.put(l.get("id"),Integer.parseInt(l.get("cantidad")));return m;}
  public void cambiar(String u,String id,int n)throws SQLException{cantidad(u,id,n);}
  public void reemplazar(String u,Map<String,Integer> lineas)throws SQLException{transaccion(c->{filas(c,"SELECT usuario FROM usuarios WHERE usuario=? FOR UPDATE",u);ejecutar(c,"DELETE FROM tienda_carrito WHERE usuario=?",u);
   // Si entre tanto se agotó un equipo, se restaura hasta donde alcance el stock.
   for(var e:lineas.entrySet())ejecutar(c,"INSERT INTO tienda_carrito(usuario,laptop_id,cantidad) SELECT ?,l.id,LEAST(?,s.unidades) FROM laptops l JOIN tienda_stock s ON s.laptop_id=l.id WHERE l.id=? AND s.unidades>0",u,e.getValue(),e.getKey());return null;});}
 };
 private final ExistenciaLaptop.Almacen almacenStock=new ExistenciaLaptop.Almacen(){
  public int leer(String id)throws SQLException{return transaccion(c->{var r=filas(c,"SELECT COALESCE(s.unidades,0) u FROM laptops l LEFT JOIN tienda_stock s ON s.laptop_id=l.id WHERE l.id=?",id);if(r.isEmpty())throw new IllegalArgumentException("Equipo no encontrado");return Integer.parseInt(r.get(0).get("u"));});}
  public void fijar(String id,int n)throws SQLException{stock(id,n);}
  public boolean fijarSi(String id,int esperado,int n)throws SQLException{String modelo=transaccion(c->ejecutar(c,"UPDATE tienda_stock SET unidades=? WHERE laptop_id=? AND unidades=?",n,id,esperado)==1?modelo(c,id):null);
   if(modelo!=null)InventarioTienda.getInstance().stockActualizado(id,modelo,n);return modelo!=null;}
 };
 private static String modelo(Connection c,String id)throws SQLException{var l=filas(c,"SELECT modelo FROM laptops WHERE id=?",id);if(l.isEmpty())throw new IllegalArgumentException("Equipo no encontrado");return l.get(0).get("modelo");}
 private String modelo(String id)throws SQLException{return transaccion(c->modelo(c,id));}
 /** Cliente del patrón: arma el comando con su receptor y se lo entrega al invocador. */
 public void cambiarCarrito(String u,String id,int n)throws Exception{GestorComandos.carrito(u).ejecutar(new CambiarCantidadCarrito(new CarritoCliente(u,almacenCarrito),id,modelo(id),n));}
 public void vaciarCarrito(String u)throws Exception{GestorComandos.carrito(u).ejecutar(new VaciarCarrito(new CarritoCliente(u,almacenCarrito)));}
 public String deshacerCarrito(String u)throws Exception{return GestorComandos.carrito(u).deshacer();}
 public void ajustarStock(String id,int n)throws Exception{if(n<0||n>10000)throw new IllegalArgumentException("Stock inválido (0 a 10000)");GestorComandos.inventario().ejecutar(new AjustarStock(new ExistenciaLaptop(id,almacenStock),modelo(id),n));}
 public String deshacerStock()throws Exception{return GestorComandos.inventario().deshacer();}
 public static String campo(Map<String,String> f,String k,int min,int max){String v=f.getOrDefault(k,"").strip();if(v.length()<min||v.length()>max||v.chars().anyMatch(Character::isISOControl))throw new IllegalArgumentException("Revisa el campo "+k);return v;}
 public static void validar(Map<String,String> f){
  campo(f,"nombre",2,100);String email=campo(f,"correo",5,150);if(!email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"))throw new IllegalArgumentException("Correo inválido");
  if(!campo(f,"telefono",9,9).matches("[0-9]{9}"))throw new IllegalArgumentException("El teléfono debe tener 9 dígitos");
  Despacho.entrega(f,null);Despacho.comprobante(f);// STRATEGY de envío: destino cubierto y dirección completa.
  MetodosPago.de(f.get("metodo")).resumen(f);// STRATEGY: cada método valida sus propios datos.
  try{UUID.fromString(f.getOrDefault("clave",""));}catch(Exception e){throw new IllegalArgumentException("Identificador de compra inválido");}
 }
 static final int MAX_PENDIENTES=3;
 /**
  * Cancela los pedidos web que siguen PENDIENTE (sin pagar) después de {@code minutos} y libera su stock.
  * No toca los POR_VERIFICAR (Yape enviado: lo revisa el personal) ni las ventas de mostrador. Devuelve cuántos canceló.
  */
 public int cancelarVencidos(int minutos)throws SQLException{
  var vencidos=transaccion(c->filas(c,"SELECT id FROM tienda_pedidos WHERE estado='PENDIENTE' AND (vendedor IS NULL OR vendedor='') AND creado < NOW() - INTERVAL ? MINUTE",minutos));
  int n=0;
  for(var v:vencidos){String id=v.get("id");
   Boolean hecho=transaccion(c->{var r=filas(c,"SELECT * FROM tienda_pedidos WHERE id=? FOR UPDATE",id);if(r.isEmpty()||!"PENDIENTE".equals(r.get(0).get("estado")))return false;
    var ctx=contexto(r.get(0));ctx.cancelar();guardar(c,id,ctx);evento(c,id,"Cancelado automáticamente: no se pagó en "+minutos+" minutos. Las unidades volvieron al stock.");return true;});
   if(hecho)n++;}
  if(n>0)System.out.printf("[tienda] %d pedido(s) sin pagar cancelado(s) por tiempo%n",n);
  return n;
 }
 /** Revisa cada 5 minutos los pedidos sin pagar (-Dtienda.minutosPendiente, por defecto 120). */
 public void iniciarCaducidad(){
  var hilo=java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r->{var t=new Thread(r,"caducidad-pedidos");t.setDaemon(true);return t;});
  hilo.scheduleWithFixedDelay(()->{try{cancelarVencidos(Integer.getInteger("tienda.minutosPendiente",120));}catch(Exception e){System.err.println("[tienda] No se pudieron revisar los pedidos vencidos: "+e.getMessage());}},1,5,java.util.concurrent.TimeUnit.MINUTES);
 }
 public String crear(String u,Map<String,String> f)throws SQLException{
  validar(f);var vendidos=new ArrayList<Map<String,String>>();String pedido=transaccion(c->{
   // Bloqueo del usuario serializa reintentos con la misma clave incluso entre procesos.
   filas(c,"SELECT usuario FROM usuarios WHERE usuario=? FOR UPDATE",u);
   var prev=filas(c,"SELECT id FROM tienda_pedidos WHERE usuario=? AND clave=?",u,f.get("clave"));if(!prev.isEmpty())return prev.get(0).get("id");
   ModoPagos.exigirDisponible(c,f.get("metodo"));// producción: sin pagos simulados
   // Cada pedido sin pagar reserva stock: con un tope por cliente nadie puede vaciar el inventario con pedidos que nunca paga.
   if(Integer.parseInt(filas(c,"SELECT COUNT(*) n FROM tienda_pedidos WHERE usuario=? AND (vendedor IS NULL OR vendedor='') AND estado='PENDIENTE'",u).get(0).get("n"))>=MAX_PENDIENTES)
    throw new IllegalArgumentException("Tienes "+MAX_PENDIENTES+" pedidos sin pagar. Págalos o cancélalos antes de hacer otro.");
   var lineas=carrito(c,u);if(lineas.isEmpty())throw new IllegalArgumentException("Tu carrito está vacío");
   BigDecimal sub=BigDecimal.ZERO,ahorro=BigDecimal.ZERO;
   for(var l:lineas){int n=Integer.parseInt(l.get("cantidad"));if(ejecutar(c,"UPDATE tienda_stock SET unidades=unidades-? WHERE laptop_id=? AND unidades>=?",n,l.get("id"),n)!=1)throw new IllegalArgumentException("Stock insuficiente para "+l.get("modelo"));
    vendidos.add(Map.of("id",l.get("id"),"modelo",l.get("modelo"),"stock",filas(c,"SELECT unidades FROM tienda_stock WHERE laptop_id=?",l.get("id")).get(0).get("unidades")));
    sub=sub.add(new BigDecimal(l.get("precio")).multiply(BigDecimal.valueOf(n)));ahorro=ahorro.add(new BigDecimal(l.get("precio_lista")).subtract(new BigDecimal(l.get("precio"))).multiply(BigDecimal.valueOf(n)));}
   Campanas.reservar(c,lineas);// tope de unidades en oferta, dentro de la misma transacción
   String id=UUID.randomUUID().toString();var metodo=MetodosPago.de(f.get("metodo"));var despacho=Despacho.entrega(f,sub);BigDecimal envio=despacho.costo();
   ejecutar(c,"INSERT INTO tienda_pedidos(id,usuario,clave,metodo,metodo_detalle,subtotal,envio,total,nombre,correo,telefono,direccion,ciudad,entrega) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?)",id,u,f.get("clave"),f.get("metodo"),metodo.resumen(f),sub,envio,sub.add(envio),f.get("nombre").strip(),f.get("correo").strip(),f.get("telefono"),despacho.direccion(),despacho.ciudad(),despacho.entrega());
   evento(c,id,"Pedido de prueba creado. Pendiente de pago con "+metodo.etiqueta()+".");guardarDespacho(c,id,despacho,Despacho.comprobante(f));
   guardarLineas(c,id,lineas,ahorro);
   ejecutar(c,"UPDATE tienda_pedidos SET dni=(SELECT dni FROM usuarios WHERE usuario=?) WHERE id=?",u,id);// para buscar las compras del cliente por DNI
   CobroYape.alCrear(c,id,f);// Yape/Plin real: pasa a POR_VERIFICAR en la misma transacción
   ejecutar(c,"DELETE FROM tienda_carrito WHERE usuario=?",u);return id;
  });
  GestorComandos.carrito(u).olvidar();// COMMAND: el carrito ya se compró; deshacer lo volvería a llenar.
  for(var v:vendidos)InventarioTienda.getInstance().stockActualizado(v.get("id"),v.get("modelo"),Integer.parseInt(v.get("stock")));// OBSERVER: tras el commit.
  return pedido;
 }
 /** Líneas con precio de lista y descuento; el pedido guarda cuánto ahorró y en qué campaña. */
 static void guardarLineas(Connection c,String id,List<Map<String,String>> lineas,BigDecimal ahorro)throws SQLException{
  String campana=null;
  for(var l:lineas){String regla=l.getOrDefault("regla_id","");boolean oferta=!regla.isEmpty();if(oferta)campana=l.get("campana");
   ejecutar(c,"INSERT INTO tienda_lineas(pedido_id,laptop_id,modelo,cantidad,precio,precio_lista,descuento,regla_id) VALUES(?,?,?,?,?,?,?,?)",id,l.get("id"),l.get("modelo"),l.get("cantidad"),l.get("precio"),oferta?l.get("precio_lista"):null,oferta?Integer.valueOf(l.get("descuento")):null,oferta?Integer.valueOf(regla):null);}
  if(ahorro.signum()>0){ejecutar(c,"UPDATE tienda_pedidos SET ahorro=?,campana=? WHERE id=?",ahorro,campana,id);evento(c,id,campana+": ahorraste USD "+ahorro.setScale(2,java.math.RoundingMode.HALF_UP).toPlainString()+" sobre el precio de lista.");}
 }
 static void evento(Connection c,String id,String msg)throws SQLException{ejecutar(c,"INSERT INTO tienda_eventos(pedido_id,mensaje) VALUES(?,?)",id,msg);}
 // ---- Número de pedido, comprobante y envío ----
 private static final java.time.format.DateTimeFormatter DIA=java.time.format.DateTimeFormatter.ofPattern("EEE d 'de' MMM",new Locale("es","PE"));
 /** Siguiente número de una serie (GL, B001, F001). El FOR UPDATE evita números repetidos entre dos cajas. */
 static int correlativo(Connection c,String serie)throws SQLException{ejecutar(c,"INSERT IGNORE INTO tienda_correlativos(serie,ultimo) VALUES(?,0)",serie);int n=Integer.parseInt(filas(c,"SELECT ultimo FROM tienda_correlativos WHERE serie=? FOR UPDATE",serie).get(0).get("ultimo"))+1;ejecutar(c,"UPDATE tienda_correlativos SET ultimo=? WHERE serie=?",n,serie);return n;}
 /** Guarda número de pedido (GL-000123), forma de entrega, fechas estimadas y tipo de comprobante. Devuelve el número. */
 static String guardarDespacho(Connection c,String id,Despacho.Entrega e,Despacho.Comprobante cp)throws SQLException{
  String numero=String.format("GL-%06d",correlativo(c,"GL"));var d=e.destino();
  ejecutar(c,"UPDATE tienda_pedidos SET numero=?,envio_tipo=?,departamento=?,provincia=?,distrito=?,entrega_desde=?,entrega_hasta=?,comprobante=?,ruc=?,razon_social=? WHERE id=?",numero,e.tarifa().clave(),d==null?null:d.departamento(),d==null?null:d.provincia(),d==null?null:d.distrito(),e.desde(),e.hasta(),cp.tipo(),cp.ruc(),cp.razonSocial(),id);
  evento(c,id,"Pedido "+numero+". Entrega: "+e.tarifa().etiqueta()+(e.costo().signum()==0?" (sin costo)":" (USD "+e.costo()+")")+". "+(e.desde().equals(e.hasta())?"Fecha estimada: "+DIA.format(e.desde()):"Llega entre el "+DIA.format(e.desde())+" y el "+DIA.format(e.hasta()))+".");
  return numero;
 }
 /** Al confirmarse el pago se emite la boleta o factura con el siguiente número de su serie (solo una vez). */
 private static void emitirComprobante(Connection c,String id)throws SQLException{
  var p=filas(c,"SELECT comprobante,comprobante_numero FROM tienda_pedidos WHERE id=?",id).get(0);if(p.get("comprobante_numero")!=null)return;
  // Sin SUNAT: comprobante de compra interno de GameLab, con su propio correlativo CP.
  String numero=String.format("CP-%08d",correlativo(c,"CP"));
  ejecutar(c,"UPDATE tienda_pedidos SET comprobante_numero=? WHERE id=?",numero,id);
  evento(c,id,"Comprobante de compra "+numero+" emitido.");
 }
 /** Opciones de entrega para un destino, con costo y fechas calculadas aquí (la página solo las muestra). */
 public String opcionesEnvio(String departamento,String provincia,String subtotal){
  var destino=departamento==null||departamento.isBlank()?null:UbigeoPeru.destino(departamento,provincia,"",false);
  BigDecimal sub;try{sub=new BigDecimal(subtotal==null||subtotal.isBlank()?"0":subtotal);}catch(NumberFormatException x){throw new IllegalArgumentException("Subtotal inválido");}
  var out=new ArrayList<Map<String,String>>();
  for(var o:com.gamelab.patrones.comportamiento.strategy.TarifasEnvio.cotizar(destino,sub)){var m=new LinkedHashMap<String,String>();var t=o.tarifa();
   m.put("clave",t.clave());m.put("etiqueta",t.etiqueta());m.put("transportista",t.transportista());m.put("aDomicilio",String.valueOf(t.aDomicilio()));
   m.put("costo",o.costo().toPlainString());m.put("desde",o.desde().toString());m.put("hasta",o.hasta().toString());m.put("detalle",o.detalle());out.add(m);}
  return "{\"ok\":true,\"zona\":\""+(destino==null?"":destino.zona())+"\",\"opciones\":"+json(out)+"}";
 }
 /** Guía sugerida para el vendedor según la empresa del pedido. */
 static String guiaSugerida(Map<String,String> p){String t=p.get("envio_tipo");if(t==null||p.get("numero")==null)return "";try{return com.gamelab.patrones.comportamiento.strategy.TarifasEnvio.de(t).guiaSugerida(p.get("numero"));}catch(IllegalArgumentException e){return "";}}
 static String transportistaDe(Map<String,String> p){String t=p.get("envio_tipo");if(t==null)return "";try{return com.gamelab.patrones.comportamiento.strategy.TarifasEnvio.de(t).transportista();}catch(IllegalArgumentException e){return "";}}
 /** El comprobante lo ven el personal, el dueño del pedido y el cliente al que el vendedor vinculó una venta de mostrador. */
 public void verificarAcceso(String id,String u,boolean personal)throws SQLException{transaccion(c->{var r=filas(c,"SELECT * FROM tienda_pedidos WHERE id=?",id);if(r.isEmpty()||!(personal||u.equals(r.get(0).get("usuario"))||deMostradorPara(c,r.get(0),u)))throw new SecurityException("Pedido no encontrado");return null;});}
 // El cliente ve sus compras web y las de mostrador que el vendedor vinculó a su cuenta (no basta el mismo DNI:
 // cualquiera podría registrarse con el DNI de otra persona).
 private static final String DE_CLIENTE=" WHERE usuario=? OR (vendedor IS NOT NULL AND vendedor<>'' AND cliente_usuario=?)";
 public List<Map<String,String>> pedidos(String u,boolean personal)throws SQLException{return transaccion(c->filas(c,"SELECT * FROM tienda_pedidos"+(personal?"":DE_CLIENTE)+" ORDER BY creado DESC LIMIT 100",personal?new Object[]{}:new Object[]{u,u}));}
 /** Venta de mostrador que el vendedor vinculó a esta cuenta de cliente: el cliente solo puede verla. */
 private boolean deMostradorPara(Connection c,Map<String,String> p,String u)throws SQLException{
  String vendedor=p.get("vendedor");if(vendedor==null||vendedor.isEmpty()||u==null||!u.equals(p.get("cliente_usuario")))return false;
  return !filas(c,"SELECT 1 FROM usuarios WHERE usuario=? AND rol='USER'",u).isEmpty();}
 Map<String,String> autorizado(Connection c,String id,String u,boolean admin)throws SQLException{
  var r=filas(c,"SELECT * FROM tienda_pedidos WHERE id=? FOR UPDATE",id);if(r.isEmpty()||(!admin&&!u.equals(r.get(0).get("usuario"))))throw new SecurityException("Pedido no encontrado");return r.get(0);
 }
 public String detalle(String id,String u,boolean personal)throws SQLException{return transaccion(c->{
  var r=filas(c,"SELECT * FROM tienda_pedidos WHERE id=?",id);boolean soloVer=!personal&&!r.isEmpty()&&!u.equals(r.get(0).get("usuario"))&&deMostradorPara(c,r.get(0),u);
  var p=soloVer?r.get(0):autorizado(c,id,u,personal);var ctx=contexto(p);return "{\"pedido\":"+json(p)+",\"acciones\":{\"pagar\":"+(!soloVer&&ctx.admitePago())+",\"cancelar\":"+(!soloVer&&ctx.admiteCancelacion())+",\"contraEntrega\":"+MetodosPago.pagaAlRecibir(p.get("metodo"))+",\"siguiente\":\""+Objects.toString(ctx.siguiente(),"")+"\",\"transportista\":\""+Json.esc(transportistaDe(p))+"\",\"guia\":\""+(personal?Json.esc(guiaSugerida(p)):"")+"\"},\"lineas\":"+json(filas(c,"SELECT laptop_id id,modelo,cantidad,precio,precio_lista,descuento FROM tienda_lineas WHERE pedido_id=?",id))+",\"eventos\":"+json(filas(c,"SELECT creado,mensaje FROM tienda_eventos WHERE pedido_id=? ORDER BY id",id))+",\"yape\":"+json(CobroYape.historial(c,id))+",\"yapeReal\":"+CobroYape.activo(c)+"}";});}
 static PedidoTienda contexto(Map<String,String> p){return new PedidoTienda(p.get("estado"),p.get("entrega"),p.get("pago"));}
 /** STATE: guarda lo que decidió el estado concreto; aquí no se pregunta por el estado. */
 static void guardar(Connection c,String id,PedidoTienda ctx)throws SQLException{
  if(ctx.isUnidadesLiberadas())Campanas.liberar(c,id);// la oferta recupera sus unidades
  if(ctx.isUnidadesLiberadas())for(var l:filas(c,"SELECT laptop_id,cantidad FROM tienda_lineas WHERE pedido_id=? ORDER BY laptop_id",id))ejecutar(c,"UPDATE tienda_stock SET unidades=unidades+? WHERE laptop_id=?",l.get("cantidad"),l.get("laptop_id"));
  ejecutar(c,"UPDATE tienda_pedidos SET estado=?,pago=? WHERE id=?",ctx.getEstado(),ctx.getPago(),id);
  if(!ctx.getSeguimiento().isEmpty())ejecutar(c,"UPDATE tienda_pedidos SET transportista=?,seguimiento=? WHERE id=?",ctx.getTransportista(),ctx.getSeguimiento(),id);
  for(String m:ctx.getEventos())evento(c,id,m);
  if(!Set.of("PENDIENTE","POR_VERIFICAR","CANCELADO").contains(ctx.getEstado()))emitirComprobante(c,id);
 }
 /** Lo que necesita el cobro con QR: total en USD, estado del pago y si aún se puede pagar. */
 public Map<String,String> datosCobro(String id,String u)throws SQLException{return transaccion(c->{var p=autorizado(c,id,u,false);var m=new LinkedHashMap<String,String>();for(String k:new String[]{"id","numero","metodo","total","pago"})m.put(k,p.get(k));m.put("admitePago",String.valueOf(contexto(p).admitePago()));return m;});}
 /** ADAPTER + STATE: la pasarela respondió; el estado del pedido decide qué pasa. */
 public void pagarQr(String id,String u,boolean aprobado,String mensaje,String detalle)throws SQLException{pagarQr(id,u,aprobado,mensaje,detalle,false);}
 /** real=true: Mercado Pago con credenciales de producción cobró de verdad. */
 public void pagarQr(String id,String u,boolean aprobado,String mensaje,String detalle,boolean real)throws SQLException{transaccion(c->{var p=autorizado(c,id,u,false);if(!MetodosPago.esQr(p.get("metodo")))throw new IllegalArgumentException("Este pedido no se paga con QR");var ctx=contexto(p);evento(c,id,mensaje);if(aprobado&&real)ctx.confirmarPagoPasarela("Mercado Pago");else if(aprobado)ctx.aprobarPago();else ctx.rechazarPago();guardar(c,id,ctx);if(aprobado&&!detalle.isEmpty())ejecutar(c,"UPDATE tienda_pedidos SET metodo_detalle=? WHERE id=?",detalle,id);return null;});}
 public void pagar(String id,String u,boolean aprobar)throws SQLException{transaccion(c->{var p=autorizado(c,id,u,false);if(Set.of("YAPE","PLIN").contains(p.get("metodo"))&&CobroYape.activo(c))throw new IllegalArgumentException("Este pago lo verifica GameLab en su Yape");if(MetodosPago.esQr(p.get("metodo")))throw new IllegalArgumentException("Este pedido se paga escaneando el QR");if(!ModoPagos.simulados()&&!MetodosPago.pagaAlRecibir(p.get("metodo")))throw new IllegalArgumentException("Este pago se confirma con la pasarela o lo verifica GameLab");var ctx=contexto(p);if(MetodosPago.pagaAlRecibir(p.get("metodo"))){if(!aprobar)throw new IllegalArgumentException("El pago en efectivo se registra al recibir el pedido");ctx.confirmarContraEntrega();}else if(aprobar)ctx.aprobarPago();else ctx.rechazarPago();guardar(c,id,ctx);return null;});}
 /** "el vendedor «Vendedor»" o "el administrador «Administrador»", para el seguimiento del pedido. */
 static String personalQue(Connection c,String u)throws SQLException{var r=filas(c,"SELECT nombre,rol FROM usuarios WHERE usuario=?",u);if(r.isEmpty())return u;return ("VENDEDOR".equals(r.get(0).get("rol"))?"el vendedor «":"el administrador «")+r.get(0).get("nombre")+"»";}
 /** STATE: personal (administrador o vendedor) avanza cualquier pedido; el cliente solo puede cancelar los suyos. */
 public void estado(String id,String u,boolean personal,Map<String,String> f)throws SQLException{transaccion(c->{var p=autorizado(c,id,u,personal);var ctx=contexto(p);String nuevo=f.get("estado");
  // Si ya pagó con Yape y el pago se está revisando, solo el personal puede cancelar (habría que devolver el dinero).
  if(!personal&&"POR_VERIFICAR".equals(p.get("estado")))throw new IllegalArgumentException("Tu pago se está verificando. Si quieres cancelar, escríbenos y te devolvemos el dinero.");
  if("CANCELADO".equals(nuevo))ctx.cancelar();
  else{if(!personal)throw new SecurityException("Acción no permitida");
   // El formulario indica a qué estado cree avanzar: si otra pestaña ya lo cambió, no se salta un paso.
   if(nuevo==null||!nuevo.equals(ctx.siguiente()))throw new IllegalArgumentException("Cambio de estado no permitido");
   ctx.avanzar(f);}
  guardar(c,id,ctx);if(personal)evento(c,id,"Gestionado por "+personalQue(c,u)+".");return null;
 });}
 // ---- OBSERVER: configuración y destino de las alertas de stock ----
 private static final Map<String,ObservadorStock> OBSERVADORES=new LinkedHashMap<>(Map.of("COMPRAS",new AlertaCompras(),"PANEL",new PanelAlmacen(),"AUDITORIA",new AuditoriaStock()));
 private static void aplicarSuscripciones(Map<String,String> cfg){var inv=InventarioTienda.getInstance();inv.setMinimo(Integer.parseInt(cfg.get("minimo")));OBSERVADORES.forEach((k,o)->{if("1".equals(cfg.get(k.toLowerCase())))inv.suscribir(o);else inv.desuscribir(o);});}
 /** Al arrancar la aplicación: restaura las suscripciones guardadas. */
 public void cargarAlertas()throws SQLException{aplicarSuscripciones(alertasConfig());}
 private Map<String,String> alertasConfig()throws SQLException{return transaccion(c->filas(c,"SELECT minimo,compras,panel,auditoria FROM tienda_alertas_config WHERE id=1").get(0));}
 public void configurarAlertas(int minimo,Set<String> activos)throws SQLException{
  if(minimo<0||minimo>1000)throw new IllegalArgumentException("El mínimo debe estar entre 0 y 1000");
  transaccion(c->ejecutar(c,"UPDATE tienda_alertas_config SET minimo=?,compras=?,panel=?,auditoria=? WHERE id=1",minimo,activos.contains("COMPRAS"),activos.contains("PANEL"),activos.contains("AUDITORIA")));
  cargarAlertas();
 }
 public void registrarAlerta(String destino,String id,String modelo,int stock,String mensaje){
  try{transaccion(c->ejecutar(c,"INSERT INTO tienda_alertas(destino,laptop_id,modelo,stock,mensaje) VALUES(?,?,?,?,?)",destino,id,modelo,stock,mensaje));}catch(SQLException e){throw new IllegalStateException(e.getMessage(),e);}
 }
 public String alertas()throws SQLException{var cfg=alertasConfig();return transaccion(c->"{\"config\":"+json(cfg)+",\"items\":"+json(filas(c,"SELECT creado,destino,modelo,stock,mensaje FROM tienda_alertas ORDER BY id DESC LIMIT 50"))+"}");}
}
