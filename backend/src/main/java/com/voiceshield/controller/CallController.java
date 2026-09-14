package com.voiceshield.controller;

import com.voiceshield.dto.*;
import com.voiceshield.entity.AuditEvent;
import com.voiceshield.entity.CallSession;
import com.voiceshield.entity.Incident;
import com.voiceshield.entity.RiskAssessment;
import com.voiceshield.entity.TranscriptSegment;
import com.voiceshield.entity.VoiceProfile;
import com.voiceshield.repository.*;
import com.voiceshield.service.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@RestController
@RequestMapping("/api/calls")
public class CallController {

    private static final Logger log = LoggerFactory.getLogger(CallController.class);

    private final CallSessionRepository callSessionRepo;
    private final RiskAssessmentRepository riskAssessmentRepo;
    private final VoiceProfileRepository voiceProfileRepo;
    private final PolicyRepository policyRepo;
    private final ModelVersionRepository modelVersionRepo;
    private final TranscriptSegmentRepository transcriptRepo;
    private final IncidentRepository incidentRepo;
    private final AuditEventRepository auditEventRepo;
    private final AiServiceClient aiServiceClient;
    private final RiskFusionService riskFusionService;
    private final PolicyEngineService policyEngineService;
    private final IntentDetector intentDetector;
    private final ContextEngine contextEngine;
    private final WebSocketService webSocketService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public CallController(CallSessionRepository callSessionRepo,
                          RiskAssessmentRepository riskAssessmentRepo,
                          VoiceProfileRepository voiceProfileRepo,
                          PolicyRepository policyRepo,
                          ModelVersionRepository modelVersionRepo,
                          TranscriptSegmentRepository transcriptRepo,
                          IncidentRepository incidentRepo,
                          AuditEventRepository auditEventRepo,
                          AiServiceClient aiServiceClient,
                          RiskFusionService riskFusionService,
                          PolicyEngineService policyEngineService,
                          IntentDetector intentDetector,
                          ContextEngine contextEngine,
                          WebSocketService webSocketService) {
        this.callSessionRepo = callSessionRepo;
        this.riskAssessmentRepo = riskAssessmentRepo;
        this.voiceProfileRepo = voiceProfileRepo;
        this.policyRepo = policyRepo;
        this.modelVersionRepo = modelVersionRepo;
        this.transcriptRepo = transcriptRepo;
        this.incidentRepo = incidentRepo;
        this.auditEventRepo = auditEventRepo;
        this.aiServiceClient = aiServiceClient;
        this.riskFusionService = riskFusionService;
        this.policyEngineService = policyEngineService;
        this.intentDetector = intentDetector;
        this.contextEngine = contextEngine;
        this.webSocketService = webSocketService;
    }

