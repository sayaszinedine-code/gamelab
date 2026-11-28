package com.gamelab.patrones.estructural.adapter;

import com.gamelab.model.Json;
import com.gamelab.patrones.comportamiento.chain.ModeloLenguaje;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.stream.Collectors;

/**
 * PATRÓN ADAPTER  (familia: estructural)
 *
 * El chat espera un ModeloLenguaje («dame instrucciones y conversación, te devuelvo texto»).
 * Groq y DeepSeek hablan HTTP + JSON en formato OpenAI (Bearer token, messages, choices[0]…).
 * Este adaptador traduce entre los dos. Cambiar de empresa es cambiar una línea de
 * config/ia.properties; el chat (ConsultaIA) no se entera.
 *
 *   ia.proveedor=groq            groq | deepseek
 *   groq.apiKey=gsk_…            (o variable de entorno GROQ_API_KEY, que tiene prioridad)
 *   groq.modelo=openai/gpt-oss-120b
 *   deepseek.apiKey=sk-…         (o DEEPSEEK_API_KEY)
 *   deepseek.modelo=deepseek-flash
 *   ia.timeoutSegundos=25
 *
 * El archivo se relee cada 30 s: pegar una clave no requiere reiniciar. La clave nunca se
 * escribe en el registro. Documentación revisada el 2026-11-28 (Groq y DeepSeek).
 */
public final class ChatIAAdapter implements ModeloLenguaje {

    /** Lo que cambia de una empresa a otra. */
    public enum Proveedor {
        // Groq: capa gratuita, sin tarjeta. https://console.groq.com/docs/openai
        // gpt-oss-120b razona antes de responder: «low» lo hace rápido; esos tokens cuentan en max_tokens.
        // (Los modelos Llama de Groq son de plan empresarial: con la cuenta gratuita dan 404.)
        GROQ("Groq", "https://api.groq.com/openai/v1/chat/completions", "openai/gpt-oss-120b", "GROQ_API_KEY",
            "\"reasoning_effort\":\"low\",", 1500),
        // DeepSeek: de pago. thinking desactivado = responde directo, más rápido y barato.
        DEEPSEEK("DeepSeek", "https://api.deepseek.com/chat/completions", "deepseek-flash", "DEEPSEEK_API_KEY",
            "\"thinking\":{\"type\":\"disabled\"},", 700);

        private final String nombre, url, modeloPorDefecto, variableEntorno, extra;
        private final int maxTokens;
        Proveedor(String nombre, String url, String modelo, String env, String extra, int maxTokens) {
            this.nombre = nombre; this.url = url; this.modeloPorDefecto = modelo; this.variableEntorno = env; this.extra = extra; this.maxTokens = maxTokens;
        }
        public String nombre() { return nombre; }
        public String url() { return url; }
        String prefijo() { return name().toLowerCase(Locale.ROOT); }

        static Proveedor de(String clave) {
            for (Proveedor p : values()) if (p.prefijo().equalsIgnoreCase(clave == null ? "" : clave.strip())) return p;
            return GROQ;
        }
    }

