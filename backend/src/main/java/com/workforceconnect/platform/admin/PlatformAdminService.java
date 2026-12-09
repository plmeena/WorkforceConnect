package com.workforceconnect.platform.admin;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.workforceconnect.platform.identity.IdentityService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlatformAdminService {
    private final JdbcTemplate jdbc;
    private final PlatformAdminAccessService access;

    public PlatformAdminService(JdbcTemplate jdbc, PlatformAdminAccessService access) {
        this.jdbc = jdbc;
        this.access = access;
    }

    public List<Map<String,Object>> assumableIdentities(Authentication auth) {
        access.requirePlatformAdmin(auth);
        return jdbc.queryForList("""
            SELECT 'EMPLOYER' AS "contextType", m.user_id AS "userId", u.email,
                   COALESCE(u.display_name, u.email, 'Employer user') AS "displayName",
                   m.tenant_id AS "tenantId", t.name AS "tenantName", m.role AS "role",
                   NULL::uuid AS "workerProfileId"
            FROM tenant_memberships m
            JOIN platform_users u ON u.id=m.user_id
            JOIN tenants t ON t.id=m.tenant_id
            WHERE m.status='ACTIVE' AND u.status='ACTIVE' AND t.status='ACTIVE'
            UNION ALL
            SELECT 'WORKER' AS "contextType", w.user_id AS "userId", u.email,
                   COALESCE(NULLIF(concat_ws(' ',w.given_name,w.family_name),''),u.display_name,u.email,'Worker') AS "displayName",
                   NULL::uuid AS "tenantId", NULL::varchar AS "tenantName", 'WORKER' AS "role",
                   w.id AS "workerProfileId"
            FROM worker_profiles w
            JOIN platform_users u ON u.id=w.user_id
            WHERE w.status='ACTIVE' AND u.status='ACTIVE'
            ORDER BY "contextType", "displayName"
            """);
    }

    public Map<String, Object> overview(Authentication auth) {
        access.requirePlatformAdmin(auth);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("tenantCount", count("SELECT count(*) FROM tenants"));
        result.put("activeTenantCount", count("SELECT count(*) FROM tenants WHERE status = 'ACTIVE'"));
        result.put("employerCount", count("SELECT count(*) FROM employer_accounts"));
        result.put("locationCount", count("SELECT count(*) FROM employer_locations"));
        result.put("workerCount", count("SELECT count(*) FROM worker_profiles"));
        result.put("activeWorkerCount", count("SELECT count(*) FROM worker_profiles WHERE status = 'ACTIVE'"));
        result.put("shiftDemandCount", count("SELECT count(*) FROM shift_demands"));
        result.put("activeShiftDemandCount", count("SELECT count(*) FROM shift_demands WHERE status = 'OPEN'"));
        return result;
    }

    public List<Map<String, Object>> tenants(Authentication auth) {
        access.requirePlatformAdmin(auth);
        return jdbc.queryForList("""
            SELECT t.id, t.name, t.slug, t.status, t.created_at AS "createdAt",
                   count(DISTINCT e.id) AS "employerCount",
                   count(DISTINCT l.id) AS "locationCount"
            FROM tenants t
            LEFT JOIN employer_accounts e ON e.tenant_id = t.id
            LEFT JOIN employer_locations l ON l.tenant_id = t.id
            GROUP BY t.id ORDER BY t.created_at DESC
            """);
    }

    public List<Map<String, Object>> employers(Authentication auth) {
        access.requirePlatformAdmin(auth);
        return jdbc.queryForList("""
            SELECT e.id, e.tenant_id AS "tenantId", t.name AS "tenantName",
                   e.legal_name AS "legalName", e.display_name AS "displayName",
                   e.business_type AS "businessType", e.status,
                   count(DISTINCT l.id) AS "locationCount"
            FROM employer_accounts e JOIN tenants t ON t.id = e.tenant_id
            LEFT JOIN employer_locations l ON l.employer_id = e.id
            GROUP BY e.id, t.name ORDER BY e.created_at DESC
            """);
    }

    public List<Map<String, Object>> locations(Authentication auth) {
        access.requirePlatformAdmin(auth);
        return jdbc.queryForList("""
            SELECT l.id, l.tenant_id AS "tenantId", l.employer_id AS "employerId",
                   t.name AS "tenantName", e.display_name AS "employerName",
                   l.name, l.city, l.region, l.postal_code AS "postalCode",
                   l.country_code AS "countryCode", l.timezone, l.status
            FROM employer_locations l
            JOIN tenants t ON t.id = l.tenant_id
            JOIN employer_accounts e ON e.id = l.employer_id
            ORDER BY l.created_at DESC
            """);
    }

    public List<Map<String, Object>> workers(Authentication auth) {
        access.requirePlatformAdmin(auth);
        return jdbc.queryForList("""
            SELECT w.id, w.user_id AS "userId", u.email,
                   concat_ws(' ', w.given_name, w.family_name) AS "displayName",
                   w.given_name AS "givenName", w.family_name AS "familyName",
                   w.phone_e164 AS "phoneE164", w.home_postal_code AS "homePostalCode",
                   w.preferred_travel_distance_km AS "preferredTravelDistanceKm",
                   w.status, w.marketplace_visible AS "marketplaceVisible",
                   w.created_at AS "createdAt",
                   COALESCE(string_agg(DISTINCT s.name || ' (' || ws.proficiency || ')', ', '), '') AS skills,
                   COALESCE((SELECT string_agg(DISTINCT concat('D', a.iso_weekday, ' ', a.start_time, '-', a.end_time, ' ', a.timezone), '; ')
                     FROM worker_availability_rules a WHERE a.worker_id = w.id AND a.status = 'ACTIVE'), '') AS availability
            FROM worker_profiles w JOIN platform_users u ON u.id = w.user_id
            LEFT JOIN worker_skills ws ON ws.worker_id = w.id
            LEFT JOIN skills s ON s.id = ws.skill_id
            GROUP BY w.id, u.email ORDER BY w.created_at DESC
            """);
    }

    public List<Map<String, Object>> shifts(Authentication auth) {
        access.requirePlatformAdmin(auth);
        return jdbc.queryForList("""
            SELECT d.id, d.tenant_id AS "tenantId", t.name AS "tenantName",
                   d.employer_id AS "employerId", e.display_name AS "employerName",
                   d.location_id AS "locationId", d.role_title AS "roleTitle",
                   d.starts_at AS "startsAt", d.ends_at AS "endsAt",
                   d.headcount, d.status, d.timezone
            FROM shift_demands d
            JOIN tenants t ON t.id = d.tenant_id
            JOIN employer_accounts e ON e.id = d.employer_id
            ORDER BY d.created_at DESC LIMIT 500
            """);
    }


    public Map<String,Object> tenantWorkspace(Authentication auth, UUID id) {
        access.requirePlatformAdmin(auth);
        Map<String,Object> result = new LinkedHashMap<>();
        result.put("record", jdbc.queryForMap("SELECT id, name, slug, status, created_at AS \"createdAt\" FROM tenants WHERE id = ?", id));
        result.put("employers", jdbc.queryForList("""
            SELECT e.id, e.display_name AS "displayName", e.legal_name AS "legalName", e.status,
                   count(DISTINCT l.id) AS "locationCount"
            FROM employer_accounts e LEFT JOIN employer_locations l ON l.employer_id=e.id
            WHERE e.tenant_id=? GROUP BY e.id ORDER BY e.display_name
            """, id));
        result.put("locations", jdbc.queryForList("""
            SELECT l.id, l.employer_id AS "employerId", e.display_name AS "employerName",
                   l.name, l.city, l.region, l.timezone, l.status
            FROM employer_locations l JOIN employer_accounts e ON e.id=l.employer_id
            WHERE l.tenant_id=? ORDER BY e.display_name,l.name
            """, id));
        result.put("shifts", jdbc.queryForList("""
            SELECT d.id, d.role_title AS "roleTitle", d.starts_at AS "startsAt", d.ends_at AS "endsAt",
                   d.headcount, d.status, e.display_name AS "employerName", l.name AS "locationName"
            FROM shift_demands d JOIN employer_accounts e ON e.id=d.employer_id
            JOIN employer_locations l ON l.id=d.location_id
            WHERE d.tenant_id=? ORDER BY d.starts_at DESC LIMIT 250
            """, id));
        result.put("counts", Map.of("employers", count("SELECT count(*) FROM employer_accounts WHERE tenant_id=?", id),
            "locations", count("SELECT count(*) FROM employer_locations WHERE tenant_id=?", id),
            "workers", count("SELECT count(DISTINCT worker_id) FROM shift_assignments WHERE tenant_id=?", id),
            "shifts", count("SELECT count(*) FROM shift_demands WHERE tenant_id=?", id)));
        return result;
    }

    public Map<String,Object> employerWorkspace(Authentication auth, UUID id) {
        access.requirePlatformAdmin(auth);
        Map<String,Object> result = new LinkedHashMap<>();
        result.put("record", jdbc.queryForMap("""
            SELECT e.id, e.tenant_id AS "tenantId", t.name AS "tenantName", e.legal_name AS "legalName",
                   e.display_name AS "displayName", e.business_type AS "businessType", e.status
            FROM employer_accounts e JOIN tenants t ON t.id=e.tenant_id WHERE e.id=?
            """, id));
        result.put("locations", jdbc.queryForList("""
            SELECT id, name, city, region, timezone, status FROM employer_locations
            WHERE employer_id=? ORDER BY name
            """, id));
        result.put("shifts", jdbc.queryForList("""
            SELECT d.id, d.role_title AS "roleTitle", d.starts_at AS "startsAt", d.ends_at AS "endsAt",
                   d.headcount, d.status, l.name AS "locationName"
            FROM shift_demands d JOIN employer_locations l ON l.id=d.location_id
            WHERE d.employer_id=? ORDER BY d.starts_at DESC LIMIT 250
            """, id));
        return result;
    }

    public Map<String,Object> locationWorkspace(Authentication auth, UUID id) {
        access.requirePlatformAdmin(auth);
        Map<String,Object> result = new LinkedHashMap<>();
        result.put("record", jdbc.queryForMap("""
            SELECT l.id, l.tenant_id AS "tenantId", t.name AS "tenantName", l.employer_id AS "employerId",
                   e.display_name AS "employerName", l.name, l.city, l.region, l.postal_code AS "postalCode",
                   l.country_code AS "countryCode", l.timezone, l.status
            FROM employer_locations l JOIN tenants t ON t.id=l.tenant_id
            JOIN employer_accounts e ON e.id=l.employer_id WHERE l.id=?
            """, id));
        result.put("shifts", jdbc.queryForList("""
            SELECT d.id, d.role_title AS "roleTitle", d.starts_at AS "startsAt", d.ends_at AS "endsAt",
                   d.headcount, d.status,
                   (SELECT count(*) FROM shift_assignments a WHERE a.shift_demand_id=d.id
                    AND a.status IN ('OFFERED','RESERVED','CONFIRMED','COMPLETED')) AS "assignmentCount"
            FROM shift_demands d WHERE d.location_id=? ORDER BY d.starts_at DESC LIMIT 250
            """, id));
        return result;
    }

    public Map<String,Object> workerWorkspace(Authentication auth, UUID id) {
        access.requirePlatformAdmin(auth);
        Map<String,Object> result = new LinkedHashMap<>();
        result.put("record", jdbc.queryForMap("""
            SELECT w.id, w.user_id AS "userId", u.email, u.display_name AS "identityDisplayName",
                   w.given_name AS "givenName", w.family_name AS "familyName", w.phone_e164 AS "phoneE164",
                   w.home_postal_code AS "homePostalCode", w.preferred_travel_distance_km AS "preferredTravelDistanceKm",
                   w.status, w.marketplace_visible AS "marketplaceVisible", w.created_at AS "createdAt"
            FROM worker_profiles w JOIN platform_users u ON u.id=w.user_id WHERE w.id=?
            """, id));
        result.put("skills", jdbc.queryForList("""
            SELECT s.id AS "skillId", s.code, s.name, s.category, ws.proficiency,
                   ws.verification_status AS "verificationStatus", ws.verified_at AS "verifiedAt"
            FROM worker_skills ws JOIN skills s ON s.id=ws.skill_id
            WHERE ws.worker_id=? ORDER BY s.category,s.name
            """, id));
        result.put("availability", jdbc.queryForList("""
            SELECT id, iso_weekday AS "isoWeekday", start_time AS "startTime", end_time AS "endTime",
                   timezone, effective_from AS "effectiveFrom", effective_until AS "effectiveUntil", status
            FROM worker_availability_rules WHERE worker_id=? ORDER BY iso_weekday,start_time
            """, id));
        result.put("exceptions", jdbc.queryForList("""
            SELECT id, local_date AS "localDate", start_time AS "startTime", end_time AS "endTime",
                   timezone, exception_type AS "exceptionType", note
            FROM worker_availability_exceptions WHERE worker_id=? ORDER BY local_date DESC LIMIT 100
            """, id));
        result.put("assignments", jdbc.queryForList("""
            SELECT a.id, a.shift_demand_id AS "shiftDemandId", d.role_title AS "roleTitle",
                   e.display_name AS "employerName", l.name AS "locationName",
                   a.starts_at AS "startsAt", a.ends_at AS "endsAt", a.status, a.created_at AS "createdAt"
            FROM shift_assignments a JOIN shift_demands d ON d.id=a.shift_demand_id
            JOIN employer_accounts e ON e.id=d.employer_id JOIN employer_locations l ON l.id=d.location_id
            WHERE a.worker_id=? ORDER BY a.starts_at DESC LIMIT 250
            """, id));
        result.put("timesheets", jdbc.queryForList("""
            SELECT ar.id, ar.shift_assignment_id AS "assignmentId", d.role_title AS "roleTitle",
                   e.display_name AS "employerName", ar.status, ar.clocked_in_at AS "clockedInAt",
                   ar.clocked_out_at AS "clockedOutAt", ar.total_break_minutes AS "breakMinutes",
                   ar.worked_minutes AS "workedMinutes", ar.regular_minutes AS "regularMinutes",
                   ar.overtime_minutes AS "overtimeMinutes", ar.total_pay AS "totalPay",
                   ar.currency_code AS "currencyCode", ar.review_note AS "reviewNote"
            FROM attendance_records ar JOIN shift_assignments a ON a.id=ar.shift_assignment_id
            JOIN shift_demands d ON d.id=a.shift_demand_id JOIN employer_accounts e ON e.id=d.employer_id
            WHERE ar.worker_id=? ORDER BY ar.clocked_in_at DESC LIMIT 250
            """, id));
        return result;
    }

    public Map<String,Object> shiftWorkspace(Authentication auth, UUID id) {
        access.requirePlatformAdmin(auth);
        Map<String,Object> result = new LinkedHashMap<>();
        result.put("record", jdbc.queryForMap("""
            SELECT d.id, d.tenant_id AS "tenantId", t.name AS "tenantName", d.employer_id AS "employerId",
                   e.display_name AS "employerName", d.location_id AS "locationId", l.name AS "locationName",
                   d.role_title AS "roleTitle", d.description, d.starts_at AS "startsAt", d.ends_at AS "endsAt",
                   d.timezone, d.headcount, d.hourly_pay_amount AS "hourlyPayAmount",
                   d.currency_code AS "currencyCode", d.status
            FROM shift_demands d JOIN tenants t ON t.id=d.tenant_id
            JOIN employer_accounts e ON e.id=d.employer_id JOIN employer_locations l ON l.id=d.location_id
            WHERE d.id=?
            """, id));
        result.put("requiredSkills", jdbc.queryForList("""
            SELECT s.id AS "skillId", s.name, s.category, r.minimum_proficiency AS "minimumProficiency", r.required
            FROM shift_demand_required_skills r JOIN skills s ON s.id=r.skill_id
            WHERE r.shift_demand_id=? ORDER BY r.required DESC,s.name
            """, id));
        result.put("assignments", jdbc.queryForList("""
            SELECT a.id, a.worker_id AS "workerId", concat_ws(' ',w.given_name,w.family_name) AS "workerName",
                   u.email, a.status, a.starts_at AS "startsAt", a.ends_at AS "endsAt",
                   a.offer_expires_at AS "offerExpiresAt", a.responded_at AS "respondedAt"
            FROM shift_assignments a JOIN worker_profiles w ON w.id=a.worker_id
            JOIN platform_users u ON u.id=w.user_id
            WHERE a.shift_demand_id=? ORDER BY a.created_at DESC
            """, id));
        result.put("timesheets", jdbc.queryForList("""
            SELECT ar.id, ar.worker_id AS "workerId", concat_ws(' ',w.given_name,w.family_name) AS "workerName",
                   ar.status, ar.clocked_in_at AS "clockedInAt", ar.clocked_out_at AS "clockedOutAt",
                   ar.total_break_minutes AS "breakMinutes", ar.worked_minutes AS "workedMinutes",
                   ar.regular_minutes AS "regularMinutes", ar.overtime_minutes AS "overtimeMinutes",
                   ar.total_pay AS "totalPay", ar.currency_code AS "currencyCode", ar.review_note AS "reviewNote"
            FROM attendance_records ar JOIN worker_profiles w ON w.id=ar.worker_id
            JOIN shift_assignments a ON a.id=ar.shift_assignment_id
            WHERE a.shift_demand_id=? ORDER BY ar.clocked_in_at DESC
            """, id));
        return result;
    }

    @Transactional
    public Map<String, Object> createTenant(Authentication auth, String name, String slug) {
        UUID actor = access.requirePlatformAdmin(auth);
        Map<String, Object> created = jdbc.queryForMap(
            "INSERT INTO tenants(name, slug) VALUES (?, ?) RETURNING id, name, slug, status",
            name, slug);
        audit(actor, null, "PLATFORM_TENANT_CREATED", "TENANT", (UUID) created.get("id"));
        return created;
    }

    @Transactional
    public Map<String, Object> createEmployer(Authentication auth, UUID tenantId, String legalName, String displayName, String businessType) {
        UUID actor = access.requirePlatformAdmin(auth);
        Map<String,Object> created = jdbc.queryForMap("""
            INSERT INTO employer_accounts(tenant_id, legal_name, display_name, business_type)
            VALUES (?, ?, ?, ?) RETURNING id, tenant_id AS "tenantId", legal_name AS "legalName",
              display_name AS "displayName", business_type AS "businessType", status
            """, tenantId, legalName, displayName, businessType);
        audit(actor, tenantId, "PLATFORM_EMPLOYER_CREATED", "EMPLOYER", (UUID)created.get("id"));
        return created;
    }

    @Transactional
    public Map<String, Object> createLocation(Authentication auth, UUID tenantId, UUID employerId, String name,
            String countryCode, String timezone, String city, String region, String postalCode) {
        UUID actor = access.requirePlatformAdmin(auth);
        Map<String,Object> created = jdbc.queryForMap("""
            INSERT INTO employer_locations(tenant_id, employer_id, name, country_code, timezone, city, region, postal_code)
            SELECT ?, e.id, ?, ?, ?, ?, ?, ? FROM employer_accounts e
            WHERE e.id = ? AND e.tenant_id = ?
            RETURNING id, tenant_id AS "tenantId", employer_id AS "employerId", name, city, region,
              postal_code AS "postalCode", country_code AS "countryCode", timezone, status
            """, tenantId, name, countryCode, timezone, city, region, postalCode, employerId, tenantId);
        audit(actor, tenantId, "PLATFORM_LOCATION_CREATED", "LOCATION", (UUID)created.get("id"));
        return created;
    }

    @Transactional
    public Map<String, Object> updateTenant(Authentication auth, UUID id, String name, String status) {
        UUID actor = access.requirePlatformAdmin(auth);
        Map<String, Object> updated = jdbc.queryForMap("""
            UPDATE tenants SET name = COALESCE(?, name), status = COALESCE(?, status), updated_at = now()
            WHERE id = ? RETURNING id, name, slug, status
            """, name, status, id);
        audit(actor, null, "PLATFORM_TENANT_UPDATED", "TENANT", id);
        return updated;
    }

    @Transactional
    public Map<String, Object> updateEmployer(Authentication auth, UUID id, String legalName,
            String displayName, String status) {
        UUID actor = access.requirePlatformAdmin(auth);
        Map<String, Object> updated = jdbc.queryForMap("""
            UPDATE employer_accounts SET legal_name = COALESCE(?, legal_name),
              display_name = COALESCE(?, display_name), status = COALESCE(?, status), updated_at = now()
            WHERE id = ? RETURNING id, tenant_id AS "tenantId", legal_name AS "legalName",
              display_name AS "displayName", business_type AS "businessType", status
            """, legalName, displayName, status, id);
        audit(actor, null, "PLATFORM_EMPLOYER_UPDATED", "EMPLOYER", id);
        return updated;
    }

    @Transactional
    public Map<String, Object> updateLocation(Authentication auth, UUID id, String name,
            String city, String region, String postalCode, String timezone, String status) {
        UUID actor = access.requirePlatformAdmin(auth);
        Map<String, Object> updated = jdbc.queryForMap("""
            UPDATE employer_locations SET name = COALESCE(?, name), city = COALESCE(?, city),
              region = COALESCE(?, region), postal_code = COALESCE(?, postal_code),
              timezone = COALESCE(?, timezone), status = COALESCE(?, status), updated_at = now()
            WHERE id = ? RETURNING id, tenant_id AS "tenantId", employer_id AS "employerId",
              name, city, region, postal_code AS "postalCode", timezone, status
            """, name, city, region, postalCode, timezone, status, id);
        audit(actor, null, "PLATFORM_LOCATION_UPDATED", "LOCATION", id);
        return updated;
    }

    @Transactional
    public Map<String,Object> createWorker(Authentication auth, UUID userId, String givenName, String familyName) {
        UUID actor = access.requirePlatformAdmin(auth);
        Map<String,Object> created = jdbc.queryForMap("""
            INSERT INTO worker_profiles(user_id, given_name, family_name)
            SELECT id, ?, ? FROM platform_users WHERE id = ?
            ON CONFLICT (user_id) DO UPDATE SET given_name = EXCLUDED.given_name,
              family_name = EXCLUDED.family_name, updated_at = now()
            RETURNING id, user_id AS "userId", given_name AS "givenName", family_name AS "familyName", status
            """, givenName, familyName, userId);
        audit(actor, null, "PLATFORM_WORKER_CREATED", "WORKER", (UUID)created.get("id"));
        return created;
    }

    @Transactional
    public Map<String, Object> updateWorker(Authentication auth, UUID id, String givenName,
            String familyName, String phoneE164, String status, Boolean marketplaceVisible) {
        UUID actor = access.requirePlatformAdmin(auth);
        Map<String, Object> updated = jdbc.queryForMap("""
            UPDATE worker_profiles SET given_name = COALESCE(?, given_name),
              family_name = COALESCE(?, family_name), phone_e164 = COALESCE(?, phone_e164),
              status = COALESCE(?, status),
              marketplace_visible = COALESCE(?, marketplace_visible), updated_at = now()
            WHERE id = ? RETURNING id, user_id AS "userId", given_name AS "givenName",
              family_name AS "familyName", phone_e164 AS "phoneE164", status,
              marketplace_visible AS "marketplaceVisible"
            """, givenName, familyName, phoneE164, status, marketplaceVisible, id);
        if ("SUSPENDED".equals(status) || "DELETED".equals(status)) {
            jdbc.update("UPDATE worker_profiles SET marketplace_visible = false WHERE id = ?", id);
        }
        audit(actor, null, "PLATFORM_WORKER_UPDATED", "WORKER", id);
        return updated;
    }

    @Transactional
    public void deleteTenant(Authentication auth, UUID id) { updateTenant(auth, id, null, "CLOSED"); }
    @Transactional
    public void deleteEmployer(Authentication auth, UUID id) { updateEmployer(auth, id, null, null, "CLOSED"); }
    @Transactional
    public void deleteLocation(Authentication auth, UUID id) { updateLocation(auth, id, null, null, null, null, null, "INACTIVE"); }
    @Transactional
    public void deleteWorker(Authentication auth, UUID id) { updateWorker(auth, id, null, null, null, "DELETED", false); }

    private long count(String sql, Object... args) { return jdbc.queryForObject(sql, Long.class, args); }

    private void audit(UUID actor, UUID tenant, String action, String type, UUID resource) {
        jdbc.update("""
            INSERT INTO audit_events(tenant_id, actor_user_id, action, resource_type, resource_id, details)
            VALUES (?, ?, ?, ?, ?, jsonb_build_object('source', 'platform-admin'))
            """, tenant, actor, action, type, resource);
    }
}
