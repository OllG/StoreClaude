package com.store.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

public record ContactUpdateRequest(@Email @Size(max = 255) String email, @Size(max = 50) String phone) {
}
