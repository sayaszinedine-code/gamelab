package com.gamelab.patrones;

import com.gamelab.patrones.comportamiento.chain.*;
import com.gamelab.patrones.estructural.adapter.ChatIAAdapter;
import java.nio.file.Files;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Demostración del chatbot de la mascota: PATRÓN CHAIN OF RESPONSIBILITY (+ ADAPTER de la IA: Groq o DeepSeek).
 * No necesita MySQL ni internet: el catálogo, los pedidos y el modelo de lenguaje se inyectan;
 * la IA se reemplaza por un ModeloFalso que no gasta cuota.
 *
 *   javac --release 17 -d /tmp/gl-out $(find src/main/java src/test/java -name '*.java')
 *   java -cp /tmp/gl-out com.gamelab.patrones.ChatbotDemo
 */
public class ChatbotDemo {

    private static int correctas = 0;

    public static void main(String[] args) throws IOException {
        List<ProductoChat> catalogo = List.of(
            //               id      marca     modelo         precio stock gpu                 vram ram peso  hz   pant  cpu
            new ProductoChat("tuf",  "ASUS",   "TUF A15",      1199, 5, "RTX 4060",          8,  16, 2.20, 144, 15.6, "Ryzen 7"),
            new ProductoChat("nitro","Acer",   "Nitro V",       899, 3, "RTX 3050",          6,   8, 2.10, 144, 15.6, "i5"),
            new ProductoChat("rog",  "ASUS",   "ROG Strix G16",2399, 2, "RTX 4080",         12,  32, 2.50, 240, 16.0, "i9"),
            new ProductoChat("zen",  "ASUS",   "Zenbook 14",    999, 4, "Intel Arc",         0,  16, 1.20,  60, 14.0, "Core Ultra 7"),
            new ProductoChat("leg",  "Lenovo", "Legion 5",     1499, 0, "RTX 4070",          8,  16, 2.40, 165, 16.0, "Ryzen 7"),    // sin stock
            new ProductoChat("asp",  "Acer",   "Aspire 3",      499, 9, "Gráficos integrados",0, 8, 0.00,  60, 15.6, "i3"));        // peso desconocido (0)
        List<Map<String, String>> pedidosAna = List.of(
            Map.of("id", "p2", "numero", "GL-000012", "estado", "ENVIADO", "seguimiento", "OLV-123456789"),
            Map.of("id", "p1", "numero", "GL-000007", "estado", "ENTREGADO"));

        AsistenteGameLab bot = new AsistenteGameLab(() -> catalogo, u -> "ana".equals(u) ? pedidosAna : List.of());

        System.out.println("--- CHAIN OF RESPONSIBILITY: chatbot de la mascota ---");
        System.out.println("Cadena: " + String.join(" → ", bot.eslabones()));
        check("La cadena tiene 9 eslabones, IA en dos puntos y termina en PorDefecto",
            bot.eslabones().size() == 9 && bot.eslabones().get(8).equals("PorDefecto")
            && bot.eslabones().get(2).equals("ConsultaIA") && bot.eslabones().get(7).equals("ConsultaIA"));

        // ---- Saludo
        RespuestaChat r = hablar(bot, "¡Hola!", "ana");
        check("«¡Hola!» lo atiende Saludo", r.intencion().equals("saludo") && !r.sugerencias().isEmpty());
        check("Un saludo con pregunta no se queda en Saludo", !hablar(bot, "hola quiero una laptop gaming", "ana").intencion().equals("saludo"));

        // ---- Recomendar
        r = hablar(bot, "Recomiéndame una laptop gaming hasta $1500", "ana");
        check("Gaming hasta $1500 → Recomendar", r.intencion().equals("recomendar"));
        check("Solo trae laptops gaming con stock y ≤ $1500 (TUF A15, Nitro V)",
            ids(r).equals(List.of("tuf", "nitro")));
        check("Cada recomendada trae botón a su ficha", r.enlaces().stream().anyMatch(e -> e.href().equals("#/laptop/tuf")));
        check("La Legion 5 sin stock nunca se recomienda", !ids(hablar(bot, "laptop gaming", "ana")).contains("leg"));
        check("Presupuesto con «1.2k» se entiende como $1200", Consulta.de("tengo 1.2k", "ana").presupuesto() == 1200);
        check("Presupuesto «2000 dólares»", Consulta.de("algo de 2000 dolares", "ana").presupuesto() == 2000);
        r = hablar(bot, "algo liviano para la universidad", "ana");
        check("Para estudiar prioriza la más liviana (Zenbook 14 primero)", ids(r).get(0).equals("zen"));
        check("Un peso desconocido (0 kg) no cuenta como «liviana»", !ids(r).contains("asp"));
        r = hablar(bot, "laptop gaming hasta $500", "ana");
        check("Sin resultados sugiere la más económica que cumple", r.texto().startsWith("No encontré") && ids(r).equals(List.of("nitro")));

        // ---- Pagos
        r = hablar(bot, "¿Cómo puedo pagar?", "ana");
        check("Pagos usa los nombres de las estrategias de MetodosPago", r.intencion().equals("pagos") && r.texto().contains("Yape") && r.texto().contains("Mercado Pago"));
        check("«aceptan plin?» explica la verificación", hablar(bot, "aceptan plin?", "ana").texto().contains("verifica"));

        // ---- Envío
        r = hablar(bot, "¿Cuánto cuesta el envío a Cusco?", "ana");
        check("Envío a Cusco cotiza con TarifasEnvio (Olva y Shalom)", r.intencion().equals("envio") && r.texto().contains("Olva") && r.texto().contains("Shalom") && r.texto().contains("$"));
        check("Envío a Lima ofrece el Delivery GameLab", hablar(bot, "hacen delivery a lima", "ana").texto().contains("Delivery GameLab"));
        check("«¿puedo recoger en tienda?» da la dirección", hablar(bot, "¿puedo recoger en tienda?", "ana").texto().contains("Lince"));

        // ---- Pedido (va antes que Envío: «envío de mi pedido» es un pedido)
        r = hablar(bot, "¿Dónde está mi pedido?", "ana");
        check("Sin número muestra el pedido más reciente", r.intencion().equals("pedido") && r.texto().contains("GL-000012") && r.texto().contains("en camino"));
        check("…con botón al seguimiento", r.enlaces().get(0).href().equals("#/pedido/p2"));
        check("«envío de gl 7» lo atiende SeguirPedido, no EnvioChat", hablar(bot, "envío de gl 7", "ana").texto().contains("GL-000007"));
        check("Un número ajeno no se encuentra", hablar(bot, "seguimiento GL-000999", "ana").texto().contains("No encuentro"));
        check("Otro cliente no ve los pedidos de ana", hablar(bot, "mi pedido GL-000012", "beto").texto().startsWith("Aún no tienes pedidos"));

        // ---- Navegar y por defecto
        r = hablar(bot, "llévame al carrito", "ana");
        check("Navegar lleva al carrito", r.intencion().equals("navegar") && r.enlaces().get(0).href().equals("#/carrito"));
        check("«quiero comparar» → #/comparar", hablar(bot, "quiero comparar", "ana").enlaces().get(0).href().equals("#/comparar"));
        r = hablar(bot, "cuál es la capital de Francia", "ana");
        check("Lo desconocido cae en PorDefecto con sugerencias", r.intencion().equals("ayuda") && r.sugerencias().size() == 4);
        check("Mensaje vacío también responde", hablar(bot, "   ", "ana").intencion().equals("ayuda"));
        check("Mensajes larguísimos se recortan a 300 caracteres", Consulta.de("a".repeat(5000), "ana").texto().length() == Consulta.MAXIMO);

        // ---- JSON
        String json = hablar(bot, "laptop gaming hasta $1500", "ana").toJson();
        check("El JSON trae texto, enlaces, sugerencias y laptops", json.contains("\"texto\":") && json.contains("\"enlaces\":[{") && json.contains("\"laptops\":[{\"id\":\"tuf\""));
        check("El JSON escapa comillas", new RespuestaChat("x", "di \"hola\"").toJson().contains("di \\\"hola\\\""));

        conDeepSeek(catalogo, pedidosAna);

        System.out.println("Todo correcto: " + correctas + " comprobaciones.");
    }

