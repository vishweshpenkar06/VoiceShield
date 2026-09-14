'use client'

import { useState, useRef, useCallback, useEffect } from 'react'
import { useRouter } from 'next/navigation'
import { useAuth } from '@/lib/auth-context'
import { Button } from '@/components/ui/button'
import { Badge } from '@/components/ui/badge'
import { ArrowLeft, Check, Mic, Square } from 'lucide-react'

const API_BASE = process.env.NEXT_PUBLIC_API_URL || 'http://localhost:8080'

export default function EnrollPage() {
  const [identityName, setIdentityName] = useState('')
  const [audioFile, setAudioFile] = useState<File | null>(null)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [success, setSuccess] = useState(false)
  const [recording, setRecording] = useState(false)
  const [waveform, setWaveform] = useState<number[]>(Array(40).fill(4))
  const [audioPreview, setAudioPreview] = useState<string | null>(null)
  const { token, user } = useAuth()
  const router = useRouter()
  const mediaRecorderRef = useRef<MediaRecorder | null>(null)
  const analyserRef = useRef<AnalyserNode | null>(null)
  const animFrameRef = useRef<number>(0)
  const audioContextRef = useRef<AudioContext | null>(null)

  const startRecording = useCallback(async () => {
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true })
      const ctx = new AudioContext()
      audioContextRef.current = ctx
      const source = ctx.createMediaStreamSource(stream)
      const analyser = ctx.createAnalyser()
      analyser.fftSize = 128
      source.connect(analyser)
      analyserRef.current = analyser

      const recorder = new MediaRecorder(stream)
      const chunks: Blob[] = []
      recorder.ondataavailable = (e) => { if (e.data.size > 0) chunks.push(e.data) }
      recorder.onstop = () => {
        const blob = new Blob(chunks, { type: 'audio/webm' })
        setAudioFile(new File([blob], 'enrollment.webm', { type: 'audio/webm' }))
        setAudioPreview(URL.createObjectURL(blob))
        stream.getTracks().forEach(t => t.stop())
        ctx.close()
      }

      mediaRecorderRef.current = recorder
      recorder.start()
      setRecording(true)
      setSuccess(false)
      setError('')

      const updateWaveform = () => {
        const data = new Uint8Array(analyser.frequencyBinCount)
        analyser.getByteFrequencyData(data)
        const bars = Array(40).fill(0).map((_, i) => {
          const idx = Math.floor(i * data.length / 40)
          return Math.max(4, (data[idx] / 255) * 60)
        })
        setWaveform(bars)
        animFrameRef.current = requestAnimationFrame(updateWaveform)
      }
      updateWaveform()
    } catch (err) {
      setError('Microphone access denied or unavailable')
    }
  }, [])

  const stopRecording = useCallback(() => {
    if (mediaRecorderRef.current && mediaRecorderRef.current.state !== 'inactive') {
      mediaRecorderRef.current.stop()
    }
    if (animFrameRef.current) cancelAnimationFrame(animFrameRef.current)
    setRecording(false)
    setWaveform(Array(40).fill(4))
  }, [])

  useEffect(() => {
    return () => {
      if (animFrameRef.current) cancelAnimationFrame(animFrameRef.current)
      if (audioContextRef.current) audioContextRef.current.close()
    }
  }, [])

  const handleEnroll = async (e: React.FormEvent) => {
    e.preventDefault()
    setError('')
    setSuccess(false)
    setLoading(true)
    try {
      if (!audioFile) throw new Error('Please record or select an audio file')
      const formData = new FormData()
      formData.append('identityName', identityName)
      formData.append('audio', audioFile)
      const res = await fetch(`${API_BASE}/api/voice-profiles`, {
        method: 'POST',
        headers: { 'Authorization': `Bearer ${token}` },
        body: formData,
      })
      if (!res.ok) {
        const body = await res.json()
        throw new Error(body?.error?.message || `HTTP ${res.status}`)
      }
      setSuccess(true)
      setIdentityName('')
      setAudioFile(null)
      setAudioPreview(null)
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Enrollment failed')
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="enroll-page">
      <div className="enroll-card">
        <div style={{ display: 'flex', alignItems: 'center', gap: 10, marginBottom: 24 }}>
          <Button variant="ghost" size="sm" onClick={() => router.push('/')} style={{ color: 'var(--muted)' }}>
            <ArrowLeft className="w-4 h-4" />
          </Button>
          <div>
            <h1 className="t-title">VOICE ENROLLMENT</h1>
            <p className="t-micro" style={{ color: 'var(--muted)', marginTop: 2 }}>Enroll trusted voice identities for verification</p>
          </div>
        </div>

        {user && (
          <div style={{
            marginBottom: 20,
            padding: '10px 12px',
            background: 'var(--panel-2)',
            border: '1px solid var(--border)',
            borderRadius: 2,
          }}>
            <p className="t-micro" style={{ color: 'var(--muted-dim)' }}>LOGGED IN AS</p>
            <p className="t-data-sm">{user.email} ({user.role})</p>
          </div>
        )}

        <form onSubmit={handleEnroll} className="space-y-5">
          <div>
            <label className="t-micro" style={{ color: 'var(--muted)', display: 'block', marginBottom: 6 }}>IDENTITY NAME</label>
            <input
              type="text"
              value={identityName}
              onChange={e => setIdentityName(e.target.value)}
              className="login-input"
              placeholder="e.g. John Smith, Authorized Caller"
              required
            />
          </div>

          <div>
            <label className="t-micro" style={{ color: 'var(--muted)', display: 'block', marginBottom: 6 }}>AUDIO SAMPLE</label>

            {/* Waveform visualizer */}
            <div className="waveform-container">
              <div className="waveform-bars">
                {waveform.map((h, i) => (
                  <div
                    key={i}
                    className={`waveform-bar ${recording ? 'active' : ''}`}
                    style={{ height: `${h}px` }}
                  />
                ))}
              </div>
              {!recording && !audioFile && (
                <div style={{ position: 'absolute', textAlign: 'center' }}>
                  <Mic style={{ width: 24, height: 24, color: 'var(--muted-dim)', margin: '0 auto 8px' }} />
                  <p className="t-data-sm" style={{ color: 'var(--muted-dim)' }}>Click record to start</p>
                </div>
              )}
            </div>

            {/* Record / Stop buttons */}
            <div style={{ display: 'flex', gap: 8, marginTop: 10 }}>
              {!recording ? (
                <Button type="button" onClick={startRecording} variant="outline" style={{ flex: 1 }}>
                  <Mic data-icon="inline-start" /> RECORD
                </Button>
              ) : (
                <Button type="button" onClick={stopRecording} variant="destructive" style={{ flex: 1 }}>
                  <Square data-icon="inline-start" /> STOP
                </Button>
              )}
            </div>

            {/* File upload fallback */}
            <div style={{ marginTop: 10 }}>
              <p className="t-micro" style={{ color: 'var(--muted-dim)', marginBottom: 6 }}>OR UPLOAD FILE</p>
              <input
                type="file"
                accept="audio/*"
                onChange={e => {
                  const f = e.target.files?.[0] || null
                  setAudioFile(f)
                  if (f) setAudioPreview(URL.createObjectURL(f))
                }}
                style={{
                  width: '100%',
                  padding: '8px 12px',
                  background: 'var(--panel-2)',
                  border: '1px solid var(--border)',
                  borderRadius: 2,
                  color: 'var(--muted)',
                  font: '11px var(--font-mono)',
                }}
              />
            </div>

            {/* Audio preview */}
            {audioPreview && (
              <div style={{ marginTop: 10 }}>
                <audio controls src={audioPreview} style={{ width: '100%', height: 32 }} />
              </div>
            )}

            <p className="t-data-sm" style={{ color: 'var(--muted-dim)', marginTop: 8 }}>
              WAV, MP3, OGG, WebM supported. 10-30 seconds recommended.
            </p>
          </div>

          {error && (
            <div style={{
              padding: '10px 12px',
              background: 'var(--risk-critical-bg)',
              border: '1px solid rgba(239, 68, 68, 0.3)',
              borderRadius: 2,
              color: 'var(--crimson)',
              font: '12px var(--font-mono)',
            }}>
              {error}
            </div>
          )}

          {success && (
            <div style={{
              padding: '10px 12px',
              background: 'var(--risk-low-bg)',
              border: '1px solid rgba(34, 197, 94, 0.3)',
              borderRadius: 2,
              color: 'var(--risk-low)',
              font: '12px var(--font-mono)',
              display: 'flex',
              alignItems: 'center',
              gap: 8,
            }}>
              <Check className="w-4 h-4" />
              Voice profile enrolled successfully
            </div>
          )}

          <Button type="submit" className="w-full" disabled={loading}>
            {loading ? 'ENROLLING...' : 'ENROLL VOICE PROFILE'}
          </Button>
        </form>

        <div style={{
          marginTop: 20,
          padding: '12px',
          background: 'var(--panel-2)',
          border: '1px solid var(--border)',
          borderRadius: 2,
        }}>
          <p className="t-micro" style={{ color: 'var(--muted)', marginBottom: 6 }}>WHAT HAPPENS NEXT</p>
          <ul style={{ margin: 0, padding: 0, listStyle: 'none' }}>
            <li className="t-data-sm" style={{ color: 'var(--muted)', marginBottom: 4 }}>
              → Audio is processed to extract a 192-dimensional embedding vector
            </li>
            <li className="t-data-sm" style={{ color: 'var(--muted)', marginBottom: 4 }}>
              → The embedding is stored for future speaker verification
            </li>
            <li className="t-data-sm" style={{ color: 'var(--muted)' }}>
              → No raw audio is retained after processing
            </li>
          </ul>
        </div>
      </div>
    </div>
  )
}
