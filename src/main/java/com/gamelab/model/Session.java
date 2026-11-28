package com.gamelab.model;

import java.time.Instant;

/**
 * Sesión activa: token aleatorio asociado a un usuario, con fecha de expiración.
 */
public record Session(String token, User user, Instant expiresAt) {

    public boolean isExpired() {
        return Instant.now().isAfter(expiresAt);
    }
}
