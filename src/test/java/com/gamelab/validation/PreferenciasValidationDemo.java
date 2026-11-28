package com.gamelab.validation;
import com.gamelab.server.PreferenciasHandler;
import java.util.*;
public class PreferenciasValidationDemo {
    public static void main(String[] args) {
        var base = Map.of("correo","","telefono","","porCorreo","false","porTelefono","false","novedades","false","ofertas","false","canalTelefono","sms");
        PreferenciasHandler.validar(base);
        rechaza(base,Map.of("porCorreo","true"));
        rechaza(base,Map.of("porTelefono","true"));
        rechaza(base,Map.of("correo","a b@test.com"));
        rechaza(base,Map.of("telefono","12345678"));
        rechaza(base,Map.of("porCorreo","true","correo","a@test.com"));
        rechaza(base,Map.of("porCorreo","yes"));
        rechaza(base,Map.of("canalTelefono","otro"));
        var valido=new HashMap<>(base);valido.putAll(Map.of("porCorreo","true","correo","a@test.com","novedades","true"));PreferenciasHandler.validar(valido);
        valido.putAll(Map.of("porTelefono","true","telefono","987654321","canalTelefono","whatsapp"));PreferenciasHandler.validar(valido);
        System.out.println("OK: canales, consentimiento, contacto y desactivación de avisos");
    }
    static void rechaza(Map<String,String> base,Map<String,String> cambio) {
        var d=new HashMap<>(base);d.putAll(cambio);
        try{PreferenciasHandler.validar(d);}catch(IllegalArgumentException e){return;}
        throw new AssertionError("Se aceptó una preferencia inválida");
    }
}
