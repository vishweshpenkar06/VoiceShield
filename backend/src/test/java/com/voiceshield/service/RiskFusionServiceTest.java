package com.voiceshield.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import static org.junit.jupiter.api.Assertions.*;

class RiskFusionServiceTest {

    private RiskFusionService service;

    @BeforeEach
    void setUp() {
        service = new RiskFusionService();
    }

    @Test
    void workedExample_exactMasterplanResult() {
        // Masterplan §8 worked example:
        // synthetic = 0.80, similarity = 0.20, replay = 0.30, intent = 0.90, context = 0.70
        // Default weights: w1=0.30, w2=0.25, w3=0.15, w4=0.20, w5=0.10

        RiskFusionService.Input input = new RiskFusionService.Input();
        input.syntheticProbability = 0.80;
        input.speakerSimilarity = 0.20;
        input.replayProbability = 0.30;
        input.intentSeverity = 0.90;
        input.contextRiskScore = 0.70;

        // Weights from the default policy
        RiskFusionService.Weights weights = new RiskFusionService.Weights();
        weights.synthetic = 0.30;
        weights.identity = 0.25;
        weights.replay = 0.15;
        weights.intent = 0.20;
        weights.context = 0.10;

        RiskFusionService.Result result = service.fuse(input, weights);

        // Verify each component
        assertEquals(80, result.syntheticComponent);
        assertEquals(80, result.identityComponent);  // (1 - 0.20) * 100 = 80
        assertEquals(30, result.replayComponent);
        assertEquals(90, result.intentComponent);
        assertEquals(70, result.contextComponent);

        // risk_raw = 0.30*80 + 0.25*80 + 0.15*30 + 0.20*90 + 0.10*70
        //          = 24 + 20 + 4.5 + 18 + 7
        //          = 73.5
        assertEquals(73.5, result.riskRaw, 0.01);
        assertEquals(74, result.riskScore); // rounded
        assertEquals("HIGH", result.riskLevel);
    }

    @Test
    void lowRisk_allows() {
        RiskFusionService.Input input = new RiskFusionService.Input();
        input.syntheticProbability = 0.05;
        input.speakerSimilarity = 0.95;
        input.replayProbability = 0.05;
        input.intentSeverity = 0.0;
        input.contextRiskScore = 0.1;

        RiskFusionService.Weights weights = defaultWeights();

        RiskFusionService.Result result = service.fuse(input, weights);

        // Components: 5, 5, 5, 0, 10
        // risk_raw = 0.30*5 + 0.25*5 + 0.15*5 + 0.20*0 + 0.10*10
        //          = 1.5 + 1.25 + 0.75 + 0 + 1 = 4.5
        assertEquals(4.5, result.riskRaw, 0.01);
        assertEquals(5, result.riskScore);
        assertEquals("LOW", result.riskLevel);
    }

    @Test
    void criticalScore_escalates() {
        RiskFusionService.Input input = new RiskFusionService.Input();
        input.syntheticProbability = 0.95;
        input.speakerSimilarity = 0.05;
        input.replayProbability = 0.80;
        input.intentSeverity = 0.95;
        input.contextRiskScore = 0.90;

        RiskFusionService.Weights weights = defaultWeights();

        RiskFusionService.Result result = service.fuse(input, weights);

        // Components: 95, 95, 80, 95, 90
        // risk_raw = 0.30*95 + 0.25*95 + 0.15*80 + 0.20*95 + 0.10*90
        //          = 28.5 + 23.75 + 12 + 19 + 9 = 92.25
        assertTrue(result.riskScore >= 80);
        assertEquals("CRITICAL", result.riskLevel);
    }

    @Test
    void clampedToZero() {
        RiskFusionService.Input input = new RiskFusionService.Input();
        input.syntheticProbability = 0.0;
        input.speakerSimilarity = 1.0;
        input.replayProbability = 0.0;
        input.intentSeverity = 0.0;
        input.contextRiskScore = 0.0;

        RiskFusionService.Weights weights = defaultWeights();

        RiskFusionService.Result result = service.fuse(input, weights);

        assertEquals(0, result.riskScore);
        assertEquals("LOW", result.riskLevel);
    }

