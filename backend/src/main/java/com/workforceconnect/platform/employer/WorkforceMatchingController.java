package com.workforceconnect.platform.employer;

import java.util.Map;
import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/shift-demands/{demandId}/matches")
public class WorkforceMatchingController {
    private final WorkforceMatchingService service;

    public WorkforceMatchingController(WorkforceMatchingService service) {
        this.service = service;
    }

    @GetMapping
    public Map<String, Object> findMatches(@PathVariable UUID tenantId,
        @PathVariable UUID demandId,
        @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit,
        Authentication auth) {
        return service.findMatches(auth, tenantId, demandId, limit);
    }
}
