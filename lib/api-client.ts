const API_BASE = process.env.NEXT_PUBLIC_API_URL || 'http://localhost:8080';

// Token stored in module scope (in-memory, not localStorage)
let authToken: string | null = null;

export function setAuthToken(token: string | null) {
  authToken = token;
}

export function getAuthToken(): string | null {
  return authToken;
}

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
  const headers: Record<string, string> = {
    ...options?.headers as Record<string, string>,
  };

  // Don't set Content-Type for FormData or octet-stream
  if (!(options?.body instanceof FormData) &&
      !headers['Content-Type'] &&
      !headers['content-type']) {
    headers['Content-Type'] = 'application/json';
  }

  // Attach auth token if available
  if (authToken) {
    headers['Authorization'] = `Bearer ${authToken}`;
  }

  const res = await fetch(url, {
    ...options,
    headers,
  });

  const body = await res.json();

  if (!res.ok) {
    const code = body?.error?.code || 'UNKNOWN_ERROR';
    const message = body?.error?.message || `HTTP ${res.status}`;

    // If 401, clear token
    if (res.status === 401) {
      authToken = null;
    }

    throw new ApiError(code, message);
  }

  return body as T;
}

export const api = {
  // Auth
  login: (email: string, password: string) =>
    request<{ token: string; refreshToken: string; user: { email: string; role: string } }>('/api/auth/login', {
      method: 'POST',
      body: JSON.stringify({ email, password }),
    }),

  refresh: (refreshToken: string) =>
    request<{ token: string }>('/api/auth/refresh', {
      method: 'POST',
      body: JSON.stringify({ refreshToken }),
    }),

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

  // Voice Profiles
  getVoiceProfiles: () =>
    request<VoiceProfileResponse[]>('/api/voice-profiles'),

  createVoiceProfile: (identityName: string, audio: File) => {
    const formData = new FormData();
    formData.append('identityName', identityName);
    formData.append('audio', audio);
    return request<VoiceProfileResponse>('/api/voice-profiles', {
      method: 'POST',
      body: formData,
    });
  },

  // Health
  getHealth: () => request<{ status: string; model_version: string }>('/health'),
  getAiHealth: () => request<AiHealthResponse>('/api/health/ai-service'),
  getModelVersions: () => request<ModelVersionResponse[]>('/api/health/models'),

  // Incidents
  getIncidents: (status?: string, severity?: string) => {
    const params = new URLSearchParams();
    if (status) params.set('status', status);
    if (severity) params.set('severity', severity);
    const qs = params.toString();
    return request<{ incidents: IncidentResponse[]; total: number }>(
      `/api/incidents${qs ? '?' + qs : ''}`
    );
  },
  getIncident: (id: string) =>
    request<IncidentDetailResponse>(`/api/incidents/${id}`),
  resolveIncident: (id: string, resolution: string) =>
    request<{ id: string; status: string; resolution: string }>(
      `/api/incidents/${id}/resolve`,
      { method: 'PUT', body: JSON.stringify({ resolution }) }
    ),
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

export interface VoiceProfileResponse {
  id: string;
  identityName: string;
  createdAt: string;
}

export interface AiHealthResponse {
  status: string;
  latencyMs: number;
  degraded: boolean;
}

export interface ModelVersionResponse {
  id: string;
  name: string;
  task: string;
  version: string;
  checkpointRef: string;
  evalMetrics: Record<string, unknown>;
  calibratedAt: string;
}

export interface IncidentResponse {
  id: string;
  callId: string;
  severity: string;
  status: string;
  reason: string;
  resolution: string | null;
  createdAt: string;
}

export interface IncidentDetailResponse extends IncidentResponse {
  riskSnapshot: {
    riskScore: number;
    riskScoreSmoothed: number;
    riskLevel: string;
    policyAction: string;
    degraded: boolean;
  };
  auditTrail: {
    id: string;
    action: string;
    resource: string;
    result: string;
    ts: string;
  }[];
}
