package com.gamelab.patrones.estructural.composite;

import java.util.List;

/**
 * PATRÓN COMPOSITE  (familia: estructural)
 *
 * Componente común a las hojas (CriterioSimple) y a los compuestos
 * (CriterioCompuesto). El cliente — LaptopRepository — trata igual a un criterio
 * suelto y a un árbol entero de criterios: a los dos les pide sql() y parametros().
 */
public interface Criterio {

    /** Fragmento SQL que se pega al WHERE. Nunca incluye valores: solo «?». */
    String sql();

    /** Añade, en orden, los valores que rellenan los «?» de sql(). */
    void parametros(List<Object> destino);

    /** true si no aporta ninguna condición (para no ensuciar el WHERE). */
    boolean vacio();
}
