'use client'

import { useState } from 'react'
import { useRouter } from 'next/navigation'
import { useAuth } from '@/lib/auth-context'
import { Button } from '@/components/ui/button'
import { Badge } from '@/components/ui/badge'
import { ShieldCheck, Upload, Check, ArrowLeft } from 'lucide-react'

const API_BASE = process.env.NEXT_PUBLIC_API_URL || 'http://localhost:8080'

export default function EnrollPage() {
  const [identityName, setIdentityName] = useState('')
  const [audioFile, setAudioFile] = useState<File | null>(null)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [success, setSuccess] = useState(false)
  const { token, user } = useAuth()
  const router = useRouter()

  const handleEnroll = async (e: React.FormEvent) => {
    e.preventDefault()
    setError('')
    setSuccess(false)
    setLoading(true)

    try {
      if (!audioFile) {
        throw new Error('Please select an audio file')
      }

      const formData = new FormData()
      formData.append('identityName', identityName)
      formData.append('audio', audioFile)

      const res = await fetch(`${API_BASE}/api/voice-profiles`, {
        method: 'POST',
        headers: {
          'Authorization': `Bearer ${token}`,
        },
        body: formData,
      })

      if (!res.ok) {
        const body = await res.json()
        throw new Error(body?.error?.message || `HTTP ${res.status}`)
      }

      const data = await res.json()
      setSuccess(true)
      setIdentityName('')
      setAudioFile(null)
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Enrollment failed')
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="min-h-screen bg-[#080c14] p-6">
      <div className="max-w-2xl mx-auto">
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
            <h1 className="text-xl font-bold text-white">VOICE PROFILE ENROLLMENT</h1>
            <p className="text-xs text-slate-400">Enroll trusted voice identities for verification</p>
          </div>
        </div>

        {user && (
          <div className="mb-6 p-3 bg-[#1e293b] border border-[#26344a] rounded">
            <p className="text-xs text-slate-400">Logged in as</p>
            <p className="text-sm text-white">{user.email} ({user.role})</p>
          </div>
        )}

        <form onSubmit={handleEnroll} className="space-y-6">
          <div>
            <label className="block text-xs text-slate-400 mb-2">IDENTITY NAME</label>
            <input
              type="text"
              value={identityName}
              onChange={e => setIdentityName(e.target.value)}
              className="w-full px-4 py-3 bg-[#1e293b] border border-[#26344a] rounded text-white text-sm focus:outline-none focus:border-emerald-500"
              placeholder="e.g., John Smith, Authorized Caller"
              required
            />
          </div>

          <div>
            <label className="block text-xs text-slate-400 mb-2">AUDIO SAMPLE</label>
            <div className="border-2 border-dashed border-[#26344a] rounded-lg p-8 text-center hover:border-emerald-500 transition-colors">
              <Upload className="w-10 h-10 mx-auto text-slate-500 mb-3" />
              <p className="text-sm text-slate-400 mb-3">
                {audioFile ? audioFile.name : 'Click to select or drag audio file'}
              </p>
              <input
                type="file"
                accept="audio/*"
                onChange={e => setAudioFile(e.target.files?.[0] || null)}
                className="block w-full text-sm text-slate-400 file:mr-4 file:py-2 file:px-4 file:rounded file:border-0 file:text-sm file:font-semibold file:bg-emerald-600 file:text-white hover:file:bg-emerald-700"
                required
              />
              <p className="text-xs text-slate-500 mt-2">
                WAV, MP3, OGG supported. 10-30 seconds recommended.
              </p>
            </div>
          </div>

          {error && (
            <div className="p-3 bg-red-900/30 border border-red-700 rounded text-red-400 text-sm">
              {error}
            </div>
          )}

          {success && (
            <div className="p-3 bg-emerald-900/30 border border-emerald-700 rounded text-emerald-400 text-sm flex items-center gap-2">
              <Check className="w-4 h-4" />
              Voice profile enrolled successfully
            </div>
          )}

          <Button
            type="submit"
            className="w-full"
            disabled={loading}
          >
            {loading ? 'ENROLLING...' : 'ENROLL VOICE PROFILE'}
          </Button>
        </form>

        <div className="mt-6 p-3 bg-[#1e293b] rounded text-xs text-slate-400">
          <p className="font-medium text-slate-300 mb-1">What happens next:</p>
          <ul className="space-y-1">
            <li>• Audio is processed to extract a 192-dimensional embedding vector</li>
            <li>• The embedding is stored for future speaker verification</li>
            <li>• No raw audio is retained after processing</li>
          </ul>
        </div>
      </div>
    </div>
  )
}