    private static final HttpClient CLIENT = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NEVER).build();

    private record Config(Proveedor proveedor, String clave, String modelo, int timeout) {}

    private final Path archivo;
    private volatile Config config;
    private volatile long leido = 0;

    public ChatIAAdapter() { this(Path.of(System.getProperty("ia.config", "config/ia.properties"))); }
    public ChatIAAdapter(Path archivo) { this.archivo = archivo; }

    private Config config() {
        if (config != null && System.currentTimeMillis() - leido < 30_000) return config;
        Properties p = new Properties();
        if (Files.exists(archivo)) {
            try (var r = Files.newBufferedReader(archivo, StandardCharsets.UTF_8)) { p.load(r); }
            catch (IOException e) { /* sin archivo legible = sin IA */ }
        }
        Proveedor prov = Proveedor.de(p.getProperty("ia.proveedor", "groq"));
        String clave = System.getenv(prov.variableEntorno);
        if (clave == null || clave.isBlank()) clave = p.getProperty(prov.prefijo() + ".apiKey", "");
        int timeout;
        try { timeout = Math.max(5, Math.min(60, Integer.parseInt(p.getProperty("ia.timeoutSegundos", "25").strip()))); }
        catch (NumberFormatException e) { timeout = 25; }
        String modelo = p.getProperty(prov.prefijo() + ".modelo", "").strip();
        config = new Config(prov, clave.strip(), modelo.isEmpty() ? prov.modeloPorDefecto : modelo, timeout);
        leido = System.currentTimeMillis();
        return config;
    }

    @Override public boolean disponible() { return !config().clave().isEmpty(); }

    @Override public String nombre() { return config().proveedor().nombre(); }

    /** Cuerpo JSON en formato OpenAI. Público para que la Demo compruebe qué se manda a cada empresa. */
    public static String cuerpo(Proveedor prov, String modelo, String instrucciones, List<Turno> conversacion) {
        String mensajes = "{\"role\":\"system\",\"content\":\"" + Json.esc(instrucciones) + "\"}"
            + conversacion.stream()
                .map(t -> ",{\"role\":\"" + ("assistant".equals(t.rol()) ? "assistant" : "user") + "\",\"content\":\"" + Json.esc(t.texto()) + "\"}")
                .collect(Collectors.joining());
        return "{\"model\":\"" + Json.esc(modelo) + "\",\"messages\":[" + mensajes + "]," + prov.extra
            + "\"response_format\":{\"type\":\"json_object\"},\"max_tokens\":" + prov.maxTokens + ",\"temperature\":0.4,\"stream\":false}";
    }

    @Override public String completar(String instrucciones, List<Turno> conversacion) throws IOException {
        Config c = config();
        if (c.clave().isEmpty()) throw new IllegalStateException("Falta " + c.proveedor().prefijo() + ".apiKey");
        // -Dia.url solo para pruebas locales (una IA simulada); en uso normal no se toca.
        URI url = URI.create(System.getProperty("ia.url", c.proveedor().url()));
        HttpRequest req = HttpRequest.newBuilder(url)
            .timeout(Duration.ofSeconds(c.timeout()))
            .header("Authorization", "Bearer " + c.clave())
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(cuerpo(c.proveedor(), c.modelo(), instrucciones, conversacion), StandardCharsets.UTF_8))
            .build();
        HttpResponse<String> res;
        try { res = CLIENT.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IOException("Consulta interrumpida"); }
        if (res.statusCode() != 200) throw new IOException(c.proveedor().nombre() + " " + motivo(res.statusCode()));
        return contenido(res.body());
    }

    /** choices[0].message.content; puede haber líneas vacías de keep-alive antes del JSON. */
    static String contenido(String cuerpo) throws IOException {
        try {
            Map<?, ?> json = (Map<?, ?>) Json.parse(cuerpo.strip());
            List<?> choices = (List<?>) json.get("choices");
            Map<?, ?> eleccion = (Map<?, ?>) choices.get(0);
            if ("length".equals(eleccion.get("finish_reason"))) throw new IOException("Respuesta cortada por longitud");
            Object texto = ((Map<?, ?>) eleccion.get("message")).get("content");
            if (!(texto instanceof String s) || s.isBlank()) throw new IOException("Respuesta vacía");
            return s;
        } catch (ClassCastException | NullPointerException | IndexOutOfBoundsException | IllegalArgumentException e) {
            throw new IOException("Respuesta con formato inesperado");
        }
    }

    /** Códigos documentados por Groq y DeepSeek, en palabras (sin repetir el cuerpo, que podría traer datos). */
    static String motivo(int estado) {
        return switch (estado) {
            case 400, 422 -> "HTTP " + estado + ": solicitud inválida (¿modelo bien escrito?)";
            case 401 -> "HTTP 401: clave inválida";
            case 402 -> "HTTP 402: la cuenta no tiene saldo";
            case 403, 404 -> "HTTP " + estado + ": modelo no disponible para esta cuenta";
            case 413 -> "HTTP 413: solicitud demasiado grande";
            case 429 -> "HTTP 429: límite de uso alcanzado (cuota gratuita)";
            case 498, 500, 502, 503 -> "HTTP " + estado + ": el servicio no está disponible ahora";
            default -> "HTTP " + estado;
        };
    }
}
