const API_BASE = process.env.NEXT_PUBLIC_API_URL || 'http://localhost:8080';

export class ApiError extends Error {
  code: string;
  constructor(code: string, message: string) {
    super(message);
    this.code = code;
    this.name = 'ApiError';
  }
}

async function request<T>(path: string, options?: RequestInit): Promise<T> {
  const url = `${API_BASE}${path}`;
  const res = await fetch(url, {
    ...options,
    headers: {
      'Content-Type': 'application/json',
      ...options?.headers,
    },
  });

  const body = await res.json();

  if (!res.ok) {
    const code = body?.error?.code || 'UNKNOWN_ERROR';
    const message = body?.error?.message || `HTTP ${res.status}`;
    throw new ApiError(code, message);
  }

  return body as T;
}

export const api = {
  // Calls
  createCall: (scenarioFlag?: string) =>
    request<{ callId: string }>('/api/calls', {
      method: 'POST',
      body: JSON.stringify({ scenarioFlag: scenarioFlag || 'STANDARD' }),
    }),

  uploadChunk: (callId: string, audioChunk: ArrayBuffer) =>
    request<RiskResponse>(`/api/calls/${callId}/chunks`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/octet-stream' },
      body: audioChunk,
    }),

  getRisk: (callId: string) =>
    request<RiskResponse>(`/api/calls/${callId}/risk`),

  // Policies
  getPolicy: () => request<PolicyResponse>('/api/policies'),
  updatePolicy: (data: { weights: Record<string, number>; thresholds: Record<string, number> }) =>
    request<PolicyResponse>('/api/policies', {
      method: 'PUT',
      body: JSON.stringify(data),
    }),

  // Health
  getHealth: () => request<{ status: string; model_version: string }>('/api/health'),
};

export interface RiskResponse {
  callId: string;
  timestamp: string;
  riskScore: number;
  riskScoreSmoothed: number;
  riskLevel: string;
  factors: {
    synthetic: { score: number; weight: number };
    identityMismatch: { score: number; weight: number };
    replay: { score: number; weight: number };
    socialEngineering: { score: number; weight: number; tags: string[] };
    context: { score: number; weight: number; reasons: string[] };
  };
  policyAction: string;
  modelVersions: {
    antiSpoof: string;
    speakerVerify: string;
    stt: string;
  };
  explanation?: string;
}

export interface PolicyResponse {
  id: string;
  version: number;
  weights: Record<string, number>;
  thresholds: Record<string, number>;
  isActive: boolean;
}
