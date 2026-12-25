package com.store.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CreateEmployeeRequest(@NotBlank String firstName, @NotBlank String lastName,
                                    @NotBlank @Email String email, String phone, @NotBlank String password,
                                    @NotNull Role role) {
}
