package com.voiceshield.controller;

import com.voiceshield.dto.PolicyResponse;
import com.voiceshield.dto.PolicyUpdateRequest;
import com.voiceshield.dto.ErrorResponse;
import com.voiceshield.entity.AuditEvent;
import com.voiceshield.entity.Policy;
import com.voiceshield.repository.AuditEventRepository;
import com.voiceshield.repository.PolicyRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/policies")
public class PolicyController {

    private final PolicyRepository policyRepo;
    private final AuditEventRepository auditEventRepo;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public PolicyController(PolicyRepository policyRepo, AuditEventRepository auditEventRepo) {
        this.policyRepo = policyRepo;
        this.auditEventRepo = auditEventRepo;
    }

    @GetMapping
    public ResponseEntity<?> getActivePolicy() {
        try {
            var policyOpt = policyRepo.findActive();
            if (policyOpt.isEmpty()) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(new ErrorResponse("NO_POLICY", "No active policy found"));
            }
            return ResponseEntity.ok(toResponse(policyOpt.get()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse("FETCH_FAILED", e.getMessage()));
        }
    }

    @PutMapping
    public ResponseEntity<?> updatePolicy(@RequestBody PolicyUpdateRequest request) {
        try {
            // Deactivate current active policy
            var currentActive = policyRepo.findActive();
            if (currentActive.isPresent()) {
                Policy prev = currentActive.get();
                prev.setIsActive(false);
                policyRepo.save(prev);
            }

            // Create new policy version
            int nextVersion = policyRepo.findMaxVersion() + 1;
            Policy newPolicy = new Policy();
            newPolicy.setVersion(nextVersion);
            newPolicy.setIsActive(true);
            newPolicy.setWeights(objectMapper.writeValueAsString(request.getWeights()));
            newPolicy.setThresholds(objectMapper.writeValueAsString(request.getThresholds()));
            policyRepo.save(newPolicy);

            // Audit the policy change
            auditEventRepo.save(new AuditEvent(null, "POLICY_UPDATED",
                    "policy:" + newPolicy.getId(), "version=" + nextVersion, null));

            return ResponseEntity.ok(toResponse(newPolicy));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse("UPDATE_FAILED", e.getMessage()));
        }
    }

    private PolicyResponse toResponse(Policy policy) {
        try {
            PolicyResponse response = new PolicyResponse();
            response.setId(policy.getId().toString());
            response.setVersion(policy.getVersion());
            response.setWeights(objectMapper.readValue(policy.getWeights(), Map.class));
            response.setThresholds(objectMapper.readValue(policy.getThresholds(), Map.class));
            response.setActive(policy.getIsActive());
            return response;
        } catch (Exception e) {
            PolicyResponse response = new PolicyResponse();
            response.setId(policy.getId().toString());
            response.setVersion(policy.getVersion());
            response.setActive(policy.getIsActive());
            return response;
        }
    }
}
