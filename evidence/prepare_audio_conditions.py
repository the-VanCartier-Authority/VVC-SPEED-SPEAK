#!/usr/bin/env python3
"""Make deterministic tests for noise, known pauses and digital silence."""
import io
import sys
import numpy as np
import pyarrow as pa
import pyarrow.parquet as pq
import soundfile as sf


def encode(samples):
    buffer = io.BytesIO()
    sf.write(buffer, np.clip(samples, -1, 1), 16000, format="WAV", subtype="PCM_16")
    return {"bytes": buffer.getvalue()}


def main():
    source, destination = sys.argv[1:]
    rows = pq.read_table(source).to_pylist()
    samples = [sf.read(io.BytesIO(r["audio"]["bytes"]), dtype="float32")[0] for r in rows]
    rng = np.random.default_rng(60523)
    cases = []
    for i in range(8):
        x = samples[i]
        noise = rng.standard_normal(len(x))
        noise *= np.sqrt(np.mean(x ** 2) / np.mean(noise ** 2)) * 10 ** (-12 / 20)
        cases.append({"id": f"noise12db:{rows[i]['id']}", "raw_transcription": rows[i]["raw_transcription"], "audio": encode(x + noise)})
    for i in range(8, 14, 2):
        reference = f"{rows[i]['raw_transcription']} {rows[i + 1]['raw_transcription']}"
        cases.append({"id": f"pause1.5s:{rows[i]['id']}+{rows[i + 1]['id']}", "raw_transcription": reference,
                      "audio": encode(np.concatenate((samples[i], np.zeros(24000), samples[i + 1])))})
    cases.append({"id": "digital-silence-8s", "raw_transcription": "", "audio": encode(np.zeros(128000))})
    pq.write_table(pa.Table.from_pylist(cases), destination)


if __name__ == "__main__":
    main()
