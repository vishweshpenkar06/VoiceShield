package com.voiceshield.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;
import reactor.netty.resources.ConnectionProvider;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

@Component
public class AiServiceClient {

    private static final Logger log = LoggerFactory.getLogger(AiServiceClient.class);
    private final WebClient webClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public AiServiceClient(@Value("${ai-service.base-url}") String baseUrl) {
        ConnectionProvider provider = ConnectionProvider.builder("ai-service")
                .maxConnections(10)
                .maxIdleTime(Duration.ofSeconds(20))
                .maxLifeTime(Duration.ofSeconds(60))
                .pendingAcquireTimeout(Duration.ofSeconds(5))
                .build();

        HttpClient httpClient = HttpClient.create(provider)
                .responseTimeout(Duration.ofSeconds(30));

        this.webClient = WebClient.builder()
                .baseUrl(baseUrl)
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .build();
    }

    public double[] extractEmbedding(String audioBase64) {
        Map<String, Object> body = Map.of("audio_base64", audioBase64);

        try {
            JsonNode response = webClient.post()
                    .uri("/embed")
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .block(Duration.ofSeconds(10));

            if (response == null) {
                throw new AiServiceException("Empty response from AI /embed endpoint");
            }

            boolean degraded = response.path("degraded").asBoolean(false);
            if (degraded) {
                log.warn("AI service /embed reported degraded mode");
            }

            JsonNode embeddingNode = response.path("embedding");
            if (!embeddingNode.isArray()) {
                throw new AiServiceException("Missing or invalid embedding in /embed response");
            }

            double[] embedding = new double[embeddingNode.size()];
            for (int i = 0; i < embeddingNode.size(); i++) {
                embedding[i] = embeddingNode.get(i).asDouble();
            }
            return embedding;
        } catch (AiServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("AI /embed call failed: {}", e.getMessage());
            throw new AiServiceException("AI /embed unavailable: " + e.getMessage(), e);
        }
    }

    public AiResult analyze(byte[] audioChunk, String sessionId, double[] enrolledEmbedding) {
        String audioBase64 = Base64.getEncoder().encodeToString(audioChunk);

        Map<String, Object> body = Map.of(
                "audio_base64", audioBase64,
                "session_id", sessionId,
                "enrolled_embedding", enrolledEmbedding != null ? enrolledEmbedding : new double[0]
        );

        try {
            JsonNode response = webClient.post()
                    .uri("/analyze")
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .block(Duration.ofSeconds(30));

            if (response == null) {
                throw new AiServiceException("Empty response from AI service");
            }

            boolean degraded = response.path("degraded").asBoolean(false);
            if (degraded) {
                log.warn("AI service reported degraded mode for session {}", sessionId);
            }

            return new AiResult(
                    response.path("synthetic_probability").asDouble(),
                    response.path("speaker_similarity").isNull()
                            ? null : response.path("speaker_similarity").asDouble(),
                    response.path("replay_probability").asDouble(),
                    response.path("confidence").asDouble(),
                    response.path("model_version").asText("unknown"),
                    response.path("is_silence").asBoolean(false),
                    objectMapper.treeToValue(response.path("prosody_features"), Map.class),
                    degraded
            );
        } catch (Exception e) {
            log.error("AI service call failed for session {}: {}", sessionId, e.getMessage());
            throw new AiServiceException("AI service unavailable: " + e.getMessage(), e);
        }
    }

    public record AiResult(
            double syntheticProbability,
            Double speakerSimilarity,
            double replayProbability,
            double confidence,
            String modelVersion,
            boolean isSilence,
            Map<String, Object> prosodyFeatures,
            boolean degraded
    ) {}

    public record TranscribeResult(
            String text,
            String language,
            double confidence,
            List<Map<String, Object>> segments,
            boolean degraded
    ) {}

    public TranscribeResult transcribe(byte[] audioChunk, String sessionId, int chunkSeq) {
        String audioBase64 = Base64.getEncoder().encodeToString(audioChunk);

        Map<String, Object> body = Map.of(
                "audio_base64", audioBase64,
                "session_id", sessionId,
                "chunk_seq", chunkSeq
        );

        try {
            JsonNode response = webClient.post()
                    .uri("/transcribe")
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .block(Duration.ofSeconds(30));

            if (response == null) {
                throw new AiServiceException("Empty response from AI /transcribe endpoint");
            }

            boolean degraded = response.path("degraded").asBoolean(false);

            List<Map<String, Object>> segments = new ArrayList<>();
            JsonNode segsNode = response.path("segments");
            if (segsNode.isArray()) {
                for (JsonNode seg : segsNode) {
                    Map<String, Object> segMap = objectMapper.convertValue(seg, Map.class);
                    segments.add(segMap);
                }
            }

            return new TranscribeResult(
                    response.path("text").asText(""),
                    response.path("language").asText("en"),
                    response.path("confidence").asDouble(0.0),
                    segments,
                    degraded
            );
        } catch (AiServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("AI /transcribe call failed for session {}: {}", sessionId, e.getMessage());
            throw new AiServiceException("AI /transcribe unavailable: " + e.getMessage(), e);
        }
    }

    public static class AiServiceException extends RuntimeException {
        public AiServiceException(String message) { super(message); }
        public AiServiceException(String message, Throwable cause) { super(message, cause); }
    }
}
