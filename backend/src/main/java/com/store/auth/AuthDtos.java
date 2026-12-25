package com.store.auth;

import com.store.user.UserDto;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(@NotBlank @Size(max = 100) String firstName,
                                  @NotBlank @Size(max = 100) String lastName,
                                  @NotBlank @Email @Size(max = 255) String email, @Size(max = 50) String phone,
                                  @NotBlank String password) {
    }

    public record LoginRequest(@NotBlank @Size(max = 255) String email, @NotBlank @Size(max = 1000) String password) {
    }

    public record ChangePasswordRequest(@NotBlank @Size(max = 1000) String currentPassword,
                                        @NotBlank @Size(max = 1000) String newPassword) {
    }

    public record AuthResponse(String token, UserDto user) {
    }

    /** token and user are null while the email still has to be confirmed. */
    public record RegisterResponse(String token, UserDto user, boolean confirmationRequired) {
    }

    public record EmailRequest(@NotBlank @Size(max = 255) String email) {
    }

    public record TokenRequest(@NotBlank @Size(max = 100) String token) {
    }

    public record ResetPasswordRequest(@NotBlank @Size(max = 100) String token,
                                       @NotBlank @Size(max = 1000) String password) {
    }
}
