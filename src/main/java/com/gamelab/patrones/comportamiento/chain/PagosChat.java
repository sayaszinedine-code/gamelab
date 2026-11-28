package com.gamelab.patrones.comportamiento.chain;

import com.gamelab.patrones.comportamiento.strategy.MetodosPago;

/**
 * Eslabón: «¿cómo pago?», «aceptan yape?», «puedo pagar en cuotas?». Los nombres salen de
 * las estrategias registradas en MetodosPago (si cambia un método, el chat lo sigue).
 */
public final class PagosChat extends ManejadorChat {

    @Override protected boolean puedeAtender(Consulta c) {
        return c.menciona("pag", "tarjeta", "yape", "plin", "cuotas", "visa", "mastercard", "mercado pago", "transferencia", "efectivo", "contra entrega", "boleta", "factura");
    }

    @Override protected RespuestaChat responder(Consulta c) {
        String tarjeta = MetodosPago.de("QR").etiqueta(), yape = MetodosPago.de("YAPE").etiqueta(), plin = MetodosPago.de("PLIN").etiqueta();
        String texto;
        if (c.menciona("yape", "plin"))
            texto = "Con " + yape + " o " + plin + ": en el pago eliges esa opción, escaneas el QR desde tu celular y pagas el monto exacto. Nuestro equipo verifica el pago y tu pedido pasa a confirmado; mientras tanto lo verás como «por verificar».";
        else if (c.menciona("boleta", "factura"))
            texto = "Al confirmar el pago emitimos tu comprobante: boleta con tu DNI o factura con RUC (con IGV desglosado). Lo puedes abrir desde el seguimiento del pedido.";
        else if (c.menciona("efectivo", "transferencia", "contra entrega"))
            texto = "En la tienda online pagas con " + tarjeta + " o con " + yape + "/" + plin + ". Si compras en nuestra tienda física con un vendedor, también aceptamos efectivo y transferencia bancaria.";
        else
            texto = "Puedes pagar de dos formas: con " + tarjeta + ", de crédito o débito y también en cuotas (GameLab nunca ve los datos de tu tarjeta), o con " + yape + "/" + plin + " escaneando el QR. En la tienda física el vendedor también acepta efectivo y transferencia.";
        return new RespuestaChat("pagos", texto).enlace("Ir al carrito", "#/carrito").sugerir("¿Cuánto cuesta el envío?", "¿Dónde está mi pedido?");
    }
}
