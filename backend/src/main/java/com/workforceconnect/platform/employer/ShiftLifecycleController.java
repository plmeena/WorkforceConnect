package com.workforceconnect.platform.employer;

import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
public class ShiftLifecycleController {
    private final ShiftLifecycleService service;
    public ShiftLifecycleController(ShiftLifecycleService service) { this.service = service; }

    public record CreateOfferRequest(@NotNull UUID workerId) {}
    public record WorkerResponseRequest(@Size(max=500) String note) {}

    @PostMapping("/api/v1/tenants/{tenantId}/shift-demands/{demandId}/offers")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Object> createOffer(@PathVariable UUID tenantId, @PathVariable UUID demandId,
            @Valid @RequestBody CreateOfferRequest request, Authentication auth) {
        return service.createOffer(auth, tenantId, demandId, request.workerId());
    }

    @GetMapping("/api/v1/workers/me/offers")
    public List<Map<String,Object>> myOffers(Authentication auth) { return service.listMyOffers(auth); }

    @PostMapping("/api/v1/workers/me/offers/{offerId}/accept")
    public Map<String,Object> accept(@PathVariable UUID offerId,
            @Valid @RequestBody(required=false) WorkerResponseRequest request, Authentication auth) {
        return service.respond(auth, offerId, true, request == null ? null : request.note());
    }

    @PostMapping("/api/v1/workers/me/offers/{offerId}/decline")
    public Map<String,Object> decline(@PathVariable UUID offerId,
            @Valid @RequestBody(required=false) WorkerResponseRequest request, Authentication auth) {
        return service.respond(auth, offerId, false, request == null ? null : request.note());
    }

    @GetMapping("/api/v1/tenants/{tenantId}/shift-demands/{demandId}/staffing")
    public Map<String,Object> staffing(@PathVariable UUID tenantId, @PathVariable UUID demandId, Authentication auth) {
        return service.staffing(auth, tenantId, demandId);
    }
}
