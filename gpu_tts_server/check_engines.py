"""Optional local integration test with both model installations."""
import asyncio
import io
import tempfile
from pathlib import Path

import httpx
import soundfile as sf

import server


async def main():
    with tempfile.TemporaryDirectory() as folder:
        server._cache_dir = Path(folder)
        transport = httpx.ASGITransport(app=server.app)
        async with httpx.AsyncClient(transport=transport, base_url="http://localhost") as client:
            assert (await client.get("/health")).json()["fish_ready"]
            params = dict(text="어라, 벌써 해가 떴다고?", speaker="청명", emotion="당황")
            assert server.fish_line(server.TtsRequest(**params)) == ("dylan", "[surprised] " + params["text"])
            for path, rate in [("/v1/tts", 24000), ("/v1/tts/fish", 44100)]:
                response = await client.post(path, json=params)
                response.raise_for_status()
                info = sf.info(io.BytesIO(response.content))
                assert info.samplerate == rate and info.duration > 0.3
                dates = [p.stat().st_mtime_ns for p in sorted(Path(folder).glob("*.wav"))]
                assert (await client.post(path, json=params)).content == response.content
                assert dates == [p.stat().st_mtime_ns for p in sorted(Path(folder).glob("*.wav"))]
                print(path, rate, info.duration, "cache OK")
            assert len(dates) == 2
            assert (await client.post(path, json={"text": " "})).status_code == 400


if __name__ == "__main__":
    asyncio.run(main())
