package com.voiceshield.controller;

import com.voiceshield.dto.ErrorResponse;
import com.voiceshield.entity.AuditEvent;
import com.voiceshield.entity.Incident;
import com.voiceshield.repository.AuditEventRepository;
import com.voiceshield.repository.IncidentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/incidents")
public class IncidentController {

    private final IncidentRepository incidentRepo;
    private final AuditEventRepository auditEventRepo;

    public IncidentController(IncidentRepository incidentRepo, AuditEventRepository auditEventRepo) {
        this.incidentRepo = incidentRepo;
        this.auditEventRepo = auditEventRepo;
    }

    @GetMapping
    public ResponseEntity<?> listIncidents(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String severity) {
        try {
            List<Incident> incidents;
            if (status != null && severity != null) {
                incidents = incidentRepo.findAllByOrderByCreatedAtDesc().stream()
                        .filter(i -> status.equalsIgnoreCase(i.getStatus()))
                        .filter(i -> severity.equalsIgnoreCase(i.getSeverity()))
                        .toList();
            } else if (status != null) {
                incidents = incidentRepo.findAllByOrderByCreatedAtDesc().stream()
                        .filter(i -> status.equalsIgnoreCase(i.getStatus()))
                        .toList();
            } else if (severity != null) {
                incidents = incidentRepo.findAllByOrderByCreatedAtDesc().stream()
                        .filter(i -> severity.equalsIgnoreCase(i.getSeverity()))
                        .toList();
            } else {
                incidents = incidentRepo.findAllByOrderByCreatedAtDesc();
            }

            List<Map<String, Object>> result = incidents.stream().map(this::toSummary).toList();
            return ResponseEntity.ok(Map.of("incidents", result, "total", result.size()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse("INCIDENT_LIST_FAILED", e.getMessage()));
        }
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getIncident(@PathVariable UUID id) {
        try {
            var incident = incidentRepo.findById(id).orElse(null);
            if (incident == null) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(new ErrorResponse("NOT_FOUND", "Incident not found"));
            }

            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("id", incident.getId());
            detail.put("callId", incident.getCallId());
            detail.put("severity", incident.getSeverity());
            detail.put("status", incident.getStatus());
            detail.put("reason", incident.getReason());
            detail.put("resolution", incident.getResolution());
            detail.put("createdAt", incident.getCreatedAt());

            try {
                detail.put("riskSnapshot", new com.fasterxml.jackson.databind.ObjectMapper()
                        .readValue(incident.getRiskSnapshot(), Map.class));
            } catch (Exception e) {
                detail.put("riskSnapshot", Map.of());
            }

            // Related audit events for this call
            var auditEvents = auditEventRepo.findByCallId(incident.getCallId());
            List<Map<String, Object>> auditList = auditEvents.stream().map(a -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", a.getId());
                m.put("action", a.getAction());
                m.put("resource", a.getResource());
                m.put("result", a.getResult());
                m.put("ts", a.getTs());
                return m;
            }).toList();
            detail.put("auditTrail", auditList);

            return ResponseEntity.ok(detail);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse("INCIDENT_FETCH_FAILED", e.getMessage()));
        }
    }

    @PutMapping("/{id}/resolve")
    public ResponseEntity<?> resolveIncident(@PathVariable UUID id, @RequestBody Map<String, String> body) {
        try {
            var incident = incidentRepo.findById(id).orElse(null);
            if (incident == null) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(new ErrorResponse("NOT_FOUND", "Incident not found"));
            }

            String resolution = body.getOrDefault("resolution", "RESOLVED");
            incident.setStatus("RESOLVED");
            incident.setResolution(resolution);
            incidentRepo.save(incident);

            // Write audit event
            auditEventRepo.save(new AuditEvent(null, "INCIDENT_RESOLVED",
                    "incident:" + id, "resolution=" + resolution, incident.getCallId()));

            return ResponseEntity.ok(Map.of(
                    "id", incident.getId(),
                    "status", "RESOLVED",
                    "resolution", resolution));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse("INCIDENT_RESOLVE_FAILED", e.getMessage()));
        }
    }

    private Map<String, Object> toSummary(Incident i) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", i.getId());
        m.put("callId", i.getCallId());
        m.put("severity", i.getSeverity());
        m.put("status", i.getStatus());
        m.put("reason", i.getReason());
        m.put("resolution", i.getResolution());
        m.put("createdAt", i.getCreatedAt());
        return m;
    }
}
