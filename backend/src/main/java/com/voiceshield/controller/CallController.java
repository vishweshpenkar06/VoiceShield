package com.voiceshield.controller;

import com.voiceshield.dto.*;
import com.voiceshield.entity.CallSession;
import com.voiceshield.entity.RiskAssessment;
import com.voiceshield.entity.VoiceProfile;
import com.voiceshield.repository.*;
import com.voiceshield.service.AiServiceClient;
import com.voiceshield.service.PolicyEngineService;
import com.voiceshield.service.RiskFusionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@RestController
@RequestMapping("/api/calls")
public class CallController {

    private final CallSessionRepository callSessionRepo;
    private final RiskAssessmentRepository riskAssessmentRepo;
    private final VoiceProfileRepository voiceProfileRepo;
    private final PolicyRepository policyRepo;
    private final ModelVersionRepository modelVersionRepo;
    private final AiServiceClient aiServiceClient;
    private final RiskFusionService riskFusionService;
    private final PolicyEngineService policyEngineService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public CallController(CallSessionRepository callSessionRepo,
                          RiskAssessmentRepository riskAssessmentRepo,
                          VoiceProfileRepository voiceProfileRepo,
                          PolicyRepository policyRepo,
                          ModelVersionRepository modelVersionRepo,
                          AiServiceClient aiServiceClient,
                          RiskFusionService riskFusionService,
                          PolicyEngineService policyEngineService) {
        this.callSessionRepo = callSessionRepo;
        this.riskAssessmentRepo = riskAssessmentRepo;
        this.voiceProfileRepo = voiceProfileRepo;
        this.policyRepo = policyRepo;
        this.modelVersionRepo = modelVersionRepo;
        this.aiServiceClient = aiServiceClient;
        this.riskFusionService = riskFusionService;
        this.policyEngineService = policyEngineService;
    }

