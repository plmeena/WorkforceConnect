package com.workforceconnect.platform.integration;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.*;
import com.workforceconnect.platform.attendance.AttendanceService;
import com.workforceconnect.platform.tenant.TenantAccessService;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/integrations")
public class ExternalIntegrationController {
    private static final Set<String> PAYROLL=Set.of("CSV_HANDOFF");
    private static final Set<String> HRIS=Set.of("GENERIC_HRIS");
    private static final Set<String> CALENDAR=Set.of("ICS_FEED");
    private final JdbcTemplate jdbc;private final TenantAccessService access;private final AttendanceService attendance;
    public ExternalIntegrationController(JdbcTemplate jdbc,TenantAccessService access,AttendanceService attendance){
        this.jdbc=jdbc;this.access=access;this.attendance=attendance;
    }
    public record CreateIntegrationRequest(String integrationType,String providerCode,String secretReference){}
    public record PayrollExportRequest(LocalDate from,LocalDate to,String idempotencyKey){}

    @PostMapping
    public Map<String,Object> create(Authentication auth,@PathVariable UUID tenantId,@RequestBody CreateIntegrationRequest body){
        UUID actor=access.requireRole(auth,tenantId,"OWNER","ADMIN");
        String type=body.integrationType()==null?"":body.integrationType().toUpperCase(Locale.ROOT);
        String provider=body.providerCode()==null?"":body.providerCode().toUpperCase(Locale.ROOT);
        boolean supported=switch(type){case "PAYROLL"->PAYROLL.contains(provider);case "HRIS"->HRIS.contains(provider);case "CALENDAR"->CALENDAR.contains(provider);default->false;};
        if(!supported)throw new IllegalArgumentException("Unsupported integration type/provider combination");
        if(body.secretReference()!=null && !body.secretReference().startsWith("arn:aws:secretsmanager:"))
            throw new IllegalArgumentException("secretReference must be an AWS Secrets Manager ARN");
        if("CSV_HANDOFF".equals(provider) && body.secretReference()!=null)
            throw new IllegalArgumentException("CSV_HANDOFF does not require provider credentials");
        UUID id=jdbc.queryForObject("""
            INSERT INTO external_integrations(tenant_id,integration_type,provider_code,status,secret_reference,created_by)
            VALUES (?,?,?,'ACTIVE',?,?) RETURNING id
            """,UUID.class,tenantId,type,provider,body.secretReference(),actor);
        return Map.of("integrationId",id,"integrationType",type,"providerCode",provider,"status","ACTIVE");
    }

    @GetMapping
    public List<Map<String,Object>> list(Authentication auth,@PathVariable UUID tenantId){
        access.requireRole(auth,tenantId,"OWNER","ADMIN","MANAGER","RECRUITER","VIEWER");
        return jdbc.query("""
            SELECT id,integration_type,provider_code,status,created_at FROM external_integrations
            WHERE tenant_id=? ORDER BY created_at DESC
            """,(rs,n)->Map.of("integrationId",rs.getObject("id",UUID.class),"integrationType",rs.getString("integration_type"),
                "providerCode",rs.getString("provider_code"),"status",rs.getString("status"),
                "createdAt",rs.getTimestamp("created_at").toInstant().toString()),tenantId);
    }

    @PostMapping("/{integrationId}/payroll-exports")
    public ResponseEntity<String> payrollExport(Authentication auth,@PathVariable UUID tenantId,
            @PathVariable UUID integrationId,@RequestBody PayrollExportRequest request,
            @RequestHeader("Idempotency-Key") String idempotencyKey){
        UUID actor=access.requireRole(auth,tenantId,"OWNER","ADMIN");
        Map<String,Object> integration=jdbc.query("""
            SELECT provider_code,status FROM external_integrations
            WHERE id=? AND tenant_id=? AND integration_type='PAYROLL'
            """,rs->rs.next()?Map.of("provider",rs.getString(1),"status",rs.getString(2)):null,integrationId,tenantId);
        if(integration==null)throw new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND);
        if(!"ACTIVE".equals(integration.get("status")) || !"CSV_HANDOFF".equals(integration.get("provider")))
            throw new IllegalStateException("This payroll integration does not have an active export adapter");
        if(request.from()==null||request.to()==null||request.to().isBefore(request.from())||
            request.to().isAfter(request.from().plusMonths(3)))throw new IllegalArgumentException("Date range must be valid and no longer than three months");
        if(idempotencyKey==null||idempotencyKey.isBlank()||idempotencyKey.length()>200)
            throw new IllegalArgumentException("A valid Idempotency-Key header is required");
        String csv=attendance.payrollCsv(auth,tenantId,request.from(),request.to());
        String checksum=sha256(csv);
        UUID job=jdbc.queryForObject("""
            INSERT INTO integration_jobs(tenant_id,integration_id,job_type,status,idempotency_key,
                request_metadata,result_metadata,created_by,completed_at)
            VALUES (?,?,'PAYROLL_EXPORT','SUCCEEDED',?,jsonb_build_object('from',?,'to',?),
                jsonb_build_object('sha256',?,'bytes',?,'delivery','DOWNLOAD'),?,now())
            ON CONFLICT(integration_id,idempotency_key) DO UPDATE SET idempotency_key=EXCLUDED.idempotency_key
            RETURNING id
            """,UUID.class,tenantId,integrationId,idempotencyKey,request.from().toString(),request.to().toString(),
                checksum,csv.getBytes(StandardCharsets.UTF_8).length,actor);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/csv"))
            .header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=workforceconnect-payroll.csv")
            .header("X-WorkforceConnect-Integration-Job",job.toString())
            .header("X-WorkforceConnect-Content-SHA256",checksum).body(csv);
    }

    @DeleteMapping("/{integrationId}")
    public Map<String,Object> disconnect(Authentication auth,@PathVariable UUID tenantId,@PathVariable UUID integrationId){
        access.requireRole(auth,tenantId,"OWNER","ADMIN");
        int n=jdbc.update("""
            UPDATE external_integrations SET status='DISCONNECTED',updated_at=now()
            WHERE id=? AND tenant_id=? AND status<>'DISCONNECTED'
            """,integrationId,tenantId);
        if(n==0)throw new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND);
        return Map.of("integrationId",integrationId,"status","DISCONNECTED");
    }
    private String sha256(String value){
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}
        catch(Exception ex){throw new IllegalStateException("SHA-256 unavailable",ex);}
    }
}