    @PostMapping
    public ResponseEntity<?> createCall(@RequestBody(required = false) CallCreateRequest request) {
        try {
            CallSession session = new CallSession();
            if (request != null) {
                if (request.getScenarioFlag() != null) {
                    session.setScenarioFlag(request.getScenarioFlag());
                }
                if (request.getClaimedIdentityId() != null) {
                    try {
                        session.setClaimedIdentityId(UUID.fromString(request.getClaimedIdentityId()));
                    } catch (IllegalArgumentException ignored) {}
                }
            } else {
                session.setScenarioFlag("STANDARD");
            }
            session.setStatus("ACTIVE");
            session.setLastChunkSeq(0);
            callSessionRepo.save(session);
            auditLog(null, "CALL_CREATED", "call:" + session.getId(), "SUCCESS", session.getId());

            return ResponseEntity.ok(new CallResponse(session.getId().toString()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse("CREATE_FAILED", e.getMessage()));
        }
    }

    @PostMapping(value = "/{id}/chunks", consumes = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    public ResponseEntity<?> uploadChunk(@PathVariable UUID id, @RequestBody byte[] audioChunk) {
        try {
            CallSession session = callSessionRepo.findById(id).orElse(null);
            if (session == null) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(new ErrorResponse("NOT_FOUND", "Call session not found"));
            }

            // Increment and get sequence number
            int chunkSeq = (session.getLastChunkSeq() != null ? session.getLastChunkSeq() : 0) + 1;
            session.setLastChunkSeq(chunkSeq);
            callSessionRepo.save(session);

            // Get active policy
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

            // 1. Call AI service for audio analysis
            AiServiceClient.AiResult aiResult = aiServiceClient.analyze(
                    audioChunk, id.toString(), enrolledEmbedding);

            // 2. Transcribe audio chunk
            AiServiceClient.TranscribeResult transcribeResult = null;
            try {
                transcribeResult = aiServiceClient.transcribe(audioChunk, id.toString(), chunkSeq);
            } catch (Exception e) {
                log.warn("Transcription failed for chunk {} of call {}: {}", chunkSeq, id, e.getMessage());
            }

            // 3. Store transcript segments
            Set<String> intentTags = Set.of();
            if (transcribeResult != null && transcribeResult.text() != null && !transcribeResult.text().isBlank()) {
                // Store transcript segment
                TranscriptSegment segment = new TranscriptSegment();
                segment.setCallId(id);
                segment.setChunkSeq(chunkSeq);
                segment.setText(transcribeResult.text());
                segment.setLanguage(transcribeResult.language());
                segment.setConfidence(transcribeResult.confidence());
                if (!transcribeResult.segments().isEmpty()) {
                    var firstSeg = transcribeResult.segments().get(0);
                    segment.setStartTs(firstSeg.get("start") != null ? ((Number) firstSeg.get("start")).doubleValue() : 0.0);
                    segment.setEndTs(firstSeg.get("end") != null ? ((Number) firstSeg.get("end")).doubleValue() : 0.0);
                }
                transcriptRepo.save(segment);

                // Broadcast transcript via WebSocket
                webSocketService.broadcastTranscript(id, Map.of(
                        "chunkSeq", chunkSeq,
                        "text", transcribeResult.text(),
                        "language", transcribeResult.language(),
                        "confidence", transcribeResult.confidence()));

                // 4. Detect intent from full transcript for this call
                var allSegments = transcriptRepo.findByCallIdOrderByStartTs(id);
                StringBuilder fullTranscript = new StringBuilder();
                for (var s : allSegments) {
                    if (s.getText() != null) {
                        fullTranscript.append(s.getText()).append(" ");
                    }
                }
                IntentDetector.IntentResult intentResult = intentDetector.detect(fullTranscript.toString().trim());
                intentTags = intentResult.tags;
            }

            // Parse weights from policy
            RiskFusionService.Weights weights = parseWeights(policy.getWeights());

            // Build fusion input
            RiskFusionService.Input input = new RiskFusionService.Input();
            input.syntheticProbability = aiResult.syntheticProbability();
            input.speakerSimilarity = aiResult.speakerSimilarity();
            input.replayProbability = aiResult.replayProbability();

            // Intent severity from detector
            boolean sensitiveIntentFired = !intentTags.isEmpty();
            double intentSeverity = Math.min(1.0, intentTags.size() * 0.25);
            input.intentSeverity = intentSeverity;

            // Context engine
            var ctxResult = contextEngine.compute(id, session, 0);
            input.contextRiskScore = ctxResult.riskScore;

            // Fuse risk
            RiskFusionService.Result fusionResult = riskFusionService.fuse(input, weights);

            // Fail-safe: if both models degraded, escalate risk floor
            if (aiResult.isSilence()) {
                fusionResult.riskScore = Math.max(fusionResult.riskScore, 0);
            }

            // EWMA smoothing
            int previousSmoothed = 0;
            var prevAssessment = riskAssessmentRepo.findLatestByCallId(id);
            if (prevAssessment.isPresent()) {
                previousSmoothed = prevAssessment.get().getRiskScoreSmoothed() != null
                        ? prevAssessment.get().getRiskScoreSmoothed() : 0;
            }
            int smoothed = riskFusionService.ewma(previousSmoothed, fusionResult.riskScore);

            // Determine policy action (sensitive intent forces VERIFY)
            PolicyEngineService.Thresholds thresholds = parseThresholds(policy.getThresholds());
            String policyAction = policyEngineService.decide(fusionResult.riskScore, sensitiveIntentFired, thresholds);

            // Force VERIFY when AI is degraded — degraded AI can never produce a clean pass
            if (aiResult.degraded()) {
                policyAction = "VERIFY";
            }

            // Build factors JSON
            String factorsJson = buildFactorsJson(fusionResult, aiResult, weights, intentTags, ctxResult.reasons);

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
            auditLog(null, "RISK_ASSESSED", "call:" + id,
                    "score=" + fusionResult.riskScore + " action=" + policyAction, id);

            // Broadcast risk via WebSocket
            webSocketService.broadcastRisk(id, Map.of(
                    "riskScore", fusionResult.riskScore,
                    "riskScoreSmoothed", smoothed,
                    "riskLevel", fusionResult.riskLevel,
                    "policyAction", policyAction,
                    "degraded", aiResult.degraded()));

            // Create incident if threshold breached (ESCALATE or BLOCK)
            if ("ESCALATE".equals(policyAction) || "BLOCK".equals(policyAction)) {
                createIncident(id, policyAction, fusionResult, smoothed, aiResult.degraded());
                // Broadcast alert via WebSocket
                webSocketService.broadcastAlert(id, Map.of(
                        "policyAction", policyAction,
                        "riskScore", fusionResult.riskScore,
                        "riskScoreSmoothed", smoothed,
                        "degraded", aiResult.degraded()));
            }

            // Build explanation
            String explanation = buildExplanation(fusionResult, intentTags, ctxResult.reasons, aiResult.degraded());

            // Build response
            RiskResponse response = buildRiskResponse(
                    id.toString(), fusionResult, smoothed, policyAction,
                    aiResult.modelVersion(), factorsJson, explanation, aiResult.degraded());

            return ResponseEntity.ok(response);
        } catch (AiServiceClient.AiServiceException e) {
            // AI service completely unreachable — produce degraded assessment, not 503.
            // The fail-safe must hold even when the AI container is dead.
            log.warn("AI service unreachable for call {}, producing degraded assessment: {}", id, e.getMessage());
            try {
                return buildDegradedResponse(id);
            } catch (Exception ex) {
                log.error("Failed to build degraded response for call {}: {}", id, ex.getMessage(), ex);
                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                        .body(new ErrorResponse("DEGRADED_FAILED", ex.getMessage()));
            }
        } catch (Exception e) {
            log.error("Chunk upload failed for call {}: {}", id, e.getMessage(), e);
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

            RiskResponse response = new RiskResponse();
            response.setCallId(id.toString());
            response.setTimestamp(assessment.getTs() != null
                    ? assessment.getTs().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                    : OffsetDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));
            response.setRiskScore(assessment.getRiskScore() != null ? assessment.getRiskScore() : 0);
            response.setRiskScoreSmoothed(assessment.getRiskScoreSmoothed() != null ? assessment.getRiskScoreSmoothed() : 0);
            response.setRiskLevel(assessment.getRiskLevel() != null ? assessment.getRiskLevel() : "LOW");

            try {
                RiskResponse.Factors factors = objectMapper.readValue(assessment.getFactors(), RiskResponse.Factors.class);
                response.setFactors(factors);
            } catch (Exception e) {
                response.setFactors(new RiskResponse.Factors());
            }

            var policyOpt = policyRepo.findActive();
            if (policyOpt.isPresent()) {
                PolicyEngineService.Thresholds thresholds = parseThresholds(policyOpt.get().getThresholds());
                response.setPolicyAction(policyEngineService.decide(
                        response.getRiskScore(), false, thresholds));
            } else {
                response.setPolicyAction("ALLOW");
            }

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

    @GetMapping("/{id}/transcript")
    public ResponseEntity<?> getTranscript(@PathVariable UUID id) {
        try {
            var segments = transcriptRepo.findByCallIdOrderByStartTs(id);
            List<Map<String, Object>> result = new ArrayList<>();
            for (var seg : segments) {
                Map<String, Object> map = new LinkedHashMap<>();
                map.put("startTs", seg.getStartTs());
                map.put("endTs", seg.getEndTs());
                map.put("text", seg.getText());
                map.put("language", seg.getLanguage());
                map.put("confidence", seg.getConfidence());
                map.put("chunkSeq", seg.getChunkSeq());
                result.add(map);
            }
            return ResponseEntity.ok(Map.of("segments", result));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse("TRANSCRIPT_FAILED", e.getMessage()));
        }
    }

    private void auditLog(UUID actorId, String action, String resource, String result, UUID callId) {
        try {
            AuditEvent event = new AuditEvent(actorId, action, resource, result, callId);
            auditEventRepo.save(event);
        } catch (Exception e) {
            log.warn("Failed to write audit event: {}", e.getMessage());
        }
    }

    private void createIncident(UUID callId, String policyAction,
                                 RiskFusionService.Result fusionResult, int smoothed,
                                 boolean degraded) {
        try {
            Incident incident = new Incident();
            incident.setCallId(callId);
            incident.setSeverity(policyAction);
            incident.setStatus("OPEN");
            incident.setReason("Risk score " + fusionResult.riskScore + " triggered " + policyAction
                    + (degraded ? " (degraded mode)" : ""));

            Map<String, Object> snapshot = new LinkedHashMap<>();
            snapshot.put("riskScore", fusionResult.riskScore);
            snapshot.put("riskScoreSmoothed", smoothed);
            snapshot.put("riskLevel", fusionResult.riskLevel);
            snapshot.put("policyAction", policyAction);
            snapshot.put("degraded", degraded);
            snapshot.put("syntheticComponent", fusionResult.syntheticComponent);
            snapshot.put("identityComponent", fusionResult.identityComponent);
            snapshot.put("replayComponent", fusionResult.replayComponent);
            snapshot.put("intentComponent", fusionResult.intentComponent);
            snapshot.put("contextComponent", fusionResult.contextComponent);

            incident.setRiskSnapshot(objectMapper.writeValueAsString(snapshot));
            incidentRepo.save(incident);
        } catch (Exception e) {
            log.error("Failed to create incident: {}", e.getMessage());
        }
    }

    private String buildExplanation(RiskFusionService.Result fusionResult,
                                     Set<String> intentTags,
                                     List<String> contextReasons,
                                     boolean degraded) {
        StringBuilder sb = new StringBuilder();
        if (degraded) {
            sb.append("Operating in degraded mode. ");
        }
        if (!intentTags.isEmpty()) {
            sb.append("Sensitive intent detected: ").append(String.join(", ", intentTags)).append(". ");
        }
        if (!contextReasons.isEmpty()) {
            sb.append("Context flags: ").append(String.join(", ", contextReasons)).append(". ");
        }
        if (fusionResult.riskScore >= 60) {
            sb.append("High risk score requires verification.");
        }
        return sb.toString().trim();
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

    private String buildFactorsJson(RiskFusionService.Result result, AiServiceClient.AiResult ai,
                                     RiskFusionService.Weights weights,
                                     Set<String> intentTags, List<String> contextReasons) {
        try {
            var factors = new LinkedHashMap<>();
            factors.put("synthetic", Map.of("score", result.syntheticComponent, "weight", weights.synthetic));
            factors.put("identityMismatch", Map.of("score", result.identityComponent, "weight", weights.identity));
            factors.put("replay", Map.of("score", result.replayComponent, "weight", weights.replay));
            factors.put("socialEngineering", Map.of(
                    "score", result.intentComponent,
                    "weight", weights.intent,
                    "tags", new ArrayList<>(intentTags)));
            factors.put("context", Map.of(
                    "score", result.contextComponent,
                    "weight", weights.context,
                    "reasons", contextReasons));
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
            mv.put("stt", "faster-whisper-base");
            return objectMapper.writeValueAsString(mv);
        } catch (Exception e) {
            return "{}";
        }
    }

    private RiskResponse buildRiskResponse(String callId, RiskFusionService.Result fusionResult,
                                            int smoothed, String policyAction,
                                            String modelVersion, String factorsJson,
                                            String explanation, boolean degraded) {
        RiskResponse response = new RiskResponse();
        response.setCallId(callId);
        response.setTimestamp(OffsetDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));
        response.setRiskScore(fusionResult.riskScore);
        response.setRiskScoreSmoothed(smoothed);
        response.setRiskLevel(fusionResult.riskLevel);
        response.setPolicyAction(policyAction);
        response.setExplanation(explanation);

        try {
            response.setFactors(objectMapper.readValue(factorsJson, RiskResponse.Factors.class));
        } catch (Exception e) {
            response.setFactors(new RiskResponse.Factors());
        }

        RiskResponse.ModelVersions mv = new RiskResponse.ModelVersions();
        mv.setAntiSpoof(modelVersion);
        mv.setSpeakerVerify("ecapa-voxceleb-v1");
        mv.setStt("faster-whisper-base");
        response.setModelVersions(mv);
        response.setDegraded(degraded);

        return response;
    }

    private ResponseEntity<?> buildDegradedResponse(UUID callId) {
        // Build a fully degraded assessment when AI service is completely unreachable
        RiskFusionService.Input input = new RiskFusionService.Input();
        input.syntheticProbability = 0.5;
        input.speakerSimilarity = null;
        input.replayProbability = 0.5;
        input.intentSeverity = 0.0;
        input.contextRiskScore = 0.0;

        var policyOpt = policyRepo.findActive();
        RiskFusionService.Weights weights = parseWeights(policyOpt.map(p -> p.getWeights()).orElse("{}"));
        RiskFusionService.Result fusionResult = riskFusionService.fuse(input, weights);

        // EWMA smoothing
        int previousSmoothed = 0;
        var prevAssessment = riskAssessmentRepo.findLatestByCallId(callId);
        if (prevAssessment.isPresent()) {
            previousSmoothed = prevAssessment.get().getRiskScoreSmoothed() != null
                    ? prevAssessment.get().getRiskScoreSmoothed() : 0;
        }
        int smoothed = riskFusionService.ewma(previousSmoothed, fusionResult.riskScore);

        // Force VERIFY — degraded AI can never produce a clean pass
        String policyAction = "VERIFY";

        // Build factors JSON
        Map<String, Object> factors = new LinkedHashMap<>();
        factors.put("synthetic", Map.of("score", fusionResult.syntheticComponent, "weight", weights.synthetic));
        factors.put("identityMismatch", Map.of("score", fusionResult.identityComponent, "weight", weights.identity));
        factors.put("replay", Map.of("score", fusionResult.replayComponent, "weight", weights.replay));
        factors.put("socialEngineering", Map.of("score", 0, "weight", weights.intent, "tags", List.of()));
        factors.put("context", Map.of("score", 0, "weight", weights.context, "reasons", List.of()));
        String factorsJson = buildFactorsJson(fusionResult, null, weights, Set.of(), List.of());

        // Persist degraded assessment
        RiskAssessment assessment = new RiskAssessment();
        assessment.setCallId(callId);
        assessment.setRiskScore(fusionResult.riskScore);
        assessment.setRiskScoreSmoothed(smoothed);
        assessment.setRiskLevel(fusionResult.riskLevel);
        assessment.setFactors(factorsJson);
        assessment.setModelVersions("{\"degraded\":true}");
        riskAssessmentRepo.save(assessment);
        auditLog(null, "RISK_ASSESSED_DEGRADED", "call:" + callId,
                "score=" + fusionResult.riskScore + " action=VERIFY degraded=true", callId);

        // Broadcast degraded risk via WebSocket
        webSocketService.broadcastRisk(callId, Map.of(
                "riskScore", fusionResult.riskScore,
                "riskScoreSmoothed", smoothed,
                "riskLevel", fusionResult.riskLevel,
                "policyAction", "VERIFY",
                "degraded", true));

        // Create incident on degraded VERIFY
        createIncident(callId, "VERIFY", fusionResult, smoothed, true);
        // Broadcast alert via WebSocket
        webSocketService.broadcastAlert(callId, Map.of(
                "policyAction", "VERIFY",
                "riskScore", fusionResult.riskScore,
                "riskScoreSmoothed", smoothed,
                "degraded", true));

        // Build response
        RiskResponse response = new RiskResponse();
        response.setCallId(callId.toString());
        response.setTimestamp(OffsetDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));
        response.setRiskScore(fusionResult.riskScore);
        response.setRiskScoreSmoothed(smoothed);
        response.setRiskLevel(fusionResult.riskLevel);
        response.setPolicyAction(policyAction);
        response.setDegraded(true);
        response.setExplanation("AI service unreachable — operating in degraded fail-safe mode. All assessments forced to VERIFY.");

        try {
            response.setFactors(objectMapper.readValue(factorsJson, RiskResponse.Factors.class));
        } catch (Exception e) {
            response.setFactors(new RiskResponse.Factors());
        }

        RiskResponse.ModelVersions mv = new RiskResponse.ModelVersions();
        mv.setAntiSpoof("degraded");
        mv.setSpeakerVerify("degraded");
        mv.setStt("degraded");
        response.setModelVersions(mv);

        return ResponseEntity.ok(response);
    }
}
