package com.voiceshield.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class RiskResponse {
    private String callId;
    private String timestamp;
    private int riskScore;
    private int riskScoreSmoothed;
    private String riskLevel;
    private Factors factors;
    private String policyAction;
    private ModelVersions modelVersions;
    private String explanation;
    private Boolean degraded;

    // Getters and setters
    public String getCallId() { return callId; }
    public void setCallId(String callId) { this.callId = callId; }
    public String getTimestamp() { return timestamp; }
    public void setTimestamp(String timestamp) { this.timestamp = timestamp; }
    public int getRiskScore() { return riskScore; }
    public void setRiskScore(int riskScore) { this.riskScore = riskScore; }
    public int getRiskScoreSmoothed() { return riskScoreSmoothed; }
    public void setRiskScoreSmoothed(int riskScoreSmoothed) { this.riskScoreSmoothed = riskScoreSmoothed; }
    public String getRiskLevel() { return riskLevel; }
    public void setRiskLevel(String riskLevel) { this.riskLevel = riskLevel; }
    public Factors getFactors() { return factors; }
    public void setFactors(Factors factors) { this.factors = factors; }
    public String getPolicyAction() { return policyAction; }
    public void setPolicyAction(String policyAction) { this.policyAction = policyAction; }
    public ModelVersions getModelVersions() { return modelVersions; }
    public void setModelVersions(ModelVersions modelVersions) { this.modelVersions = modelVersions; }
    public String getExplanation() { return explanation; }
    public void setExplanation(String explanation) { this.explanation = explanation; }
    public Boolean getDegraded() { return degraded; }
    public void setDegraded(Boolean degraded) { this.degraded = degraded; }

    public static class Factors {
        private FactorDetail synthetic;
        private FactorDetail identityMismatch;
        private FactorDetail replay;
        private SocialEngineering socialEngineering;
        private ContextDetail context;

        public FactorDetail getSynthetic() { return synthetic; }
        public void setSynthetic(FactorDetail s) { this.synthetic = s; }
        public FactorDetail getIdentityMismatch() { return identityMismatch; }
        public void setIdentityMismatch(FactorDetail i) { this.identityMismatch = i; }
        public FactorDetail getReplay() { return replay; }
        public void setReplay(FactorDetail r) { this.replay = r; }
        public SocialEngineering getSocialEngineering() { return socialEngineering; }
        public void setSocialEngineering(SocialEngineering s) { this.socialEngineering = s; }
        public ContextDetail getContext() { return context; }
        public void setContext(ContextDetail c) { this.context = c; }
    }

    public static class FactorDetail {
        private int score;
        private double weight;

        public FactorDetail() {}
        public FactorDetail(int score, double weight) { this.score = score; this.weight = weight; }
        public int getScore() { return score; }
        public void setScore(int score) { this.score = score; }
        public double getWeight() { return weight; }
        public void setWeight(double weight) { this.weight = weight; }
    }

    public static class SocialEngineering {
        private int score;
        private double weight;
        private java.util.List<String> tags;

        public int getScore() { return score; }
        public void setScore(int score) { this.score = score; }
        public double getWeight() { return weight; }
        public void setWeight(double weight) { this.weight = weight; }
        public java.util.List<String> getTags() { return tags; }
        public void setTags(java.util.List<String> tags) { this.tags = tags; }
    }

    public static class ContextDetail {
        private int score;
        private double weight;
        private java.util.List<String> reasons;

        public int getScore() { return score; }
        public void setScore(int score) { this.score = score; }
        public double getWeight() { return weight; }
        public void setWeight(double weight) { this.weight = weight; }
        public java.util.List<String> getReasons() { return reasons; }
        public void setReasons(java.util.List<String> reasons) { this.reasons = reasons; }
    }

    public static class ModelVersions {
        private String antiSpoof;
        private String speakerVerify;
        private String stt;

        public String getAntiSpoof() { return antiSpoof; }
        public void setAntiSpoof(String a) { this.antiSpoof = a; }
        public String getSpeakerVerify() { return speakerVerify; }
        public void setSpeakerVerify(String s) { this.speakerVerify = s; }
        public String getStt() { return stt; }
        public void setStt(String s) { this.stt = s; }
    }
}
