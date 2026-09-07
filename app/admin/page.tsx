'use client'

import { useState, useEffect } from 'react'
import { useRouter } from 'next/navigation'
import { useAuth } from '@/lib/auth-context'
import { Button } from '@/components/ui/button'
import { Badge } from '@/components/ui/badge'
import { ShieldCheck, ArrowLeft, Save, RefreshCw } from 'lucide-react'

const API_BASE = process.env.NEXT_PUBLIC_API_URL || 'http://localhost:8080'

interface PolicyData {
  id: string
  version: number
  weights: Record<string, number>
  thresholds: Record<string, number>
  isActive: boolean
}

const WEIGHT_KEYS = [
  { key: 'synthetic', label: 'Synthetic Detection', description: 'Weight for AI-generated voice detection' },
  { key: 'identity', label: 'Identity Mismatch', description: 'Weight for voice impersonation detection' },
  { key: 'replay', label: 'Replay Detection', description: 'Weight for recording replay detection' },
  { key: 'intent', label: 'Social Engineering', description: 'Weight for social engineering intent' },
  { key: 'context', label: 'Context Analysis', description: 'Weight for contextual risk factors' },
]

const THRESHOLD_KEYS = [
  { key: 'monitor', label: 'MONITOR', color: 'bg-blue-500', description: 'Score above this triggers monitoring' },
  { key: 'warn', label: 'WARN', color: 'bg-yellow-500', description: 'Score above this triggers warning' },
  { key: 'verify', label: 'VERIFY', color: 'bg-orange-500', description: 'Score above this triggers verification' },
  { key: 'block', label: 'BLOCK', color: 'bg-red-500', description: 'Score above this triggers blocking' },
]

