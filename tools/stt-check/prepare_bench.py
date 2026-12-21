"""Fetches a small benchmark of real human speech from public datasets (CI only, never committed):
- Indian-accented English: EdAcc (University of Edinburgh, CC BY-SA 4.0), speakers whose accent is Indian
- Telugu: Google FLEURS te_in test split (CC BY 4.0)
Each clip is saved as 16 kHz mono WAV with its reference text, then a copy with fan-like noise.
Usage: prepare_bench.py OUT_DIR [PER_SET]
"""
import io
import os
import sys

import numpy as np
import soundfile as sf
from datasets import Audio, load_dataset

out = sys.argv[1]
per_set = int(sys.argv[2]) if len(sys.argv) > 2 else 40
rng = np.random.default_rng(7)


def resample(x, rate):
    if rate == 16000:
        return x.astype(np.float32)
    n = int(round(len(x) * 16000 / rate))
    return np.interp(np.linspace(0, len(x) - 1, n), np.arange(len(x)), x).astype(np.float32)


def fan_noise(n):
    # Brown-ish noise with a hum, like a ceiling fan.
    white = rng.standard_normal(n)
    brown = np.cumsum(white)
    brown -= np.convolve(brown, np.ones(4000) / 4000, mode="same")
    hum = np.sin(2 * np.pi * 100 * np.arange(n) / 16000)
    noise = brown / (np.std(brown) + 1e-9) + 0.3 * hum
    return noise / (np.std(noise) + 1e-9)


def save(folder, name, audio, text):
    os.makedirs(folder, exist_ok=True)
    # Half a second of quiet before and a second after, as when someone speaks to the phone.
    pad = lambda s: np.zeros(int(16000 * s), dtype=np.float32)
    clip = np.concatenate([pad(0.5), audio, pad(1.0)])
    sf.write(os.path.join(folder, name + ".wav"), clip, 16000, subtype="PCM_16")
    with open(os.path.join(folder, name + ".txt"), "w", encoding="utf-8") as f:
        f.write(text.strip() + "\n")
    # The same clip in a noisy room, about 10 dB under the voice.
    speech_power = np.mean(audio ** 2) + 1e-12
    noise = fan_noise(len(clip)) * np.sqrt(speech_power / 10)
    noisy = np.clip(clip + noise, -1, 1).astype(np.float32)
    os.makedirs(folder + "_noisy", exist_ok=True)
    sf.write(os.path.join(folder + "_noisy", name + ".wav"), noisy, 16000, subtype="PCM_16")
    with open(os.path.join(folder + "_noisy", name + ".txt"), "w", encoding="utf-8") as f:
        f.write(text.strip() + "\n")


def take(stream, folder, pick, text_of, limit):
    kept = 0
    for row in stream:
        if not pick(row):
            continue
        a = row["audio"]
        try:
            data, rate = sf.read(io.BytesIO(a["bytes"]), dtype="float64", always_2d=True)
        except Exception as e:
            print("skipped a clip:", repr(e))
            continue
        audio = resample(data.mean(axis=1), rate)
        seconds = len(audio) / 16000
        if seconds < 1.5 or seconds > 9.5:
            continue
        text = text_of(row)
        if not text or not text.strip():
            continue
        save(folder, f"{kept:03d}", audio, text)
        kept += 1
        if kept >= limit:
            break
    print(f"{folder}: {kept} clips")


try:
    en = load_dataset("edinburghcstr/edacc", split="test", streaming=True)
    en = en.cast_column("audio", Audio(decode=False))
    take(en, os.path.join(out, "en_indian"),
         lambda r: "india" in (str(r.get("accent", "")) + str(r.get("raw_accent", ""))).lower(),
         lambda r: r["text"], per_set)
except Exception as e:
    print("Indian English set failed:", repr(e))

try:
    te = load_dataset("parquet", data_files="hf://datasets/google/fleurs@refs%2Fconvert%2Fparquet/te_in/test/*.parquet",
                      split="train", streaming=True)
    te = te.cast_column("audio", Audio(decode=False))
    take(te, os.path.join(out, "te_fleurs"), lambda r: True,
         lambda r: r.get("raw_transcription") or r.get("transcription"), per_set)
except Exception as e:
    print("Telugu set failed:", repr(e))
