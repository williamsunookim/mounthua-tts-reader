"""Install pinned Windows CUDA binaries and model without modifying Qwen."""
import hashlib
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path

DEST = Path(__file__).resolve().parent / "models" / "fish"
DEST.mkdir(parents=True, exist_ok=True)


def fetch(name, url, digest):
    target = DEST / name
    if not target.exists():
        temp = target.with_suffix(".part")
        if len(sys.argv) == 2:
            shutil.copyfile(Path(sys.argv[1]) / name, temp)
        else:
            subprocess.run(["curl.exe", "-fL", "--retry", "3", url, "-o", str(temp)], check=True)
    else:
        temp = target
    sha = hashlib.sha256()
    with temp.open("rb") as stream:
        for chunk in iter(lambda: stream.read(8 * 1024 * 1024), b""):
            sha.update(chunk)
    if sha.hexdigest() != digest:
        raise RuntimeError(f"SHA-256 mismatch: {temp}. Remove this file and retry.")
    if temp != target:
        temp.replace(target)
    return target


archive = fetch("cli.zip",
    "https://github.com/0xShug0/audio.cpp/releases/download/v0.9.8-mr3-acemusic/audio-v0.9.8-mr3-acemusic-bin-windows-x64-cuda12.4.zip",
    "acc93c4ababc973b9cca29839314dcabdb0b67e0780e013c00aa5ca4fd9b28dc")
with zipfile.ZipFile(archive) as bundle:
    bundle.extractall(DEST / "bin")
fetch("fish.gguf",
    "https://huggingface.co/abhinand/Fish-Audio-S2-Pro-Q4_K-GGUF-audiocpp/resolve/main/fish-audio-s2-pro-q4_k.gguf",
    "f4af49867d1d1e9797e1496bdd5883e3355acd98adbf71a6671ffea7c4e9bc5e")
print("Fish S2 Pro Q4_K ready. Run start_server.bat.")
