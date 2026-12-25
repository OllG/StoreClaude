package com.store.common;

import com.store.user.User;
import com.store.user.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Reads an optional Bearer token. An invalid token, or one of an inactive/deleted user, leaves the request
 * anonymous (so protected endpoints answer 401 and public ones such as POST /orders still work as guest).
 * Created inside SecurityConfig and not a bean, so it is not registered twice.
 */
class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final JsonErrorWriter writer;

    /** Public endpoints that keep working for a user who still has to change the password. */
    private static final List<String> PUBLIC_PREFIXES = List.of("/api/auth/", "/api/products", "/api/home", "/api/orders");

    JwtAuthenticationFilter(JwtService jwtService, UserRepository userRepository, JsonErrorWriter writer) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.writer = writer;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            User user = jwtService.parse(header.substring(7).trim()).map(this::load).orElse(null);
            if (user != null) {
                if (user.isMustChangePassword() && !allowedBeforePasswordChange(request)) {
                    writer.write(response, 403, "PASSWORD_CHANGE_REQUIRED", "Please change your password first");
                    return;
                }
                authenticate(user);
            }
        }
        chain.doFilter(request, response);
    }

    /** The user of the token, or null if the account is gone, inactive, or has ended its sessions. */
    private User load(JwtService.TokenClaims claims) {
        return userRepository.findById(claims.userId())
                .filter(u -> u.isActive() && u.getTokenVersion() == claims.version())
                .orElse(null);
    }

    /** An allow list on the raw path, so an unusually encoded path is refused rather than let through. */
    private static boolean allowedBeforePasswordChange(HttpServletRequest request) {
        String path = request.getRequestURI();
        return "GET".equals(request.getMethod()) && path.equals("/api/me")
                || "PUT".equals(request.getMethod()) && path.equals("/api/me/password")
                || PUBLIC_PREFIXES.stream().anyMatch(path::startsWith);
    }

    private void authenticate(User user) {
        // The current role from the database wins over the claim, so role changes apply immediately.
        AuthPrincipal principal = new AuthPrincipal(user.getId(), user.getEmail(), user.getRole(),
                user.getFirstName() + " " + user.getLastName());
        var auth = new UsernamePasswordAuthenticationToken(principal, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())));
        SecurityContextHolder.getContext().setAuthentication(auth);
    }
}
