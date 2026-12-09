package com.workforceconnect.platform.config;

import java.util.Arrays;
import java.util.List;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.ClientRegistrations;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@Profile("!local")
@EnableConfigurationProperties(OidcProviderProperties.class)
public class SecurityConfig {
    @Value("${API_JWT_ISSUER_URI:}")
    private String issuerUri;
    @Value("${API_JWT_AUDIENCE:}")
    private String audience;
    @Value("${SERVER_SERVLET_SESSION_COOKIE_DOMAIN:}")
    private String cookieDomain;
    @Value("${SESSION_COOKIE_SECURE:false}")
    private boolean secureCookies;
    @Value("${workforceconnect.security.allowed-origins:}")
    private String allowedOrigins;
    @Value("${workforceconnect.security.web-base-url:http://localhost:3000}")
    private String webBaseUrl;

    @Bean
    ClientRegistrationRepository clientRegistrationRepository(OidcProviderProperties properties) {
        var providers = properties.getProviders();
        if (providers == null || providers.isEmpty()) {
            throw new IllegalStateException("Configure at least one OIDC provider under workforceconnect.security.oidc.providers.");
        }
        List<ClientRegistration> registrations = providers.entrySet().stream().map(entry -> {
            String id = entry.getKey();
            OidcProviderProperties.Provider provider = entry.getValue();
            if (!id.matches("[a-z0-9][a-z0-9_-]{0,63}")) {
                throw new IllegalStateException("Invalid OIDC registration ID: " + id);
            }
            if (provider.getIssuerUri() == null || provider.getIssuerUri().isBlank()
                    || provider.getClientId() == null || provider.getClientId().isBlank()
                    || provider.getClientSecret() == null || provider.getClientSecret().isBlank()) {
                throw new IllegalStateException("OIDC provider '" + id + "' requires issuer-uri, client-id and client-secret.");
            }
            try {
                return ClientRegistrations.fromIssuerLocation(provider.getIssuerUri())
                    .registrationId(id)
                    .clientId(provider.getClientId())
                    .clientSecret(provider.getClientSecret())
                    .clientName(provider.getClientName() == null || provider.getClientName().isBlank() ? id : provider.getClientName())
                    .clientAuthenticationMethod(switch (provider.getClientAuthenticationMethod() == null ? "client_secret_basic" : provider.getClientAuthenticationMethod()) {
                        case "client_secret_basic" -> ClientAuthenticationMethod.CLIENT_SECRET_BASIC;
                        case "client_secret_post" -> ClientAuthenticationMethod.CLIENT_SECRET_POST;
                        case "none" -> ClientAuthenticationMethod.NONE;
                        default -> throw new IllegalStateException("Unsupported client authentication method for OIDC provider '" + id + "'.");
                    })
                    .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                    .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                    .scope(provider.getScopes() == null || provider.getScopes().isEmpty()
                        ? List.of("openid", "profile", "email") : provider.getScopes())
                    .build();
            } catch (Exception ex) {
                throw new IllegalStateException("Unable to load OIDC discovery metadata for provider '" + id + "'. Check its issuer URI.", ex);
            }
        }).toList();
        boolean defaultExists = registrations.stream()
            .anyMatch(registration -> registration.getRegistrationId().equals(properties.getDefaultRegistrationId()));
        if (!defaultExists) {
            throw new IllegalStateException("OIDC default-registration-id must match one configured provider.");
        }
        return new InMemoryClientRegistrationRepository(registrations);
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        CookieCsrfTokenRepository csrfRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfRepository.setCookieCustomizer(cookie -> {
            cookie.path("/").sameSite("Lax").secure(secureCookies);
            if (cookieDomain != null && !cookieDomain.isBlank()) cookie.domain(cookieDomain);
        });
        http.csrf(csrf -> csrf.csrfTokenRepository(csrfRepository)
                .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()))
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

        // API JWT validation is independent from browser login and can use any issuer
        // that issues JWT access tokens for the configured WorkAnyTime API audience.
        if (issuerUri != null && !issuerUri.isBlank()) {
            if (audience == null || audience.isBlank()) {
                throw new IllegalStateException("API_JWT_AUDIENCE must be configured with API_JWT_ISSUER_URI.");
            }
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
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "X-Request-Id", "X-XSRF-TOKEN"));
        config.setExposedHeaders(List.of("Content-Disposition", "X-Request-Id"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }

    @Bean
    @ConditionalOnProperty(name = "api.jwt.issuer-uri")
    JwtDecoder jwtDecoder() {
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
