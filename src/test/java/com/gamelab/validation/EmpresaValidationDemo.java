package com.gamelab.validation;

import com.gamelab.patrones.creacional.singleton.EmpresaRepository;
import java.util.HashMap;
import java.util.Map;

/** Ejecutable sin base de datos: reglas de la ficha de empresa. */
public final class EmpresaValidationDemo {
    public static void main(String[] args) {
        Map<String, String> datos = new HashMap<>(Map.of(
            "nombre", " GameLab ", "ciudad", "Lima", "descripcion", "Venta y comparación de laptops para estudiantes.",
            "actividad", "Venta y comparación de laptops", "publico", "Público general",
            "modalidad", "Tienda virtual", "correo", "contacto@example.com", "telefono", "+51 987654321"));
        if (!EmpresaRepository.validar(datos).get("nombre").equals("GameLab")) throw new AssertionError("Normalización");
        rechaza(datos, "nombre", " ");
        rechaza(datos, "descripcion", "Breve");
        rechaza(datos, "ruc", "123");
        rechaza(datos, "correo", "sin-correo");
        rechaza(datos, "telefono", "-------");
        rechaza(datos, "publico", "opción inexistente");
        rechaza(datos, "servicios", "Servicio inventado");
        rechaza(datos, "direccion", "x".repeat(201));
        datos.put("servicios", "Venta de laptops|Venta de laptops");
        if (!EmpresaRepository.validar(datos).get("servicios").equals("Venta de laptops")) throw new AssertionError("Servicios duplicados");
        System.out.println("OK: validación, límites, opciones, normalización y servicios duplicados");
    }
    private static void rechaza(Map<String, String> base, String campo, String valor) {
        Map<String, String> datos = new HashMap<>(base);
        datos.put(campo, valor);
        try { EmpresaRepository.validar(datos); }
        catch (IllegalArgumentException esperado) { return; }
        throw new AssertionError("Debe rechazar: " + campo);
    }
}
