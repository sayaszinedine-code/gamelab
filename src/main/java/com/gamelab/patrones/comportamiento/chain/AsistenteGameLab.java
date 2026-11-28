package com.gamelab.patrones.comportamiento.chain;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Arma la cadena del chatbot de la mascota y es el único punto que usa el servidor.
 *
 *   Saludo → SeguirPedido → ConsultaIA(preguntas abiertas) → Recomendar → PagosChat
 *          → EnvioChat → Navegar → ConsultaIA(respaldo) → PorDefecto
 *
 * El orden importa: lo más específico va primero («envío de mi pedido GL-000012» es un
 * pedido, no una pregunta general de envíos) y PorDefecto cierra la cadena.
 * Los pedidos nunca llegan a la IA: SeguirPedido los atiende antes, sin salir del servidor.
 * Sin modelo configurado (o si falla) los eslabones de IA se saltan y todo sigue con reglas.
 * El catálogo, los pedidos y el modelo se inyectan, así la Demo prueba la cadena sin MySQL ni internet.
 */
public final class AsistenteGameLab {

    private final ManejadorChat cabeza;
    private final HistorialChat historial = new HistorialChat();

    public AsistenteGameLab(Supplier<List<ProductoChat>> catalogo, Function<String, List<Map<String, String>>> pedidosDe) {
        this(catalogo, pedidosDe, ModeloLenguaje.NINGUNO, LimiteIA.porDefecto());
    }

    public AsistenteGameLab(Supplier<List<ProductoChat>> catalogo, Function<String, List<Map<String, String>>> pedidosDe,
                            ModeloLenguaje modelo, LimiteIA limite) {
        Semaphore simultaneas = new Semaphore(3);   // compartido por los dos eslabones de IA
        cabeza = new Saludo();
        cabeza.enlazar(new SeguirPedido(pedidosDe))
              .enlazar(new ConsultaIA(modelo, catalogo, historial, limite, simultaneas, ConsultaIA.preguntasAbiertas()))
              .enlazar(new Recomendar(catalogo))
              .enlazar(new PagosChat())
              .enlazar(new EnvioChat())
              .enlazar(new Navegar())
              .enlazar(new ConsultaIA(modelo, catalogo, historial, limite, simultaneas, ConsultaIA.respaldo()))
              .enlazar(new PorDefecto());
    }

    public RespuestaChat responder(String mensaje, String usuario) {
        Consulta c = Consulta.de(mensaje, usuario);
        RespuestaChat r = cabeza.atender(c);
        // La charla resuelta por las reglas también sirve de contexto a la IA, salvo lo de pedidos
        // (números GL, guías y estados no salen del servidor).
        if (!c.texto().isBlank() && !"pedido".equals(r.intencion())) historial.anotar(usuario, c.texto(), r.texto());
        return r;
    }

    /** Botón «↺» del chat: la IA olvida la conversación de ese cliente. */
    public void olvidar(String usuario) { historial.olvidar(usuario); }

    /** Nombres de los eslabones en orden (para la Demo y la exposición). */
    public List<String> eslabones() {
        List<String> out = new ArrayList<>();
        for (ManejadorChat m = cabeza; m != null; m = m.siguiente()) out.add(m.getClass().getSimpleName());
        return out;
    }
}
