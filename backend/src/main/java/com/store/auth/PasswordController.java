package com.store.auth;

import com.store.auth.AuthDtos.AuthResponse;
import com.store.auth.AuthDtos.ChangePasswordRequest;
import com.store.common.AuthPrincipal;
import com.store.common.ClientIp;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** The logged-in user's own password. Also reachable while a password change is required. */
@RestController
@RequestMapping("/api/me/password")
public class PasswordController {

    private final AuthService service;

    public PasswordController(AuthService service) {
        this.service = service;
    }

    /** Ends all other sessions; the response carries a new token for this one. */
    @PutMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    public AuthResponse change(@AuthenticationPrincipal AuthPrincipal me, @Valid @RequestBody ChangePasswordRequest req,
                               HttpServletRequest http) {
        return service.changePassword(me.id(), req, ClientIp.of(http));
    }
}
