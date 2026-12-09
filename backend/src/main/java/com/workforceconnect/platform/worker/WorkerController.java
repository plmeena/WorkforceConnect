package com.workforceconnect.platform.worker;

import java.util.Map;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/workers")
public class WorkerController {
    private final WorkerService service;
    public WorkerController(WorkerService service) { this.service = service; }

    public record UpsertWorkerProfileRequest(@Size(max=100) String givenName,
        @Size(max=100) String familyName,
        @Pattern(regexp="^$|^\\+[1-9][0-9]{7,14}$") String phoneE164,
        @Size(max=30) String homePostalCode,
        @Min(0) @Max(500) Integer preferredTravelDistanceKm) {}

    public record MarketplaceVisibilityRequest(@NotNull Boolean visible) {}

    @GetMapping("/me")
    public Map<String, Object> getMyProfile(Authentication auth) {
        return service.getMyProfile(auth);
    }

    @GetMapping("/me/assignments")
    public java.util.List<Map<String,Object>> getMyAssignments(Authentication auth) {
        return service.listMyAssignments(auth);
    }

    @PutMapping("/me/marketplace-visibility")
    public Map<String, Object> setMarketplaceVisibility(@Valid @RequestBody MarketplaceVisibilityRequest request,
        Authentication auth) {
        return service.setMarketplaceVisibility(auth, request.visible());
    }

    @PutMapping("/me")
    @ResponseStatus(HttpStatus.OK)
    public Map<String, Object> upsert(@Valid @RequestBody UpsertWorkerProfileRequest request, Authentication auth) {
        return service.upsertMyProfile(auth, request.givenName(), request.familyName(), request.phoneE164(),
            request.homePostalCode(), request.preferredTravelDistanceKm());
    }
}
