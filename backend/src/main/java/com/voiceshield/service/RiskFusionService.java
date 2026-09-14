package com.voiceshield.service;

import org.springframework.stereotype.Service;

@Service
public class RiskFusionService {

    public static class Input {
        public double syntheticProbability;
        public Double speakerSimilarity;
        public double replayProbability;
        public double intentSeverity;
        public double contextRiskScore;
    }

    public static class Weights {
        public double synthetic;
        public double identity;
        public double replay;
        public double intent;
        public double context;
    }

    public static class Result {
        public int syntheticComponent;
        public int identityComponent;
        public int replayComponent;
        public int intentComponent;
        public int contextComponent;
        public double riskRaw;
        public int riskScore;
        public String riskLevel;

        public Result(int synth, int ident, int replay, int intent, int ctx, double raw, int score, String level) {
            this.syntheticComponent = synth;
            this.identityComponent = ident;
            this.replayComponent = replay;
            this.intentComponent = intent;
            this.contextComponent = ctx;
            this.riskRaw = raw;
            this.riskScore = score;
            this.riskLevel = level;
        }
    }

    public Result fuse(Input input, Weights weights) {
        int syntheticComponent = (int) Math.round(input.syntheticProbability * 100);
        int replayComponent = (int) Math.round(input.replayProbability * 100);
        int intentComponent = (int) Math.round(input.intentSeverity * 100);
        int contextComponent = (int) Math.round(input.contextRiskScore * 100);

        // When speaker similarity is unknown (degraded AI or no enrollment),
        // assume 50% mismatch as conservative floor — never a clean pass.
        boolean degradedIdentity = input.speakerSimilarity == null;
        int identityComponent;
        if (degradedIdentity) {
            identityComponent = 50;
        } else {
            identityComponent = (int) Math.round((1.0 - input.speakerSimilarity) * 100);
        }

        double riskRaw = weights.synthetic * syntheticComponent
                + weights.identity * identityComponent
                + weights.replay * replayComponent
                + weights.intent * intentComponent
                + weights.context * contextComponent;

        int riskScore = (int) Math.round(Math.max(0, Math.min(100, riskRaw)));
        String riskLevel = riskLevelFor(riskScore);

        return new Result(syntheticComponent, identityComponent, replayComponent,
                intentComponent, contextComponent, riskRaw, riskScore, riskLevel);
    }

    private String riskLevelFor(int score) {
        if (score < 20) return "LOW";
        if (score < 40) return "GUARDED";
        if (score < 60) return "ELEVATED";
        if (score < 80) return "HIGH";
        return "CRITICAL";
    }

    public int ewma(int previous, int raw) {
        double alpha = 0.4;
        return (int) Math.round(previous * (1 - alpha) + raw * alpha);
    }
}
