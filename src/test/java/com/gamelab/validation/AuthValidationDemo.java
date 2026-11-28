package com.gamelab.validation;
public final class AuthValidationDemo {
    static int checks;
    static void check(boolean condition) {
        checks++;
        if (!condition) throw new AssertionError("Validación " + checks);
    }
    public static void main(String[] args) {
        for (String s : new String[]{"ana", "ana_23", "a".repeat(20)}) check(AuthValidation.username(s) == null);
        for (String s : new String[]{"", "ab", "a".repeat(21), " admin", "admin ", "ad min", "admin+-+-", "Admin", "ana\t", "ana\u00a0", "ana\u200b"}) check(AuthValidation.username(s) != null);
        for (String s : new String[]{"José Pérez", "Ana", "Ana María López", "Á".repeat(40)}) check(AuthValidation.name(s) == null);
        // El nombre admite SOLO letras: se rechazan apóstrofos y guiones a propósito.
        for (String s : new String[]{"A", " Ana", "Ana ", "Ana  María", "Ana123", "<script>", "a".repeat(41),
                                     "O’Connor", "Jean-Luc", "Ana😀", "Ana_María"}) check(AuthValidation.name(s) != null);
        // normalizeName() sí limpia los espacios sobrantes antes de validar.
        check(AuthValidation.name(AuthValidation.normalizeName("   Ana   Torres  ")) == null);
        check("Ana Torres".equals(AuthValidation.normalizeName("   Ana   Torres  ")));
        for (String s : new String[]{"Abcdef1!", "Aa1!" + "x".repeat(60)}) check(AuthValidation.newPassword(s) == null);
        for (String s : new String[]{"", "Abcd1!", "abcdefgh", "ABCDEFG1!", "Abcdefgh!", "Abcdefg1", "Abcd 12!", "Aa1!" + "x".repeat(61), "Abcd12!\n", "Abcd12!\u00a0", "Abcd12!\u200b"}) check(AuthValidation.newPassword(s) != null);
        check(AuthValidation.newPassword(null) != null);
        check(AuthValidation.username(null) != null);
        check(AuthValidation.name(null) != null);
        check(AuthValidation.loginPassword("admin123") == null);
        check(AuthValidation.loginPassword("patrones") == null);
        System.out.println(checks + " comprobaciones correctas.");
    }
}
