import asyncio
import hashlib
import gc
import subprocess
import tempfile
import io
import os
import socket
import time
from pathlib import Path
from typing import Any, Optional

import numpy as np
import soundfile as sf
import torch
import uvicorn
from fastapi import FastAPI, HTTPException
from fastapi.responses import Response
from huggingface_hub import snapshot_download
from pydantic import BaseModel

try:
    from faster_qwen3_tts import FasterQwen3TTS
    HAS_FASTER_QWEN = True
except ImportError:
    FasterQwen3TTS = None
    HAS_FASTER_QWEN = False

from qwen_tts import Qwen3TTSModel

MODEL_06B = "Qwen/Qwen3-TTS-12Hz-0.6B-CustomVoice"
MODEL_17B = "Qwen/Qwen3-TTS-12Hz-1.7B-CustomVoice"

EMOTION_DIRECTIONS = {
    "차분": "차분하고 안정적인 어조로 자연스럽게 말해줘.",
    "능청": "능청스럽고 장난기 넘치며 여유롭게 비웃듯 말해줘.",
    "분노": "강하게 분노하고 격앙된 목소리로 힘차게 외치듯 말해줘.",
    "냉정": "감정 기복 없이 차갑고 건조하며 짧고 단호하게 말해줘.",
    "당황": "당황하고 어이없어하며 말투가 살짝 다급하게 말해줘.",
    "호쾌": "시원시원하고 기운 넘치며 호탕한 청년 톤으로 말해줘.",
    "슬픔": "낮고 가라앉은 목소리로 애절하고 먹먹한 슬픔을 담아 말해줘.",
    "긴박": "위급하고 긴장감이 가득한 빠른 호흡으로 급박하게 말해줘.",
    "온화": "따뜻하고 인자하며 여유롭고 부드러운 어조로 말해줘.",
    "속삭임": "아주 낮고 은밀하게 속삭이듯 작은 목소리로 말해줘.",
}

CHARACTER_SPEAKER_MAP = {
    "나레이터": "Ryan",
    "청명": "Dylan",
    "백천": "Aiden",
    "유이설": "Sohee",
    "윤종": "Eric",
    "조걸": "Dylan",
    "현종": "Uncle_Fu",
    "현영": "Uncle_Fu",
    "현상": "Uncle_Fu",
    "당소소": "Vivian",
    "혜연": "Aiden",
    "당군악": "Uncle_Fu",
    "임소병": "Eric",
    "장일소": "Ryan",
    "백상": "Aiden",
    "남자 단역": "Eric",
    "여자 단역": "Serena",
    "노인 단역": "Uncle_Fu",
}


class TtsRequest(BaseModel):
    text: str
    speaker: str = "나레이터"
    gender: str = "UNKNOWN"
    age_group: str = "ADULT"
    emotion: str = "차분"
    acting_prompt: str = ""
    segment_type: str = "DIALOGUE"
    seed: int = 100001
    speed: float = 1.0
    force_regenerate: bool = False


class OpenAiSpeechRequest(BaseModel):
    model: str = "qwen3-tts"
    input: str
    voice: str = "Ryan"
    instructions: str = ""
    response_format: str = "wav"


app = FastAPI(title="Mount Hua TTS · Fish S2 Pro / Qwen3")

_model: Any = None
_using_faster_backend: bool = False
_loaded_model_id: str = ""
_supported_speakers: list[str] = []
_gpu_lock = asyncio.Lock()
_cache_dir = Path(__file__).parent / "cache"
_cache_dir.mkdir(parents=True, exist_ok=True)


def pick_model_id() -> str:
    requested = os.environ.get("QWEN_TTS_MODEL", "auto").strip()
    if requested.lower() == "0.6b":
        return MODEL_06B
    if requested.lower() == "1.7b":
        return MODEL_17B
    if requested.lower() != "auto" and "/" in requested:
        return requested

    if torch.cuda.is_available():
        free_bytes, total_bytes = torch.cuda.mem_get_info()
        free_gb = free_bytes / (1024 ** 3)
        print(f"[GPU] {torch.cuda.get_device_name(0)} | Free VRAM: {free_gb:.2f} GB / {total_bytes / (1024 ** 3):.2f} GB")
        if free_gb >= 5.2:
            return MODEL_17B
        print("[GPU] Free VRAM < 5.2 GB -> auto-selecting Qwen3-TTS 0.6B-CustomVoice for smooth operation.")
        return MODEL_06B
    return MODEL_06B


