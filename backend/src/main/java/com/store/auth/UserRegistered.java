package com.store.auth;

/** A new account that waits for its email to be confirmed. Published inside the registration transaction. */
public record UserRegistered(String email, String token) {
}
