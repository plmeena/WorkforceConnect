package com.workforceconnect.platform.employer;

import java.util.Map;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}")
public class EmployerController {
    private final EmployerService service;
    public EmployerController(EmployerService service) { this.service = service; }

    public record CreateEmployerRequest(@NotBlank @Size(max=250) String legalName,
        @NotBlank @Size(max=200) String displayName,
        @NotBlank @Pattern(regexp="COMPANY|FRANCHISE|SOLE_PROPRIETOR|NONPROFIT|OTHER") String businessType) {}
    public record CreateLocationRequest(@NotBlank @Size(max=200) String name,
        @NotBlank @Pattern(regexp="[A-Z]{2}") String countryCode,
        @NotBlank @Size(max=80) String timezone,
        @Size(max=120) String city, @Size(max=120) String region, @Size(max=30) String postalCode) {}

    @PostMapping("/employers")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> createEmployer(@PathVariable UUID tenantId,
        @Valid @RequestBody CreateEmployerRequest request, Authentication auth) {
        return service.createEmployer(auth, tenantId, request.legalName(), request.displayName(), request.businessType());
    }

    @PostMapping("/employers/{employerId}/locations")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> createLocation(@PathVariable UUID tenantId, @PathVariable UUID employerId,
        @Valid @RequestBody CreateLocationRequest request, Authentication auth) {
        return service.createLocation(auth, tenantId, employerId, request.name(), request.countryCode(),
            request.timezone(), request.city(), request.region(), request.postalCode());
    }
}
