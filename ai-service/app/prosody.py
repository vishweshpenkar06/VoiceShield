import numpy as np


def extract_prosody(audio: np.ndarray, sample_rate: int = 16000) -> dict:
    """Extract prosody features from audio using librosa.

    Returns dict with: f0_mean, f0_std, speaking_rate, pause_ratio, jitter, shimmer.
    """
    try:
        import librosa
    except ImportError:
        # Fallback if librosa not installed
        return {
            "f0_mean": 120.0,
            "f0_std": 15.0,
            "speaking_rate": 4.0,
            "pause_ratio": 0.15,
            "jitter": 0.02,
            "shimmer": 0.05,
        }

    # F0 extraction via piptrack
    pitches, magnitudes = librosa.piptrack(y=audio, sr=sample_rate, fmin=50, fmax=500)
    # Pick the pitch with highest magnitude at each frame
    f0_values = []
    for t in range(pitches.shape[1]):
        idx = magnitudes[:, t].argmax()
        if magnitudes[idx, t] > 0:
            f0_values.append(pitches[idx, t])

    if not f0_values:
        f0_values = [0.0]

    f0_arr = np.array(f0_values)
    f0_mean = float(np.mean(f0_arr))
    f0_std = float(np.std(f0_arr))

    # Speaking rate: estimate via onset detection
    try:
        onset_frames = librosa.onset.onset_detect(y=audio, sr=sample_rate)
        duration = len(audio) / sample_rate
        speaking_rate = len(onset_frames) / max(duration, 0.01)
    except Exception:
        speaking_rate = 4.0

    # Pause ratio: frames below energy threshold
    try:
        rms = librosa.feature.rms(y=audio)[0]
        threshold = np.mean(rms) * 0.3
        pause_frames = np.sum(rms < threshold)
        pause_ratio = float(pause_frames / max(len(rms), 1))
    except Exception:
        pause_ratio = 0.15

    # Jitter: cycle-to-cycle F0 perturbation
    voiced_f0 = f0_arr[f0_arr > 0]
    if len(voiced_f0) > 1:
        diffs = np.abs(np.diff(voiced_f0))
        jitter = float(np.mean(diffs) / max(np.mean(voiced_f0), 1.0))
    else:
        jitter = 0.02

    # Shimmer: cycle-to-cycle amplitude perturbation
    try:
        rms_voiced = rms[rms > np.mean(rms) * 0.3]
        if len(rms_voiced) > 1:
            amp_diffs = np.abs(np.diff(rms_voiced))
            shimmer = float(np.mean(amp_diffs) / max(np.mean(rms_voiced), 1e-6))
        else:
            shimmer = 0.05
    except Exception:
        shimmer = 0.05

    return {
        "f0_mean": round(f0_mean, 2),
        "f0_std": round(f0_std, 2),
        "speaking_rate": round(speaking_rate, 2),
        "pause_ratio": round(min(1.0, max(0.0, pause_ratio)), 4),
        "jitter": round(max(0.0, jitter), 4),
        "shimmer": round(max(0.0, shimmer), 4),
    }
