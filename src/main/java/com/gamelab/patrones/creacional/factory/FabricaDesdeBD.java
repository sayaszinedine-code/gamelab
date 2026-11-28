package com.gamelab.patrones.creacional.factory;

import com.gamelab.patrones.creacional.builder.LaptopBuilder;

import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * FACTORY METHOD — fábrica concreta: crea una Laptop a partir de una fila de MySQL.
 * Es la que usa LaptopRepository al recorrer un ResultSet.
 */
public class FabricaDesdeBD extends FabricaDeLaptops<ResultSet> {

    @Override
    protected LaptopBuilder construir(ResultSet r) throws SQLException {
        return LaptopBuilder.nueva()
                .id(r.getString("id"))
                .marca(r.getString("marca"))
                .modelo(r.getString("modelo"))
                .serie(r.getString("serie"))
                .precio(r.getInt("precio"))
                .lanzamiento(r.getInt("lanzamiento"))
                .destacado(r.getBoolean("destacado"))
                .cpu(r.getString("cpu"), r.getInt("nucleos"), r.getDouble("turbo"), r.getInt("npu"))
                .gpu(r.getString("gpu"), r.getInt("vram"), r.getInt("tgp"))
                .memoria(r.getInt("ram"), r.getString("ram_tipo"), r.getDouble("ssd"))
                .pantalla(r.getDouble("pantalla"), r.getString("resolucion"), r.getString("panel"),
                          r.getInt("hz"), r.getInt("brillo"))
                .chasis(r.getDouble("peso"), r.getDouble("grosor"), r.getString("chasis"), r.getString("color"))
                .bateria(r.getDouble("bateria"))
                .so(r.getString("so"))
                .puertos(r.getString("puertos"))
                .refrigeracion(r.getString("refrigeracion"))
                .teclado(r.getString("teclado"))
                .wifi(r.getString("wifi"))
                .tema(r.getString("tema_a"), r.getString("tema_b"));
    }
}
