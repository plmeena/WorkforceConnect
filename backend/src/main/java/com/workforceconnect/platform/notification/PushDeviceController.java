package com.workforceconnect.platform.notification;

import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import com.workforceconnect.platform.identity.IdentityService;

@RestController
@RequestMapping("/api/v1/users/me/push-devices")
public class PushDeviceController {
    private final JdbcTemplate jdbc; private final IdentityService identity;
    public PushDeviceController(JdbcTemplate jdbc,IdentityService identity){this.jdbc=jdbc;this.identity=identity;}

    public record RegisterDeviceRequest(String endpointArn,String deviceLabel) {}

    @PostMapping
    public Map<String,Object> register(Authentication auth,@RequestBody RegisterDeviceRequest request) {
        UUID user=identity.resolveOrCreate(auth);
        if(request.endpointArn()==null || !request.endpointArn().matches("^arn:aws:sns:[a-z0-9-]+:[0-9]{12}:endpoint/(GCM|APNS|APNS_SANDBOX)/[A-Za-z0-9_-]+/[A-Za-z0-9-]+$"))
            throw new IllegalArgumentException("A valid AWS SNS mobile push endpoint ARN is required");
        UUID id=jdbc.queryForObject("""
            INSERT INTO push_device_endpoints(user_id,provider,endpoint_arn,device_label)
            VALUES (?,'AWS_SNS',?,?)
            ON CONFLICT(endpoint_arn) DO UPDATE SET user_id=EXCLUDED.user_id,
                device_label=EXCLUDED.device_label,status='ACTIVE',updated_at=now()
            RETURNING id
            """,UUID.class,user,request.endpointArn(),request.deviceLabel());
        return Map.of("deviceId",id,"status","ACTIVE");
    }

    @DeleteMapping("/{deviceId}")
    public Map<String,Object> revoke(Authentication auth,@PathVariable UUID deviceId) {
        UUID user=identity.resolveOrCreate(auth);
        int changed=jdbc.update("UPDATE push_device_endpoints SET status='REVOKED',updated_at=now() WHERE id=? AND user_id=? AND status='ACTIVE'",deviceId,user);
        if(changed==0) throw new org.springframework.security.access.AccessDeniedException("Push device not found for this user");
        return Map.of("deviceId",deviceId,"status","REVOKED");
    }
}
