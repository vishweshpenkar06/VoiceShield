'use client'

import { useState, useEffect } from 'react'
import { useRouter } from 'next/navigation'
import { useAuth } from '@/lib/auth-context'
import { Button } from '@/components/ui/button'
import { Badge } from '@/components/ui/badge'
import { ShieldCheck, ArrowLeft, RefreshCw, Activity, Server, Brain } from 'lucide-react'

const API_BASE = process.env.NEXT_PUBLIC_API_URL || 'http://localhost:8080'
const AI_BASE = process.env.NEXT_PUBLIC_AI_URL || 'http://localhost:8000'

interface HealthStatus {
  status: string
  timestamp: string
  version: string
}

interface AiHealthStatus {
  status: string
  model_version: string
  models_loaded: {
    anti_spoof: boolean
    speaker_verify: boolean
  }
  latency_ms: number
}

interface ModelVersion {
  id: string
  name: string
  task: string
  version: string
  calibrated_at: string
}

export default function HealthPage() {
  const [backendHealth, setBackendHealth] = useState<HealthStatus | null>(null)
  const [aiHealth, setAiHealth] = useState<AiHealthStatus | null>(null)
  const [modelVersions, setModelVersions] = useState<ModelVersion[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const { token } = useAuth()
  const router = useRouter()

  const fetchHealth = async () => {
    setLoading(true)
    setError('')
    try {
      const [backendRes, aiRes] = await Promise.allSettled([
        fetch(`${API_BASE}/health`, {
          headers: { 'Authorization': `Bearer ${token}` },
        }),
        fetch(`${AI_BASE}/health`),
      ])

      if (backendRes.status === 'fulfilled' && backendRes.value.ok) {
        const data = await backendRes.value.json()
        setBackendHealth({
          status: data.status || 'UP',
          timestamp: new Date().toISOString(),
          version: '1.0.0',
        })
      }

      if (aiRes.status === 'fulfilled' && aiRes.value.ok) {
        const data = await aiRes.value.json()
        setAiHealth(data)
      }

      // Try to fetch model versions from backend
      try {
        const modelsRes = await fetch(`${API_BASE}/api/health/models`, {
          headers: { 'Authorization': `Bearer ${token}` },
        })
        if (modelsRes.ok) {
          const models = await modelsRes.json()
          setModelVersions(models)
        }
      } catch {
        // Models endpoint may not exist yet
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Health check failed')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    if (token) fetchHealth()
  }, [token])

  const getStatusColor = (status: string) => {
    switch (status?.toUpperCase()) {
      case 'UP': return 'bg-emerald-500'
      case 'DEGRADED': return 'bg-yellow-500'
      case 'DOWN': return 'bg-red-500'
      default: return 'bg-slate-500'
    }
  }

  return (
    <div className="min-h-screen bg-[#080c14] p-6">
      <div className="max-w-4xl mx-auto">
        <div className="flex items-center gap-3 mb-8">
          <Button
            variant="ghost"
            size="sm"
            onClick={() => router.push('/')}
            className="text-slate-400 hover:text-white"
          >
            <ArrowLeft className="w-4 h-4" />
          </Button>
          <ShieldCheck className="w-8 h-8 text-emerald-500" />
          <div>
            <h1 className="text-xl font-bold text-white">SYSTEM HEALTH</h1>
            <p className="text-xs text-slate-400">Service status and model information</p>
          </div>
        </div>

        {loading ? (
          <div className="text-center py-12 text-slate-400">Checking services...</div>
        ) : error ? (
          <div className="p-4 bg-red-900/30 border border-red-700 rounded text-red-400">
            {error}
          </div>
        ) : (
          <div className="space-y-6">
            {/* Service Status Cards */}
            <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
              {/* Backend */}
              <div className="bg-[#0f172a] border border-[#26344a] rounded-lg p-6">
                <div className="flex items-center gap-3 mb-4">
                  <Server className="w-6 h-6 text-slate-400" />
                  <div>
                    <h2 className="font-bold text-white">Backend API</h2>
                    <p className="text-xs text-slate-400">Spring Boot (Java 21)</p>
                  </div>
                </div>
                <div className="flex items-center gap-2">
                  <span className={`w-3 h-3 rounded-full ${getStatusColor(backendHealth?.status || '')}`} />
                  <span className="text-white">{backendHealth?.status || 'UNKNOWN'}</span>
                </div>
                <p className="text-xs text-slate-500 mt-2">
                  {backendHealth?.timestamp ? new Date(backendHealth.timestamp).toLocaleString() : 'N/A'}
                </p>
              </div>

              {/* AI Service */}
              <div className="bg-[#0f172a] border border-[#26344a] rounded-lg p-6">
                <div className="flex items-center gap-3 mb-4">
                  <Brain className="w-6 h-6 text-slate-400" />
                  <div>
                    <h2 className="font-bold text-white">AI Service</h2>
                    <p className="text-xs text-slate-400">FastAPI (Python 3.11)</p>
                  </div>
                </div>
                <div className="flex items-center gap-2">
                  <span className={`w-3 h-3 rounded-full ${getStatusColor(aiHealth?.status || '')}`} />
                  <span className="text-white">{aiHealth?.status || 'UNKNOWN'}</span>
                </div>
                {aiHealth?.latency_ms !== undefined && (
                  <p className="text-xs text-slate-500 mt-2">
                    Latency: {aiHealth.latency_ms}ms
                  </p>
                )}
              </div>
            </div>

            {/* Model Status */}
            {aiHealth?.models_loaded && (
              <div className="bg-[#0f172a] border border-[#26344a] rounded-lg p-6">
                <h3 className="font-bold text-white mb-4">Loaded Models</h3>
                <div className="grid grid-cols-2 gap-4">
                  <div className="flex items-center gap-3">
                    <Activity className="w-5 h-5 text-slate-400" />
                    <div>
                      <p className="text-sm text-white">Anti-Spoof</p>
                      <Badge className={aiHealth.models_loaded.anti_spoof ? 'bg-emerald-500' : 'bg-slate-500'}>
                        {aiHealth.models_loaded.anti_spoof ? 'LOADED' : 'NOT LOADED'}
                      </Badge>
                    </div>
                  </div>
                  <div className="flex items-center gap-3">
                    <Activity className="w-5 h-5 text-slate-400" />
                    <div>
                      <p className="text-sm text-white">Speaker Verify</p>
                      <Badge className={aiHealth.models_loaded.speaker_verify ? 'bg-emerald-500' : 'bg-slate-500'}>
                        {aiHealth.models_loaded.speaker_verify ? 'LOADED' : 'NOT LOADED'}
                      </Badge>
                    </div>
                  </div>
                </div>
              </div>
            )}

            {/* Model Versions */}
            {modelVersions.length > 0 && (
              <div className="bg-[#0f172a] border border-[#26344a] rounded-lg p-6">
                <h3 className="font-bold text-white mb-4">Model Versions</h3>
                <div className="space-y-3">
                  {modelVersions.map(model => (
                    <div key={model.id} className="flex items-center justify-between p-3 bg-[#1e293b] rounded">
                      <div>
                        <p className="text-sm text-white">{model.name}</p>
                        <p className="text-xs text-slate-400">{model.task}</p>
                      </div>
                      <div className="text-right">
                        <Badge variant="outline">{model.version}</Badge>
                        <p className="text-xs text-slate-500 mt-1">
                          {model.calibrated_at ? new Date(model.calibrated_at).toLocaleDateString() : 'N/A'}
                        </p>
                      </div>
                    </div>
                  ))}
                </div>
              </div>
            )}

            {/* Refresh Button */}
            <div className="flex justify-center">
              <Button
                variant="outline"
                onClick={fetchHealth}
                disabled={loading}
                className="flex items-center gap-2"
              >
                <RefreshCw className="w-4 h-4" />
                Refresh
              </Button>
            </div>
          </div>
        )}
      </div>
    </div>
  )
}
