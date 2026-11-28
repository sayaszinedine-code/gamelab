package com.gamelab.patrones.creacional.builder;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** "1234.50" → "MIL DOSCIENTOS TREINTA Y CUATRO CON 50/100 DÓLARES AMERICANOS", como en las boletas del Perú. */
final class MontoEnLetras {

    private static final String[] UNIDADES = {"", "UNO", "DOS", "TRES", "CUATRO", "CINCO", "SEIS", "SIETE", "OCHO", "NUEVE", "DIEZ",
        "ONCE", "DOCE", "TRECE", "CATORCE", "QUINCE", "DIECISÉIS", "DIECISIETE", "DIECIOCHO", "DIECINUEVE", "VEINTE",
        "VEINTIUNO", "VEINTIDÓS", "VEINTITRÉS", "VEINTICUATRO", "VEINTICINCO", "VEINTISÉIS", "VEINTISIETE", "VEINTIOCHO", "VEINTINUEVE"};
    private static final String[] DECENAS = {"", "", "", "TREINTA", "CUARENTA", "CINCUENTA", "SESENTA", "SETENTA", "OCHENTA", "NOVENTA"};
    private static final String[] CENTENAS = {"", "CIENTO", "DOSCIENTOS", "TRESCIENTOS", "CUATROCIENTOS", "QUINIENTOS", "SEISCIENTOS",
        "SETECIENTOS", "OCHOCIENTOS", "NOVECIENTOS"};

    private MontoEnLetras() {}

    static String dolares(BigDecimal monto) {
        BigDecimal m = monto.setScale(2, RoundingMode.HALF_UP);
        long entero = m.longValue();
        int centimos = m.remainder(BigDecimal.ONE).movePointRight(2).intValue();
        return (entero == 0 ? "CERO" : letras(entero)) + String.format(" CON %02d/100 DÓLARES AMERICANOS", centimos);
    }

    private static String letras(long n) {
        if (n >= 1_000_000) {
            long millones = n / 1_000_000, resto = n % 1_000_000;
            return (millones == 1 ? "UN MILLÓN" : apocopar(letras(millones)) + " MILLONES") + (resto > 0 ? " " + letras(resto) : "");
        }
        if (n >= 1000) {
            long miles = n / 1000, resto = n % 1000;
            return (miles == 1 ? "MIL" : apocopar(letras(miles)) + " MIL") + (resto > 0 ? " " + letras(resto) : "");
        }
        if (n == 100) return "CIEN";
        if (n > 100) return CENTENAS[(int) n / 100] + (n % 100 > 0 ? " " + letras(n % 100) : "");
        if (n < 30) return UNIDADES[(int) n];
        return DECENAS[(int) n / 10] + (n % 10 > 0 ? " Y " + UNIDADES[(int) n % 10] : "");
    }

    /** Delante de MIL o MILLONES: "UNO" → "UN", "VEINTIUNO" → "VEINTIÚN". */
    private static String apocopar(String s) {
        if (s.endsWith("VEINTIUNO")) return s.substring(0, s.length() - 3) + "ÚN";
        return s.endsWith("UNO") ? s.substring(0, s.length() - 1) : s;
    }
}
