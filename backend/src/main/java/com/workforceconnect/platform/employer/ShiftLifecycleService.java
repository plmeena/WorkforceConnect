package com.workforceconnect.platform.employer;

import java.time.Instant;
import java.util.*;
import com.workforceconnect.platform.identity.IdentityService;
import com.workforceconnect.platform.tenant.TenantAccessService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShiftLifecycleService {
    private final JdbcTemplate jdbc;
    private final TenantAccessService access;
    private final IdentityService identity;
    private final WorkforceMatchingService matching;

    public ShiftLifecycleService(JdbcTemplate jdbc, TenantAccessService access,
            IdentityService identity, WorkforceMatchingService matching) {
        this.jdbc = jdbc;
        this.access = access;
        this.identity = identity;
        this.matching = matching;
    }

    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> createOffer(Authentication auth, UUID tenantId, UUID demandId, UUID workerId) {
        UUID actorId = access.requireRole(auth, tenantId, "OWNER", "ADMIN", "MANAGER", "RECRUITER");
        lockDemand(tenantId, demandId);
        expireDemandOffers(demandId);
        Map<String, Object> matches = matching.findMatches(auth, tenantId, demandId, 200);
        List<Map<String, Object>> candidates = (List<Map<String, Object>>) matches.get("candidates");
        if (candidates == null || candidates.stream().noneMatch(c -> workerId.equals(c.get("workerId"))))
            throw new IllegalArgumentException("Worker is not currently eligible for this shift");

        Map<String, Object> demand = demandState(tenantId, demandId);
        if (!"OPEN".equals(demand.get("status")) || !((Instant)demand.get("startsAt")).isAfter(Instant.now()))
            throw new IllegalStateException("Shift demand is no longer open for offers");
        expireOffers(demandId, workerId);
        int active = countAssignments(demandId);
        if (active >= ((Number)demand.get("headcount")).intValue())
            throw new IllegalStateException("Shift demand has no remaining slots for offers");

        UUID assignmentId = jdbc.queryForObject("""
            INSERT INTO shift_assignments(tenant_id, shift_demand_id, worker_id, starts_at, ends_at,
                status, offered_by, offer_expires_at)
            SELECT d.tenant_id, d.id, w.id, d.starts_at, d.ends_at,
                'OFFERED', ?, now() + interval '24 hours'
            FROM shift_demands d
            JOIN worker_profiles w ON w.id = ?
            JOIN platform_users u ON u.id = w.user_id AND u.status = 'ACTIVE'
            WHERE d.id = ? AND d.tenant_id = ? AND d.status = 'OPEN'
              AND w.status = 'ACTIVE' AND w.marketplace_visible = TRUE
            RETURNING id
            """, UUID.class, actorId, workerId, demandId, tenantId);
        UUID recipient = jdbc.queryForObject("SELECT user_id FROM worker_profiles WHERE id = ?",
            UUID.class, workerId);
        jdbc.update("""
            INSERT INTO notification_outbox(tenant_id, recipient_user_id, event_type,
                aggregate_type, aggregate_id, payload)
            VALUES (?, ?, 'SHIFT_OFFERED', 'SHIFT_ASSIGNMENT', ?,
                jsonb_build_object('assignmentId', ?::text, 'demandId', ?::text))
            """, tenantId, recipient, assignmentId, assignmentId, demandId);
        audit(tenantId, actorId, "SHIFT_OFFER_CREATED", "SHIFT_ASSIGNMENT", assignmentId);
        Instant expires = Instant.now().plusSeconds(86400);
        return Map.of("assignmentId", assignmentId, "demandId", demandId, "workerId", workerId,
            "status", "OFFERED", "expiresAt", expires.toString());
    }

    @Transactional
    public List<Map<String, Object>> listMyOffers(Authentication auth) {
        UUID userId = identity.resolveOrCreate(auth);
        UUID workerId = workerId(userId);
        expireWorkerOffers(workerId);
        return jdbc.query("""
            SELECT a.id AS assignment_id, a.shift_demand_id, a.status, a.offer_expires_at,
                d.role_title, d.starts_at, d.ends_at, d.timezone, d.hourly_pay_amount, d.currency_code,
                l.name AS location_name, e.display_name AS employer_name
            FROM shift_assignments a
            JOIN shift_demands d ON d.id = a.shift_demand_id
            JOIN employer_locations l ON l.id = d.location_id
            JOIN employer_accounts e ON e.id = d.employer_id
            WHERE a.worker_id = ? AND a.status IN ('OFFERED','CONFIRMED','DECLINED','EXPIRED','CANCELLED')
            ORDER BY d.starts_at
            """, (rs, row) -> {
                Map<String,Object> m = new LinkedHashMap<>();
                m.put("offerId", rs.getObject("assignment_id", UUID.class));
                m.put("demandId", rs.getObject("shift_demand_id", UUID.class));
                m.put("status", rs.getString("status"));
                m.put("expiresAt", rs.getTimestamp("offer_expires_at") == null ? null : rs.getTimestamp("offer_expires_at").toInstant().toString());
                m.put("roleTitle", rs.getString("role_title"));
                m.put("startsAt", rs.getTimestamp("starts_at").toInstant().toString());
                m.put("endsAt", rs.getTimestamp("ends_at").toInstant().toString());
                m.put("timezone", rs.getString("timezone"));
                m.put("hourlyPayAmount", rs.getBigDecimal("hourly_pay_amount"));
                m.put("currencyCode", rs.getString("currency_code"));
                m.put("locationName", rs.getString("location_name"));
                m.put("employerName", rs.getString("employer_name"));
                return m;
            }, workerId);
    }

    @Transactional
    public Map<String, Object> respond(Authentication auth, UUID offerId, boolean accept, String note) {
        UUID userId = identity.resolveOrCreate(auth);
        UUID workerId = workerId(userId);
        Map<String,Object> offer = jdbc.query("""
            SELECT id, tenant_id, shift_demand_id, status, offer_expires_at
            FROM shift_assignments WHERE id = ? AND worker_id = ? FOR UPDATE
            """, rs -> rs.next() ? Map.of(
                "id", rs.getObject("id", UUID.class),
                "tenantId", rs.getObject("tenant_id", UUID.class),
                "demandId", rs.getObject("shift_demand_id", UUID.class),
                "status", rs.getString("status"),
                "expiresAt", rs.getTimestamp("offer_expires_at") == null ? Instant.EPOCH : rs.getTimestamp("offer_expires_at").toInstant()
            ) : null, offerId, workerId);
        if (offer == null) throw new AccessDeniedException("Offer is not available to this worker");
        UUID tenantId = (UUID)offer.get("tenantId");
        UUID demandId = (UUID)offer.get("demandId");
        lockDemand(tenantId, demandId);
        if (!"OFFERED".equals(offer.get("status"))) throw new IllegalStateException("Offer is no longer pending");
        if (!((Instant)offer.get("expiresAt")).isAfter(Instant.now())) {
            jdbc.update("UPDATE shift_assignments SET status='EXPIRED', responded_at=now(), updated_at=now() WHERE id=?", offerId);
            return Map.of("offerId", offerId, "demandId", demandId, "status", "EXPIRED");
        }
        if (accept) {
            Map<String,Object> demand = demandState(tenantId, demandId);
            if (!"OPEN".equals(demand.get("status")) || !((Instant)demand.get("startsAt")).isAfter(Instant.now())) {
                jdbc.update("UPDATE shift_assignments SET status='EXPIRED', responded_at=now(), updated_at=now() WHERE id=?", offerId);
                return Map.of("offerId", offerId, "demandId", demandId, "status", "EXPIRED",
                    "reason", "SHIFT_NO_LONGER_OPEN");
            }
            if (countConfirmed(demandId) >= ((Number)demand.get("headcount")).intValue()) {
                jdbc.update("UPDATE shift_assignments SET status='EXPIRED', responded_at=now(), updated_at=now() WHERE id=?", offerId);
                return Map.of("offerId", offerId, "demandId", demandId, "status", "EXPIRED",
                    "reason", "SHIFT_ALREADY_FILLED");
            }
            jdbc.update("""
                UPDATE shift_assignments SET status='CONFIRMED', responded_at=now(),
                    worker_note=?, updated_at=now() WHERE id=? AND status='OFFERED'
                """, note, offerId);
            int confirmed = countConfirmed(demandId);
            if (confirmed >= ((Number)demand.get("headcount")).intValue()) {
                jdbc.update("UPDATE shift_demands SET status='FILLED', updated_at=now() WHERE id=? AND tenant_id=?",
                    demandId, tenantId);
                jdbc.update("""
                    UPDATE shift_assignments SET status='EXPIRED', updated_at=now()
                    WHERE shift_demand_id=? AND status='OFFERED' AND id<>?
                    """, demandId, offerId);
            }
            enqueueWorkerEvent(tenantId, workerId, "SHIFT_ACCEPTED", offerId, demandId);
            audit(tenantId, userId, "SHIFT_OFFER_ACCEPTED", "SHIFT_ASSIGNMENT", offerId);
            return Map.of("offerId", offerId, "demandId", demandId, "status", "CONFIRMED",
                "confirmedHeadcount", confirmed);
        }
        jdbc.update("""
            UPDATE shift_assignments SET status='DECLINED', responded_at=now(),
                worker_note=?, updated_at=now() WHERE id=? AND status='OFFERED'
            """, note, offerId);
        audit(tenantId, userId, "SHIFT_OFFER_DECLINED", "SHIFT_ASSIGNMENT", offerId);
        return Map.of("offerId", offerId, "demandId", demandId, "status", "DECLINED");
    }

    @Transactional(readOnly = true)
    public Map<String,Object> staffing(Authentication auth, UUID tenantId, UUID demandId) {
        access.requireRole(auth, tenantId, "OWNER", "ADMIN", "MANAGER", "RECRUITER", "VIEWER");
        Map<String,Object> demand = demandState(tenantId, demandId);
        Map<String,Object> counts = jdbc.queryForMap("""
            SELECT COUNT(*) FILTER (WHERE status IN ('CONFIRMED','COMPLETED')) AS confirmed,
                   COUNT(*) FILTER (WHERE status='OFFERED' AND offer_expires_at > now()) AS pending_offers
            FROM shift_assignments WHERE shift_demand_id=?
            """, demandId);
        int headcount = ((Number)demand.get("headcount")).intValue();
        int confirmed = ((Number)counts.get("confirmed")).intValue();
        return Map.of("demandId", demandId, "status", demand.get("status"),
            "headcount", headcount, "confirmedCount", confirmed,
            "openSlots", Math.max(0, headcount-confirmed),
            "pendingOfferCount", ((Number)counts.get("pending_offers")).intValue());
    }

    private UUID workerId(UUID userId) {
        UUID id = jdbc.query("SELECT id FROM worker_profiles WHERE user_id=? AND status='ACTIVE'",
            rs -> rs.next() ? rs.getObject("id", UUID.class) : null, userId);
        if (id == null) throw new IllegalStateException("An active worker profile is required");
        return id;
    }

    private void lockDemand(UUID tenantId, UUID demandId) {
        Integer found = jdbc.query("""
            SELECT 1 FROM shift_demands WHERE id=? AND tenant_id=? FOR UPDATE
            """, rs -> rs.next() ? rs.getInt(1) : null, demandId, tenantId);
        if (found == null) throw new IllegalArgumentException("Shift demand not found in this tenant");
    }

    private Map<String,Object> demandState(UUID tenantId, UUID demandId) {
        Map<String,Object> result = jdbc.query("""
            SELECT id, status, starts_at, headcount FROM shift_demands WHERE id=? AND tenant_id=?
            """, rs -> rs.next() ? Map.of("id", rs.getObject("id", UUID.class),
                "status", rs.getString("status"), "startsAt", rs.getTimestamp("starts_at").toInstant(),
                "headcount", rs.getInt("headcount")) : null, demandId, tenantId);
        if (result == null) throw new IllegalArgumentException("Shift demand not found in this tenant");
        return result;
    }

    private int countAssignments(UUID demandId) {
        return jdbc.queryForObject("""
            SELECT COUNT(*) FROM shift_assignments
            WHERE shift_demand_id=? AND status IN ('OFFERED','RESERVED','CONFIRMED')
              AND (status <> 'OFFERED' OR offer_expires_at > now())
            """, Integer.class, demandId);
    }

    private int countConfirmed(UUID demandId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM shift_assignments WHERE shift_demand_id=? AND status='CONFIRMED'",
            Integer.class, demandId);
    }

    private void expireDemandOffers(UUID demandId) {
        jdbc.update("""
            UPDATE shift_assignments SET status='EXPIRED', updated_at=now()
            WHERE shift_demand_id=? AND status='OFFERED' AND offer_expires_at <= now()
            """, demandId);
    }

    private void expireOffers(UUID demandId, UUID workerId) {
        jdbc.update("""
            UPDATE shift_assignments SET status='EXPIRED', updated_at=now()
            WHERE shift_demand_id=? AND worker_id=? AND status='OFFERED' AND offer_expires_at <= now()
            """, demandId, workerId);
    }

    private void expireWorkerOffers(UUID workerId) {
        jdbc.update("""
            UPDATE shift_assignments SET status='EXPIRED', updated_at=now()
            WHERE worker_id=? AND status='OFFERED' AND offer_expires_at <= now()
            """, workerId);
    }

    private void enqueueWorkerEvent(UUID tenantId, UUID workerId, String event, UUID offerId, UUID demandId) {
        jdbc.update("""
            INSERT INTO notification_outbox(tenant_id, recipient_user_id, event_type, aggregate_type, aggregate_id, payload)
            SELECT ?, user_id, ?, 'SHIFT_ASSIGNMENT', ?,
                jsonb_build_object('assignmentId', ?::text, 'demandId', ?::text)
            FROM worker_profiles WHERE id=?
            """, tenantId, event, offerId, offerId, demandId, workerId);
    }

    private void audit(UUID tenantId, UUID actorId, String action, String type, UUID resourceId) {
        jdbc.update("""
            INSERT INTO audit_events(tenant_id, actor_user_id, action, resource_type, resource_id)
            VALUES (?, ?, ?, ?, ?)
            """, tenantId, actorId, action, type, resourceId);
    }
}
