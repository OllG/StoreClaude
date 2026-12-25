package com.store.common;

import com.store.user.UserRepository;
import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import tools.jackson.databind.ObjectMapper;

@Configuration
@EnableMethodSecurity
@EnableConfigurationProperties(JwtProperties.class)
public class SecurityConfig {

    @Bean
    static RoleHierarchy roleHierarchy() {
        return RoleHierarchyImpl.fromHierarchy("""
                ROLE_ADMIN > ROLE_MANAGER
                ROLE_MANAGER > ROLE_EMPLOYEE
                ROLE_EMPLOYEE > ROLE_CUSTOMER
                """);
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, JwtService jwtService, UserRepository userRepository,
                                    ObjectMapper mapper) throws Exception {
        JsonErrorWriter writer = new JsonErrorWriter(mapper);
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(c -> c.configurationSource(corsSource()))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) -> writer.write(res, 401, "UNAUTHORIZED",
                                "Authentication required"))
                        .accessDeniedHandler((req, res, ex) -> writer.write(res, 403, "FORBIDDEN",
                                "You do not have access to this resource")))
                .addFilterBefore(new JwtAuthenticationFilter(jwtService, userRepository, writer),
                        AnonymousAuthenticationFilter.class)
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/actuator/health/**", "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**")
                        .permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login", "/api/orders",
                                "/api/orders/track",
                                "/api/orders/track/cancel", "/api/orders/track/return",
                                "/api/orders/track/test-advance", "/api/auth/confirm-email", "/api/auth/resend-confirmation",
                                "/api/auth/forgot-password", "/api/auth/reset-password")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/products", "/api/products/**", "/api/home", "/api/testing")
                        .permitAll()
                        // Role rules also live in the URL layer so a bad body cannot turn a 403 into a 400.
                        .requestMatchers("/api/admin/discounts/**", "/api/admin/stats/**", "/api/admin/categories/**")
                        .hasRole("MANAGER")
                        .requestMatchers(HttpMethod.POST, "/api/admin/products").hasRole("MANAGER")
                        .requestMatchers(HttpMethod.PUT, "/api/admin/products/*").hasRole("MANAGER")
                        .requestMatchers(HttpMethod.PATCH, "/api/admin/products/*/status",
                                "/api/admin/products/*/price").hasRole("MANAGER")
                        .requestMatchers("/api/admin/employees", "/api/admin/settings/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/admin/users/*/role", "/api/admin/users/*/active")
                        .hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/admin/users/*/reset-password")
                        .hasRole("ADMIN")
                        .requestMatchers("/api/admin/**").hasRole("EMPLOYEE")
                        .anyRequest().authenticated())
                .build();
    }

    private CorsConfigurationSource corsSource() {
        CorsConfiguration cfg = new CorsConfiguration();
        cfg.setAllowedOrigins(List.of("http://localhost:4200"));
        cfg.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cfg.setAllowedHeaders(List.of("*"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cfg);
        return source;
    }
}
