package com.workforceconnect.platform.skill;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.workforceconnect.platform.identity.IdentityService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SkillService {
    private final JdbcTemplate jdbc;
    private final IdentityService identity;

    public SkillService(JdbcTemplate jdbc, IdentityService identity) {
        this.jdbc = jdbc;
        this.identity = identity;
    }

    public List<Map<String, Object>> listActiveSkills() {
        return jdbc.queryForList("""
            SELECT code, name, category, description
            FROM skills WHERE status = 'ACTIVE' ORDER BY category, name
            """);
    }

    public List<Map<String, Object>> getMySkills(Authentication auth) {
        UUID userId = identity.resolveOrCreate(auth);
        return jdbc.queryForList("""
            SELECT s.code, s.name, s.category, ws.proficiency, ws.verification_status AS "verificationStatus"
            FROM worker_skills ws
            JOIN worker_profiles wp ON wp.id = ws.worker_id
            JOIN skills s ON s.id = ws.skill_id
            WHERE wp.user_id = ? AND wp.status = 'ACTIVE'
            ORDER BY s.category, s.name
            """, userId);
    }

    @Transactional
    public List<Map<String, Object>> replaceMySkills(Authentication auth, List<WorkerSkillInput> skills) {
        UUID userId = identity.resolveOrCreate(auth);
        UUID workerId = jdbc.query("""
            SELECT id FROM worker_profiles WHERE user_id = ? AND status = 'ACTIVE'
            """, rs -> rs.next() ? rs.getObject("id", UUID.class) : null, userId);
        if (workerId == null) {
            throw new IllegalStateException("Create an active worker profile before registering skills");
        }

        List<String> codes = skills.stream().map(s -> s.skillCode().trim().toUpperCase()).distinct().toList();
        if (codes.size() != skills.size()) {
            throw new IllegalArgumentException("Duplicate skill codes are not allowed");
        }
        for (WorkerSkillInput skill : skills) {
            Integer found = jdbc.queryForObject("""
                SELECT count(*) FROM skills WHERE code = ? AND status = 'ACTIVE'
                """, Integer.class, skill.skillCode().trim().toUpperCase());
            if (found == null || found == 0) {
                throw new IllegalArgumentException("Unknown or inactive skill code: " + skill.skillCode());
            }
        }

        jdbc.update("DELETE FROM worker_skills WHERE worker_id = ?", workerId);
        for (WorkerSkillInput skill : skills) {
            jdbc.update("""
                INSERT INTO worker_skills(worker_id, skill_id, proficiency, verification_status)
                SELECT ?, id, ?, 'SELF_DECLARED' FROM skills WHERE code = ? AND status = 'ACTIVE'
                """, workerId, skill.proficiency(), skill.skillCode().trim().toUpperCase());
        }
        return jdbc.queryForList("""
            SELECT s.code, s.name, ws.proficiency, ws.verification_status
            FROM worker_skills ws JOIN skills s ON s.id = ws.skill_id
            WHERE ws.worker_id = ? ORDER BY s.name
            """, workerId);
    }

    public record WorkerSkillInput(String skillCode, String proficiency) {}
}
