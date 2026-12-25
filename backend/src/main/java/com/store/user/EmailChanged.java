package com.store.user;

/** Staff changed the login email of an account; the old address is told. */
public record EmailChanged(String oldEmail) {
}
