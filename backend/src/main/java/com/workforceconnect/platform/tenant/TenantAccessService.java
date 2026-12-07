package com.workforceconnect.platform.tenant;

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

    public UUID requireActiveMember(Authentication authentication, UUID tenantId) {
        UUID userId = identity.resolveOrCreate(authentication);
        Integer count = jdbc.queryForObject("""
            SELECT count(*) FROM tenant_memberships
            WHERE tenant_id = ? AND user_id = ? AND status = 'ACTIVE'
            """, Integer.class, tenantId, userId);
        if (count == null || count == 0) {
            throw new AccessDeniedException("Active tenant membership required");
        }
        return userId;
    }
}
