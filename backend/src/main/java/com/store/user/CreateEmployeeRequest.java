package com.store.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateEmployeeRequest(@NotBlank @Size(max = 100) String firstName,
                                    @NotBlank @Size(max = 100) String lastName,
                                    @NotBlank @Email @Size(max = 255) String email, @Size(max = 50) String phone,
                                    @NotBlank String password,
                                    @NotNull Role role) {
}
