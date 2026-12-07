package com.workforceconnect.platform.attendance;

import java.time.LocalDate;
import java.time.Instant;
import java.math.BigDecimal;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
public class AttendanceController {
    private final AttendanceService service;
    public AttendanceController(AttendanceService service){this.service=service;}

    public record BreakRequest(Boolean unpaid) {}
    public record ReviewRequest(@NotNull Boolean approve, @Size(max=1000) String note) {}
    public record TimekeepingPolicyRequest(int weeklyOvertimeThresholdHours, @NotNull BigDecimal overtimeMultiplier) {}
    public record CorrectionRequest(@NotNull Instant clockedInAt, @NotNull Instant clockedOutAt) {}

    @PostMapping("/api/v1/workers/me/assignments/{assignmentId}/clock-in")
    public Map<String,Object> clockIn(@PathVariable UUID assignmentId,Authentication auth){return service.clockIn(auth,assignmentId);}

    @PostMapping("/api/v1/workers/me/attendance/{attendanceId}/breaks/start")
    public Map<String,Object> startBreak(@PathVariable UUID attendanceId,@RequestBody(required=false) BreakRequest request,Authentication auth){
        return service.startBreak(auth,attendanceId,request==null||!Boolean.FALSE.equals(request.unpaid()));
    }

    @PostMapping("/api/v1/workers/me/attendance/{attendanceId}/breaks/end")
    public Map<String,Object> endBreak(@PathVariable UUID attendanceId,Authentication auth){return service.endBreak(auth,attendanceId);}

    @PostMapping("/api/v1/workers/me/attendance/{attendanceId}/clock-out")
    public Map<String,Object> clockOut(@PathVariable UUID attendanceId,Authentication auth){return service.clockOut(auth,attendanceId);}

    @PutMapping("/api/v1/workers/me/attendance/{attendanceId}/correction")
    public Map<String,Object> correct(@PathVariable UUID attendanceId,@Valid @RequestBody CorrectionRequest request,Authentication auth){
        return service.correctRejectedTimesheet(auth,attendanceId,request.clockedInAt(),request.clockedOutAt());
    }

    @PostMapping("/api/v1/workers/me/attendance/{attendanceId}/submit")
    public Map<String,Object> submit(@PathVariable UUID attendanceId,Authentication auth){return service.submitTimesheet(auth,attendanceId);}

    @PutMapping("/api/v1/tenants/{tenantId}/timekeeping-policy")
    public Map<String,Object> updatePolicy(@PathVariable UUID tenantId,@RequestBody TimekeepingPolicyRequest request,Authentication auth){
        return service.updatePolicy(auth,tenantId,request.weeklyOvertimeThresholdHours(),request.overtimeMultiplier());
    }

    @GetMapping("/api/v1/tenants/{tenantId}/shift-demands/{demandId}/timesheets")
    public List<Map<String,Object>> timesheets(@PathVariable UUID tenantId,@PathVariable UUID demandId,Authentication auth){
        return service.listTimesheets(auth,tenantId,demandId);
    }

    @PostMapping("/api/v1/tenants/{tenantId}/timesheets/{attendanceId}/review")
    public Map<String,Object> review(@PathVariable UUID tenantId,@PathVariable UUID attendanceId,@Valid @RequestBody ReviewRequest request,Authentication auth){
        return service.reviewTimesheet(auth,tenantId,attendanceId,request.approve(),request.note());
    }

    @GetMapping(value="/api/v1/tenants/{tenantId}/payroll/export",produces="text/csv")
    public ResponseEntity<String> payroll(@PathVariable UUID tenantId,@RequestParam LocalDate from,@RequestParam LocalDate to,Authentication auth){
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/csv"))
            .header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=workforceconnect-payroll.csv")
            .body(service.payrollCsv(auth,tenantId,from,to));
    }
}