    @PostMapping
    public ResponseEntity<?> createCall(@RequestBody(required = false) CallCreateRequest request) {
        try {
            CallSession session = new CallSession();
            if (request != null && request.getScenarioFlag() != null) {
                session.setScenarioFlag(request.getScenarioFlag());
            } else {
                session.setScenarioFlag("STANDARD");
            }
            session.setStatus("ACTIVE");
            callSessionRepo.save(session);

            return ResponseEntity.ok(new CallResponse(session.getId().toString()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse("CREATE_FAILED", e.getMessage()));
        }
    }

    @PostMapping(value = "/{id}/chunks", consumes = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    public ResponseEntity<?> uploadChunk(@PathVariable UUID id, @RequestBody byte[] audioChunk) {
        try {
            CallSession session = callSessionRepo.findById(id)
                    .orElse(null);
            if (session == null) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(new ErrorResponse("NOT_FOUND", "Call session not found"));
            }

            // Get active policy for weights and thresholds
            var policyOpt = policyRepo.findActive();
            if (policyOpt.isEmpty()) {
                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                        .body(new ErrorResponse("NO_POLICY", "No active policy found"));
            }
            var policy = policyOpt.get();

            // Get enrolled embedding if claimed identity exists
            double[] enrolledEmbedding = null;
            if (session.getClaimedIdentityId() != null) {
                var profile = voiceProfileRepo.findById(session.getClaimedIdentityId()).orElse(null);
                if (profile != null) {
                    enrolledEmbedding = profile.getEmbedding();
                }
            }

            // Call AI service
            AiServiceClient.AiResult aiResult = aiServiceClient.analyze(
                    audioChunk, id.toString(), enrolledEmbedding);

            // Parse weights from policy
            RiskFusionService.Weights weights = parseWeights(policy.getWeights());

            // Build fusion input
            RiskFusionService.Input input = new RiskFusionService.Input();
            input.syntheticProbability = aiResult.syntheticProbability();
            // speakerSimilarity is null when model is degraded — default to 0.5 (unknown)
            input.speakerSimilarity = aiResult.speakerSimilarity() != null
                    ? aiResult.speakerSimilarity() : 0.5;
            input.replayProbability = aiResult.replayProbability();
            // Intent and context are zero in Phase 1 (no STT yet)
            input.intentSeverity = 0.0;
            input.contextRiskScore = 0.0;

            // Fuse risk
            RiskFusionService.Result fusionResult = riskFusionService.fuse(input, weights);

            // Get previous smoothed score for EWMA
            int previousSmoothed = 0;
            var prevAssessment = riskAssessmentRepo.findLatestByCallId(id);
            if (prevAssessment.isPresent()) {
                previousSmoothed = prevAssessment.get().getRiskScoreSmoothed() != null
                        ? prevAssessment.get().getRiskScoreSmoothed() : 0;
            }
            int smoothed = riskFusionService.ewma(previousSmoothed, fusionResult.riskScore);

            // Determine policy action
            PolicyEngineService.Thresholds thresholds = parseThresholds(policy.getThresholds());
            String policyAction = policyEngineService.decide(fusionResult.riskScore, false, thresholds);

            // Build factors JSON
            String factorsJson = buildFactorsJson(fusionResult, aiResult, weights);

            // Build model versions JSON
            String modelVersionsJson = buildModelVersionsJson(aiResult.modelVersion());

            // Persist risk assessment
            RiskAssessment assessment = new RiskAssessment();
            assessment.setCallId(id);
            assessment.setRiskScore(fusionResult.riskScore);
            assessment.setRiskScoreSmoothed(smoothed);
            assessment.setRiskLevel(fusionResult.riskLevel);
            assessment.setFactors(factorsJson);
            assessment.setModelVersions(modelVersionsJson);
            riskAssessmentRepo.save(assessment);

            // Build response
            RiskResponse response = buildRiskResponse(
                    id.toString(), fusionResult, smoothed, policyAction,
                    aiResult.modelVersion(), factorsJson);

            return ResponseEntity.ok(response);
        } catch (AiServiceClient.AiServiceException e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(new ErrorResponse("AI_SERVICE_UNAVAILABLE", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse("CHUNK_FAILED", e.getMessage()));
        }
    }

    @GetMapping("/{id}/risk")
    public ResponseEntity<?> getRisk(@PathVariable UUID id) {
        try {
            var assessmentOpt = riskAssessmentRepo.findLatestByCallId(id);
            if (assessmentOpt.isEmpty()) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(new ErrorResponse("NO_RISK", "No risk assessment found for this call"));
            }

            var assessment = assessmentOpt.get();
            var session = callSessionRepo.findById(id).orElse(null);
            String scenarioFlag = session != null ? session.getScenarioFlag() : "STANDARD";

            RiskResponse response = new RiskResponse();
            response.setCallId(id.toString());
            response.setTimestamp(assessment.getTs() != null
                    ? assessment.getTs().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                    : OffsetDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));
            response.setRiskScore(assessment.getRiskScore() != null ? assessment.getRiskScore() : 0);
            response.setRiskScoreSmoothed(assessment.getRiskScoreSmoothed() != null ? assessment.getRiskScoreSmoothed() : 0);
            response.setRiskLevel(assessment.getRiskLevel() != null ? assessment.getRiskLevel() : "LOW");

            // Parse factors from stored JSON
            try {
                RiskResponse.Factors factors = objectMapper.readValue(assessment.getFactors(), RiskResponse.Factors.class);
                response.setFactors(factors);
            } catch (Exception e) {
                response.setFactors(new RiskResponse.Factors());
            }

            // Determine policy action from the score
            var policyOpt = policyRepo.findActive();
            if (policyOpt.isPresent()) {
                PolicyEngineService.Thresholds thresholds = parseThresholds(policyOpt.get().getThresholds());
                response.setPolicyAction(policyEngineService.decide(
                        response.getRiskScore(), false, thresholds));
            } else {
                response.setPolicyAction("ALLOW");
            }

            // Parse model versions
            try {
                RiskResponse.ModelVersions mv = objectMapper.readValue(assessment.getModelVersions(), RiskResponse.ModelVersions.class);
                response.setModelVersions(mv);
            } catch (Exception e) {
                response.setModelVersions(new RiskResponse.ModelVersions());
            }

            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse("RISK_FETCH_FAILED", e.getMessage()));
        }
    }

    private RiskFusionService.Weights parseWeights(String weightsJson) {
        try {
            Map<String, Double> map = objectMapper.readValue(weightsJson, Map.class);
            RiskFusionService.Weights w = new RiskFusionService.Weights();
            w.synthetic = map.getOrDefault("synthetic", 0.30);
            w.identity = map.getOrDefault("identity", 0.25);
            w.replay = map.getOrDefault("replay", 0.15);
            w.intent = map.getOrDefault("intent", 0.20);
            w.context = map.getOrDefault("context", 0.10);
            return w;
        } catch (Exception e) {
            RiskFusionService.Weights w = new RiskFusionService.Weights();
            w.synthetic = 0.30;
            w.identity = 0.25;
            w.replay = 0.15;
            w.intent = 0.20;
            w.context = 0.10;
            return w;
        }
    }

    private PolicyEngineService.Thresholds parseThresholds(String thresholdsJson) {
        try {
            Map<String, Integer> map = objectMapper.readValue(thresholdsJson, Map.class);
            PolicyEngineService.Thresholds t = new PolicyEngineService.Thresholds();
            t.allow = map.getOrDefault("allow", 20);
            t.monitor = map.getOrDefault("monitor", 40);
            t.warn = map.getOrDefault("warn", 60);
            t.verify = map.getOrDefault("verify", 80);
            return t;
        } catch (Exception e) {
            PolicyEngineService.Thresholds t = new PolicyEngineService.Thresholds();
            t.allow = 20;
            t.monitor = 40;
            t.warn = 60;
            t.verify = 80;
            return t;
        }
    }

    private String buildFactorsJson(RiskFusionService.Result result, AiServiceClient.AiResult ai, RiskFusionService.Weights weights) {
        try {
            var factors = new LinkedHashMap<>();
            factors.put("synthetic", Map.of("score", result.syntheticComponent, "weight", weights.synthetic));
            factors.put("identityMismatch", Map.of("score", result.identityComponent, "weight", weights.identity));
            factors.put("replay", Map.of("score", result.replayComponent, "weight", weights.replay));
            factors.put("socialEngineering", Map.of(
                    "score", result.intentComponent,
                    "weight", weights.intent,
                    "tags", List.of()));
            factors.put("context", Map.of(
                    "score", result.contextComponent,
                    "weight", weights.context,
                    "reasons", List.of()));
            return objectMapper.writeValueAsString(factors);
        } catch (Exception e) {
            return "{}";
        }
    }

    private String buildModelVersionsJson(String aiModelVersion) {
        try {
            var mv = new LinkedHashMap<>();
            mv.put("antiSpoof", aiModelVersion);
            mv.put("speakerVerify", "ecapa-voxceleb-v1");
            mv.put("stt", "faster-whisper-medium");
            return objectMapper.writeValueAsString(mv);
        } catch (Exception e) {
            return "{}";
        }
    }

    private RiskResponse buildRiskResponse(String callId, RiskFusionService.Result fusionResult,
                                            int smoothed, String policyAction,
                                            String modelVersion, String factorsJson) {
        RiskResponse response = new RiskResponse();
        response.setCallId(callId);
        response.setTimestamp(OffsetDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));
        response.setRiskScore(fusionResult.riskScore);
        response.setRiskScoreSmoothed(smoothed);
        response.setRiskLevel(fusionResult.riskLevel);
        response.setPolicyAction(policyAction);

        try {
            response.setFactors(objectMapper.readValue(factorsJson, RiskResponse.Factors.class));
        } catch (Exception e) {
            response.setFactors(new RiskResponse.Factors());
        }

        RiskResponse.ModelVersions mv = new RiskResponse.ModelVersions();
        mv.setAntiSpoof(modelVersion);
        mv.setSpeakerVerify("ecapa-voxceleb-v1");
        mv.setStt("faster-whisper-medium");
        response.setModelVersions(mv);

        return response;
    }
}
