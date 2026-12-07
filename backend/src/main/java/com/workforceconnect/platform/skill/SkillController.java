package com.workforceconnect.platform.skill;

import java.util.List;
import java.util.Map;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class SkillController {
    private final SkillService service;

    public SkillController(SkillService service) { this.service = service; }

    public record WorkerSkillRequest(
        @NotBlank @Size(max=100) @Pattern(regexp="[A-Za-z0-9._-]+") String skillCode,
        @NotBlank @Pattern(regexp="BEGINNER|INTERMEDIATE|ADVANCED|EXPERT|UNSPECIFIED") String proficiency
    ) {}

    @GetMapping("/skills")
    public List<Map<String, Object>> listSkills() {
        return service.listActiveSkills();
    }

    @GetMapping("/workers/me/skills")
    public List<Map<String, Object>> getMySkills(Authentication auth) {
        return service.getMySkills(auth);
    }

    @PutMapping("/workers/me/skills")
    public List<Map<String, Object>> replaceMySkills(
        @Valid @RequestBody List<@Valid WorkerSkillRequest> skills, Authentication auth) {
        return service.replaceMySkills(auth, skills.stream()
            .map(s -> new SkillService.WorkerSkillInput(s.skillCode(), s.proficiency())).toList());
    }
}
