package com.workforceconnect.platform.worker;

import java.util.Map;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.UUID;

import com.workforceconnect.platform.identity.IdentityService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WorkerService {
    private final JdbcTemplate jdbc;
    private final IdentityService identity;

    public WorkerService(JdbcTemplate jdbc, IdentityService identity) {
        this.jdbc = jdbc;
        this.identity = identity;
    }

    public Map<String, Object> getMyProfile(Authentication auth) {
        UUID userId = identity.resolveOrCreate(auth);
        List<Map<String, Object>> rows = jdbc.queryForList("""
            SELECT id, given_name AS "givenName", family_name AS "familyName",
                   phone_e164 AS "phoneE164", home_postal_code AS "homePostalCode",
                   preferred_travel_distance_km AS "preferredTravelDistanceKm",
                   marketplace_visible AS "marketplaceVisible"
            FROM worker_profiles WHERE user_id = ? AND status = 'ACTIVE'
            """, userId);
        if (rows.isEmpty()) return Map.of("profileExists", false);
        Map<String, Object> result = new LinkedHashMap<>(rows.get(0));
        result.put("profileExists", true);
        return result;
    }

    public List<Map<String,Object>> listMyAssignments(Authentication auth) {
        UUID userId = identity.resolveOrCreate(auth);
        return jdbc.queryForList("""
            SELECT a.id AS "assignmentId", a.shift_demand_id AS "demandId",
                   a.status AS "assignmentStatus", a.starts_at AS "startsAt", a.ends_at AS "endsAt",
                   d.role_title AS "roleTitle", d.description, d.timezone, d.headcount,
                   d.hourly_pay_amount AS "hourlyPayAmount", d.currency_code AS "currencyCode",
                   e.display_name AS "employerName", l.name AS "locationName",
                   ar.id AS "attendanceId", ar.status AS "attendanceStatus",
                   ar.clocked_in_at AS "clockedInAt", ar.clocked_out_at AS "clockedOutAt",
                   ar.worked_minutes AS "workedMinutes", ar.regular_minutes AS "regularMinutes",
                   ar.overtime_minutes AS "overtimeMinutes", ar.total_pay AS "totalPay"
            FROM shift_assignments a
            JOIN worker_profiles w ON w.id=a.worker_id
            JOIN shift_demands d ON d.id=a.shift_demand_id
            JOIN employer_accounts e ON e.id=d.employer_id
            JOIN employer_locations l ON l.id=d.location_id
            LEFT JOIN attendance_records ar ON ar.shift_assignment_id=a.id
            WHERE w.user_id=? AND w.status='ACTIVE'
            ORDER BY a.starts_at DESC LIMIT 250
            """, userId);
    }

    @Transactional
    public Map<String, Object> setMarketplaceVisibility(Authentication auth, boolean visible) {
        UUID userId = identity.resolveOrCreate(auth);
        int changed = jdbc.update("""
            UPDATE worker_profiles SET marketplace_visible = ?, updated_at = now()
            WHERE user_id = ? AND status = 'ACTIVE'
            """, visible, userId);
        if (changed == 0) throw new IllegalStateException("Create an active worker profile before changing marketplace visibility");
        return Map.of("marketplaceVisible", visible);
    }

    @Transactional
    public Map<String, Object> upsertMyProfile(Authentication auth, String givenName, String familyName,
                                                String phoneE164, String homePostalCode, Integer travelDistanceKm) {
        UUID userId = identity.resolveOrCreate(auth);
        UUID profileId = jdbc.queryForObject("""
            INSERT INTO worker_profiles(user_id, given_name, family_name, phone_e164, home_postal_code,
                                         preferred_travel_distance_km)
            VALUES (?, ?, ?, ?, ?, ?)
            ON CONFLICT (user_id) DO UPDATE
              SET given_name = EXCLUDED.given_name,
                  family_name = EXCLUDED.family_name,
                  phone_verified_at = CASE WHEN worker_profiles.phone_e164 IS DISTINCT FROM EXCLUDED.phone_e164 THEN NULL ELSE worker_profiles.phone_verified_at END,
                  phone_e164 = EXCLUDED.phone_e164,
                  home_postal_code = EXCLUDED.home_postal_code,
                  preferred_travel_distance_km = EXCLUDED.preferred_travel_distance_km,
                  updated_at = now()
            RETURNING id
            """, UUID.class, userId, givenName, familyName, phoneE164, homePostalCode, travelDistanceKm);
        return Map.of("id", profileId, "userId", userId, "status", "ACTIVE");
    }
}
