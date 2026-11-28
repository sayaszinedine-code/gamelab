package com.gamelab.patrones.creacional.factory;

import com.gamelab.model.Laptop;
import com.gamelab.patrones.creacional.builder.LaptopBuilder;

import java.sql.SQLException;

/**
 * PATRÓN FACTORY METHOD  (familia: creacional)
 *
 * Problema: una Laptop nace de dos sitios muy distintos — una fila de MySQL
 * (ResultSet) y un formulario del panel de administración (Map de textos). Si el
 * resto de la aplicación tuviera que saber de dónde vino, habría un "if" por todas
 * partes y añadir una tercera fuente (un CSV, otra API) obligaría a tocarlo todo.
 *
 * Solución: esta clase define el esqueleto de la creación (crear) y delega el paso
 * que cambia — leer la fuente — en el método fábrica `construir`, que cada subclase
 * implementa a su manera. El cliente siempre recibe el mismo producto: una Laptop.
 *
 * @param <F> tipo de la fuente de datos (ResultSet, Map, …)
 */
public abstract class FabricaDeLaptops<F> {

    /** Método fábrica: cada subclase sabe leer SU fuente y llenar el builder. */
    protected abstract LaptopBuilder construir(F fuente) throws SQLException;

    /** Operación plantilla: igual para todas las fuentes. */
    public final Laptop crear(F fuente) throws SQLException {
        return construir(fuente).build();
    }
}
