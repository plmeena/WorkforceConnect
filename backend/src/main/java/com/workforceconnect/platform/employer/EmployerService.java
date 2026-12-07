package com.workforceconnect.platform.employer;

import java.util.Map;
import java.util.UUID;

import com.workforceconnect.platform.tenant.TenantAccessService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EmployerService {
    private final JdbcTemplate jdbc;
    private final TenantAccessService access;

    public EmployerService(JdbcTemplate jdbc, TenantAccessService access) {
        this.jdbc = jdbc;
        this.access = access;
    }

    @Transactional
    public Map<String, Object> createEmployer(Authentication auth, UUID tenantId, String legalName,
                                               String displayName, String businessType) {
        access.requireRole(auth, tenantId, "OWNER", "ADMIN", "MANAGER");
        UUID id = jdbc.queryForObject("""
            INSERT INTO employer_accounts(tenant_id, legal_name, display_name, business_type)
            VALUES (?, ?, ?, ?) RETURNING id
            """, UUID.class, tenantId, legalName, displayName, businessType);
        return Map.of("id", id, "tenantId", tenantId, "legalName", legalName,
                      "displayName", displayName, "businessType", businessType, "status", "ACTIVE");
    }

    @Transactional
    public Map<String, Object> createLocation(Authentication auth, UUID tenantId, UUID employerId,
            String name, String countryCode, String timezone, String city, String region, String postalCode) {
        access.requireRole(auth, tenantId, "OWNER", "ADMIN", "MANAGER");
        Integer owned = jdbc.queryForObject("""
            SELECT count(*) FROM employer_accounts WHERE id = ? AND tenant_id = ?
            """, Integer.class, employerId, tenantId);
        if (owned == null || owned == 0) {
            throw new org.springframework.security.access.AccessDeniedException("Employer does not belong to tenant");
        }
        UUID id = jdbc.queryForObject("""
            INSERT INTO employer_locations(tenant_id, employer_id, name, country_code, timezone, city, region, postal_code)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING id
            """, UUID.class, tenantId, employerId, name, countryCode, timezone, city, region, postalCode);
        return Map.of("id", id, "tenantId", tenantId, "employerId", employerId,
                      "name", name, "countryCode", countryCode, "timezone", timezone);
    }
}
