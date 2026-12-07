package com.workforceconnect.platform.attendance;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.util.*;
import com.workforceconnect.platform.identity.IdentityService;
import com.workforceconnect.platform.tenant.TenantAccessService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AttendanceService {
    private final JdbcTemplate jdbc;
    private final IdentityService identity;
    private final TenantAccessService access;

    public AttendanceService(JdbcTemplate jdbc, IdentityService identity, TenantAccessService access) {
        this.jdbc = jdbc; this.identity = identity; this.access = access;
    }

    @Transactional
    public Map<String,Object> clockIn(Authentication auth, UUID assignmentId) {
        UUID userId = identity.resolveOrCreate(auth);
        Map<String,Object> a = assignmentForWorker(assignmentId, userId);
        if (!"CONFIRMED".equals(a.get("status"))) throw new IllegalStateException("Only a confirmed shift can be clocked in");
        Instant now = Instant.now();
        Instant starts = (Instant)a.get("startsAt");
        if (now.isBefore(starts.minus(Duration.ofHours(2)))) throw new IllegalStateException("Clock-in is available within two hours before shift start");
        if (!now.isBefore((Instant)a.get("endsAt"))) throw new IllegalStateException("Shift has already ended");
        UUID workerId = (UUID)a.get("workerId");
        UUID attendanceId = jdbc.queryForObject("""
            INSERT INTO attendance_records(tenant_id, shift_assignment_id, worker_id, clocked_in_at)
            VALUES (?, ?, ?, ?) RETURNING id
            """, UUID.class, a.get("tenantId"), assignmentId, workerId, now);
        audit((UUID)a.get("tenantId"), userId, "WORKER_CLOCKED_IN", attendanceId);
        return Map.of("attendanceId", attendanceId, "assignmentId", assignmentId,
            "status", "CLOCKED_IN", "clockedInAt", now.toString());
    }

    @Transactional
    public Map<String,Object> startBreak(Authentication auth, UUID attendanceId, boolean unpaid) {
        UUID userId = identity.resolveOrCreate(auth);
        Map<String,Object> record = lockWorkerAttendance(attendanceId, userId);
        if (!"CLOCKED_IN".equals(record.get("status"))) throw new IllegalStateException("A break can start only while clocked in");
        UUID breakId = jdbc.queryForObject("""
            INSERT INTO attendance_breaks(attendance_record_id, started_at, unpaid)
            VALUES (?, now(), ?) RETURNING id
            """, UUID.class, attendanceId, unpaid);
        jdbc.update("UPDATE attendance_records SET status='ON_BREAK', updated_at=now() WHERE id=?", attendanceId);
        audit((UUID)record.get("tenantId"), userId, "BREAK_STARTED", attendanceId);
        return Map.of("attendanceId", attendanceId, "breakId", breakId, "status", "ON_BREAK", "unpaid", unpaid);
    }

    @Transactional
    public Map<String,Object> endBreak(Authentication auth, UUID attendanceId) {
        UUID userId = identity.resolveOrCreate(auth);
        Map<String,Object> record = lockWorkerAttendance(attendanceId, userId);
        if (!"ON_BREAK".equals(record.get("status"))) throw new IllegalStateException("No active break exists");
        int changed = jdbc.update("""
            UPDATE attendance_breaks SET ended_at=now()
            WHERE id=(SELECT id FROM attendance_breaks WHERE attendance_record_id=? AND ended_at IS NULL FOR UPDATE)
            """, attendanceId);
        if (changed != 1) throw new IllegalStateException("No active break exists");
        jdbc.update("UPDATE attendance_records SET status='CLOCKED_IN', updated_at=now() WHERE id=?", attendanceId);
        audit((UUID)record.get("tenantId"), userId, "BREAK_ENDED", attendanceId);
        return Map.of("attendanceId", attendanceId, "status", "CLOCKED_IN");
    }

    @Transactional
    public Map<String,Object> clockOut(Authentication auth, UUID attendanceId) {
        UUID userId = identity.resolveOrCreate(auth);
        Map<String,Object> record = lockWorkerAttendance(attendanceId, userId);
        if (!"CLOCKED_IN".equals(record.get("status"))) throw new IllegalStateException("End any active break before clocking out");
        Instant now = Instant.now();
        Instant in = (Instant)record.get("clockedInAt");
        if (!now.isAfter(in)) throw new IllegalStateException("Clock-out must be after clock-in");
        jdbc.update("UPDATE attendance_records SET clocked_out_at=?, status='CLOCKED_OUT', updated_at=now() WHERE id=?",
            now, attendanceId);
        Map<String,Object> totals = calculateMinutes(attendanceId, in, now);
        jdbc.update("""
            UPDATE attendance_records SET total_break_minutes=?, worked_minutes=?, updated_at=now()
            WHERE id=?
            """, totals.get("unpaidBreakMinutes"), totals.get("workedMinutes"), attendanceId);
        jdbc.update("UPDATE shift_assignments SET status='COMPLETED', updated_at=now() WHERE id=? AND status='CONFIRMED'",
            record.get("assignmentId"));
        audit((UUID)record.get("tenantId"), userId, "WORKER_CLOCKED_OUT", attendanceId);
        return Map.of("attendanceId", attendanceId, "status", "CLOCKED_OUT",
            "clockedOutAt", now.toString(), "unpaidBreakMinutes", totals.get("unpaidBreakMinutes"),
            "workedMinutes", totals.get("workedMinutes"));
    }

    @Transactional
    public Map<String,Object> correctRejectedTimesheet(Authentication auth, UUID attendanceId,
            Instant correctedClockIn, Instant correctedClockOut) {
        UUID userId = identity.resolveOrCreate(auth);
        Map<String,Object> record = lockWorkerAttendance(attendanceId, userId);
        if (!"REJECTED".equals(record.get("status")))
            throw new IllegalStateException("Only a rejected timesheet can be corrected");
        if (correctedClockIn == null || correctedClockOut == null || !correctedClockOut.isAfter(correctedClockIn))
            throw new IllegalArgumentException("Corrected clock-out must be after corrected clock-in");
        Map<String,Object> totals = calculateMinutes(attendanceId, correctedClockIn, correctedClockOut);
        int elapsed = (int)Duration.between(correctedClockIn, correctedClockOut).toMinutes();
        if (((Number)totals.get("unpaidBreakMinutes")).intValue() > elapsed)
            throw new IllegalArgumentException("Unpaid breaks cannot exceed the corrected shift duration");
        jdbc.update("""
            UPDATE attendance_records SET clocked_in_at=?, clocked_out_at=?,
                total_break_minutes=?, worked_minutes=?, updated_at=now()
            WHERE id=? AND status='REJECTED'
            """, correctedClockIn, correctedClockOut, totals.get("unpaidBreakMinutes"),
            totals.get("workedMinutes"), attendanceId);
        audit((UUID)record.get("tenantId"), userId, "TIMESHEET_CORRECTED", attendanceId);
        return Map.of("attendanceId", attendanceId, "status", "REJECTED",
            "clockedInAt", correctedClockIn.toString(), "clockedOutAt", correctedClockOut.toString(),
            "workedMinutes", totals.get("workedMinutes"));
    }

    @Transactional
    public Map<String,Object> submitTimesheet(Authentication auth, UUID attendanceId) {
        UUID userId = identity.resolveOrCreate(auth);
        Map<String,Object> record = lockWorkerAttendance(attendanceId, userId);
        if (!Set.of("CLOCKED_OUT", "REJECTED").contains(record.get("status")))
            throw new IllegalStateException("Only a clocked-out or rejected timesheet can be submitted");
        jdbc.update("""
            UPDATE attendance_records SET status='SUBMITTED', worker_submitted_at=now(),
                review_note=NULL, employer_reviewed_at=NULL, reviewed_by=NULL, updated_at=now() WHERE id=?
            """, attendanceId);
        UUID employerRecipient = tenantNotificationRecipient((UUID)record.get("tenantId"));
        if (employerRecipient != null)
            enqueue((UUID)record.get("tenantId"), employerRecipient, "TIMESHEET_SUBMITTED", attendanceId);
        audit((UUID)record.get("tenantId"), userId, "TIMESHEET_SUBMITTED", attendanceId);
        return Map.of("attendanceId", attendanceId, "status", "SUBMITTED");
    }

    @Transactional
    public Map<String,Object> reviewTimesheet(Authentication auth, UUID tenantId, UUID attendanceId,
            boolean approve, String note) {
        UUID reviewer = access.requireRole(auth, tenantId, "OWNER", "ADMIN", "MANAGER");
        Map<String,Object> record = jdbc.query("""
            SELECT ar.id, ar.worker_id, ar.status, ar.clocked_in_at, ar.clocked_out_at,
                   ar.worked_minutes, sa.shift_demand_id, d.starts_at, d.timezone,
                   d.hourly_pay_amount, d.currency_code
            FROM attendance_records ar
            JOIN shift_assignments sa ON sa.id=ar.shift_assignment_id
            JOIN shift_demands d ON d.id=sa.shift_demand_id
            WHERE ar.id=? AND ar.tenant_id=? FOR UPDATE OF ar
            """, rs -> rs.next() ? row(rs) : null, attendanceId, tenantId);
        if (record == null) throw new IllegalArgumentException("Timesheet not found for this tenant");
        if (!"SUBMITTED".equals(record.get("status"))) throw new IllegalStateException("Timesheet is not awaiting review");
        if (!approve) {
            jdbc.update("""
                UPDATE attendance_records SET status='REJECTED', employer_reviewed_at=now(),
                    reviewed_by=?, review_note=?, updated_at=now() WHERE id=?
                """, reviewer, note, attendanceId);
            enqueue(tenantId, workerUserId((UUID)record.get("workerId")), "TIMESHEET_REJECTED", attendanceId);
            enqueue(tenantId, workerUserId((UUID)record.get("workerId")), "TIMESHEET_REJECTED", attendanceId);
            audit(tenantId, reviewer, "TIMESHEET_REJECTED", attendanceId);
            return Map.of("attendanceId", attendanceId, "status", "REJECTED");
        }

        jdbc.update("INSERT INTO tenant_timekeeping_policies(tenant_id) VALUES (?) ON CONFLICT DO NOTHING", tenantId);
        Map<String,Object> policy = jdbc.query("""
            SELECT weekly_overtime_threshold_minutes, overtime_multiplier
            FROM tenant_timekeeping_policies WHERE tenant_id=? FOR UPDATE
            """, rs -> rs.next() ? Map.of("threshold", rs.getInt(1), "multiplier", rs.getBigDecimal(2)) : null,
            tenantId);
        if (policy == null) throw new IllegalStateException("Tenant timekeeping policy is unavailable");
        int worked = ((Number)record.get("workedMinutes")).intValue();
        ZoneId zone = ZoneId.of((String)record.get("timezone"));
        LocalDate weekDate = ((Instant)record.get("startsAt")).atZone(zone).toLocalDate()
            .with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        Instant weekStart = weekDate.atStartOfDay(zone).toInstant();
        Instant weekEnd = weekDate.plusDays(7).atStartOfDay(zone).toInstant();
        Integer prior = jdbc.queryForObject("""
            SELECT COALESCE(SUM(ar.worked_minutes),0)::integer
            FROM attendance_records ar
            JOIN shift_assignments sa ON sa.id=ar.shift_assignment_id
            WHERE ar.tenant_id=? AND ar.worker_id=? AND ar.status='APPROVED'
              AND ar.clocked_in_at >= ? AND ar.clocked_in_at < ? AND ar.id<>?
            """, Integer.class, tenantId, record.get("workerId"), weekStart, weekEnd, attendanceId);
        int threshold = (Integer)policy.get("threshold");
        int regular = Math.max(0, Math.min(worked, threshold - prior));
        int overtime = worked - regular;
        BigDecimal rate = (BigDecimal)record.get("hourlyPayAmount");
        BigDecimal multiplier = (BigDecimal)policy.get("multiplier");
        BigDecimal regularPay = rate == null ? null : rate.multiply(BigDecimal.valueOf(regular))
            .divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);
        BigDecimal overtimePay = rate == null ? null : rate.multiply(multiplier)
            .multiply(BigDecimal.valueOf(overtime)).divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);
        BigDecimal totalPay = regularPay == null ? null : regularPay.add(overtimePay);
        jdbc.update("""
            UPDATE attendance_records SET status='APPROVED', regular_minutes=?, overtime_minutes=?,
                hourly_rate=?, regular_pay=?, overtime_pay=?, total_pay=?, currency_code=?,
                employer_reviewed_at=now(), reviewed_by=?, review_note=?, updated_at=now()
            WHERE id=?
            """, regular, overtime, rate, regularPay, overtimePay, totalPay,
            record.get("currencyCode"), reviewer, note, attendanceId);
        enqueue(tenantId, workerUserId((UUID)record.get("workerId")), "TIMESHEET_APPROVED", attendanceId);
        audit(tenantId, reviewer, "TIMESHEET_APPROVED", attendanceId);
        return Map.of("attendanceId", attendanceId, "status", "APPROVED",
            "workedMinutes", worked, "regularMinutes", regular, "overtimeMinutes", overtime,
            "regularPay", regularPay == null ? BigDecimal.ZERO : regularPay,
            "overtimePay", overtimePay == null ? BigDecimal.ZERO : overtimePay,
            "totalPay", totalPay == null ? BigDecimal.ZERO : totalPay,
            "currencyCode", record.get("currencyCode") == null ? "" : record.get("currencyCode"));
    }

    @Transactional
    public Map<String,Object> updatePolicy(Authentication auth, UUID tenantId, int weeklyThresholdHours, BigDecimal multiplier) {
        UUID reviewer = access.requireRole(auth, tenantId, "OWNER", "ADMIN");
        if (weeklyThresholdHours < 1 || weeklyThresholdHours > 168)
            throw new IllegalArgumentException("Weekly overtime threshold must be between 1 and 168 hours");
        if (multiplier == null || multiplier.compareTo(BigDecimal.ONE) < 0
                || multiplier.compareTo(new BigDecimal("5.00")) > 0)
            throw new IllegalArgumentException("Overtime multiplier must be between 1.00 and 5.00");
        int thresholdMinutes = weeklyThresholdHours * 60;
        jdbc.update("""
            INSERT INTO tenant_timekeeping_policies(tenant_id, weekly_overtime_threshold_minutes, overtime_multiplier, updated_by, updated_at)
            VALUES (?, ?, ?, ?, now())
            ON CONFLICT (tenant_id) DO UPDATE SET
                weekly_overtime_threshold_minutes=EXCLUDED.weekly_overtime_threshold_minutes,
                overtime_multiplier=EXCLUDED.overtime_multiplier,
                updated_by=EXCLUDED.updated_by, updated_at=now()
            """, tenantId, thresholdMinutes, multiplier, reviewer);
        audit(tenantId, reviewer, "TIMEKEEPING_POLICY_UPDATED", tenantId);
        return Map.of("tenantId", tenantId, "weeklyOvertimeThresholdHours", weeklyThresholdHours,
            "overtimeMultiplier", multiplier);
    }

    @Transactional
    public List<Map<String,Object>> listTimesheets(Authentication auth, UUID tenantId, UUID demandId) {
        access.requireRole(auth, tenantId, "OWNER", "ADMIN", "MANAGER", "VIEWER");
        return jdbc.query("""
            SELECT ar.id, ar.worker_id, wp.given_name, wp.family_name, ar.status,
                ar.clocked_in_at, ar.clocked_out_at, ar.worked_minutes, ar.total_break_minutes,
                ar.regular_minutes, ar.overtime_minutes, ar.total_pay, ar.currency_code, ar.review_note
            FROM attendance_records ar JOIN worker_profiles wp ON wp.id=ar.worker_id
            JOIN shift_assignments sa ON sa.id=ar.shift_assignment_id
            WHERE ar.tenant_id=? AND sa.shift_demand_id=? ORDER BY ar.clocked_in_at
            """, (rs,n)->{
                Map<String,Object> m=new LinkedHashMap<>();
                m.put("attendanceId",rs.getObject("id",UUID.class));m.put("workerId",rs.getObject("worker_id",UUID.class));
                m.put("workerName",Objects.toString(rs.getString("given_name"),"")+" "+Objects.toString(rs.getString("family_name"),""));
                m.put("status",rs.getString("status"));m.put("clockedInAt",rs.getTimestamp("clocked_in_at").toInstant().toString());
                m.put("clockedOutAt",rs.getTimestamp("clocked_out_at")==null?null:rs.getTimestamp("clocked_out_at").toInstant().toString());
                m.put("workedMinutes",rs.getObject("worked_minutes"));m.put("unpaidBreakMinutes",rs.getInt("total_break_minutes"));
                m.put("regularMinutes",rs.getObject("regular_minutes"));m.put("overtimeMinutes",rs.getObject("overtime_minutes"));
                m.put("totalPay",rs.getBigDecimal("total_pay"));m.put("currencyCode",rs.getString("currency_code"));m.put("reviewNote",rs.getString("review_note"));
                return m;
            },tenantId,demandId);
    }

    @Transactional
    public String payrollCsv(Authentication auth, UUID tenantId, LocalDate from, LocalDate to) {
        access.requireRole(auth, tenantId, "OWNER", "ADMIN");
        if (from == null || to == null || to.isBefore(from) || to.isAfter(from.plusMonths(3)))
            throw new IllegalArgumentException("Provide a valid date range of at most three months");
        List<Map<String,Object>> rows=jdbc.queryForList("""
            SELECT wp.id AS worker_id, wp.given_name, wp.family_name, ar.clocked_in_at,
                ar.clocked_out_at, ar.worked_minutes, ar.regular_minutes, ar.overtime_minutes,
                ar.hourly_rate, ar.regular_pay, ar.overtime_pay, ar.total_pay, ar.currency_code,
                d.role_title, l.name AS location_name
            FROM attendance_records ar JOIN worker_profiles wp ON wp.id=ar.worker_id
            JOIN shift_assignments sa ON sa.id=ar.shift_assignment_id
            JOIN shift_demands d ON d.id=sa.shift_demand_id
            JOIN employer_locations l ON l.id=d.location_id
            WHERE ar.tenant_id=? AND ar.status='APPROVED'
              AND ar.clocked_out_at >= ? AND ar.clocked_out_at < ?
            ORDER BY ar.clocked_out_at
            """,tenantId,from.atStartOfDay(ZoneOffset.UTC).toInstant(),to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant());
        StringBuilder csv=new StringBuilder("worker_id,worker_name,clocked_in_at,clocked_out_at,worked_minutes,regular_minutes,overtime_minutes,hourly_rate,regular_pay,overtime_pay,total_pay,currency,role,location\n");
        for(Map<String,Object> r:rows){
            csv.append(csv(r.get("worker_id"))).append(',').append(csv(Objects.toString(r.get("given_name"),"")+" "+Objects.toString(r.get("family_name"),""))).append(',')
                .append(csv(r.get("clocked_in_at"))).append(',').append(csv(r.get("clocked_out_at"))).append(',')
                .append(csv(r.get("worked_minutes"))).append(',').append(csv(r.get("regular_minutes"))).append(',')
                .append(csv(r.get("overtime_minutes"))).append(',').append(csv(r.get("hourly_rate"))).append(',')
                .append(csv(r.get("regular_pay"))).append(',').append(csv(r.get("overtime_pay"))).append(',')
                .append(csv(r.get("total_pay"))).append(',').append(csv(r.get("currency_code"))).append(',')
                .append(csv(r.get("role_title"))).append(',').append(csv(r.get("location_name"))).append('\n');
        }
        return csv.toString();
    }

    private Map<String,Object> assignmentForWorker(UUID assignmentId, UUID userId) {
        Map<String,Object> a=jdbc.query("""
            SELECT sa.id,sa.tenant_id,sa.worker_id,sa.status,sa.starts_at,sa.ends_at,wp.user_id
            FROM shift_assignments sa JOIN worker_profiles wp ON wp.id=sa.worker_id
            WHERE sa.id=? AND wp.user_id=? FOR UPDATE OF sa
            """,rs->rs.next()?Map.of("tenantId",rs.getObject("tenant_id",UUID.class),"workerId",rs.getObject("worker_id",UUID.class),
                "assignmentId",rs.getObject("id",UUID.class),"status",rs.getString("status"),"startsAt",rs.getTimestamp("starts_at").toInstant(),"endsAt",rs.getTimestamp("ends_at").toInstant()):null,
            assignmentId,userId);
        if(a==null)throw new AccessDeniedException("Assignment is not available to this worker");
        return a;
    }

    private Map<String,Object> lockWorkerAttendance(UUID id, UUID userId) {
        Map<String,Object> m=jdbc.query("""
            SELECT ar.id,ar.tenant_id,ar.worker_id,ar.shift_assignment_id,ar.status,ar.clocked_in_at
            FROM attendance_records ar
            WHERE ar.id=? AND ar.worker_id=(SELECT id FROM worker_profiles WHERE user_id=?)
            FOR UPDATE OF ar
            """,rs->rs.next()?Map.of("tenantId",rs.getObject("tenant_id",UUID.class),"workerId",rs.getObject("worker_id",UUID.class),
                "assignmentId",rs.getObject("shift_assignment_id",UUID.class),"status",rs.getString("status"),
                "clockedInAt",rs.getTimestamp("clocked_in_at").toInstant()):null,id,userId);
        if(m==null)throw new AccessDeniedException("Attendance record is not available to this worker");
        return m;
    }

    private Map<String,Object> calculateMinutes(UUID id, Instant in, Instant out) {
        Integer unpaid=jdbc.queryForObject("""
            SELECT COALESCE(SUM(EXTRACT(EPOCH FROM (COALESCE(ended_at, now())-started_at))/60)::integer,0)
            FROM attendance_breaks WHERE attendance_record_id=? AND unpaid=TRUE
            """,Integer.class,id);
        int elapsed=(int)Duration.between(in,out).toMinutes();
        int breakMinutes=unpaid==null?0:unpaid;
        return Map.of("unpaidBreakMinutes",breakMinutes,"workedMinutes",Math.max(0,elapsed-breakMinutes));
    }

    private Map<String,Object> row(java.sql.ResultSet rs) throws java.sql.SQLException {
        Map<String,Object> m=new HashMap<>();
        m.put("workerId",rs.getObject("worker_id",UUID.class));m.put("status",rs.getString("status"));
        m.put("workedMinutes",rs.getObject("worked_minutes"));m.put("startsAt",rs.getTimestamp("starts_at").toInstant());
        m.put("timezone",rs.getString("timezone"));m.put("hourlyPayAmount",rs.getBigDecimal("hourly_pay_amount"));
        m.put("currencyCode",rs.getString("currency_code"));return m;
    }

    private UUID tenantNotificationRecipient(UUID tenantId) {
        return jdbc.query("""
            SELECT user_id FROM tenant_memberships
            WHERE tenant_id=? AND status='ACTIVE' AND role IN ('OWNER','ADMIN','MANAGER')
            ORDER BY CASE role WHEN 'OWNER' THEN 0 WHEN 'ADMIN' THEN 1 ELSE 2 END, created_at
            LIMIT 1
            """, rs -> rs.next() ? rs.getObject("user_id", UUID.class) : null, tenantId);
    }

    private UUID workerUserId(UUID workerId) {
        return jdbc.queryForObject("SELECT user_id FROM worker_profiles WHERE id=?",UUID.class,workerId);
    }
    private void enqueue(UUID tenantId, UUID recipient, String event, UUID id) {
        jdbc.update("""
            INSERT INTO notification_outbox(tenant_id,recipient_user_id,event_type,aggregate_type,aggregate_id,payload)
            VALUES(?, ?, ?, 'ATTENDANCE_RECORD', ?, jsonb_build_object('attendanceId',?::text))
            """,tenantId,recipient,event,id,id);
    }
    private void audit(UUID tenantId, UUID actor, String action, UUID id) {
        jdbc.update("""
            INSERT INTO audit_events(tenant_id,actor_user_id,action,resource_type,resource_id)
            VALUES(?, ?, ?, 'ATTENDANCE_RECORD', ?)
            """,tenantId,actor,action,id);
    }
    private String csv(Object value) {
        if (value == null) return "";
        String escaped = value.toString().replace("\"", "\"\"");
        return "\"" + escaped + "\"";
    }
}