    /** DeepSeek de mentira: guarda lo que recibió y devuelve lo que se le indique. */
    static final class ModeloFalso implements ModeloLenguaje {
        String respuesta = "{\"texto\":\"ok\"}";
        IOException error;
        int llamadas;
        String instrucciones;
        List<Turno> conversacion = List.of();
        public boolean disponible() { return true; }
        public String nombre() { return "Falsa"; }
        public String completar(String i, List<Turno> c) throws IOException {
            llamadas++; instrucciones = i; conversacion = new ArrayList<>(c);
            if (error != null) throw error;
            return respuesta;
        }
    }

    static final class RelojFijo extends Clock {
        Instant ahora = Instant.parse("2026-11-28T15:00:00Z");
        public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        public Clock withZone(java.time.ZoneId z) { return this; }
        public Instant instant() { return ahora; }
    }

    private static void conDeepSeek(List<ProductoChat> catalogo, List<Map<String, String>> pedidosAna) throws IOException {
        System.out.println("--- Con IA (ModeloFalso, híbrido) ---");
        ModeloFalso ia = new ModeloFalso();
        RelojFijo reloj = new RelojFijo();
        AsistenteGameLab bot = new AsistenteGameLab(() -> catalogo, u -> "ana".equals(u) ? pedidosAna : List.of(), ia,
            new LimiteIA(4, 100, 10 * 60_000L, reloj));

        // Pregunta abierta: la IA va ANTES que Recomendar.
        ia.respuesta = """
            {"texto":"La TUF A15 tiene RTX 4060, más potente que la RTX 3050 de la Nitro V.",
             "laptops":["tuf","nitro","inventada-9000"],
             "enlaces":[{"texto":"Ver catálogo","href":"#/catalogo"},{"texto":"Oferta","href":"https://sitio-malo.example"}],
             "sugerencias":["¿Cuál tiene mejor pantalla?"]}""";
        RespuestaChat r = hablar(bot, "¿Qué diferencia hay entre la TUF A15 y la Nitro V?", "ana");
        check("Pregunta abierta → ConsultaIA (intención «ia»)", r.intencion().equals("ia") && ia.llamadas == 1);
        check("La respuesta dice qué IA respondió (etiqueta del chat)", r.toJson().contains("\"fuente\":\"Falsa\""));
        check("Solo quedan laptops que existen (se descarta «inventada-9000»)", ids(r).equals(List.of("tuf", "nitro")));
        check("Enlaces externos se descartan; los de la tienda quedan", r.enlaces().stream().noneMatch(e -> e.href().startsWith("http"))
            && r.enlaces().stream().anyMatch(e -> e.href().equals("#/catalogo")));
        check("Con 2 laptops se agrega «Compararlas»", r.enlaces().stream().anyMatch(e -> e.href().equals("#/comparar")));
        check("El contexto lleva el catálogo con precios reales", ia.instrucciones.contains("tuf | ASUS TUF A15 | USD 1199"));
        check("…pero no las laptops sin stock ni el usuario", !ia.instrucciones.contains("Legion 5") && !ia.instrucciones.contains("ana"));
        check("…y las políticas salen de las estrategias (Yape, hora de corte)", ia.instrucciones.contains("Yape") && ia.instrucciones.contains("15:00"));

        // Repreguntas sobre lo anterior: van a la IA, que recuerda la conversación.
        ia.respuesta = "{\"texto\":\"La Nitro V es la más barata; su pantalla es de 144 Hz.\",\"laptops\":[\"nitro\"]}";
        check("«¿y la más barata de esas…?» va a la IA, no a Recomendar", hablar(bot, "¿y la más barata de esas tiene buena pantalla?", "ana").intencion().equals("ia"));
        check("«la primera tiene buena batería?» también", hablar(bot, "la primera tiene buena batería?", "ana").intencion().equals("ia"));
        check("Sin IA, la misma repregunta la sigue atendiendo una regla",
            !new AsistenteGameLab(() -> catalogo, u -> List.of()).responder("¿y la más barata de esas?", "ana").intencion().equals("ia"));
        reloj.ahora = reloj.ahora.plus(Duration.ofMinutes(11));   // empieza una ventana nueva de 10 min para la prueba del límite

        // Con un catálogo grande la IA solo ve un extracto: en la repregunta deben seguir las laptops de antes.
        List<ProductoChat> grande = new ArrayList<>();
        for (int i = 0; i < 60; i++)
            grande.add(new ProductoChat("gen" + i, "Genérica", "Modelo " + i, 400 + i, 5, "Radeon X", 12, 16, 1.0, 144, 15.6, "Ryzen 5"));
        grande.add(new ProductoChat("zz4070", "MSI", "Vector 17", 3000, 2, "RTX 4070", 8, 32, 3.0, 240, 17.0, "i9"));
        ModeloFalso ia2 = new ModeloFalso();
        AsistenteGameLab bot2 = new AsistenteGameLab(() -> grande, u -> List.of(), ia2, LimiteIA.porDefecto());
        hablar(bot2, "¿qué diferencia hay entre la RTX 4070 y la 4060?", "ana");
        check("La pregunta sobre RTX 4070 lleva esa laptop en el extracto", ia2.instrucciones.contains("zz4070 |"));
        hablar(bot2, "¿y la más barata de esas tiene buena pantalla?", "ana");
        check("En la repregunta el extracto sigue llevándola (usa las preguntas anteriores)", ia2.instrucciones.contains("zz4070 |"));
        check("Las instrucciones avisan que es un extracto (no decir «no tenemos»)", ia2.instrucciones.contains("extracto"));

        // Lo que las reglas saben responder NO gasta IA.
        int antes = ia.llamadas;
        check("«¿Cómo puedo pagar?» lo siguen respondiendo las reglas", hablar(bot, "¿Cómo puedo pagar?", "ana").intencion().equals("pagos"));
        check("«laptop gaming hasta $1500» sigue en Recomendar", hablar(bot, "laptop gaming hasta $1500", "ana").intencion().equals("recomendar"));
        check("…sin llamar a la IA", ia.llamadas == antes);

        // Pedidos: nunca salen del servidor (ni a Groq ni a DeepSeek).
        hablar(bot, "¿Dónde está mi pedido?", "ana");
        ia.respuesta = "{\"texto\":\"No tengo ese dato, pero te cuento qué hace GameLab.\"}";
        r = hablar(bot, "cuéntame un chiste de gatos", "ana");
        check("Lo que ninguna regla entiende va a la IA de respaldo", r.intencion().equals("ia"));
        check("La IA recibe la conversación previa", ia.conversacion.stream().anyMatch(t -> t.texto().contains("¿Cómo puedo pagar?")));
        check("…pero nada del pedido (ni GL-000012 ni la guía)", ia.conversacion.stream().noneMatch(t -> t.texto().contains("GL-0000") || t.texto().contains("OLV-")));

        // Fallos: la cadena sigue con PorDefecto.
        int antesDelFallo = ia.llamadas;
        ia.error = new IOException("HTTP 429: límite de uso alcanzado (cuota gratuita)");
        check("Si la IA falla (sin cuota), responde PorDefecto", hablar(bot, "cuál es la capital de Francia", "ana").intencion().equals("ayuda"));
        check("…y solo se intentó una vez, no en los dos eslabones", ia.llamadas == antesDelFallo + 1);
        ia.error = null; ia.respuesta = "{\"texto\":\"ya volví\"}";
        check("Tras un fallo, la IA se pausa 30 s (no se hace esperar al cliente)", hablar(bot, "¿qué diferencia hay entre OLED e IPS?", "ana").intencion().equals("ayuda") && ia.llamadas == antesDelFallo + 1);
        reloj.ahora = reloj.ahora.plusSeconds(31);
        ia.respuesta = "{roto";
        check("JSON roto del modelo → PorDefecto", hablar(bot, "cuál es la capital de Francia", "ana").intencion().equals("ayuda"));
        ia.respuesta = "Hola, te ayudo con laptops.";
        check("Texto plano del modelo se usa tal cual", hablar(bot, "cuál es la capital de Perú", "ana").texto().equals("Hola, te ayudo con laptops."));

        // Límite de uso: 4 por cliente cada 10 minutos (en esta ventana ana ya usó 4: chiste, Francia, roto, Perú).
        int antesDelLimite = ia.llamadas;
        check("Pasado el límite, ya no se llama a la IA", hablar(bot, "cuál es la capital de Chile", "ana").intencion().equals("ayuda") && ia.llamadas == antesDelLimite);
        check("Otro cliente tiene su propio cupo", hablar(bot, "cuál es la capital de Chile", "beto").intencion().equals("ia"));
        reloj.ahora = reloj.ahora.plus(Duration.ofMinutes(11));
        check("Pasados 10 minutos, ana vuelve a tener cupo", hablar(bot, "cuál es la capital de Chile", "ana").intencion().equals("ia"));

        bot.olvidar("ana");
        hablar(bot, "cuál es la capital de Bolivia", "ana");
        check("«↺» hace que la IA olvide la conversación", ia.conversacion.size() == 1);

        // Adapter: un solo adaptador para proveedores con formato OpenAI (Groq y DeepSeek).
        String cuerpo = "\n\n{\"id\":\"x\",\"choices\":[{\"index\":0,\"message\":{\"role\":\"assistant\",\"content\":\"{\\\"texto\\\":\\\"Hola\\\"}\"},\"finish_reason\":\"stop\"}]}";
        check("El adaptador lee choices[0].message.content (con keep-alive previo)", leer(cuerpo).equals("{\"texto\":\"Hola\"}"));
        boolean cortada = false;
        try { leer("{\"choices\":[{\"message\":{\"content\":\"{\\\"tex\"},\"finish_reason\":\"length\"}]}"); } catch (IOException e) { cortada = true; }
        check("Respuesta cortada por longitud = fallo (no se muestra a medias)", cortada);
        if (System.getenv("GROQ_API_KEY") == null && System.getenv("DEEPSEEK_API_KEY") == null)
            check("Sin clave, el adaptador no está disponible", !new ChatIAAdapter(Path.of("no-existe.properties")).disponible());
        Path cfg = Files.createTempFile("ia", ".properties");
        Files.writeString(cfg, "ia.proveedor=groq\ngroq.apiKey=gsk_prueba\n");
        ChatIAAdapter groq = new ChatIAAdapter(cfg);
        check("ia.proveedor=groq → usa Groq", groq.disponible() && groq.nombre().equals("Groq"));
        check("Groq apunta a api.groq.com/openai/v1", ChatIAAdapter.Proveedor.GROQ.url().equals("https://api.groq.com/openai/v1/chat/completions"));
        String cuerpoGroq = ChatIAAdapter.cuerpo(ChatIAAdapter.Proveedor.GROQ, "openai/gpt-oss-120b", "Responde en JSON", List.of(new ModeloLenguaje.Turno("user", "hola")));
        check("A Groq no se le manda «thinking» (parámetro solo de DeepSeek)", !cuerpoGroq.contains("thinking") && cuerpoGroq.contains("\"json_object\""));
        check("A DeepSeek sí, para que no razone (más rápido y barato)",
            ChatIAAdapter.cuerpo(ChatIAAdapter.Proveedor.DEEPSEEK, "deepseek-flash", "JSON", List.of()).contains("\"thinking\":{\"type\":\"disabled\"}"));
        Files.writeString(cfg, "ia.proveedor=deepseek\ndeepseek.apiKey=sk_prueba\n");
        check("ia.proveedor=deepseek → usa DeepSeek", new ChatIAAdapter(cfg).nombre().equals("DeepSeek"));
        Files.delete(cfg);
    }

    private static String leer(String cuerpo) throws IOException {
        try {
            var m = ChatIAAdapter.class.getDeclaredMethod("contenido", String.class);
            m.setAccessible(true);
            return (String) m.invoke(null, cuerpo);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof IOException io) throw io;
            throw new IllegalStateException(e.getCause());
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    private static RespuestaChat hablar(AsistenteGameLab bot, String msg, String usuario) {
        RespuestaChat r = bot.responder(msg, usuario);
        System.out.printf("  %-45s → %-10s %s%n", "«" + msg.strip() + "»", r.intencion(), r.texto().length() > 70 ? r.texto().substring(0, 70) + "…" : r.texto());
        return r;
    }

    private static List<String> ids(RespuestaChat r) { return r.laptops().stream().map(ProductoChat::id).toList(); }

    private static void check(String nombre, boolean ok) {
        System.out.printf("[%s] %s%n", ok ? " OK " : "FALLA", nombre);
        if (!ok) throw new AssertionError(nombre);
        correctas++;
    }
}
