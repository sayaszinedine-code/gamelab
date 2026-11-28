package com.gamelab;

import com.gamelab.patrones.creacional.singleton.DatabaseConnection;
import com.gamelab.patrones.creacional.singleton.UserRepository;
import com.gamelab.validation.AuthValidation;

import java.io.Console;
import java.util.Arrays;
import java.util.Set;

/**
 * Crea una cuenta del personal (ADMIN o VENDEDOR) en una base nueva, pidiendo la contraseña por consola
 * (no queda en el historial de comandos ni en el código). Reemplaza a la antigua semilla de schema.sql.
 *
 *   java -cp gamelab.jar com.gamelab.CrearPersonal <usuario> <dni> <ADMIN|VENDEDOR> "<Nombre completo>" <correo> [telefono]
 */
public final class CrearPersonal {

    public static void main(String[] args) throws Exception {
        if (args.length < 5) {
            System.err.println("Uso: CrearPersonal <usuario> <dni> <ADMIN|VENDEDOR> \"<Nombre completo>\" <correo> [telefono]");
            System.exit(2);
        }
        String usuario = args[0].strip().toLowerCase(), dni = args[1].strip(), rol = args[2].strip().toUpperCase();
        String nombre = args[3], correo = args[4].strip(), telefono = args.length > 5 ? args[5].strip() : "";
        if (!Set.of("ADMIN", "VENDEDOR").contains(rol)) fallar("El rol debe ser ADMIN o VENDEDOR.");
        if (!dni.matches("[0-9]{8}")) fallar("El DNI debe tener 8 dígitos.");
        if (!telefono.isEmpty() && !telefono.matches("[0-9]{9}")) fallar("El teléfono debe tener 9 dígitos.");

        Console consola = System.console();
        if (consola == null) fallar("Ejecuta este comando en una terminal: la contraseña se pide sin mostrarla.");
        char[] c1 = consola.readPassword("Contraseña para %s: ", usuario);
        char[] c2 = consola.readPassword("Repítela: ");
        try {
            if (c1 == null || !Arrays.equals(c1, c2)) fallar("Las contraseñas no coinciden.");
            String clave = new String(c1);
            String error = AuthValidation.newPassword(clave);
            if (error != null) fallar(error);

            var r = UserRepository.getInstance().register(usuario, nombre, clave, correo, dni, "ALTA DE PERSONAL");
            if (!r.ok()) fallar(r.error());
            var db = DatabaseConnection.getInstance();
            synchronized (db) {
                try (var ps = db.getConnection().prepareStatement("UPDATE usuarios SET rol=?, telefono=? WHERE usuario=?")) {
                    ps.setString(1, rol);
                    ps.setString(2, telefono);
                    ps.setString(3, usuario);
                    ps.executeUpdate();
                }
            }
            System.out.printf("Cuenta %s creada con rol %s.%n", usuario, rol);
        } finally {
            if (c1 != null) Arrays.fill(c1, ' ');
            if (c2 != null) Arrays.fill(c2, ' ');
        }
        System.exit(0);
    }

    private static void fallar(String mensaje) {
        System.err.println("ERROR: " + mensaje);
        System.exit(1);
    }
}
