package com.workforceconnect.platform.worker;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.DateTimeException;
import java.util.Map;
import java.util.UUID;

import com.workforceconnect.platform.identity.IdentityService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AvailabilityService {
    private final JdbcTemplate jdbc;
    private final IdentityService identity;

    public AvailabilityService(JdbcTemplate jdbc, IdentityService identity) {
        this.jdbc = jdbc;
        this.identity = identity;
    }

    public java.util.List<Map<String, Object>> listRules(Authentication auth) {
        UUID userId = identity.resolveOrCreate(auth);
        return jdbc.queryForList("""
            SELECT r.id, r.iso_weekday AS "isoWeekday", r.start_time AS "startTime",
                   r.end_time AS "endTime", r.timezone, r.effective_from AS "effectiveFrom",
                   r.effective_until AS "effectiveUntil", r.status
            FROM worker_availability_rules r
            JOIN worker_profiles wp ON wp.id = r.worker_id
            WHERE wp.user_id = ? AND wp.status = 'ACTIVE'
            ORDER BY r.iso_weekday, r.start_time
            """, userId);
    }

    @Transactional
    public Map<String, Object> addRule(Authentication auth, int weekday, LocalTime start, LocalTime end,
                                       String timezone, LocalDate from, LocalDate until) {
        validateTimezone(timezone);
        if (start.equals(end)) throw new IllegalArgumentException("Availability interval cannot be zero length");
        if (until != null && until.isBefore(from)) throw new IllegalArgumentException("effectiveUntil must not precede effectiveFrom");
        UUID workerId = requireWorker(auth);
        UUID id = jdbc.queryForObject("""
            INSERT INTO worker_availability_rules(worker_id, iso_weekday, start_time, end_time,
                timezone, effective_from, effective_until)
            VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id
            """, UUID.class, workerId, weekday, start, end, timezone, from, until);
        return Map.of("id", id, "workerId", workerId, "isoWeekday", weekday,
            "startTime", start.toString(), "endTime", end.toString(), "timezone", timezone,
            "effectiveFrom", from.toString(), "status", "ACTIVE");
    }

    @Transactional
    public Map<String, Object> addException(Authentication auth, LocalDate date, LocalTime start, LocalTime end,
                                             String timezone, String type, String note) {
        validateTimezone(timezone);
        if (start.equals(end)) throw new IllegalArgumentException("Availability interval cannot be zero length");
        UUID workerId = requireWorker(auth);
        UUID id = jdbc.queryForObject("""
            INSERT INTO worker_availability_exceptions(worker_id, local_date, start_time, end_time,
                timezone, exception_type, note)
            VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id
            """, UUID.class, workerId, date, start, end, timezone, type, note);
        return Map.of("id", id, "workerId", workerId, "localDate", date.toString(),
            "startTime", start.toString(), "endTime", end.toString(), "timezone", timezone,
            "exceptionType", type);
    }

    private UUID requireWorker(Authentication auth) {
        UUID userId = identity.resolveOrCreate(auth);
        UUID workerId = jdbc.query("""
            SELECT id FROM worker_profiles WHERE user_id = ? AND status = 'ACTIVE'
            """, rs -> rs.next() ? rs.getObject("id", UUID.class) : null, userId);
        if (workerId == null) throw new IllegalStateException("Create an active worker profile before setting availability");
        return workerId;
    }

    private void validateTimezone(String timezone) {
        try { ZoneId.of(timezone); }
        catch (DateTimeException ex) { throw new IllegalArgumentException("timezone must be a valid IANA time-zone identifier"); }
    }
}
