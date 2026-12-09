package com.workforceconnect.platform.employer;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/shift-demands")
public class ShiftDemandController {
    private final ShiftDemandService service;

    public ShiftDemandController(ShiftDemandService service) { this.service = service; }

    public record RequiredSkillRequest(@NotBlank @Size(max=100) String skillCode,
        @NotBlank @Pattern(regexp="BEGINNER|INTERMEDIATE|ADVANCED|EXPERT|UNSPECIFIED") String minimumProficiency,
        boolean required) {}

    public record CreateShiftDemandRequest(@NotNull UUID employerId, @NotNull UUID locationId,
        @NotBlank @Size(max=160) String roleTitle, @Size(max=1000) String description,
        @NotNull Instant startsAt, @NotNull Instant endsAt, @NotBlank @Size(max=80) String timezone,
        @Min(1) @Max(500) int headcount, @DecimalMin("0.00") BigDecimal hourlyPayAmount,
        @Pattern(regexp="[A-Z]{3}") String currencyCode,
        @Size(max=50) List<@Valid RequiredSkillRequest> requiredSkills) {}

    @GetMapping("/workspace")
    public Map<String,Object> myWorkspace(@PathVariable UUID tenantId, Authentication auth) {
        return service.myWorkspace(auth, tenantId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> create(@PathVariable UUID tenantId,
        @Valid @RequestBody CreateShiftDemandRequest request, Authentication auth) {
        List<ShiftDemandService.RequiredSkillInput> skills = request.requiredSkills() == null ? List.of()
            : request.requiredSkills().stream().map(s -> new ShiftDemandService.RequiredSkillInput(
                s.skillCode(), s.minimumProficiency(), s.required())).toList();
        return service.create(auth, tenantId, new ShiftDemandService.ShiftDemandInput(
            request.employerId(), request.locationId(), request.roleTitle(), request.description(),
            request.startsAt(), request.endsAt(), request.timezone(), request.headcount(),
            request.hourlyPayAmount(), request.currencyCode(), skills));
    }

    @PostMapping("/{demandId}/publish")
    public Map<String, Object> publish(@PathVariable UUID tenantId, @PathVariable UUID demandId,
                                       Authentication auth) {
        return service.publish(auth, tenantId, demandId);
    }
}
