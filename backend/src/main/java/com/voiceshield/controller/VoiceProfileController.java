package com.voiceshield.controller;

import com.voiceshield.dto.ErrorResponse;
import com.voiceshield.entity.AuditEvent;
import com.voiceshield.entity.VoiceProfile;
import com.voiceshield.repository.AuditEventRepository;
import com.voiceshield.repository.VoiceProfileRepository;
import com.voiceshield.service.AiServiceClient;
import com.voiceshield.service.VoiceProfileService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/voice-profiles")
public class VoiceProfileController {

    private final VoiceProfileService voiceProfileService;
    private final VoiceProfileRepository voiceProfileRepo;
    private final AuditEventRepository auditEventRepo;

    public VoiceProfileController(VoiceProfileService voiceProfileService,
                                   VoiceProfileRepository voiceProfileRepo,
                                   AuditEventRepository auditEventRepo) {
        this.voiceProfileService = voiceProfileService;
        this.voiceProfileRepo = voiceProfileRepo;
        this.auditEventRepo = auditEventRepo;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> createProfile(
            @RequestParam("identityName") String identityName,
            @RequestParam("audio") MultipartFile audioFile
    ) {
        try {
            if (audioFile.isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(new ErrorResponse("EMPTY_AUDIO", "Audio file is required"));
            }

            byte[] audioBytes = audioFile.getBytes();
            String audioBase64 = Base64.getEncoder().encodeToString(audioBytes);

            // Call AI service for embedding
            double[] embedding = voiceProfileService.extractEmbedding(audioBase64);

            // Store profile with embedding
            VoiceProfile profile = new VoiceProfile();
            profile.setIdentityName(identityName);
            profile.setEmbedding(embedding);
            profile.setEmbeddingModelVersion("ecapa-voxceleb-v1");
            voiceProfileRepo.save(profile);

            // Audit the enrollment
            auditEventRepo.save(new AuditEvent(null, "VOICE_PROFILE_CREATED",
                    "profile:" + profile.getId(), "name=" + identityName, null));

            Map<String, Object> response = new HashMap<>();
            response.put("id", profile.getId().toString());
            response.put("identityName", profile.getIdentityName());
            response.put("createdAt", profile.getCreatedAt().toString());
            response.put("embeddingDim", embedding.length);

            return ResponseEntity.ok(response);
        } catch (AiServiceClient.AiServiceException e) {
            if (e.getMessage().contains("degraded")) {
                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                        .body(new ErrorResponse("MODEL_DEGRADED",
                                "AI service is running in degraded mode. Cannot enroll voice profiles."));
            }
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(new ErrorResponse("AI_ERROR", e.getMessage()));
        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse("READ_FAILED", "Failed to read audio file"));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse("ENROLL_FAILED", e.getMessage()));
        }
    }

    @GetMapping
    public ResponseEntity<List<Map<String, Object>>> listProfiles() {
        List<VoiceProfile> profiles = voiceProfileRepo.findAll();
        List<Map<String, Object>> result = profiles.stream()
                .map(p -> {
                    Map<String, Object> map = new HashMap<>();
                    map.put("id", p.getId().toString());
                    map.put("identityName", p.getIdentityName());
                    map.put("createdAt", p.getCreatedAt() != null ? p.getCreatedAt().toString() : null);
                    return map;
                })
                .toList();
        return ResponseEntity.ok(result);
    }
}
