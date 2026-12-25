package com.store.common;

import com.store.user.Role;

/** The authenticated user as seen by controllers: use @AuthenticationPrincipal AuthPrincipal. */
public record AuthPrincipal(long id, String email, Role role, String name) {
}
