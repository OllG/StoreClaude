package com.store.auth;

import com.store.auth.AuthDtos.AuthResponse;
import com.store.auth.AuthDtos.EmailRequest;
import com.store.auth.AuthDtos.RegisterResponse;
import com.store.auth.AuthDtos.ResetPasswordRequest;
import com.store.auth.AuthDtos.TokenRequest;
import com.store.auth.AuthDtos.LoginRequest;
import com.store.auth.AuthDtos.RegisterRequest;
import com.store.common.ClientIp;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService service;

    private final EmailAccountService accounts;

    public AuthController(AuthService service, EmailAccountService accounts) {
        this.service = service;
        this.accounts = accounts;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public RegisterResponse register(@Valid @RequestBody RegisterRequest req, HttpServletRequest http) {
        return service.register(req, ClientIp.of(http));
    }

    @PostMapping("/confirm-email")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirmEmail(@Valid @RequestBody TokenRequest req) {
        accounts.confirmEmail(req.token());
    }

    @PostMapping("/resend-confirmation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resendConfirmation(@Valid @RequestBody EmailRequest req) {
        accounts.resendConfirmation(req.email());
    }

    @PostMapping("/forgot-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void forgotPassword(@Valid @RequestBody EmailRequest req) {
        accounts.forgotPassword(req.email());
    }

    @PostMapping("/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@Valid @RequestBody ResetPasswordRequest req) {
        accounts.resetPassword(req.token(), req.password());
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest req, HttpServletRequest http) {
        return service.login(req, ClientIp.of(http));
    }
}
