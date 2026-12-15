#!/usr/bin/env python3
"""Measure MediaPipe CPU ASR against unique, ordered FLEURS es-419 test references."""
import argparse
import io
import json
import re
import resource
import time
import unicodedata

import numpy as np
import pyarrow.parquet as pq
import soundfile as sf
from mediapipe.tasks.python.audio import AudioTranscriber, AudioTranscriberOptions
from mediapipe.tasks.python.core.base_options import BaseOptions


def normalize(text):
    text = unicodedata.normalize("NFC", text).casefold()
    return re.sub(r"[^\w]+", " ", text).strip()


def distance(reference, hypothesis):
    prev = list(range(len(hypothesis) + 1))
    for i, a in enumerate(reference, 1):
        cur = [i]
        for j, b in enumerate(hypothesis, 1):
            cur.append(min(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + (a != b)))
        prev = cur
    return prev[-1]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("model")
    parser.add_argument("corpus")
    parser.add_argument("output")
    parser.add_argument("--limit", type=int, default=40)
    parser.add_argument("--delegate", choices=("CPU", "GPU"), default="CPU")
    args = parser.parse_args()

    options = AudioTranscriberOptions(
        base_options=BaseOptions(model_asset_path=args.model, delegate=BaseOptions.Delegate[args.delegate]),
        sample_rate_hz=16000,
        enable_interim_results=True,
    )
    metrics = []
    start = time.perf_counter()
    with AudioTranscriber.create_from_options(options) as engine:
        engine.prewarm()
        init = time.perf_counter() - start
        seen = set()
        with open(args.output, "w", encoding="utf-8") as out:
            for batch in pq.ParquetFile(args.corpus).iter_batches(batch_size=16):
                for row in batch.to_pylist():
                    if row["id"] in seen:
                        continue
                    seen.add(row["id"])
                    samples, rate = sf.read(io.BytesIO(row["audio"]["bytes"]), dtype="float32")
                    if rate != 16000 or samples.ndim != 1:
                        raise ValueError(f"Unexpected audio format for {row['id']}")
                    raw_reference = row["raw_transcription"]
                    start = time.perf_counter()
                    first_ms = first_audio_ms = None
                    segments = []
                    for i in range(0, len(samples), 1600):
                        result = engine.transcribe(samples[i : i + 1600], end_of_stream=False)
                        for segment in result.segments:
                            if segment.is_final:
                                segments.append(segment.transcript.strip())
                            elif segment.transcript.strip() and first_ms is None:
                                first_ms = (time.perf_counter() - start) * 1000
                                first_audio_ms = min(i + 1600, len(samples)) / 16
                    stop = time.perf_counter()
                    segments.extend(s.transcript.strip() for s in engine.finish_stream().segments if s.is_final)
                    elapsed = time.perf_counter() - start
                    hypothesis = " ".join(filter(None, segments))
                    ref, hyp = normalize(raw_reference), normalize(hypothesis)
                    row_metrics = {
                        "id": row["id"], "reference": raw_reference, "hypothesis": hypothesis,
                        "audio_s": len(samples) / 16000, "inference_s": elapsed,
                        "partial_compute_ms": first_ms, "partial_audio_ms": first_audio_ms,
                        "flush_ms": (time.perf_counter() - stop) * 1000,
                        "word_errors": distance(ref.split(), hyp.split()), "words": len(ref.split()),
                        "char_errors": distance(ref.replace(" ", ""), hyp.replace(" ", "")),
                        "chars": len(ref.replace(" ", "")),
                    }
                    metrics.append(row_metrics)
                    out.write(json.dumps(row_metrics, ensure_ascii=False) + "\n")
                    out.flush()
                    if len(metrics) >= args.limit:
                        break
                if len(metrics) >= args.limit:
                    break
    stat = {
        "sessions": len(metrics),
        "delegate": args.delegate,
        "process_peak_rss_kib": resource.getrusage(resource.RUSAGE_SELF).ru_maxrss,
        "nonempty_finals": sum(bool(r["hypothesis"]) for r in metrics),
        "init_s": init,
        "wer": sum(r["word_errors"] for r in metrics) / sum(r["words"] for r in metrics),
        "cer": sum(r["char_errors"] for r in metrics) / sum(r["chars"] for r in metrics),
        "rtf": sum(r["inference_s"] for r in metrics) / sum(r["audio_s"] for r in metrics),
    }
    for key in ("partial_compute_ms", "partial_audio_ms", "flush_ms"):
        series = [r[key] for r in metrics if r[key] is not None]
        if series:
            stat[key] = dict(count=len(series), p50=float(np.percentile(series, 50)), p95=float(np.percentile(series, 95)))
    print(json.dumps(stat, indent=2))


if __name__ == "__main__":
    main()
