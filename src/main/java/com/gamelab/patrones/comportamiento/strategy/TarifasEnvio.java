package com.gamelab.patrones.comportamiento.strategy;

import com.gamelab.tienda.UbigeoPeru.Destino;
import com.gamelab.tienda.UbigeoPeru.Zona;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.MonthDay;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * STRATEGY — registro de las formas de entrega y sus estrategias concretas.
 *
 * Funciona además como lista blanca: una clave no registrada se rechaza. El cálculo de
 * fechas (días hábiles en Lima, sin domingos ni feriados nacionales) es común a todas.
 */
public final class TarifasEnvio {

    public static final ZoneId LIMA = ZoneId.of("America/Lima");
    /** Pedidos confirmados después de esta hora empiezan a contar desde el día hábil siguiente. */
    public static final LocalTime HORA_CORTE = LocalTime.of(15, 0);
    /** Dirección de la tienda para el recojo (de prueba). */
    public static final String TIENDA = "Tienda GameLab · Av. Arequipa 2450, Lince, Lima (dirección de prueba) · lun. a sáb. de 10:00 a 20:00";

    private static final Map<String, TarifaEnvio> REGISTRO = new LinkedHashMap<>();

    static {
        registrar(new RecojoTienda());
        registrar(new DeliveryLima());
        registrar(new CourierDomicilio());
        registrar(new AgenciaProvincia());
    }

    private TarifasEnvio() {}

    private static void registrar(TarifaEnvio t) { REGISTRO.put(t.clave(), t); }

    public static TarifaEnvio de(String clave) {
        TarifaEnvio t = clave == null ? null : REGISTRO.get(clave);
        if (t == null) throw new IllegalArgumentException("Elige cómo quieres recibir tu pedido");
        return t;
    }

    /** Opción de entrega ya cotizada para un destino. */
    public record Opcion(TarifaEnvio tarifa, BigDecimal costo, LocalDate desde, LocalDate hasta, String detalle) {}

    /** Todas las estrategias que llegan a ese destino (null = solo el recojo en tienda). */
    public static List<Opcion> cotizar(Destino destino, BigDecimal subtotal) {
        List<Opcion> out = new ArrayList<>();
        for (TarifaEnvio t : REGISTRO.values())
            if (t.cubre(destino)) out.add(cotizar(t, destino, subtotal));
        return out;
    }

    public static Opcion cotizar(TarifaEnvio t, Destino destino, BigDecimal subtotal) {
        if (!t.cubre(destino)) throw new IllegalArgumentException(t.etiqueta() + " no llega a " + (destino == null ? "ese destino" : destino.provincia()) + ". Elige otra forma de entrega.");
        int[] d = t.dias(destino);
        LocalDate base = inicio(ZonedDateTime.now(LIMA));
        return new Opcion(t, t.costo(destino, subtotal), sumarHabiles(base, d[0]), sumarHabiles(base, d[1]), t.detalle(destino));
    }

    // ---------------------------------------------------------------- calendario

    /** Día desde el que se cuentan los plazos: hoy si es hábil y antes del corte; si no, el siguiente hábil. */
    static LocalDate inicio(ZonedDateTime ahora) {
        LocalDate dia = ahora.toLocalDate();
        if (!habil(dia) || ahora.toLocalTime().isAfter(HORA_CORTE)) dia = sumarHabiles(dia, 1);
        return dia;
    }

    static LocalDate sumarHabiles(LocalDate desde, int dias) {
        LocalDate d = desde;
        for (int i = 0; i < dias; ) { d = d.plusDays(1); if (habil(d)) i++; }
        return d;
    }

    private static final Set<MonthDay> FERIADOS = Set.of(
        MonthDay.of(1, 1), MonthDay.of(5, 1), MonthDay.of(6, 7), MonthDay.of(6, 29), MonthDay.of(7, 23), MonthDay.of(7, 28), MonthDay.of(7, 29),
        MonthDay.of(8, 6), MonthDay.of(8, 30), MonthDay.of(10, 8), MonthDay.of(11, 1), MonthDay.of(12, 8), MonthDay.of(12, 9), MonthDay.of(12, 25));

    /** Lunes a sábado, sin feriados nacionales del Perú (incluye Jueves y Viernes Santo). */
    static boolean habil(LocalDate d) {
        if (d.getDayOfWeek() == DayOfWeek.SUNDAY || FERIADOS.contains(MonthDay.from(d))) return false;
        LocalDate pascua = pascua(d.getYear());
        return !d.equals(pascua.minusDays(3)) && !d.equals(pascua.minusDays(2));
    }

