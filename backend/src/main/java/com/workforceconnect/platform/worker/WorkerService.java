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
