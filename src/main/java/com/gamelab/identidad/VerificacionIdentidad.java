package com.gamelab.identidad;

import com.gamelab.model.Json;
import com.gamelab.patrones.comportamiento.strategy.VerificacionReniec;
import com.gamelab.patrones.comportamiento.strategy.VerificacionSimulada;
import com.gamelab.patrones.comportamiento.strategy.VerificadorDni;
import com.gamelab.patrones.comportamiento.strategy.VerificadorDni.Persona;
import com.gamelab.patrones.creacional.singleton.GeneradorDniSintetico;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Properties;

/**
 * Cliente del patrón STRATEGY VerificadorDni: decide QUÉ estrategia verifica un DNI.
 *
 *   1. DNI sintético (creado por GeneradorDniSintetico) → VerificacionSimulada: es ficticio
 *      a propósito y RENIEC nunca lo encontraría.
 *   2. Hay token de RENIEC → VerificacionReniec. Si el servicio falla (sin internet, token
 *      rechazado, límite agotado) se usa la simulada y se avisa con el motivo.
 *   3. No hay token → VerificacionSimulada.
 *
 * Quien llama (registro, admin, vendedor, «Mis avisos») recibe siempre un Resultado con la
 * fuente y la marca "simulada", para rotularlo en pantalla y guardarlo en usuarios.dni_fuente.
 */
public final class VerificacionIdentidad {

    public enum Estado { VERIFICADO, NO_ENCONTRADO, INVALIDO }

    /** Lo que vio la verificación. persona es null salvo en VERIFICADO. */
    public record Resultado(Estado estado, Persona persona, String fuente, boolean simulada, String aviso) {
        public boolean ok() { return estado == Estado.VERIFICADO; }

        /** JSON compatible con los formularios que ya leían la respuesta de Decolecta. */
        public String json() {
            if (!ok()) return Json.error(aviso);
            return "{\"ok\":true,\"document_number\":\"" + persona.dni() + "\""
                + ",\"first_name\":\"" + Json.esc(persona.nombres()) + "\""
                + ",\"first_last_name\":\"" + Json.esc(persona.apellidoPaterno()) + "\""
                + ",\"second_last_name\":\"" + Json.esc(persona.apellidoMaterno()) + "\""
                + ",\"nombres\":\"" + Json.esc(persona.nombres()) + "\""
                + ",\"apellidos\":\"" + Json.esc(persona.apellidos()) + "\""
                + ",\"fuente\":\"" + Json.esc(fuente) + "\",\"simulada\":" + simulada
                + ",\"aviso\":\"" + Json.esc(aviso) + "\"}";
        }
    }

    /** Texto que acompaña SIEMPRE a una verificación simulada. */
    public static final String ROTULO_SIMULACION = "SIMULACIÓN — verificación de prueba: los datos son ficticios.";

    private VerificacionIdentidad() {}

    public static Resultado verificar(String dni) {
        if (dni == null || !dni.matches("[0-9]{8}"))
            return new Resultado(Estado.INVALIDO, null, "", false, "El DNI debe tener exactamente 8 dígitos (solo números).");
        if (GeneradorDniSintetico.getInstance().esSintetico(dni))
            return conEstrategia(new VerificacionSimulada(), dni, ROTULO_SIMULACION + " DNI sintético creado por el generador.");

        Properties config = configuracion();
        String token = valor("RENIEC_API_TOKEN", config, "reniec.token", "");
        if (token.isEmpty())
            return conEstrategia(new VerificacionSimulada(), dni, ROTULO_SIMULACION + " No hay token de RENIEC configurado.");
        try {
            VerificadorDni reniec = new VerificacionReniec(valor("RENIEC_API_URL", config, "reniec.url", "https://api.decolecta.com/v1/reniec/dni"), token);
            Optional<Persona> p = reniec.verificar(dni);
            return p.map(persona -> new Resultado(Estado.VERIFICADO, persona, reniec.fuente(), false, "Identidad verificada con RENIEC (Decolecta)."))
                    .orElseGet(() -> new Resultado(Estado.NO_ENCONTRADO, null, reniec.fuente(), false, "RENIEC no encontró datos para ese DNI. Revisa el número."));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return conEstrategia(new VerificacionSimulada(), dni, ROTULO_SIMULACION + " La consulta a RENIEC se interrumpió.");
        } catch (Exception e) {
            System.out.println("[DNI] RENIEC no respondió (" + e.getMessage() + "); se usa la verificación simulada.");
            return conEstrategia(new VerificacionSimulada(), dni, ROTULO_SIMULACION + " RENIEC no respondió.");
        }
    }

    private static Resultado conEstrategia(VerificadorDni estrategia, String dni, String aviso) {
        try {
            return estrategia.verificar(dni)
                .map(p -> new Resultado(Estado.VERIFICADO, p, estrategia.fuente(), estrategia.simulada(), aviso))
                .orElseGet(() -> new Resultado(Estado.NO_ENCONTRADO, null, estrategia.fuente(), estrategia.simulada(), "Ese DNI no es válido (no puede tener los 8 dígitos iguales)."));
        } catch (Exception e) {
            return new Resultado(Estado.NO_ENCONTRADO, null, estrategia.fuente(), estrategia.simulada(), "No se pudo verificar el DNI.");
        }
    }

    // Se lee en cada consulta: guardar un token nuevo no requiere reiniciar el servidor.
    public static Properties configuracion() {
        Properties config = new Properties();
        Path archivo = Path.of(System.getProperty("reniec.config", "config/reniec.properties"));
        if (Files.exists(archivo)) {
            try (var reader = Files.newBufferedReader(archivo)) { config.load(reader); } catch (IOException ignorada) { }
        }
        return config;
    }

    public static String valor(String entorno, Properties config, String clave, String defecto) {
        String valor = System.getenv(entorno);
        if (valor == null || valor.isBlank()) valor = config.getProperty(clave, defecto);
        return valor == null ? "" : valor.strip();
    }
}
