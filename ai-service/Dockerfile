FROM python:3.11-slim

WORKDIR /app

# Install system dependencies for audio processing
RUN apt-get update && apt-get install -y --no-install-recommends \
    libsndfile1 \
    ffmpeg \
    curl \
    && rm -rf /var/lib/apt/lists/*

COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

# Pre-download Silero VAD model (cached layer)
RUN python -c "import torch; torch.hub.load('snakers4/silero-vad', 'silero_vad', force_reload=True)" || true

# Pre-download AASIST-L anti-spoof checkpoint from HuggingFace
RUN mkdir -p /app/checkpoints/aasist && \
    python -c " \
from huggingface_hub import hf_hub_download; \
hf_hub_download( \
    repo_id='SpeechAntiSpoofingBenchmarks/AASIST-L', \
    filename='AASIST-L.pth', \
    local_dir='/app/checkpoints/aasist' \
); \
print('AASIST-L checkpoint downloaded successfully') \
"

# Pre-download ECAPA-TDNN speaker verification model from SpeechBrain
RUN mkdir -p /app/checkpoints/ecapa-voxceleb && \
    python -c " \
from speechbrain.pretrained import EncoderClassifier; \
model = EncoderClassifier.from_hparams( \
    source='speechbrain/spkrec-ecapa-voxceleb', \
    savedir='/app/checkpoints/ecapa-voxceleb', \
    run_opts={'device': 'cpu'} \
); \
print('ECAPA-TDNN model downloaded successfully') \
"

COPY app/ ./app/

EXPOSE 8001

CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8001"]
