package com.gamelab.reportes;

import com.gamelab.patrones.creacional.singleton.DatabaseConnection;
import com.gamelab.tienda.TiendaRepository;
import java.sql.*;
import java.util.*;

/**
 * Datos del panel del administrador: ventas por mes, laptops más comparadas y
 * clientes nuevos por mes. También registra cada vez que un cliente añade un
 * equipo al comparador (tabla comparaciones).
 */
public final class PanelRepository {
 private static final PanelRepository INSTANCE=new PanelRepository();
 public static PanelRepository getInstance(){return INSTANCE;}
 private PanelRepository(){}

 private static List<Map<String,String>> filas(String sql,Object...args)throws SQLException{
  var db=DatabaseConnection.getInstance();
  synchronized(db){try(var s=db.getConnection().prepareStatement(sql)){for(int i=0;i<args.length;i++)s.setObject(i+1,args[i]);try(var r=s.executeQuery()){
   var out=new ArrayList<Map<String,String>>();var m=r.getMetaData();
   while(r.next()){var row=new LinkedHashMap<String,String>();for(int i=1;i<=m.getColumnCount();i++)row.put(m.getColumnLabel(i),r.getString(i)==null?"0":r.getString(i));out.add(row);}
   return out;
  }}}
 }

 /** Guarda que un cliente añadió esta laptop al comparador. Ignora ids que no existen. */
 public void registrarComparacion(String usuario,String laptopId)throws SQLException{
  var db=DatabaseConnection.getInstance();
  synchronized(db){try(var s=db.getConnection().prepareStatement("INSERT INTO comparaciones(usuario,laptop_id) SELECT ?,id FROM laptops WHERE id=?")){
   s.setString(1,usuario);s.setString(2,laptopId);s.executeUpdate();
  }}
 }

 /** Últimos 12 meses. Las ventas excluyen pedidos cancelados; los clientes son cuentas con rol USER. */
 public String panelJson()throws SQLException{
  var ventas=filas("SELECT DATE_FORMAT(creado,'%Y-%m') mes,COUNT(*) pedidos,SUM(total) total FROM tienda_pedidos WHERE estado<>'CANCELADO' AND creado>=DATE_SUB(CURDATE(),INTERVAL 12 MONTH) GROUP BY mes ORDER BY mes");
  var resumen=filas("SELECT COUNT(*) pedidos,COALESCE(SUM(total),0) ingresos,(SELECT COUNT(*) FROM tienda_pedidos WHERE estado='CANCELADO') cancelados,(SELECT COUNT(DISTINCT COALESCE(NULLIF(dni,''),usuario)) FROM tienda_pedidos WHERE estado<>'CANCELADO') compradores FROM tienda_pedidos WHERE estado<>'CANCELADO'");
  var comparadas=filas("SELECT l.id,l.marca,l.modelo,COUNT(*) veces,COUNT(DISTINCT c.usuario) clientes FROM comparaciones c JOIN laptops l ON l.id=c.laptop_id GROUP BY l.id,l.marca,l.modelo ORDER BY veces DESC,l.modelo LIMIT 10");
  var clientes=filas("SELECT DATE_FORMAT(creado,'%Y-%m') mes,COUNT(*) nuevos FROM clientes WHERE creado>=DATE_SUB(CURDATE(),INTERVAL 12 MONTH) GROUP BY mes ORDER BY mes");
  var totales=filas("SELECT (SELECT COUNT(*) FROM clientes) clientes,(SELECT COUNT(*) FROM comparaciones) comparaciones");
  return "{\"ok\":true,\"resumen\":"+TiendaRepository.json(resumen.get(0))+",\"totales\":"+TiendaRepository.json(totales.get(0))
   +",\"ventas\":"+TiendaRepository.json(ventas)+",\"comparadas\":"+TiendaRepository.json(comparadas)+",\"clientes\":"+TiendaRepository.json(clientes)+"}";
 }
}
