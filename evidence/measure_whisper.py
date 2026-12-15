#!/usr/bin/env python3
"""Score the Spanish Whisper TFLite export on the exact Ald clips used for Parakeet."""
import argparse
from collections import Counter
import io
import json
import resource
import time

import numpy as np
import pyarrow.parquet as pq
import soundfile as sf
from ai_edge_litert.interpreter import Interpreter
from tokenizers import Tokenizer

from measure_asr import distance, normalize


def mel_features(samples, mel):
    samples = np.pad(samples, (0, 480_000 - len(samples)))
    centered = np.pad(samples, 200, mode="reflect")
    frames = np.lib.stride_tricks.sliding_window_view(centered, 400)[::160][:3000]
    window = np.hanning(401)[:-1]
    powers = np.abs(np.fft.rfft(frames * window)) ** 2
    log = np.log10(np.maximum(mel @ powers.T, 1e-10))
    normalized = (np.maximum(log, log.max() - 8) + 4) / 4
    return normalized.astype(np.float32)[None, ...]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("model")
    parser.add_argument("filters")
    parser.add_argument("tokenizer")
    parser.add_argument("corpus")
    parser.add_argument("output")
    args = parser.parse_args()

    start = time.perf_counter()
    engine = Interpreter(model_path=args.model, num_threads=2)
    engine.allocate_tensors()
    init_s = time.perf_counter() - start
    infer = engine.get_signature_runner("serving_transcribe")
    tokenizer = Tokenizer.from_file(args.tokenizer)
    with np.load(args.filters) as archive:
        mel = archive["mel_80"]
    dtype_counts = Counter(str(np.dtype(item["dtype"])) for item in engine.get_tensor_details())
    rows = []
    with open(args.output, "w", encoding="utf-8") as out:
        for batch in pq.ParquetFile(args.corpus).iter_batches(batch_size=8):
            for row in batch.to_pylist():
                wav, rate = sf.read(io.BytesIO(row["audio"]["bytes"]), dtype="float32")
                if rate != 16000 or wav.ndim != 1 or len(wav) > 480_000:
                    raise ValueError("Expected a mono 16 kHz clip of at most 30 seconds")
                start = time.perf_counter()
                tokens = infer(input_features=mel_features(wav, mel))["sequences"].flatten().tolist()
                wall_s = time.perf_counter() - start
                ref = row["raw_transcription"]
                hypothesis = tokenizer.decode(tokens).strip()
                ref_norm, hyp_norm = normalize(ref), normalize(hypothesis)
                data = dict(
                    id=row["id"], reference=ref, hypothesis=hypothesis,
                    audio_s=len(wav) / 16000, inference_s=wall_s,
                    word_errors=distance(ref_norm.split(), hyp_norm.split()), words=len(ref_norm.split()),
                    char_errors=distance(ref_norm.replace(" ", ""), hyp_norm.replace(" ", "")),
                    chars=len(ref_norm.replace(" ", "")),
                )
                rows.append(data)
                out.write(json.dumps(data, ensure_ascii=False) + "\n")
                out.flush()
    inference_s = [x["inference_s"] for x in rows]
    print(json.dumps(dict(
        sessions=len(rows), nonempty_finals=sum(bool(r["hypothesis"]) for r in rows),
        init_s=init_s, process_peak_rss_kib=resource.getrusage(resource.RUSAGE_SELF).ru_maxrss,
        tensor_dtypes=dict(dtype_counts),
        wer=sum(r["word_errors"] for r in rows) / sum(r["words"] for r in rows),
        cer=sum(r["char_errors"] for r in rows) / sum(r["chars"] for r in rows),
        rtf=sum(inference_s) / sum(r["audio_s"] for r in rows),
        p50_clip_s=float(np.percentile(inference_s, 50)), p95_clip_s=float(np.percentile(inference_s, 95)),
    ), indent=2))


if __name__ == "__main__":
    main()
