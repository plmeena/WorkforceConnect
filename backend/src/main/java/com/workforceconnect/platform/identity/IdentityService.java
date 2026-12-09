package com.workforceconnect.platform.identity;

import java.util.UUID;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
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
        if (authentication.getPrincipal() instanceof LocalAssumedPrincipal localPrincipal) {
            return jdbc.queryForObject(
                "SELECT id FROM platform_users WHERE id = ? AND status = 'ACTIVE'",
                UUID.class, localPrincipal.userId());
        }
        String issuer = "unknown";
        String subject = authentication.getName();
        String email = null;
        String displayName = null;
        if (authentication instanceof JwtAuthenticationToken jwtAuth) {
            issuer = jwtAuth.getToken().getIssuer() == null ? "unknown" : jwtAuth.getToken().getIssuer().toString();
            subject = jwtAuth.getToken().getSubject();
            email = jwtAuth.getToken().getClaimAsString("email");
            displayName = jwtAuth.getToken().getClaimAsString("name");
        } else if (authentication.getPrincipal() instanceof OidcUser oidcUser) {
            issuer = oidcUser.getIssuer() == null ? "unknown" : oidcUser.getIssuer().toString();
            subject = oidcUser.getSubject();
            email = oidcUser.getEmail();
            displayName = oidcUser.getFullName();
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
    /**
     * Returns the authenticated user's own active workspace memberships.
     * This is used only for UI routing; every business API still enforces its own authorization.
     */
    @Transactional
    public Map<String, Object> describe(Authentication authentication) {
        UUID userId = resolveOrCreate(authentication);
        boolean platformAdmin = Boolean.TRUE.equals(jdbc.queryForObject(
            "SELECT EXISTS (SELECT 1 FROM platform_admins WHERE user_id = ?)",
            Boolean.class, userId));
        List<Map<String, Object>> memberships = jdbc.queryForList("""
            SELECT tm.tenant_id AS "tenantId", t.name AS "tenantName", tm.role AS role
            FROM tenant_memberships tm
            JOIN tenants t ON t.id = tm.tenant_id
            WHERE tm.user_id = ? AND tm.status = 'ACTIVE' AND t.status = 'ACTIVE'
            ORDER BY t.name
            """, userId);
        boolean worker = Boolean.TRUE.equals(jdbc.queryForObject(
            "SELECT EXISTS (SELECT 1 FROM worker_profiles WHERE user_id = ? AND status = 'ACTIVE')",
            Boolean.class, userId));
        List<String> roles = new ArrayList<>();
        if (platformAdmin) roles.add("PLATFORM_ADMIN");
        if (!memberships.isEmpty()) roles.add("EMPLOYER");
        if (worker) roles.add("WORKER");
        return Map.of(
            "userId", userId,
            "subject", authentication.getName(),
            "authenticated", true,
            "roles", roles,
            "tenantMemberships", memberships,
            "workerProfileActive", worker
        );
    }

}