def load_model() -> Any:
    global _model, _using_faster_backend, _loaded_model_id, _supported_speakers
    if _model is not None:
        return _model

    if torch.cuda.is_available():
        torch.set_float32_matmul_precision("high")

    model_id = pick_model_id()
    device = "cuda" if torch.cuda.is_available() else "cpu"
    dtype = torch.bfloat16 if (device == "cuda" and torch.cuda.is_bf16_supported()) else torch.float32
    print(f"[Server] Loading {model_id} on {device} (dtype={dtype}, faster_cuda_graphs={HAS_FASTER_QWEN and device == 'cuda'})...")
    t0 = time.time()

    os.environ.setdefault("HF_HUB_DISABLE_SYMLINKS_WARNING", "1")
    local_dir = Path(__file__).parent / "models" / model_id.split("/")[-1]
    local_dir.mkdir(parents=True, exist_ok=True)
    local_snapshot = snapshot_download(
        repo_id=model_id,
        local_dir=str(local_dir),
        token=os.environ.get("HF_TOKEN") or False,
        max_workers=4,
    )

    if HAS_FASTER_QWEN and device == "cuda" and os.environ.get("DISABLE_FASTER_QWEN", "") != "1":
        _model = FasterQwen3TTS.from_pretrained(local_snapshot, device="cuda", dtype=dtype)
        _using_faster_backend = True
        try:
            _supported_speakers = list(_model.model.get_supported_speakers())
        except Exception:
            _supported_speakers = ["sohee", "ryan", "aiden", "vivian", "serena", "uncle_fu", "dylan", "eric", "ono_anna"]

        # Capture CUDA Graphs once at startup so the first real request is already blazing fast
        print("[Server] Warming up & capturing CUDA graphs (one-time ~4s)...")
        _model.generate_custom_voice(
            text="화산낭독 서버 준비 완료.",
            speaker=_supported_speakers[0] if _supported_speakers else "ryan",
            language="Korean",
            instruct=None,
            temperature=0.25,
            top_p=0.7,
            top_k=15,
        )
    else:
        load_kwargs = {"device_map": "cuda:0" if device == "cuda" else "cpu", "dtype": dtype}
        if device == "cuda":
            load_kwargs["attn_implementation"] = "sdpa"
        _model = Qwen3TTSModel.from_pretrained(local_snapshot, **load_kwargs)
        _using_faster_backend = False
        try:
            _supported_speakers = list(_model.get_supported_speakers())
        except Exception:
            _supported_speakers = ["sohee", "ryan", "aiden", "vivian", "serena", "uncle_fu", "dylan", "eric", "ono_anna"]

    _loaded_model_id = model_id
    backend_tag = "FasterQwen3TTS (CUDA Graphs)" if _using_faster_backend else "Qwen3TTS (Eager)"
    print(f"[Server] Ready in {time.time() - t0:.1f}s! Backend: {backend_tag} | Speakers: {_supported_speakers}")
    return _model


def resolve_speaker(name: str, gender: str, age_group: str, seed: int) -> str:
    available = _supported_speakers or ["sohee", "ryan", "aiden", "vivian", "serena", "uncle_fu", "dylan", "eric", "ono_anna"]
    avail_lower = {s.lower(): s for s in available}

    if name.lower() in avail_lower:
        return avail_lower[name.lower()]

    preferred = CHARACTER_SPEAKER_MAP.get(name)
    if preferred and preferred.lower() in avail_lower:
        return avail_lower[preferred.lower()]

    female_pool = [s for s in ["Sohee", "Vivian", "Serena", "Ono_Anna"] if s.lower() in avail_lower]
    elder_pool = [s for s in ["Uncle_Fu", "Ryan"] if s.lower() in avail_lower]
    male_pool = [s for s in ["Ryan", "Aiden", "Dylan", "Eric", "Uncle_Fu"] if s.lower() in avail_lower]

    g = gender.upper()
    a = age_group.upper()
    if g == "FEMALE" and female_pool:
        return avail_lower[female_pool[abs(seed) % len(female_pool)].lower()]
    if a == "ELDER" and elder_pool:
        return avail_lower[elder_pool[abs(seed) % len(elder_pool)].lower()]
    if male_pool:
        return avail_lower[male_pool[abs(seed) % len(male_pool)].lower()]
    return available[0]


