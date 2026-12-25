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

    JwtAuthenticationFilter(JwtService jwtService, UserRepository userRepository) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            jwtService.parse(header.substring(7).trim()).ifPresent(p -> authenticate(p));
        }
        chain.doFilter(request, response);
    }

    private void authenticate(AuthPrincipal claims) {
        User user = userRepository.findById(claims.id()).orElse(null);
        if (user == null || !user.isActive()) {
            return;
        }
        // The current role from the database wins over the claim, so role changes apply immediately.
        AuthPrincipal principal = new AuthPrincipal(user.getId(), user.getEmail(), user.getRole(),
                user.getFirstName() + " " + user.getLastName());
        var auth = new UsernamePasswordAuthenticationToken(principal, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())));
        SecurityContextHolder.getContext().setAuthentication(auth);
    }
}
