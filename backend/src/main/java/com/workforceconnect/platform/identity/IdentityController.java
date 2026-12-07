package com.workforceconnect.platform.identity;

import java.util.Map;
import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/identity")
public class IdentityController {
    private final IdentityService identity;
    public IdentityController(IdentityService identity) { this.identity = identity; }

    @GetMapping("/me")
    public Map<String, Object> me(Authentication authentication) {
        UUID userId = identity.resolveOrCreate(authentication);
        return Map.of("userId", userId, "subject", authentication.getName(), "authenticated", true);
    }
}
