package com.gamelab.validation;

/** Reglas compartidas por los endpoints y el repositorio Singleton. */
public final class AuthValidation {
    private AuthValidation() {}
    public static String username(String value) {
        return value != null && value.matches("[a-z0-9_.]{3,20}") ? null
            : "Usuario: 3 a 20 caracteres, solo minúsculas, números, punto o guion bajo; sin espacios.";
    }
    /**
     * Quita los espacios de los extremos y deja un solo espacio entre palabras.
     * Se aplica ANTES de validar (lo hace UserRepository.register) para no
     * castigar al usuario por un espacio de más. Transformar y validar son cosas
     * distintas: por eso name() no normaliza, solo dice sí o no.
     */
    public static String normalizeName(String value) {
        return value == null ? "" : value.trim().replaceAll("\\s+", " ");
    }

    /**
     * El nombre admite SOLO letras (con tildes y ñ) y un espacio simple entre
     * nombres. Nada de números, símbolos, guiones, apóstrofos ni emojis.
     */
    public static String name(String value) {
        if (value == null || value.isEmpty())  return "Escribe tu nombre.";
        if (value.length() < 2)                return "Nombre: mínimo 2 letras.";
        if (value.length() > 40)               return "Nombre: máximo 40 caracteres.";
        if (value.matches(".*\\d.*"))           return "El nombre no puede llevar números.";
        if (!value.matches("[\\p{L}\\p{M}]+(?: [\\p{L}\\p{M}]+)*"))
            return "El nombre solo admite letras y un espacio entre nombres (sin símbolos).";
        return null;
    }

    public static String loginPassword(String value) {
        return value != null && value.matches("[!-~]{1,64}") ? null
            : "Contraseña: 1 a 64 caracteres ASCII visibles, sin espacios.";
    }
    public static String newPassword(String value) {
        if (loginPassword(value) != null || value.length() < 8)
            return "Contraseña: 8 a 64 caracteres ASCII visibles, sin espacios.";
        if (!value.matches(".*[a-z].*") || !value.matches(".*[A-Z].*")
            || !value.matches(".*[0-9].*") || !value.matches(".*[^A-Za-z0-9].*"))
            return "Incluye una mayúscula, una minúscula, un número y un símbolo.";
        return null;
    }
}