def is_narration_request(speaker_name: str, segment_type: str) -> bool:
    return speaker_name.strip() == "나레이터" or segment_type.upper() == "NARRATION"


def build_instruct(req: TtsRequest) -> Optional[str]:
    if is_narration_request(req.speaker, req.segment_type):
        return (
            "한국어 오디오북을 읽는 차분한 전문 성우처럼 낭독해 줘. "
            "낮고 따뜻한 음색과 일정한 속도를 유지하고, 의미 단위로 자연스럽게 쉬어 줘. "
            "받침과 문장 끝은 또렷하게 발음하고 과장된 억양은 피해 줘."
        )

    emotion_key = req.emotion.strip()
    emotion_cue = EMOTION_DIRECTIONS.get(emotion_key)
    if not emotion_cue:
        emotion_cue = f"{emotion_key} 감정을 담아 한국어로 자연스럽게 말해줘." if emotion_key else EMOTION_DIRECTIONS["차분"]

    parts = []
    if req.acting_prompt.strip():
        parts.append(req.acting_prompt.strip())
    parts.append(emotion_cue)
    if req.segment_type.upper() == "THOUGHT":
        parts.append("속마음 독백이므로 낮고 은밀하게 혼잣말하듯 발화해줘.")
    return " ".join(parts)