    /** Domingo de Pascua (algoritmo de Meeus/Butcher). */
    private static LocalDate pascua(int y) {
        int a = y % 19, b = y / 100, c = y % 100, d = b / 4, e = b % 4, f = (b + 8) / 25, g = (b - f + 1) / 3;
        int h = (19 * a + b - d - g + 15) % 30, i = c / 4, k = c % 4, l = (32 + 2 * e + 2 * i - h - k) % 7, m = (a + 11 * h + 22 * l) / 451;
        return LocalDate.of(y, (h + l - 7 * m + 114) / 31, (h + l - 7 * m + 114) % 31 + 1);
    }

    private static String digitos(int n) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < n; i++) s.append(ThreadLocalRandom.current().nextInt(10));
        return s.toString();
    }

    private static BigDecimal usd(String v) { return new BigDecimal(v); }

    // ---------------------------------------------------------------- estrategias concretas

    /** Recojo en la tienda de Lince: gratis, listo al día hábil siguiente. */
    static final class RecojoTienda implements TarifaEnvio {
        public String clave() { return "RECOJO"; }
        public String etiqueta() { return "Recojo en tienda"; }
        public String transportista() { return ""; }
        public boolean aDomicilio() { return false; }
        public boolean cubre(Destino d) { return true; }
        public BigDecimal costo(Destino d, BigDecimal subtotal) { return BigDecimal.ZERO.setScale(2); }
        public int[] dias(Destino d) { return new int[]{1, 1}; }
        public String detalle(Destino d) { return TIENDA + ". Trae tu DNI."; }
        public String guiaSugerida(String numero) { return ""; }
    }

    /** Reparto propio en Lima Metropolitana y Callao; gratis desde USD 1,500. */
    static final class DeliveryLima implements TarifaEnvio {
        static final BigDecimal GRATIS_DESDE = usd("1500");
        public String clave() { return "LIMA"; }
        public String etiqueta() { return "Delivery GameLab (Lima y Callao)"; }
        public String transportista() { return "GameLab Delivery"; }
        public boolean aDomicilio() { return true; }
        public boolean cubre(Destino d) { return d != null && d.zona() == Zona.LIMA; }
        public BigDecimal costo(Destino d, BigDecimal subtotal) { return subtotal != null && subtotal.compareTo(GRATIS_DESDE) >= 0 ? BigDecimal.ZERO.setScale(2) : usd("6.00"); }
        public int[] dias(Destino d) { return new int[]{1, 2}; }
        public String detalle(Destino d) { return "Motorizado de GameLab hasta tu puerta, de 9:00 a 19:00. Gratis desde USD 1,500."; }
        public String guiaSugerida(String numero) { return "GLD-" + numero.replace("GL-", ""); }
    }

    /** Olva Courier a domicilio en provincias: tarifa y plazo según la zona. */
    static final class CourierDomicilio implements TarifaEnvio {
        public String clave() { return "OLVA"; }
        public String etiqueta() { return "Olva Courier a domicilio"; }
        public String transportista() { return "Olva Courier"; }
        public boolean aDomicilio() { return true; }
        public boolean cubre(Destino d) { return d != null && d.zona() != Zona.LIMA; }
        public BigDecimal costo(Destino d, BigDecimal subtotal) {
            return switch (d.zona()) { case COSTA -> usd("12.00"); case SIERRA -> usd("15.00"); default -> usd("20.00"); };
        }
        public int[] dias(Destino d) {
            return switch (d.zona()) { case COSTA -> new int[]{2, 4}; case SIERRA -> new int[]{3, 5}; default -> new int[]{5, 8}; };
        }
        public String detalle(Destino d) { return "Olva entrega en tu dirección de " + d.provincia() + " y te llama antes de llegar. Pagas el envío aquí, no al courier."; }
        public String guiaSugerida(String numero) { return "OLV-" + digitos(9); }
    }

    /** Shalom: más barato, el cliente recoge en la agencia de su provincia con su DNI. */
    static final class AgenciaProvincia implements TarifaEnvio {
        public String clave() { return "SHALOM"; }
        public String etiqueta() { return "Shalom, recojo en agencia"; }
        public String transportista() { return "Shalom"; }
        public boolean aDomicilio() { return false; }
        public boolean cubre(Destino d) { return d != null && d.zona() != Zona.LIMA; }
        public BigDecimal costo(Destino d, BigDecimal subtotal) {
            return switch (d.zona()) { case COSTA -> usd("8.00"); case SIERRA -> usd("10.00"); default -> usd("14.00"); };
        }
        public int[] dias(Destino d) {
            return switch (d.zona()) { case COSTA -> new int[]{2, 3}; case SIERRA -> new int[]{3, 4}; default -> new int[]{4, 6}; };
        }
        public String detalle(Destino d) { return "Recoges en la agencia Shalom de " + d.provincia() + " con tu DNI y la clave que te enviamos."; }
        public String guiaSugerida(String numero) { return "SHL-" + digitos(8); }
    }
}
