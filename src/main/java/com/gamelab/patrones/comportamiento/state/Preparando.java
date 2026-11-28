package com.gamelab.patrones.comportamiento.state;

import com.gamelab.tienda.TiendaRepository;
import java.util.Map;

/** STATE — en preparación: se envía con transportista y guía, o queda listo para recojo. */
class Preparando implements EstadoPedido {

    @Override public String nombre() { return "PREPARANDO"; }

    @Override
    public String siguiente(PedidoTienda p) {
        return (p.esRecojo() ? new ListoRecojo() : new Enviado()).nombre();
    }

    @Override
    public void avanzar(PedidoTienda p, Map<String, String> datos) {
        if (!p.esRecojo()) {
            p.registrarEnvio(TiendaRepository.campo(datos, "transportista", 2, 80),
                             TiendaRepository.campo(datos, "seguimiento", 3, 100));
        }
        EstadoPedido nuevo = p.esRecojo() ? new ListoRecojo() : new Enviado();
        p.cambiarEstado(nuevo);
        p.anotar("Estado: " + nuevo.nombre().replace('_', ' '));
    }
}
