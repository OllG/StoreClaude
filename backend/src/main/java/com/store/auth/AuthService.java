package com.store.auth;

import com.store.auth.AuthDtos.AuthResponse;
import com.store.auth.AuthDtos.LoginRequest;
import com.store.auth.AuthDtos.RegisterRequest;
import com.store.common.ForbiddenException;
import com.store.common.JwtService;
import com.store.common.UnauthorizedException;
import com.store.user.Role;
import com.store.user.User;
import com.store.user.UserDto;
import com.store.user.UserRepository;
import com.store.user.UserService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AuthService {

    private final UserService userService;
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;

    public AuthService(UserService userService, UserRepository users, PasswordEncoder encoder, JwtService jwt) {
        this.userService = userService;
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
    }

    public AuthResponse register(RegisterRequest req) {
        User u = userService.create(req.firstName(), req.lastName(), req.email(), req.phone(), req.password(),
                Role.CUSTOMER);
        return new AuthResponse(jwt.generate(u), UserDto.from(u));
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest req) {
        User u = users.findByEmailIgnoreCase(UserService.normalizeEmail(req.email()))
                .filter(found -> encoder.matches(req.password(), found.getPasswordHash()))
                .orElseThrow(() -> new UnauthorizedException("BAD_CREDENTIALS", "Invalid email or password"));
        if (!u.isActive()) {
            throw new ForbiddenException("ACCOUNT_INACTIVE", "This account is deactivated");
        }
        return new AuthResponse(jwt.generate(u), UserDto.from(u));
    }
}
