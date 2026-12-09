package com.workforceconnect.platform.config;

import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import com.workforceconnect.platform.identity.LocalAssumedPrincipal;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Local development only. Activating the "local" Spring profile disables JWT
 * verification and supplies one synthetic local identity to the application.
 * Never activate this profile in a shared, staging, or production environment.
 */
@Configuration
@Profile("local")
public class LocalSecurityConfig {

    private final JdbcTemplate jdbc;

    public LocalSecurityConfig(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Bean
    SecurityFilterChain localSecurityFilterChain(HttpSecurity http) throws Exception {
        http.csrf(csrf -> csrf.disable())
            .cors(Customizer.withDefaults())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .headers(headers -> headers
                .frameOptions(frame -> frame.deny())
                .contentTypeOptions(Customizer.withDefaults())
                .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'none'; frame-ancestors 'none'; base-uri 'none'")))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .anyRequest().permitAll())
            .addFilterBefore(localIdentityFilter(), AnonymousAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    CorsConfigurationSource localCorsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(List.of("http://localhost:3000", "http://127.0.0.1:3000",
            "http://localhost:19006", "http://127.0.0.1:19006"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "X-Request-Id"));
        config.setExposedHeaders(List.of("Content-Disposition", "X-Request-Id"));
        config.setAllowCredentials(false);
        config.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }

    private OncePerRequestFilter localIdentityFilter() {
        return new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                    FilterChain filterChain) throws ServletException, IOException {
                String assumedUserId = request.getHeader("X-WC-Local-User-Id");
                Object principal = "local-dev-user";
                if (assumedUserId != null && !assumedUserId.isBlank()) {
                    try {
                        UUID userId = UUID.fromString(assumedUserId);
                        Boolean active = jdbc.queryForObject(
                            "SELECT EXISTS (SELECT 1 FROM platform_users WHERE id = ? AND status = 'ACTIVE')",
                            Boolean.class, userId);
                        if (!Boolean.TRUE.equals(active)) {
                            response.sendError(HttpServletResponse.SC_FORBIDDEN, "Assumed local user is not active");
                            return;
                        }
                        principal = new LocalAssumedPrincipal(userId);
                    } catch (IllegalArgumentException ex) {
                        response.sendError(HttpServletResponse.SC_BAD_REQUEST, "Invalid local assumed user ID");
                        return;
                    }
                }
                var authentication = UsernamePasswordAuthenticationToken.authenticated(
                    principal, "N/A", List.of(new SimpleGrantedAuthority("ROLE_USER")));
                SecurityContextHolder.getContext().setAuthentication(authentication);
                filterChain.doFilter(request, response);
            }
        };
    }
}
