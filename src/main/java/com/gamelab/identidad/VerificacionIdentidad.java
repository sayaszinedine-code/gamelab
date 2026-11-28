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

    /** NO_DISPONIBLE: RENIEC no está configurado o no respondió, y no estamos en modo prueba. */
    public enum Estado { VERIFICADO, NO_ENCONTRADO, INVALIDO, NO_DISPONIBLE }

    /** Lo que vio la verificación. persona es null salvo en VERIFICADO. */
    public record Resultado(Estado estado, Persona persona, String fuente, boolean simulada, String aviso) {
        public boolean ok() { return estado == Estado.VERIFICADO; }
        /** 200 verificado, 503 servicio no disponible, 404 el resto. */
        public int codigoHttp() { return ok() ? 200 : estado == Estado.NO_DISPONIBLE ? 503 : 404; }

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

        /**
         * Para el registro (sin sesión): primer nombre completo, el resto y los apellidos solo con iniciales.
         * Así la página pública no sirve para averiguar el nombre completo de cualquier DNI.
         * El nombre real de la cuenta lo vuelve a calcular el servidor al registrar.
         */
        public String jsonPublico() {
            if (!ok()) return Json.error(aviso);
            return "{\"ok\":true,\"document_number\":\"" + persona.dni() + "\""
                + ",\"nombres\":\"" + Json.esc(enmascarar(persona.nombres())) + "\""
                + ",\"apellidos\":\"" + Json.esc(iniciales(persona.apellidos())) + "\""
                + ",\"fuente\":\"" + Json.esc(fuente) + "\",\"simulada\":" + simulada
                + ",\"aviso\":\"" + Json.esc(aviso) + "\"}";
        }
    }

    /** «ANA LUCÍA» → «ANA L.» */
    public static String enmascarar(String nombres) {
        String[] p = nombres == null ? new String[0] : nombres.strip().split("\\s+");
        if (p.length == 0 || p[0].isEmpty()) return "";
        String resto = iniciales(String.join(" ", java.util.Arrays.copyOfRange(p, 1, p.length)));
        return resto.isEmpty() ? p[0] : p[0] + " " + resto;
    }

    /** «QUISPE ROJAS» → «Q. R.» */
    public static String iniciales(String texto) {
        if (texto == null || texto.isBlank()) return "";
        return java.util.Arrays.stream(texto.strip().split("\\s+")).map(w -> w.substring(0, 1) + ".").collect(java.util.stream.Collectors.joining(" "));
    }

    /** Texto que acompaña SIEMPRE a una verificación simulada. */
    public static final String ROTULO_SIMULACION = "SIMULACIÓN — verificación de prueba: los datos son ficticios.";

    private static final String NO_DISPONIBLE = "No pudimos verificar tu DNI en este momento. Inténtalo en unos minutos.";
    /** Tope de consultas reales a RENIEC (cuestan dinero): por minuto, para toda la tienda. */
    private static final int MAX_CONSULTAS_MINUTO = Integer.getInteger("reniec.maxPorMinuto", 30);
    private static final java.util.Deque<Long> CONSULTAS = new java.util.ArrayDeque<>();
    /** Respuestas reales de RENIEC por DNI durante 10 minutos: repetir el DNI no gasta otra consulta. */
    private static final long CACHE_MS = 10 * 60_000L;
    private record EnCache(Resultado resultado, long hasta) {}
    private static final java.util.Map<String, EnCache> CACHE = new java.util.concurrent.ConcurrentHashMap<>();

    private VerificacionIdentidad() {}

    /** Sin RENIEC: en modo prueba se usa la simulación rotulada; en producción, el DNI no se da por verificado. */
    private static Resultado sinReniec(String dni, String motivo) {
        if (com.gamelab.ModoPrueba.activo()) return conEstrategia(new VerificacionSimulada(), dni, ROTULO_SIMULACION + " " + motivo);
        System.out.println("[DNI] " + motivo + " No se verifica el DNI (producción).");
        return new Resultado(Estado.NO_DISPONIBLE, null, "", false, NO_DISPONIBLE);
    }

    private static synchronized boolean hayCupo() {
        long ahora = System.currentTimeMillis();
        while (!CONSULTAS.isEmpty() && ahora - CONSULTAS.peekFirst() > 60_000) CONSULTAS.pollFirst();
        if (CONSULTAS.size() >= MAX_CONSULTAS_MINUTO) return false;
        CONSULTAS.addLast(ahora);
        return true;
    }

    public static Resultado verificar(String dni) {
        if (dni == null || !dni.matches("[0-9]{8}"))
            return new Resultado(Estado.INVALIDO, null, "", false, "El DNI debe tener exactamente 8 dígitos (solo números).");
        if (GeneradorDniSintetico.getInstance().esSintetico(dni))
            return conEstrategia(new VerificacionSimulada(), dni, ROTULO_SIMULACION + " DNI sintético creado por el generador.");

        Properties config = configuracion();
        String token = valor("RENIEC_API_TOKEN", config, "reniec.token", "");
        if (token.isEmpty()) return sinReniec(dni, "No hay token de RENIEC configurado.");
        EnCache guardado = CACHE.get(dni);
        if (guardado != null && guardado.hasta() > System.currentTimeMillis()) return guardado.resultado();
        if (!hayCupo()) return sinReniec(dni, "Se alcanzó el tope de consultas a RENIEC por minuto.");
        try {
            VerificadorDni reniec = new VerificacionReniec(valor("RENIEC_API_URL", config, "reniec.url", "https://api.decolecta.com/v1/reniec/dni"), token);
            Optional<Persona> p = reniec.verificar(dni);
            Resultado r = p.map(persona -> new Resultado(Estado.VERIFICADO, persona, reniec.fuente(), false, "Identidad verificada con RENIEC (Decolecta)."))
                    .orElseGet(() -> new Resultado(Estado.NO_ENCONTRADO, null, reniec.fuente(), false, "RENIEC no encontró datos para ese DNI. Revisa el número."));
            if (CACHE.size() > 5_000) CACHE.clear();
            CACHE.put(dni, new EnCache(r, System.currentTimeMillis() + CACHE_MS));
            return r;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return sinReniec(dni, "La consulta a RENIEC se interrumpió.");
        } catch (Exception e) {
            return sinReniec(dni, "RENIEC no respondió (" + e.getClass().getSimpleName() + ").");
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
