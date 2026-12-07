package com.workforceconnect.platform.tenant;

import java.util.Map;
import java.util.UUID;

import com.workforceconnect.platform.identity.IdentityService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.core.Authentication;

@Service
public class TenantService {
    private final JdbcTemplate jdbc;
    private final IdentityService identity;

    public TenantService(JdbcTemplate jdbc, IdentityService identity) {
        this.jdbc = jdbc;
        this.identity = identity;
    }

    @Transactional
    public Map<String, Object> create(Authentication authentication, String name, String slug) {
        UUID userId = identity.resolveOrCreate(authentication);
        UUID tenantId = jdbc.queryForObject(
            "INSERT INTO tenants(name, slug) VALUES (?, ?) RETURNING id", UUID.class, name, slug);
        jdbc.update("""
            INSERT INTO tenant_memberships(tenant_id, user_id, role, status)
            VALUES (?, ?, 'OWNER', 'ACTIVE')
            """, tenantId, userId);
        return Map.of("id", tenantId, "name", name, "slug", slug, "membershipRole", "OWNER");
    }
}
