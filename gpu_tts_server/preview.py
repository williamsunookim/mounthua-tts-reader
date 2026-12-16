"""Render a short audiobook preview locally using the server's synthesis path."""
import asyncio
import io
from pathlib import Path

import numpy as np
import soundfile as sf

import server


async def main():
    await server.on_startup()
    lines = [
        server.TtsRequest(text="새벽 안개가 걷히자, 산등성이 너머로 작은 불빛 하나가 보였다.", segment_type="NARRATION"),
        server.TtsRequest(text="잠깐만요. 저기, 누가 우리를 기다리고 있는 것 같아요.", speaker="Sohee", emotion="속삭임"),
        server.TtsRequest(text="그 순간, 오래된 나무 문이 천천히 열렸다.", segment_type="NARRATION"),
    ]
    parts = []
    for line in lines:
        response = await server.synthesize_endpoint(line)
        samples, rate = sf.read(io.BytesIO(response.body))
        if parts:
            if rate != previous_rate:
                raise ValueError("Inconsistent sample rates")
            parts.append(np.zeros(round(rate * 0.28)))
        parts.append(samples)
        previous_rate = rate
    sf.write(Path(__file__).with_name("preview.wav"), np.concatenate(parts), rate, subtype="PCM_16")


if __name__ == "__main__":
    asyncio.run(main())
