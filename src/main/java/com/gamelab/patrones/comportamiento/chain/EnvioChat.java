package com.gamelab.patrones.comportamiento.chain;

import com.gamelab.patrones.comportamiento.strategy.TarifasEnvio;
import com.gamelab.tienda.UbigeoPeru;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Eslabón: «¿cuánto cuesta el envío a Arequipa?», «hacen delivery?», «puedo recoger?».
 * Si menciona un departamento cotiza con las estrategias reales de TarifasEnvio.
 */
public final class EnvioChat extends ManejadorChat {

    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("EEE d 'de' MMM", Locale.forLanguageTag("es-PE"));

    @Override protected boolean puedeAtender(Consulta c) {
        return c.menciona("envi", "delivery", "despacho", "entrega", "recoger", "recojo", "olva", "shalom", "courier", "llega a", "mandan", "tienda fisica", "direccion de la tienda", "donde queda")
            || departamento(c) != null;
    }

    /** Departamento del Perú mencionado en el mensaje (comparando sin tildes). */
    static String departamento(Consulta c) {
        String t = " " + c.normal() + " ";
        for (String d : UbigeoPeru.departamentos()) if (t.contains(" " + Consulta.normalizar(d) + " ")) return d;
        return null;
    }

    @Override protected RespuestaChat responder(Consulta c) {
        String corte = TarifasEnvio.HORA_CORTE.toString();
        if (c.menciona("recoger", "recojo", "tienda fisica", "direccion de la tienda", "donde queda"))
            return new RespuestaChat("envio", "Puedes recoger gratis en " + TarifasEnvio.TIENDA + ". Queda listo al día hábil siguiente; trae tu DNI.")
                .enlace("Ir al carrito", "#/carrito");
        String dep = departamento(c);
        if (dep != null) {
            var destino = UbigeoPeru.capital(dep);
            String opciones = TarifasEnvio.cotizar(destino, BigDecimal.ZERO).stream()
                .filter(o -> !"RECOJO".equals(o.tarifa().clave()))
                .map(o -> o.tarifa().etiqueta() + ": " + (o.costo().signum() == 0 ? "gratis" : "$" + o.costo().toPlainString())
                    + ", llega entre el " + DIA.format(o.desde()) + " y el " + DIA.format(o.hasta()))
                .collect(Collectors.joining("; "));
            return new RespuestaChat("envio", "Envío a " + (destino.provincia().equals(dep) ? dep : destino.provincia() + " (" + dep + ")") + ": " + opciones + (opciones.endsWith(".") ? "" : ".")
                + (destino.zona() == UbigeoPeru.Zona.LIMA ? " El delivery es gratis desde $1,500." : "")
                + " Pedidos pagados después de las " + corte + " salen al día hábil siguiente.")
                .enlace("Ir al carrito", "#/carrito").sugerir("¿Cómo puedo pagar?");
        }
        return new RespuestaChat("envio", "Enviamos a todo el Perú. En Lima y Callao: Delivery GameLab ($6, gratis desde $1,500, 1-2 días hábiles). En provincias: Olva a domicilio o Shalom para recoger en agencia (2 a 8 días según la zona). También puedes recoger gratis en nuestra tienda de Lince. Pedidos pagados después de las " + corte + " salen al día hábil siguiente.")
            .enlace("Ir al carrito", "#/carrito").sugerir("Envío a Arequipa", "Envío a Cusco", "¿Puedo recoger en tienda?");
    }
}
