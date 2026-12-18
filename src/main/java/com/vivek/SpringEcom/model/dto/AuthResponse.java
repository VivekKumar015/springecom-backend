package com.vivek.SpringEcom.model.dto;

public record AuthResponse(
        String token,
        String tokenType,
        long expiresInSeconds,
        String name,
        String email,
        String role
) {
}