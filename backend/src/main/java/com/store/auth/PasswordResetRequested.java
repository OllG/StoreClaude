package com.store.auth;

public record PasswordResetRequested(String email, String token) {
}
