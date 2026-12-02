package com.gamelab.patrones.comportamiento.strategy;

import java.time.DateTimeException;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * STRATEGY — registro de los métodos de pago y sus estrategias concretas.
 *
 * Funciona además como lista blanca: una clave no registrada se rechaza.
 */
public final class MetodosPago {

    private static final Map<String, MetodoPago> REGISTRO = new LinkedHashMap<>();
    private static final Set<String> BANCOS = Set.of("BCP", "Interbank", "BBVA", "Scotiabank", "BanBif", "Banco de la Nación");

    static {
        registrar(new Tarjeta());
        registrar(new BilleteraMovil("YAPE", "Yape"));
        registrar(new BilleteraMovil("PLIN", "Plin"));
        registrar(new Transferencia());
        registrar(new Efectivo());
        registrar(new PagoQr());
    }

    private MetodosPago() {}

    private static void registrar(MetodoPago metodo) { REGISTRO.put(metodo.clave(), metodo); }

    public static MetodoPago de(String clave) {
        MetodoPago metodo = clave == null ? null : REGISTRO.get(clave);
        if (metodo == null) throw new IllegalArgumentException("Método de pago no disponible");
        return metodo;
    }

    /** Los pedidos antiguos guardan claves que ya no están registradas: esos se pagaron por adelantado. */
    public static boolean pagaAlRecibir(String clave) {
        MetodoPago metodo = REGISTRO.get(clave);
        return metodo != null && metodo.pagaAlRecibir();
    }

    /** El pago con QR no se registra a mano: lo confirma la pasarela (ver ProveedorQr). */
    public static boolean esQr(String clave) { return "QR".equals(clave); }

    private static String texto(Map<String, String> datos, String campo) {
        return datos.getOrDefault(campo, "").strip();
    }

    /** Tarjeta de crédito o débito: se validan los datos y solo se guardan marca, tipo y últimos 4 dígitos. */
    private static final Set<String> MARCAS_POS = Set.of("Visa", "Mastercard", "American Express", "Diners Club");

    /**
     * Tarjeta cobrada en el POS del mostrador: el vendedor NO escribe el número completo ni el CVV
     * (el cobro lo hace el POS). Solo se registran marca, tipo, últimos 4 dígitos y la operación del voucher.
     */
    public static String resumenPos(Map<String, String> datos) {
        String tipo = texto(datos, "tarjetaTipo");
        if (!Set.of("CREDITO", "DEBITO").contains(tipo)) throw new IllegalArgumentException("Elige tarjeta de crédito o débito");
        String marca = texto(datos, "tarjetaMarca");
        if (!MARCAS_POS.contains(marca)) throw new IllegalArgumentException("Elige la marca de la tarjeta");
        String ultimos = texto(datos, "tarjetaUltimos4");
        if (!ultimos.matches("[0-9]{4}")) throw new IllegalArgumentException("Escribe los últimos 4 dígitos de la tarjeta (vienen en el voucher)");
        String operacion = texto(datos, "posOperacion");
        if (!operacion.matches("[0-9]{4,12}")) throw new IllegalArgumentException("Escribe el número de operación del voucher del POS (4 a 12 dígitos)");
        return marca + (tipo.equals("CREDITO") ? " crédito" : " débito") + " •••• " + ultimos + " · POS op. " + operacion;
    }

    private static final class Tarjeta implements MetodoPago {
        @Override public String clave() { return "TARJETA"; }
        @Override public String etiqueta() { return "Tarjeta"; }

        @Override
        public String resumen(Map<String, String> datos) {
            String tipo = texto(datos, "tarjetaTipo");
            if (!Set.of("CREDITO", "DEBITO").contains(tipo)) throw new IllegalArgumentException("Elige tarjeta de crédito o débito");
            if (!texto(datos, "tarjetaTitular").matches("[\\p{L} .'-]{2,60}")) throw new IllegalArgumentException("Escribe el nombre del titular de la tarjeta");
            String numero = texto(datos, "tarjetaNumero").replaceAll("[ -]", "");
            String marca = marca(numero);
            if (marca == null || !pasaLuhn(numero)) throw new IllegalArgumentException("El número de tarjeta no es válido");
            if (!vigente(texto(datos, "tarjetaVencimiento"))) throw new IllegalArgumentException("Revisa el vencimiento de la tarjeta (MM/AA)");
            if (!texto(datos, "tarjetaCvv").matches(marca.equals("American Express") ? "[0-9]{4}" : "[0-9]{3}")) throw new IllegalArgumentException("Revisa el código de seguridad (CVV)");
            return marca + (tipo.equals("CREDITO") ? " crédito" : " débito") + " •••• " + numero.substring(numero.length() - 4);
        }

