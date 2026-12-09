package com.workforceconnect.platform.config;

import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.web.filter.OncePerRequestFilter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@Profile("!local")
public class SecurityConfig {
    @Value("${OIDC_ISSUER_URI:}")
    private String issuerUri;
    @Value("${GOOGLE_OIDC_CLIENT_ID:}")
    private String googleClientId;
    @Value("${GOOGLE_OIDC_CLIENT_SECRET:}")
    private String googleClientSecret;
    @Value("${OIDC_AUDIENCE:api://default}")
    private String audience;
    @Value("${workforceconnect.security.allowed-origins:}")
    private String allowedOrigins;
    @Value("${workforceconnect.security.web-base-url:http://localhost:3000}")
    private String webBaseUrl;

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        if (googleClientId == null || googleClientId.isBlank() || googleClientId.startsWith("local-dev-")
                || googleClientSecret == null || googleClientSecret.isBlank() || googleClientSecret.startsWith("local-dev-")) {
            throw new IllegalStateException("GOOGLE_OIDC_CLIENT_ID and GOOGLE_OIDC_CLIENT_SECRET must be configured before starting the hosted application.");
        }
        http.csrf(csrf -> csrf.disable())
            .cors(Customizer.withDefaults())
            .addFilterBefore(apiOriginValidationFilter(), AuthorizationFilter.class)
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
            .headers(headers -> headers
                .frameOptions(frame -> frame.deny())
                .contentTypeOptions(Customizer.withDefaults())
                .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31_536_000))
                .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'none'; frame-ancestors 'none'; base-uri 'none'")))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/health/**", "/actuator/info", "/api/v1/calendar/**").permitAll()
                .requestMatchers("/oauth2/**", "/login/**", "/error").permitAll()
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .anyRequest().authenticated())
            .oauth2Login(oauth -> oauth.defaultSuccessUrl(webBaseUrl + "/", true))
            .logout(logout -> logout
                .logoutUrl("/logout")
                .invalidateHttpSession(true)
                .clearAuthentication(true)
                .deleteCookies("WATSESSION", "JSESSIONID")
                .logoutSuccessHandler((request, response, authentication) -> response.setStatus(204)));

        // Browser users authenticate with the Spring-managed OIDC session.
        // Enable bearer-token authentication only when a separate JWT issuer is configured
        // for native/API clients. Google OAuth access tokens are opaque and are not API JWTs.
        if (issuerUri != null && !issuerUri.isBlank()) {
            http.oauth2ResourceServer(oauth -> oauth.jwt(Customizer.withDefaults()));
        }
        return http.build();
    }

    @Bean
    OncePerRequestFilter apiOriginValidationFilter() {
        List<String> origins = allowedOrigins == null || allowedOrigins.isBlank()
            ? List.of() : Arrays.stream(allowedOrigins.split(",")).map(String::trim)
                .filter(value -> !value.isBlank()).toList();
        return new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                    FilterChain chain) throws ServletException, IOException {
                String method = request.getMethod();
                String path = request.getRequestURI();
                boolean stateChanging = !List.of("GET", "HEAD", "OPTIONS").contains(method);
                boolean protectedBrowserEndpoint = path.startsWith("/api/") || "/logout".equals(path);
                String origin = request.getHeader("Origin");
                // Native clients commonly omit Origin. Browser requests must match the portal origin.
                if (stateChanging && protectedBrowserEndpoint && origin != null && !origins.contains(origin)) {
                    response.sendError(HttpServletResponse.SC_FORBIDDEN, "Untrusted request origin");
                    return;
                }
                chain.doFilter(request, response);
            }
        };
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        List<String> origins = allowedOrigins == null || allowedOrigins.isBlank()
            ? List.of() : Arrays.stream(allowedOrigins.split(",")).map(String::trim)
                .filter(value -> !value.isBlank()).toList();
        config.setAllowedOrigins(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "X-Request-Id"));
        config.setExposedHeaders(List.of("Content-Disposition", "X-Request-Id"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }

    @Bean
    @ConditionalOnProperty(name = "OIDC_ISSUER_URI")
    JwtDecoder jwtDecoder() {
        if (issuerUri == null || issuerUri.isBlank()) {
            throw new IllegalStateException("OIDC_ISSUER_URI must not be blank when API bearer-token validation is enabled.");
        }
        if (audience == null || audience.isBlank()) {
            throw new IllegalStateException("OIDC_AUDIENCE must be set to the API audience configured by the bearer-token issuer.");
        }
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withIssuerLocation(issuerUri).build();
        OAuth2TokenValidator<Jwt> issuerAndTime = JwtValidators.createDefaultWithIssuer(issuerUri);
        OAuth2TokenValidator<Jwt> audienceValidator = token -> token.getAudience().contains(audience)
            ? OAuth2TokenValidatorResult.success()
            : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token",
                "The access token does not target this API.", null));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(issuerAndTime, audienceValidator));
        return decoder;
    }
}
