package com.store.user;

import jakarta.validation.constraints.Email;

public record ContactUpdateRequest(@Email String email, String phone) {
}
