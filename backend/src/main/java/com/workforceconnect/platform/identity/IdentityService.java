package com.workforceconnect.platform.identity;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

@Service
public class IdentityService {
    private final JdbcTemplate jdbc;

    public IdentityService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public UUID resolveOrCreate(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()
                || "anonymousUser".equals(authentication.getName())) {
            throw new org.springframework.security.access.AccessDeniedException("Authenticated identity required");
        }
        String authenticatedName = authentication.getName();
        if (authenticatedName != null && authenticatedName.startsWith("local-user:")) {
            try {
                UUID assumedUserId = UUID.fromString(authenticatedName.substring("local-user:".length()));
                return jdbc.queryForObject(
                    "SELECT id FROM platform_users WHERE id = ? AND status = 'ACTIVE'",
                    UUID.class, assumedUserId);
            } catch (IllegalArgumentException ex) {
                throw new org.springframework.security.access.AccessDeniedException("Invalid local assumed identity");
            }
        }
        String issuer = "unknown";
        String subject = authenticatedName;
        String email = null;
        String displayName = null;
        if (authentication instanceof JwtAuthenticationToken jwtAuth) {
            issuer = jwtAuth.getToken().getIssuer() == null ? "unknown" : jwtAuth.getToken().getIssuer().toString();
            subject = jwtAuth.getToken().getSubject();
            email = jwtAuth.getToken().getClaimAsString("email");
            displayName = jwtAuth.getToken().getClaimAsString("name");
        }
        return jdbc.queryForObject("""
            INSERT INTO platform_users (oidc_issuer, oidc_subject, email, display_name)
            VALUES (?, ?, ?, ?)
            ON CONFLICT (oidc_issuer, oidc_subject)
            DO UPDATE SET email = COALESCE(EXCLUDED.email, platform_users.email),
                          display_name = COALESCE(EXCLUDED.display_name, platform_users.display_name),
                          updated_at = now()
            RETURNING id
            """, UUID.class, issuer, subject, email, displayName);
    }
}
