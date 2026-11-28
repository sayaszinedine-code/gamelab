package com.gamelab.validation;
import com.gamelab.patrones.creacional.singleton.ClienteRepository;
import java.util.*;
public final class ClienteValidationDemo {
    public static void main(String[] args) {
        var base=Map.of("dni","00000000","nombres"," Ana María ","apellidos","Muñoz Pérez","correo","prueba@example.com","telefono","987654321","direccion","");
        if(!ClienteRepository.validar(base).get("nombres").equals("Ana María"))throw new AssertionError("Normalización");
        for(var caso:Map.of("dni","123","nombres","<script>","correo","incorrecto","telefono","-------","direccion","x".repeat(201)).entrySet()) {
            var datos=new HashMap<>(base);datos.put(caso.getKey(),caso.getValue());
            try {ClienteRepository.validar(datos);}catch(IllegalArgumentException esperado){continue;}
            throw new AssertionError("Debió rechazar "+caso.getKey());
        }
        for (String telefono : List.of("12345678", "1234567890", "+51987654321", "987 65432", "98765432a", " 987654321", "987654321 ")) rechaza(base, "telefono", telefono);
        for (String correo : List.of("ana example.com", "ana@@example.com", "ana@example", "ana @example.com", "ana@example..com", ".ana@example.com", "ana..m@example.com", "ana@-example.com", "ana@example.com ", "ana\u00a0@example.com")) rechaza(base, "correo", correo);
        for (String correo : List.of("ana@example.com", "ana.maria+compras@tienda.com.pe")) {
            var datos = new HashMap<>(base); datos.put("correo", correo); ClienteRepository.validar(datos);
        }
        rechaza(base, "dni", " 12345678");
        rechaza(base, "nombres", "Ana23");
        rechaza(base, "apellidos", "Pérez  Torres");
        System.out.println("OK: límites, espacios, DNI, correo, teléfono y nombres de clientes");
    }
    private static void rechaza(Map<String,String> base, String campo, String valor) {
        var datos = new HashMap<>(base); datos.put(campo, valor);
        try { ClienteRepository.validar(datos); } catch (IllegalArgumentException esperado) { return; }
        throw new AssertionError("Debe rechazar " + campo);
    }
}