export default function AdminPage() {
  const [policy, setPolicy] = useState<PolicyData | null>(null)
  const [weights, setWeights] = useState<Record<string, number>>({})
  const [thresholds, setThresholds] = useState<Record<string, number>>({})
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const [success, setSuccess] = useState('')
  const { token, user } = useAuth()
  const router = useRouter()

  const fetchPolicy = async () => {
    setLoading(true)
    setError('')
    try {
      const res = await fetch(`${API_BASE}/api/policies`, {
        headers: { 'Authorization': `Bearer ${token}` },
      })
      if (!res.ok) throw new Error('Failed to fetch policy')
      const data = await res.json()
      setPolicy(data)
      setWeights(data.weights)
      setThresholds(data.thresholds)
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load policy')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    if (token) fetchPolicy()
  }, [token])

  const handleSave = async () => {
    setSaving(true)
    setError('')
    setSuccess('')
    try {
      const res = await fetch(`${API_BASE}/api/policies`, {
        method: 'PUT',
        headers: {
          'Authorization': `Bearer ${token}`,
          'Content-Type': 'application/json',
        },
        body: JSON.stringify({ weights, thresholds }),
      })
      if (!res.ok) {
        const body = await res.json()
        throw new Error(body?.error?.message || 'Failed to save policy')
      }
      const data = await res.json()
      setPolicy(data)
      setSuccess('Policy saved successfully')
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to save')
    } finally {
      setSaving(false)
    }
  }

  const updateWeight = (key: string, value: number) => {
    setWeights(prev => ({ ...prev, [key]: Math.round(value * 100) / 100 }))
  }

  const updateThreshold = (key: string, value: number) => {
    setThresholds(prev => ({ ...prev, [key]: value }))
  }

  if (loading) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-[#080c14]">
        <div className="text-slate-400">Loading policy...</div>
      </div>
    )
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
            <h1 className="text-xl font-bold text-white">POLICY CONFIGURATION</h1>
            <p className="text-xs text-slate-400">Adjust risk fusion weights and decision thresholds</p>
          </div>
          {user?.role === 'ADMIN' && <Badge className="ml-auto">ADMIN</Badge>}
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
          {/* Weights Panel */}
          <div className="bg-[#0f172a] border border-[#26344a] rounded-lg p-6">
            <div className="flex items-center justify-between mb-6">
              <div>
                <h2 className="text-lg font-bold text-white">Risk Fusion Weights</h2>
                <p className="text-xs text-slate-400">Must sum to 1.0</p>
              </div>
              <Badge variant="outline">
                Sum: {(Object.values(weights).reduce((a, b) => a + b, 0) * 100).toFixed(0)}%
              </Badge>
            </div>

            <div className="space-y-4">
              {WEIGHT_KEYS.map(({ key, label, description }) => (
                <div key={key}>
                  <div className="flex items-center justify-between mb-1">
                    <label className="text-sm text-slate-300">{label}</label>
                    <span className="text-sm text-white font-mono">
                      {((weights[key] || 0) * 100).toFixed(0)}%
                    </span>
                  </div>
                  <input
                    type="range"
                    min="0"
                    max="1"
                    step="0.01"
                    value={weights[key] || 0}
                    onChange={e => updateWeight(key, parseFloat(e.target.value))}
                    className="w-full h-2 bg-[#1e293b] rounded-lg appearance-none cursor-pointer accent-emerald-500"
                  />
                  <p className="text-xs text-slate-500 mt-1">{description}</p>
                </div>
              ))}
            </div>
          </div>

          {/* Thresholds Panel */}
          <div className="bg-[#0f172a] border border-[#26344a] rounded-lg p-6">
            <div className="flex items-center justify-between mb-6">
              <div>
                <h2 className="text-lg font-bold text-white">Decision Thresholds</h2>
                <p className="text-xs text-slate-400">Risk score boundaries</p>
              </div>
            </div>

            <div className="space-y-4">
              {THRESHOLD_KEYS.map(({ key, label, color, description }) => (
                <div key={key}>
                  <div className="flex items-center justify-between mb-1">
                    <label className="text-sm text-slate-300 flex items-center gap-2">
                      <span className={`w-3 h-3 rounded-full ${color}`} />
                      {label}
                    </label>
                    <span className="text-sm text-white font-mono">
                      ≥ {thresholds[key] || 0}
                    </span>
                  </div>
                  <input
                    type="range"
                    min="0"
                    max="100"
                    step="1"
                    value={thresholds[key] || 0}
                    onChange={e => updateThreshold(key, parseInt(e.target.value))}
                    className="w-full h-2 bg-[#1e293b] rounded-lg appearance-none cursor-pointer accent-emerald-500"
                  />
                  <p className="text-xs text-slate-500 mt-1">{description}</p>
                </div>
              ))}
            </div>
          </div>
        </div>

        {/* Policy Info */}
        <div className="mt-6 bg-[#1e293b] border border-[#26344a] rounded-lg p-4">
          <div className="flex items-center justify-between">
            <div>
              <p className="text-sm text-slate-400">
                Policy ID: <span className="text-white font-mono">{policy?.id?.slice(0, 8) || 'N/A'}</span>
              </p>
              <p className="text-sm text-slate-400">
                Version: <span className="text-white">{policy?.version || 'N/A'}</span>
              </p>
            </div>
            <Badge className={policy?.isActive ? 'bg-emerald-500' : 'bg-slate-500'}>
              {policy?.isActive ? 'ACTIVE' : 'INACTIVE'}
            </Badge>
          </div>
        </div>

        {/* Actions */}
        <div className="mt-6 flex gap-3">
          <Button
            variant="outline"
            onClick={fetchPolicy}
            disabled={loading}
            className="flex items-center gap-2"
          >
            <RefreshCw className="w-4 h-4" />
            Reload
          </Button>
          <Button
            onClick={handleSave}
            disabled={saving || user?.role !== 'ADMIN'}
            className="flex items-center gap-2"
          >
            <Save className="w-4 h-4" />
            {saving ? 'SAVING...' : 'SAVE POLICY'}
          </Button>
        </div>

        {error && (
          <div className="mt-4 p-3 bg-red-900/30 border border-red-700 rounded text-red-400 text-sm">
            {error}
          </div>
        )}

        {success && (
          <div className="mt-4 p-3 bg-emerald-900/30 border border-emerald-700 rounded text-emerald-400 text-sm">
            {success}
          </div>
        )}
      </div>
    </div>
  )
}
