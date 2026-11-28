package com.gamelab.model;

/**
 * Usuario del sistema. Se guarda el hash PBKDF2 con sal de la contraseña (ver ClaveSegura), nunca el texto plano.
 */
public record User(String username, String displayName, String role, String passwordHash) {

    public String toJson() {
        return "{\"usuario\":\"" + Json.esc(username) + "\","
             + "\"nombre\":\"" + Json.esc(displayName) + "\","
             + "\"rol\":\"" + Json.esc(role) + "\"}";
    }
}