    @Test
    void clampedToHundred() {
        RiskFusionService.Input input = new RiskFusionService.Input();
        input.syntheticProbability = 1.0;
        input.speakerSimilarity = 0.0;
        input.replayProbability = 1.0;
        input.intentSeverity = 1.0;
        input.contextRiskScore = 1.0;

        RiskFusionService.Weights weights = defaultWeights();

        RiskFusionService.Result result = service.fuse(input, weights);

        assertEquals(100, result.riskScore);
        assertEquals("CRITICAL", result.riskLevel);
    }

    @Test
    void riskLevelBoundaries() {
        RiskFusionService.Weights weights = defaultWeights();

        // LOW: 0-19
        assertLevel(10, weights, "LOW");
        assertLevel(19, weights, "LOW");

        // GUARDED: 20-39
        assertLevel(20, weights, "GUARDED");
        assertLevel(39, weights, "GUARDED");

        // ELEVATED: 40-59
        assertLevel(40, weights, "ELEVATED");
        assertLevel(59, weights, "ELEVATED");

        // HIGH: 60-79
        assertLevel(60, weights, "HIGH");
        assertLevel(79, weights, "HIGH");

        // CRITICAL: 80-100
        assertLevel(80, weights, "CRITICAL");
        assertLevel(100, weights, "CRITICAL");
    }

    private void assertLevel(int score, RiskFusionService.Weights weights, String expectedLevel) {
        // Craft input to produce exact score
        RiskFusionService.Input input = new RiskFusionService.Input();
        // All components equal, each gets weight*component
        // To get score S with equal components: S = sum(wi) * component = 1.0 * component
        // So component = score
        double component = score;
        input.syntheticProbability = component / 100.0;
        input.speakerSimilarity = 1.0 - (component / 100.0);
        input.replayProbability = component / 100.0;
        input.intentSeverity = component / 100.0;
        input.contextRiskScore = component / 100.0;

        RiskFusionService.Result result = service.fuse(input, weights);
        assertEquals(expectedLevel, result.riskLevel,
                "Score " + score + " should be " + expectedLevel + " but was " + result.riskLevel);
    }

    private RiskFusionService.Weights defaultWeights() {
        RiskFusionService.Weights w = new RiskFusionService.Weights();
        w.synthetic = 0.30;
        w.identity = 0.25;
        w.replay = 0.15;
        w.intent = 0.20;
        w.context = 0.10;
        return w;
    }

    @Test
    void degraded_noSpeakerSimilarity_forcesIdentityFloor() {
        RiskFusionService.Input input = new RiskFusionService.Input();
        input.syntheticProbability = 0.10;
        input.speakerSimilarity = null;  // degraded — no enrolled embedding
        input.replayProbability = 0.10;
        input.intentSeverity = 0.0;
        input.contextRiskScore = 0.0;

        RiskFusionService.Weights weights = defaultWeights();

        RiskFusionService.Result result = service.fuse(input, weights);

        // identityComponent should be 50 (conservative floor), not 0 or 100
        assertEquals(50, result.identityComponent,
                "Degraded mode must use identity floor of 50, not fabricate a value");
        // Risk score must be non-zero: at least w.identity * 50 = 0.25 * 50 = 12.5
        assertTrue(result.riskScore >= 12,
                "Degraded AI must not produce a clean pass score; got " + result.riskScore);
    }

    @Test
    void degraded_withHighSynthetic_cannotPass() {
        RiskFusionService.Input input = new RiskFusionService.Input();
        input.syntheticProbability = 0.85;
        input.speakerSimilarity = null;  // degraded
        input.replayProbability = 0.0;
        input.intentSeverity = 0.0;
        input.contextRiskScore = 0.0;

        RiskFusionService.Weights weights = defaultWeights();

        RiskFusionService.Result result = service.fuse(input, weights);

        // identityComponent = 50, syntheticComponent = 85
        // risk_raw = 0.30*85 + 0.25*50 + 0.15*0 + 0.20*0 + 0.10*0 = 25.5 + 12.5 = 38
        assertEquals(50, result.identityComponent);
        assertEquals(85, result.syntheticComponent);
        assertTrue(result.riskScore >= 30,
                "Degraded + high synthetic must not pass; got " + result.riskScore);
    }
}
