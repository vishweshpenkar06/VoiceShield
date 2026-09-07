import { api, ApiError, type RiskResponse } from './api-client';

export type InferenceFrame = {
  sessionId: string;
  audioChunk: ArrayBuffer;
  timestamp: number;
};

export type InferenceResult = {
  riskScore: number;
  riskScoreSmoothed: number;
  riskLevel: string;
  factors: RiskResponse['factors'];
  policyAction: string;
  modelVersions: RiskResponse['modelVersions'];
  explanation?: string;
};

/**
 * Production VoiceInferenceClient that calls the real backend API.
 * Replaces the fake deterministic engine with real model inference.
 */
export interface VoiceInferenceClient {
  createCall(scenarioFlag?: string): Promise<{ callId: string }>;
  analyzeChunk(callId: string, audioChunk: ArrayBuffer): Promise<InferenceResult>;
  getRisk(callId: string): Promise<InferenceResult>;
}

class BackendInferenceClient implements VoiceInferenceClient {
  async createCall(scenarioFlag?: string): Promise<{ callId: string }> {
    return api.createCall(scenarioFlag);
  }

  async analyzeChunk(callId: string, audioChunk: ArrayBuffer): Promise<InferenceResult> {
    const response: RiskResponse = await api.uploadChunk(callId, audioChunk);
    return {
      riskScore: response.riskScore,
      riskScoreSmoothed: response.riskScoreSmoothed,
      riskLevel: response.riskLevel,
      factors: response.factors,
      policyAction: response.policyAction,
      modelVersions: response.modelVersions,
      explanation: response.explanation,
    };
  }

  async getRisk(callId: string): Promise<InferenceResult> {
    const response: RiskResponse = await api.getRisk(callId);
    return {
      riskScore: response.riskScore,
      riskScoreSmoothed: response.riskScoreSmoothed,
      riskLevel: response.riskLevel,
      factors: response.factors,
      policyAction: response.policyAction,
      modelVersions: response.modelVersions,
      explanation: response.explanation,
    };
  }
}

export const inferenceClient: VoiceInferenceClient = new BackendInferenceClient();
