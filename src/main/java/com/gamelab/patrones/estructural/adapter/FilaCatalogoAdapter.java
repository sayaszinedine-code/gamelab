package com.gamelab.patrones.estructural.adapter;
import java.sql.*;
import java.util.List;
/** Adapter: transforma columnas JDBC y tipos SQL en filas uniformes del reporte. */
public final class FilaCatalogoAdapter {
 public List<String> adaptar(ResultSet r) throws SQLException {
  return List.of(r.getString("id"),r.getString("marca"),r.getString("modelo"),r.getString("gpu"),Integer.toString(r.getInt("ram")),Integer.toString(r.getInt("precio")));
 }
}
