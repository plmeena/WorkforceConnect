package com.workforceconnect.platform.admin;

import java.util.List;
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
@RequestMapping("/api/v1/admin")
public class PlatformAdminController {
    private final PlatformAdminService service;
    public PlatformAdminController(PlatformAdminService service) { this.service = service; }

    public record CreateTenantRequest(@NotBlank @Size(max=200) String name,
        @NotBlank @Size(max=100) @Pattern(regexp="[a-z0-9]+(?:-[a-z0-9]+)*") String slug) {}
    public record CreateEmployerRequest(@NotBlank @Size(max=250) String legalName,
        @NotBlank @Size(max=200) String displayName,
        @NotBlank @Pattern(regexp="COMPANY|FRANCHISE|SOLE_PROPRIETOR|NONPROFIT|OTHER") String businessType) {}
    public record CreateLocationRequest(@NotBlank @Size(max=200) String name,
        @NotBlank @Pattern(regexp="[A-Z]{2}") String countryCode, @NotBlank @Size(max=80) String timezone,
        @Size(max=120) String city, @Size(max=120) String region, @Size(max=30) String postalCode) {}
    public record TenantUpdate(@Size(max=200) String name, @Pattern(regexp="ACTIVE|SUSPENDED|CLOSED") String status) {}
    public record EmployerUpdate(@Size(max=250) String legalName, @Size(max=200) String displayName,
        @Pattern(regexp="ACTIVE|SUSPENDED|CLOSED") String status) {}
    public record LocationUpdate(@Size(max=200) String name, @Size(max=120) String city,
        @Size(max=120) String region, @Size(max=30) String postalCode, @Size(max=80) String timezone,
        @Pattern(regexp="ACTIVE|INACTIVE") String status) {}
    public record CreateWorkerRequest(@NotBlank String userId, @Size(max=100) String givenName, @Size(max=100) String familyName) {}
    public record WorkerUpdate(@Size(max=100) String givenName, @Size(max=100) String familyName,
        @Pattern(regexp="^$|^\\+[1-9][0-9]{7,14}$") String phoneE164,
        @Pattern(regexp="ACTIVE|PAUSED|SUSPENDED|DELETED") String status, Boolean marketplaceVisible) {}

    @GetMapping("/overview") public Map<String,Object> overview(Authentication auth) { return service.overview(auth); }
    @GetMapping("/assumable-identities") public List<Map<String,Object>> assumableIdentities(Authentication auth) { return service.assumableIdentities(auth); }
    @GetMapping("/tenants/{id}/workspace") public Map<String,Object> tenantWorkspace(@PathVariable UUID id, Authentication auth) { return service.tenantWorkspace(auth,id); }
    @GetMapping("/employers/{id}/workspace") public Map<String,Object> employerWorkspace(@PathVariable UUID id, Authentication auth) { return service.employerWorkspace(auth,id); }
    @GetMapping("/locations/{id}/workspace") public Map<String,Object> locationWorkspace(@PathVariable UUID id, Authentication auth) { return service.locationWorkspace(auth,id); }
    @GetMapping("/workers/{id}/workspace") public Map<String,Object> workerWorkspace(@PathVariable UUID id, Authentication auth) { return service.workerWorkspace(auth,id); }
    @GetMapping("/shifts/{id}/workspace") public Map<String,Object> shiftWorkspace(@PathVariable UUID id, Authentication auth) { return service.shiftWorkspace(auth,id); }
    @GetMapping("/tenants") public List<Map<String,Object>> tenants(Authentication auth) { return service.tenants(auth); }
    @GetMapping("/employers") public List<Map<String,Object>> employers(Authentication auth) { return service.employers(auth); }
    @GetMapping("/locations") public List<Map<String,Object>> locations(Authentication auth) { return service.locations(auth); }
    @GetMapping("/workers") public List<Map<String,Object>> workers(Authentication auth) { return service.workers(auth); }
    @GetMapping("/shifts") public List<Map<String,Object>> shifts(Authentication auth) { return service.shifts(auth); }

    @PostMapping("/tenants") @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Object> createTenant(@Valid @RequestBody CreateTenantRequest r, Authentication a) {
        return service.createTenant(a, r.name(), r.slug());
    }
    @PostMapping("/tenants/{tenantId}/employers") @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Object> createEmployer(@PathVariable UUID tenantId, @Valid @RequestBody CreateEmployerRequest r, Authentication a) {
        return service.createEmployer(a, tenantId, r.legalName(), r.displayName(), r.businessType());
    }
    @PostMapping("/tenants/{tenantId}/employers/{employerId}/locations") @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Object> createLocation(@PathVariable UUID tenantId, @PathVariable UUID employerId,
        @Valid @RequestBody CreateLocationRequest r, Authentication a) {
        return service.createLocation(a, tenantId, employerId, r.name(), r.countryCode(), r.timezone(), r.city(), r.region(), r.postalCode());
    }

    @PatchMapping("/tenants/{id}") public Map<String,Object> updateTenant(@PathVariable UUID id,
        @Valid @RequestBody TenantUpdate r, Authentication a) { return service.updateTenant(a,id,r.name(),r.status()); }
    @DeleteMapping("/tenants/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteTenant(@PathVariable UUID id, Authentication a) { service.deleteTenant(a,id); }

    @PatchMapping("/employers/{id}") public Map<String,Object> updateEmployer(@PathVariable UUID id,
        @Valid @RequestBody EmployerUpdate r, Authentication a) { return service.updateEmployer(a,id,r.legalName(),r.displayName(),r.status()); }
    @DeleteMapping("/employers/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteEmployer(@PathVariable UUID id, Authentication a) { service.deleteEmployer(a,id); }

    @PatchMapping("/locations/{id}") public Map<String,Object> updateLocation(@PathVariable UUID id,
        @Valid @RequestBody LocationUpdate r, Authentication a) {
        return service.updateLocation(a,id,r.name(),r.city(),r.region(),r.postalCode(),r.timezone(),r.status());
    }
    @DeleteMapping("/locations/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteLocation(@PathVariable UUID id, Authentication a) { service.deleteLocation(a,id); }

    @PostMapping("/workers") @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Object> createWorker(@Valid @RequestBody CreateWorkerRequest r, Authentication a) {
        return service.createWorker(a, UUID.fromString(r.userId()), r.givenName(), r.familyName());
    }
    @PatchMapping("/workers/{id}") public Map<String,Object> updateWorker(@PathVariable UUID id,
        @Valid @RequestBody WorkerUpdate r, Authentication a) {
        return service.updateWorker(a,id,r.givenName(),r.familyName(),r.phoneE164(),r.status(),r.marketplaceVisible());
    }
    @DeleteMapping("/workers/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteWorker(@PathVariable UUID id, Authentication a) { service.deleteWorker(a,id); }
}
