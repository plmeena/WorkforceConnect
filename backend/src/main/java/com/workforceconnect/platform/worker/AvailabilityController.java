package com.workforceconnect.platform.worker;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Map;

import jakarta.validation.Valid;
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
@RequestMapping("/api/v1/workers/me/availability")
public class AvailabilityController {
    private final AvailabilityService service;

    public AvailabilityController(AvailabilityService service) { this.service = service; }

    public record RuleRequest(@Min(1) @Max(7) int isoWeekday, @NotNull LocalTime startTime,
        @NotNull LocalTime endTime, @NotBlank @Size(max=80) String timezone,
        @NotNull LocalDate effectiveFrom, LocalDate effectiveUntil) {}

    public record ExceptionRequest(@NotNull LocalDate localDate, @NotNull LocalTime startTime,
        @NotNull LocalTime endTime, @NotBlank @Size(max=80) String timezone,
        @NotBlank @Pattern(regexp="UNAVAILABLE|AVAILABLE") String exceptionType,
        @Size(max=300) String note) {}

    @GetMapping("/rules")
    public java.util.List<Map<String, Object>> listRules(Authentication auth) {
        return service.listRules(auth);
    }

    @PostMapping("/rules")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> addRule(@Valid @RequestBody RuleRequest request, Authentication auth) {
        return service.addRule(auth, request.isoWeekday(), request.startTime(), request.endTime(),
            request.timezone(), request.effectiveFrom(), request.effectiveUntil());
    }

    @PostMapping("/exceptions")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> addException(@Valid @RequestBody ExceptionRequest request, Authentication auth) {
        return service.addException(auth, request.localDate(), request.startTime(), request.endTime(),
            request.timezone(), request.exceptionType(), request.note());
    }
}
