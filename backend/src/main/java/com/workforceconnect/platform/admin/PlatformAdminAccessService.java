package com.workforceconnect.platform.admin;

import java.util.UUID;
import com.workforceconnect.platform.identity.IdentityService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

@Service
public class PlatformAdminAccessService {
    private final JdbcTemplate jdbc;
    private final IdentityService identity;

    public PlatformAdminAccessService(JdbcTemplate jdbc, IdentityService identity) {
        this.jdbc = jdbc;
        this.identity = identity;
    }

    public UUID requirePlatformAdmin(Authentication authentication) {
        UUID userId = identity.resolveOrCreate(authentication);
        Boolean allowed = jdbc.queryForObject(
            "SELECT EXISTS (SELECT 1 FROM platform_admins WHERE user_id = ?)",
            Boolean.class, userId);
        if (!Boolean.TRUE.equals(allowed)) {
            throw new AccessDeniedException("Platform administrator access required");
        }
        return userId;
    }
}
