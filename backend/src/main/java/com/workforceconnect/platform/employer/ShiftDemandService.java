package com.workforceconnect.platform.employer;

import java.time.Instant;
import java.sql.Timestamp;
import java.time.ZoneId;
import java.time.DateTimeException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.workforceconnect.platform.identity.IdentityService;
import com.workforceconnect.platform.tenant.TenantAccessService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShiftDemandService {
    private final JdbcTemplate jdbc;
    private final TenantAccessService access;
    private final IdentityService identity;

    public ShiftDemandService(JdbcTemplate jdbc, TenantAccessService access, IdentityService identity) {
        this.jdbc = jdbc;
        this.access = access;
        this.identity = identity;
    }

    @Transactional
    public Map<String, Object> create(Authentication auth, UUID tenantId, ShiftDemandInput input) {
        UUID actorId = access.requireRole(auth, tenantId, "OWNER", "ADMIN", "MANAGER", "RECRUITER");
        validateTimezone(input.timezone());
        if (!input.endsAt().isAfter(input.startsAt())) throw new IllegalArgumentException("endsAt must be after startsAt");
        if ((input.hourlyPayAmount() == null) != (input.currencyCode() == null))
            throw new IllegalArgumentException("hourlyPayAmount and currencyCode must be provided together");
        if (input.currencyCode() != null && !input.currencyCode().matches("[A-Z]{3}"))
            throw new IllegalArgumentException("currencyCode must be a three-letter uppercase ISO currency code");

        String locationTimezone = jdbc.query("""
            SELECT timezone FROM employer_locations
            WHERE id = ? AND employer_id = ? AND tenant_id = ? AND status = 'ACTIVE'
            """, rs -> rs.next() ? rs.getString("timezone") : null,
            input.locationId(), input.employerId(), tenantId);
        if (locationTimezone == null)
            throw new IllegalArgumentException("Active employer location must belong to the supplied employer and tenant");
        if (!locationTimezone.equals(input.timezone()))
            throw new IllegalArgumentException("Shift timezone must match the employer location timezone");

        UUID id = jdbc.queryForObject("""
            INSERT INTO shift_demands(tenant_id, employer_id, location_id, role_title, description,
                starts_at, ends_at, timezone, headcount, hourly_pay_amount, currency_code, created_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id
            """, UUID.class, tenantId, input.employerId(), input.locationId(), input.roleTitle(),
            input.description(), Timestamp.from(input.startsAt()), Timestamp.from(input.endsAt()), input.timezone(), input.headcount(),
            input.hourlyPayAmount(), input.currencyCode(), actorId);

        for (RequiredSkillInput required : input.requiredSkills()) {
            UUID skillId = jdbc.query("""
                SELECT id FROM skills WHERE code = ? AND status = 'ACTIVE'
                """, rs -> rs.next() ? rs.getObject("id", UUID.class) : null, required.skillCode().toUpperCase());
            if (skillId == null) throw new IllegalArgumentException("Unknown or inactive skill code: " + required.skillCode());
            jdbc.update("""
                INSERT INTO shift_demand_required_skills(shift_demand_id, skill_id, minimum_proficiency, required)
                VALUES (?, ?, ?, ?)
                """, id, skillId, required.minimumProficiency(), required.required());
        }
        return Map.of("id", id, "tenantId", tenantId, "employerId", input.employerId(),
            "locationId", input.locationId(), "roleTitle", input.roleTitle(),
            "startsAt", input.startsAt().toString(), "endsAt", input.endsAt().toString(),
            "timezone", input.timezone(), "headcount", input.headcount(), "status", "DRAFT");
    }

    @Transactional
    public Map<String, Object> publish(Authentication auth, UUID tenantId, UUID demandId) {
        access.requireRole(auth, tenantId, "OWNER", "ADMIN", "MANAGER", "RECRUITER");
        int changed = jdbc.update("""
            UPDATE shift_demands SET status = 'OPEN', updated_at = now()
            WHERE id = ? AND tenant_id = ? AND status = 'DRAFT' AND starts_at > now()
            """, demandId, tenantId);
        if (changed == 0) throw new IllegalArgumentException("Demand not found, not a draft, or its start time has passed");
        return Map.of("id", demandId, "tenantId", tenantId, "status", "OPEN");
    }

    private void validateTimezone(String timezone) {
        try { ZoneId.of(timezone); }
        catch (DateTimeException ex) { throw new IllegalArgumentException("timezone must be a valid IANA time-zone identifier"); }
    }

    public record RequiredSkillInput(String skillCode, String minimumProficiency, boolean required) {}
    public record ShiftDemandInput(UUID employerId, UUID locationId, String roleTitle, String description,
        Instant startsAt, Instant endsAt, String timezone, int headcount,
        java.math.BigDecimal hourlyPayAmount, String currencyCode, List<RequiredSkillInput> requiredSkills) {}
}