        private static String marca(String n) {
            if (n.matches("4([0-9]{12}|[0-9]{15})")) return "Visa";
            if (n.matches("(5[1-5][0-9]{14}|2(22[1-9]|2[3-9][0-9]|[3-6][0-9]{2}|7[01][0-9]|720)[0-9]{12})")) return "Mastercard";
            if (n.matches("3[47][0-9]{13}")) return "American Express";
            if (n.matches("3(0[0-5]|[68][0-9])[0-9]{11}")) return "Diners Club";
            return null;
        }

        private static boolean pasaLuhn(String n) {
            int suma = 0;
            for (int i = 0; i < n.length(); i++) {
                int d = n.charAt(n.length() - 1 - i) - '0';
                suma += i % 2 == 0 ? d : d * 2 > 9 ? d * 2 - 9 : d * 2;
            }
            return suma % 10 == 0;
        }

        private static boolean vigente(String mmAa) {
            if (!mmAa.matches("[0-9]{2}/[0-9]{2}")) return false;
            try {
                YearMonth vence = YearMonth.of(2000 + Integer.parseInt(mmAa.substring(3)), Integer.parseInt(mmAa.substring(0, 2)));
                YearMonth hoy = YearMonth.now(ZoneId.of("America/Lima"));
                return !vence.isBefore(hoy) && !vence.isAfter(hoy.plusYears(20));
            } catch (DateTimeException e) {
                return false;
            }
        }
    }

    /** Yape y Plin piden lo mismo: celular y código de aprobación. El código no se guarda. */
    private record BilleteraMovil(String clave, String etiqueta) implements MetodoPago {
        @Override
        public String resumen(Map<String, String> datos) {
            // Pago real: el cliente pagó al Yape de GameLab y manda el número de operación; GameLab lo verifica a mano.
            String operacion = texto(datos, "billeteraOperacion");
            if (!operacion.isEmpty()) {
                if (!operacion.matches("[0-9]{6,12}")) throw new IllegalArgumentException("El número de operación debe tener de 6 a 12 dígitos");
                return "Operación •••• " + operacion.substring(operacion.length() - 4);
            }
            String celular = texto(datos, "billeteraCelular");
            if (!celular.matches("9[0-9]{8}")) throw new IllegalArgumentException("El celular debe tener 9 dígitos y empezar con 9");
            if (!texto(datos, "billeteraCodigo").matches("[0-9]{6}")) throw new IllegalArgumentException("El código de aprobación debe tener 6 dígitos");
            return "Celular ••• ••• " + celular.substring(6);
        }
    }

    /** Transferencia: se guardan el banco y los últimos 4 dígitos de la operación. */
    private static final class Transferencia implements MetodoPago {
        @Override public String clave() { return "TRANSFERENCIA"; }
        @Override public String etiqueta() { return "Transferencia bancaria"; }

        @Override
        public String resumen(Map<String, String> datos) {
            String banco = texto(datos, "transferenciaBanco");
            if (!BANCOS.contains(banco)) throw new IllegalArgumentException("Elige el banco de la transferencia");
            String operacion = texto(datos, "transferenciaOperacion");
            if (!operacion.matches("[0-9]{6,12}")) throw new IllegalArgumentException("El número de operación debe tener de 6 a 12 dígitos");
            return banco + " · operación •••• " + operacion.substring(operacion.length() - 4);
        }
    }

    /** Efectivo: no pide datos y se cobra al entregar el pedido. */
    private static final class Efectivo implements MetodoPago {
        @Override public String clave() { return "EFECTIVO"; }
        @Override public String etiqueta() { return "Efectivo"; }
        @Override public boolean pagaAlRecibir() { return true; }

        @Override
        public String resumen(Map<String, String> datos) {
            return "RECOJO".equals(datos.get("entrega")) ? "Al recoger en tienda" : "Contra entrega en domicilio";
        }
    }

    /** QR: no pide datos en el formulario; el pago se hace después, escaneando el QR del pedido. */
    private static final class PagoQr implements MetodoPago {
        @Override public String clave() { return "QR"; }
        @Override public String etiqueta() { return "tarjeta (Mercado Pago)"; }

        @Override
        public String resumen(Map<String, String> datos) {
            return "Pendiente de escanear el QR";
        }
    }
}
