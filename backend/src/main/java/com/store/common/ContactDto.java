package com.store.common;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/** Contact details (order snapshot and requests). */
public record ContactDto(@NotBlank String firstName, @NotBlank String lastName, @NotBlank @Email String email,
                         String phone) {
}
