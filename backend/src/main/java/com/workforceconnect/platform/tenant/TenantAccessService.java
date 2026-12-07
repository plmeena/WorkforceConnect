package com.workforceconnect.platform.tenant;

import java.util.Arrays;
import java.util.UUID;

import com.workforceconnect.platform.identity.IdentityService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

@Service
public class TenantAccessService {
    private final JdbcTemplate jdbc;
    private final IdentityService identity;

    public TenantAccessService(JdbcTemplate jdbc, IdentityService identity) {
        this.jdbc = jdbc;
        this.identity = identity;
    }

    public UUID requireRole(Authentication authentication, UUID tenantId, String... allowedRoles) {
        UUID userId = identity.resolveOrCreate(authentication);
        String role = jdbc.query("""
            SELECT role FROM tenant_memberships
            WHERE tenant_id = ? AND user_id = ? AND status = 'ACTIVE'
            """, rs -> rs.next() ? rs.getString("role") : null, tenantId, userId);
        if (role == null || Arrays.stream(allowedRoles).noneMatch(role::equals)) {
            throw new AccessDeniedException("Insufficient active tenant role");
        }
        return userId;
    }
}
