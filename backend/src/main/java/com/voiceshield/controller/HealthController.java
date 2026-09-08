package com.voiceshield.controller;

import com.voiceshield.service.RetentionPurgeService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class HealthController {

    private final RetentionPurgeService retentionService;

    public HealthController(RetentionPurgeService retentionService) {
        this.retentionService = retentionService;
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "UP");
    }

    @GetMapping("/api/health/retention")
    public Map<String, Object> retention() {
        var status = retentionService.getStatus();
        return Map.of(
                "retainEvidenceAudio", status.retainEvidenceAudio(),
                "retentionDays", status.retentionDays(),
                "mode", status.mode());
    }
}
