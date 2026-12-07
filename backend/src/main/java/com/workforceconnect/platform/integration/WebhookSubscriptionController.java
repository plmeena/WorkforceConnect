package com.workforceconnect.platform.integration;

import java.util.*;
import java.net.URI;
import com.workforceconnect.platform.tenant.TenantAccessService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/webhooks")
public class WebhookSubscriptionController {
    private static final Set<String> EVENTS=Set.of("SHIFT_OFFERED","SHIFT_ACCEPTED","SHIFT_DECLINED",
        "TIMESHEET_SUBMITTED","TIMESHEET_REJECTED","TIMESHEET_APPROVED");
    private final JdbcTemplate jdbc;private final TenantAccessService access;private final Set<String> allowedHosts;
    public WebhookSubscriptionController(JdbcTemplate jdbc,TenantAccessService access,
            @org.springframework.beans.factory.annotation.Value("${workforceconnect.webhooks.allowed-hosts:}") String allowedHosts){
        this.jdbc=jdbc;this.access=access;this.allowedHosts=Arrays.stream(allowedHosts.split(",")).map(String::trim).map(String::toLowerCase).filter(v->!v.isBlank()).collect(java.util.stream.Collectors.toUnmodifiableSet());
    }
    public record CreateRequest(String targetUrl,String secretReference,List<String> eventTypes){}

    @PostMapping
    public Map<String,Object> create(Authentication auth,@PathVariable UUID tenantId,@RequestBody CreateRequest body) throws Exception {
        UUID actor=access.requireRole(auth,tenantId,"OWNER","ADMIN");
        URI uri=WebhookDispatcher.validatePublicHttpsUrl(body.targetUrl(),allowedHosts);
        if(body.secretReference()==null || !body.secretReference().startsWith("arn:aws:secretsmanager:"))
            throw new IllegalArgumentException("secretReference must be an AWS Secrets Manager secret ARN");
        if(body.eventTypes()==null || body.eventTypes().isEmpty() || body.eventTypes().stream().anyMatch(e->!EVENTS.contains(e)))
            throw new IllegalArgumentException("At least one supported event type is required");
        UUID id=jdbc.queryForObject("""
            INSERT INTO webhook_subscriptions(tenant_id,target_url,secret_reference,event_types,created_by)
            VALUES (?,?,?,?::text[],?) RETURNING id
            """,UUID.class,tenantId,uri.toString(),body.secretReference(),body.eventTypes().toArray(String[]::new),actor);
        return Map.of("subscriptionId",id,"status","ACTIVE","eventTypes",body.eventTypes());
    }
    @GetMapping
    public List<Map<String,Object>> list(Authentication auth,@PathVariable UUID tenantId) {
        access.requireRole(auth,tenantId,"OWNER","ADMIN","MANAGER","RECRUITER","VIEWER");
        return jdbc.query("""
            SELECT id,target_url,event_types,status,created_at FROM webhook_subscriptions
            WHERE tenant_id=? ORDER BY created_at DESC
            """,(rs,n)->Map.of("subscriptionId",rs.getObject("id",UUID.class),"targetUrl",rs.getString("target_url"),
                "eventTypes",rs.getArray("event_types").getArray(),"status",rs.getString("status"),
                "createdAt",rs.getTimestamp("created_at").toInstant().toString()),tenantId);
    }
    @DeleteMapping("/{subscriptionId}")
    public Map<String,Object> revoke(Authentication auth,@PathVariable UUID tenantId,@PathVariable UUID subscriptionId) {
        access.requireRole(auth,tenantId,"OWNER","ADMIN");
        int n=jdbc.update("UPDATE webhook_subscriptions SET status='REVOKED',updated_at=now() WHERE id=? AND tenant_id=? AND status<>'REVOKED'",subscriptionId,tenantId);
        if(n==0)throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND);
        return Map.of("subscriptionId",subscriptionId,"status","REVOKED");
    }
}