def wav_bytes_from_array(audio: np.ndarray, sample_rate: int) -> bytes:
    # One gain per utterance preserves the dynamics within each line.
    audio = np.asarray(audio, dtype=np.float32).reshape(-1).copy()
    if not audio.size or not np.isfinite(audio).all():
        raise ValueError("Invalid TTS waveform")
    peak = float(np.max(np.abs(audio)))
    if peak < 1e-5:
        raise ValueError("Silent TTS waveform")
    frame = max(1, sample_rate // 50)
    padded = np.pad(audio, (0, -audio.size % frame))
    power = np.mean(padded.reshape(-1, frame) ** 2, axis=1)
    active = power[power >= power.max() * 0.001]
    rms = float(np.sqrt(active.mean()))
    # Target -20 dBFS, limit boosts to 6 dB and leave 1 dB peak headroom.
    gain = min(2.0, max(0.5, 0.1 / rms), 0.89 / peak)
    audio *= gain
    fade = min(sample_rate // 200, audio.size // 2)
    if fade:
        ramp = np.linspace(0, 1, fade, dtype=np.float32)
        audio[:fade] *= ramp
        audio[-fade:] *= ramp[::-1]
    buf = io.BytesIO()
    sf.write(buf, audio, sample_rate, format="WAV", subtype="PCM_16")
    return buf.getvalue()


def synthesize_sync(
    text: str,
    speaker: str,
    instruct: Optional[str],
    seed: int,
    locked_narrator: bool = False,
) -> bytes:
    model = load_model()
    torch.manual_seed(seed)
    if torch.cuda.is_available():
        torch.cuda.manual_seed_all(seed)

    if _using_faster_backend:
        if locked_narrator:
            gen_kwargs = {
                "do_sample": True,
                "temperature": 0.2,
                "top_p": 0.65,
                "top_k": 15,
                "repetition_penalty": 1.08,
            }
        else:
            gen_kwargs = {
                "do_sample": True,
                "temperature": 0.55,
                "top_p": 0.85,
                "top_k": 30,
                "repetition_penalty": 1.05,
            }
        wavs, sr = model.generate_custom_voice(
            text=text,
            speaker=speaker,
            language="Korean",
            instruct=instruct,
            **gen_kwargs,
        )
    else:
        if locked_narrator:
            gen_kwargs = {
                "do_sample": True,
                "temperature": 0.2,
                "top_p": 0.65,
                "top_k": 15,
                "repetition_penalty": 1.08,
                "subtalker_dosample": False,
            }
        else:
            gen_kwargs = {
                "do_sample": True,
                "temperature": 0.55,
                "top_p": 0.85,
                "top_k": 30,
                "repetition_penalty": 1.05,
                "subtalker_dosample": True,
                "subtalker_temperature": 0.45,
                "subtalker_top_p": 0.8,
            }
        with torch.inference_mode():
            wavs, sr = model.generate_custom_voice(
                text=text,
                language="Korean",
                speaker=speaker,
                instruct=instruct,
                **gen_kwargs,
            )

    audio = np.asarray(wavs[0], dtype=np.float32)
    return wav_bytes_from_array(audio, int(sr))


ROOT = Path(__file__).resolve().parent
FISH = ROOT / "models" / "fish"
CLI = FISH / "bin" / "audiocpp_cli.exe"
WEIGHTS = FISH / "fish.gguf"
REFERENCE = "고요한 산길을 따라 한참을 걸었다. 바람에 실려 온 매화 향기가 어쩐지 낯익었다."
TAGS = {
    "능청": "[chuckles]", "분노": "[angry]", "냉정": "[cold tone]",
    "당황": "[surprised]", "호쾌": "[laughing]", "슬픔": "[sad]",
    "긴박": "[urgent]", "온화": "[gentle]", "속삭임": "[whisper]",
}


def fish_ready():
    return (torch.cuda.is_available() and CLI.is_file() and WEIGHTS.is_file()
            and (ROOT / "voices" / "ryan.wav").is_file())


def fish_line(req):
    narration = is_narration_request(req.speaker, req.segment_type)
    voice = "ryan" if narration else resolve_speaker(
        req.speaker, req.gender, req.age_group, req.seed).lower()
    tag = TAGS.get(req.emotion.strip(), "")
    if req.segment_type.upper() == "THOUGHT":
        tag = "[whisper]"
    text = req.text.strip().replace("[", "(").replace("]", ")")
    return voice, text if narration or not tag else f"{tag} {text}"


def render_fish(voice, text, seed):
    global _model, _loaded_model_id
    # The separate CUDA process needs the VRAM occupied by Qwen's graphs.
    if _model is not None:
        _model = None
        _loaded_model_id = ""
        gc.collect()
        torch.cuda.empty_cache()
    env = os.environ.copy()
    env["PATH"] = str(Path(torch.__file__).parent / "lib") + os.pathsep + env["PATH"]
    with tempfile.TemporaryDirectory(dir=_cache_dir) as tmp:
        output = Path(tmp) / "speech.wav"
        command = [str(CLI), "--task", "tts", "--family", "fish_audio",
                   "--model", str(WEIGHTS), "--backend", "cuda", "--seed", str(seed),
                   "--text", text, "--out", str(output), "--voice-ref",
                   str(ROOT / "voices" / f"{voice}.wav"), "--reference-text", REFERENCE]
        result = subprocess.run(command, cwd=FISH, env=env, capture_output=True,
                                timeout=180, creationflags=subprocess.CREATE_NO_WINDOW)
        if result.returncode or not output.is_file():
            print(result.stderr[-1200:].decode(errors="replace"))
            raise HTTPException(503, f"Fish 합성 실패 ({result.returncode}). CUDA 및 설치 상태를 확인하세요.")
        audio, rate = sf.read(output, dtype="float32")
        return wav_bytes_from_array(audio, rate)


@app.post("/v1/tts/fish")
async def fish_endpoint(req: TtsRequest):
    if not req.text.strip() or len(req.text) > 4000:
        raise HTTPException(400, "Fish 입력은 1~4000자여야 합니다.")
    voice, text = fish_line(req)
    seed = 42 if is_narration_request(req.speaker, req.segment_type) else req.seed % 2147483647
    key = hashlib.sha256(f"fish-q4-v1|{voice}|{seed}|{text}".encode()).hexdigest()
    path = _cache_dir / f"{key}.wav"
    async with _gpu_lock:
        if not req.force_regenerate and path.is_file() and path.stat().st_size > 44:
            return Response(path.read_bytes(), media_type="audio/wav")
        if not fish_ready():
            raise HTTPException(503, "PC에서 install_fish.bat을 실행하고 NVIDIA GPU를 확인하세요.")
        if req.force_regenerate:
            seed = time.time_ns() % 2147483647
        try:
            data = await asyncio.to_thread(render_fish, voice, text, seed)
        except subprocess.TimeoutExpired:
            raise HTTPException(504, "Fish 합성 시간 초과")
        temp = path.with_suffix(".tmp")
        temp.write_bytes(data)
        temp.replace(path)
        return Response(data, media_type="audio/wav")


@app.get("/health")
async def health():
    gpu_name = torch.cuda.get_device_name(0) if torch.cuda.is_available() else "CPU"
    free_gb, total_gb = (0.0, 0.0)
    if torch.cuda.is_available():
        f, t = torch.cuda.mem_get_info()
        free_gb = round(f / (1024 ** 3), 2)
        total_gb = round(t / (1024 ** 3), 2)
    return {
        "ok": True,
        "gpu": gpu_name,
        "backend": "faster-qwen3-tts (CUDA Graphs)" if _using_faster_backend else "qwen-tts (eager)",
        "free_vram_gb": free_gb,
        "total_vram_gb": total_gb,
        "model": _loaded_model_id or pick_model_id(),
        "fish_ready": fish_ready(),
        "speakers": _supported_speakers,
    }


@app.post("/v1/tts")
async def synthesize_endpoint(req: TtsRequest):
    text = req.text.strip()
    if not text:
        raise HTTPException(status_code=400, detail="text is empty")

    narrator_locked = is_narration_request(req.speaker, req.segment_type)
    narrator_override = os.environ.get("QWEN_NARRATOR_SPEAKER", "").strip()
    speaker = (
        resolve_speaker(narrator_override, "UNKNOWN", "ADULT", req.seed)
        if (narrator_locked and narrator_override)
        else resolve_speaker(req.speaker, req.gender, req.age_group, req.seed)
    )
    instruct = build_instruct(req)

    cache_key = hashlib.sha256(
        f"v4|{_loaded_model_id or pick_model_id()}|{speaker}|{narrator_locked}|{req.seed}|{instruct or ''}|{text}".encode("utf-8")
    ).hexdigest()[:32]
    cache_file = _cache_dir / f"{cache_key}.wav"

    if not req.force_regenerate and cache_file.is_file() and cache_file.stat().st_size > 44:
        return Response(content=cache_file.read_bytes(), media_type="audio/wav")

    effective_seed = (
        100001
        if (narrator_locked and not req.force_regenerate)
        else (req.seed if not req.force_regenerate else (req.seed + int(time.time() * 1000) % 997 + 1))
    )

    async with _gpu_lock:
        t0 = time.time()
        wav_bytes = await asyncio.to_thread(
            synthesize_sync, text, speaker, instruct, effective_seed, narrator_locked
        )
        elapsed = time.time() - t0
        mode_tag = "NARRATOR-LOCK" if narrator_locked else req.emotion
        print(f"[TTS] {req.speaker}({speaker}) | {mode_tag} | {len(text)}자 | {elapsed:.2f}s")

    cache_file.write_bytes(wav_bytes)
    return Response(content=wav_bytes, media_type="audio/wav")


@app.post("/v1/audio/speech")
async def openai_compatible_speech(req: OpenAiSpeechRequest):
    text = req.input.strip()
    if not text:
        raise HTTPException(status_code=400, detail="input is empty")
    speaker = resolve_speaker(req.voice, "UNKNOWN", "ADULT", 100001)
    instruct = req.instructions.strip() or EMOTION_DIRECTIONS["차분"]
    async with _gpu_lock:
        wav_bytes = await asyncio.to_thread(synthesize_sync, text, speaker, instruct, 100001, False)
    return Response(content=wav_bytes, media_type="audio/wav")


def print_lan_urls(port: int):
    print("\n============================================================")
    print("  화산낭독 집 GPU 감정 TTS 서버 (Fish S2 Pro / Qwen3)")
    print("============================================================")
    try:
        hostname = socket.gethostname()
        ips = socket.gethostbyname_ex(hostname)[2]
        for ip in ips:
            if not ip.startswith("127."):
                print(f"  갤럭시 앱에 입력할 주소:  http://{ip}:{port}")
    except Exception:
        pass
    print(f"  로컬 테스트 주소:        http://127.0.0.1:{port}/health")
    print("============================================================\n")


if __name__ == "__main__":
    port = int(os.environ.get("PORT", "8088"))
    print_lan_urls(port)
    uvicorn.run(app, host="0.0.0.0", port=port, log_level="info")
