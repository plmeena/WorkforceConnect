package com.workforceconnect.platform.employer;

import java.time.*;
import java.sql.Timestamp;
import java.time.zone.ZoneOffsetTransition;
import java.util.*;
import java.util.stream.Collectors;

import com.workforceconnect.platform.tenant.TenantAccessService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WorkforceMatchingService {
    private static final Map<String, Integer> PROFICIENCY = Map.of(
        "UNSPECIFIED", 0, "BEGINNER", 1, "INTERMEDIATE", 2, "ADVANCED", 3, "EXPERT", 4
    );

    private final JdbcTemplate jdbc;
    private final TenantAccessService access;

    public WorkforceMatchingService(JdbcTemplate jdbc, TenantAccessService access) {
        this.jdbc = jdbc;
        this.access = access;
    }

    @Transactional
    public Map<String, Object> findMatches(Authentication auth, UUID tenantId, UUID demandId, int limit) {
        access.requireRole(auth, tenantId, "OWNER", "ADMIN", "MANAGER", "RECRUITER");
        Demand demand = jdbc.query("""
            SELECT id, starts_at, ends_at, timezone, status
            FROM shift_demands WHERE id = ? AND tenant_id = ?
            """, rs -> rs.next() ? new Demand(rs.getObject("id", UUID.class),
                rs.getTimestamp("starts_at").toInstant(), rs.getTimestamp("ends_at").toInstant(),
                rs.getString("timezone"), rs.getString("status")) : null, demandId, tenantId);
        if (demand == null) throw new IllegalArgumentException("Shift demand not found in this tenant");
        if (!"OPEN".equals(demand.status())) throw new IllegalStateException("Only OPEN shift demands can be matched");
        if (!demand.startsAt().isAfter(Instant.now())) throw new IllegalStateException("Shift start time has passed");

        List<Requirement> requirements = jdbc.query("""
            SELECT s.code, r.minimum_proficiency, r.required
            FROM shift_demand_required_skills r
            JOIN skills s ON s.id = r.skill_id
            WHERE r.shift_demand_id = ?
            ORDER BY s.code
            """, (rs, row) -> new Requirement(rs.getString("code"),
                rs.getString("minimum_proficiency"), rs.getBoolean("required")), demandId);

        List<Worker> workers = jdbc.query("""
            SELECT w.id, w.given_name, w.family_name
            FROM worker_profiles w
            JOIN platform_users u ON u.id = w.user_id
            WHERE w.status = 'ACTIVE' AND u.status = 'ACTIVE' AND w.marketplace_visible = TRUE
            ORDER BY w.id
            """, (rs, row) -> new Worker(rs.getObject("id", UUID.class),
                rs.getString("given_name"), rs.getString("family_name")));

        List<Map<String, Object>> eligible = new ArrayList<>();
        Map<String, Integer> excluded = new TreeMap<>();
        for (Worker worker : workers) {
            List<String> reasons = new ArrayList<>();
            List<WorkerSkill> skills = jdbc.query("""
                SELECT s.code, ws.proficiency, ws.verification_status
                FROM worker_skills ws JOIN skills s ON s.id = ws.skill_id
                WHERE ws.worker_id = ? AND s.status = 'ACTIVE'
                """, (rs, row) -> new WorkerSkill(rs.getString("code"), rs.getString("proficiency"),
                    rs.getString("verification_status")), worker.id());

            Map<String, WorkerSkill> byCode = skills.stream()
                .collect(Collectors.toMap(WorkerSkill::code, s -> s, (a, b) -> a));
            int proficiencyTotal = 0;
            int proficiencyCount = 0;
            int optionalBonus = 0;
            boolean hasUnverifiedRelevantSkill = false;
            for (Requirement requirement : requirements) {
                WorkerSkill actual = byCode.get(requirement.code());
                boolean meets = actual != null &&
                    ("UNSPECIFIED".equals(requirement.minimumProficiency()) ||
                     PROFICIENCY.getOrDefault(actual.proficiency(), 0) >=
                     PROFICIENCY.getOrDefault(requirement.minimumProficiency(), 0));
                if (requirement.required() && !meets) {
                    reasons.add(actual == null ? "MISSING_REQUIRED_SKILL:" + requirement.code()
                        : "INSUFFICIENT_PROFICIENCY:" + requirement.code());
                } else if (meets && requirement.required()) {
                    if (!"VERIFIED".equals(actual.verificationStatus())) hasUnverifiedRelevantSkill = true;
                    proficiencyTotal += PROFICIENCY.getOrDefault(actual.proficiency(), 0);
                    proficiencyCount++;
                } else if (meets) {
                    if (!"VERIFIED".equals(actual.verificationStatus())) hasUnverifiedRelevantSkill = true;
                    optionalBonus += 2;
                }
            }

            if (hasAssignmentConflict(worker.id(), demand.startsAt(), demand.endsAt())) {
                reasons.add("OVERLAPPING_ACTIVE_ASSIGNMENT");
            }
            if (!isAvailable(worker.id(), demand.startsAt(), demand.endsAt())) {
                reasons.add("NOT_AVAILABLE_FOR_FULL_SHIFT");
            }

            if (!reasons.isEmpty()) {
                reasons.forEach(reason -> excluded.merge(reason.substring(0, reason.indexOf(':') > 0
                    ? reason.indexOf(':') : reason.length()), 1, Integer::sum));
                continue;
            }

            int skillScore = proficiencyCount == 0 ? 0 :
                (int) Math.round(20.0 * proficiencyTotal / (4.0 * proficiencyCount));
            int score = Math.min(100, 70 + skillScore + 10 + Math.min(10, optionalBonus));
            List<String> explanation = new ArrayList<>();
            explanation.add("AVAILABLE_FOR_FULL_SHIFT");
            if (proficiencyCount > 0) explanation.add("MEETS_REQUIRED_SKILL_PROFICIENCY");
            if (optionalBonus > 0) explanation.add("ADDITIONAL_PREFERRED_SKILLS");
            if (hasUnverifiedRelevantSkill)
                explanation.add("SOME_SKILLS_ARE_SELF_DECLARED_OR_UNVERIFIED");

            Map<String, Object> candidate = new LinkedHashMap<>();
            candidate.put("workerId", worker.id());
            candidate.put("displayName", displayName(worker));
            candidate.put("matchScore", score);
            candidate.put("reasons", explanation);
            eligible.add(candidate);
        }

        eligible.sort(Comparator.<Map<String, Object>, Integer>comparing(
            c -> (Integer) c.get("matchScore")).reversed()
            .thenComparing(c -> String.valueOf(c.get("displayName")))
            .thenComparing(c -> String.valueOf(c.get("workerId"))));
        int totalEligible = eligible.size();
        List<Map<String, Object>> ranked = eligible.stream().limit(limit).toList();

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("demandId", demandId);
        response.put("status", demand.status());
        response.put("evaluatedWorkerCount", workers.size());
        response.put("eligibleWorkerCount", totalEligible);
        response.put("returnedCandidateCount", ranked.size());
        response.put("candidates", ranked);
        response.put("excludedCountsByReason", excluded);
        response.put("selectionMode", "EMPLOYER_CONTROLLED");
        response.put("scoring", Map.of("base", 70, "requiredSkillProficiency", 20,
            "fullShiftAvailability", 10, "optionalSkillsBonus", "up to 10; final score capped at 100"));
        response.put("notes", List.of(
            "Hard eligibility checks are applied before ranking.",
            "Worker-declared skills are not treated as verified credentials.",
            "Matching does not create offers or assignments."
        ));
        return response;
    }

    private boolean hasAssignmentConflict(UUID workerId, Instant startsAt, Instant endsAt) {
        Integer count = jdbc.queryForObject("""
            SELECT count(*) FROM shift_assignments
            WHERE worker_id = ? AND status IN ('OFFERED', 'RESERVED', 'CONFIRMED')
              AND starts_at < ? AND ends_at > ?
            """, Integer.class, workerId, Timestamp.from(endsAt), Timestamp.from(startsAt));
        return count != null && count > 0;
    }

    private boolean isAvailable(UUID workerId, Instant shiftStart, Instant shiftEnd) {
        List<AvailabilityRule> rules = jdbc.query("""
            SELECT iso_weekday, start_time, end_time, timezone, effective_from, effective_until
            FROM worker_availability_rules
            WHERE worker_id = ? AND status = 'ACTIVE'
            """, (rs, row) -> new AvailabilityRule(rs.getInt("iso_weekday"),
                rs.getTime("start_time").toLocalTime(), rs.getTime("end_time").toLocalTime(),
                rs.getString("timezone"), rs.getDate("effective_from").toLocalDate(),
                rs.getDate("effective_until") == null ? null : rs.getDate("effective_until").toLocalDate()), workerId);

        List<AvailabilityException> exceptions = jdbc.query("""
            SELECT local_date, start_time, end_time, timezone, exception_type
            FROM worker_availability_exceptions WHERE worker_id = ?
            """, (rs, row) -> new AvailabilityException(rs.getDate("local_date").toLocalDate(),
                rs.getTime("start_time").toLocalTime(), rs.getTime("end_time").toLocalTime(),
                rs.getString("timezone"), rs.getString("exception_type")), workerId);

        List<TimeRange> available = new ArrayList<>();
        for (AvailabilityRule rule : rules) {
            ZoneId zone = ZoneId.of(rule.timezone());
            LocalDate first = shiftStart.atZone(zone).toLocalDate().minusDays(1);
            LocalDate last = shiftEnd.atZone(zone).toLocalDate();
            for (LocalDate date = first; !date.isAfter(last); date = date.plusDays(1)) {
                if (date.getDayOfWeek().getValue() != rule.isoWeekday() ||
                    date.isBefore(rule.effectiveFrom()) ||
                    (rule.effectiveUntil() != null && date.isAfter(rule.effectiveUntil()))) continue;
                TimeRange range = toRange(date, rule.start(), rule.end(), zone);
                if (range != null) available.add(range);
            }
        }

        List<TimeRange> unavailable = new ArrayList<>();
        for (AvailabilityException exception : exceptions) {
            ZoneId zone = ZoneId.of(exception.timezone());
            TimeRange range = toRange(exception.localDate(), exception.start(), exception.end(), zone);
            if (range == null) continue;
            if ("AVAILABLE".equals(exception.type())) available.add(range);
            else unavailable.add(range);
        }
        for (TimeRange block : unavailable) available = subtract(available, block);
        return covers(available, shiftStart, shiftEnd);
    }

    private TimeRange toRange(LocalDate date, LocalTime start, LocalTime end, ZoneId zone) {
        LocalDateTime localStart = date.atTime(start);
        LocalDateTime localEnd = date.atTime(end);
        if (!end.isAfter(start)) localEnd = localEnd.plusDays(1);
        Instant from = resolve(localStart, zone);
        Instant to = resolve(localEnd, zone);
        return to.isAfter(from) ? new TimeRange(from, to) : null;
    }

    // Deterministic DST policy: shift nonexistent local times forward to the transition's
    // first valid local time; for an overlap, choose the earlier offset.
    private Instant resolve(LocalDateTime local, ZoneId zone) {
        List<ZoneOffset> offsets = zone.getRules().getValidOffsets(local);
        if (offsets.size() == 1) return local.toInstant(offsets.get(0));
        if (offsets.size() == 2) return local.toInstant(offsets.get(0));
        ZoneOffsetTransition transition = zone.getRules().getTransition(local);
        return transition.getDateTimeAfter().toInstant(transition.getOffsetAfter());
    }

    private List<TimeRange> subtract(List<TimeRange> source, TimeRange block) {
        List<TimeRange> result = new ArrayList<>();
        for (TimeRange range : source) {
            if (!range.overlaps(block)) { result.add(range); continue; }
            if (block.start().isAfter(range.start()))
                result.add(new TimeRange(range.start(), block.start().isBefore(range.end()) ? block.start() : range.end()));
            if (block.end().isBefore(range.end()))
                result.add(new TimeRange(block.end().isAfter(range.start()) ? block.end() : range.start(), range.end()));
        }
        return result.stream().filter(r -> r.end().isAfter(r.start())).toList();
    }

    private boolean covers(List<TimeRange> ranges, Instant start, Instant end) {
        List<TimeRange> sorted = ranges.stream().filter(r -> r.end().isAfter(start) && r.start().isBefore(end))
            .sorted(Comparator.comparing(TimeRange::start)).toList();
        Instant cursor = start;
        for (TimeRange range : sorted) {
            if (range.start().isAfter(cursor)) return false;
            if (range.end().isAfter(cursor)) cursor = range.end();
            if (!cursor.isBefore(end)) return true;
        }
        return false;
    }

    private String displayName(Worker worker) {
        String name = ((worker.givenName() == null ? "" : worker.givenName()) + " " +
            (worker.familyName() == null ? "" : worker.familyName())).trim();
        return name.isBlank() ? "Worker" : name;
    }

    private record Demand(UUID id, Instant startsAt, Instant endsAt, String timezone, String status) {}
    private record Worker(UUID id, String givenName, String familyName) {}
    private record Requirement(String code, String minimumProficiency, boolean required) {}
    private record WorkerSkill(String code, String proficiency, String verificationStatus) {}
    private record AvailabilityRule(int isoWeekday, LocalTime start, LocalTime end, String timezone,
        LocalDate effectiveFrom, LocalDate effectiveUntil) {}
    private record AvailabilityException(LocalDate localDate, LocalTime start, LocalTime end,
        String timezone, String type) {}
    private record TimeRange(Instant start, Instant end) {
        boolean overlaps(TimeRange other) { return start.isBefore(other.end()) && end.isAfter(other.start()); }
    }
}
