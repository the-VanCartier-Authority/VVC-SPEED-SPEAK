#!/usr/bin/env python3
"""Prepare a deterministic 30-clip smoke test from the Ald corpus."""
import csv
import subprocess
import sys
import zipfile
import pyarrow as pa
import pyarrow.parquet as pq


def main():
    transcript_path, archive_path, output_path = sys.argv[1:]
    with open(transcript_path, encoding="utf-8-sig", newline="") as transcripts:
        rows = list(csv.reader(transcripts, delimiter="|"))
    with zipfile.ZipFile(archive_path) as archive:
        available = set(archive.namelist())
        rows = [r for r in rows if len(r) >= 2 and r[1] and f"{r[0]}.wav" in available]
        clips = []
        for i in range(30):
            name, ref, *_ = rows[i * len(rows) // 30]
            wav = subprocess.run(
                ["ffmpeg", "-v", "error", "-i", "pipe:0", "-ar", "16000", "-ac", "1", "-c:a", "pcm_s16le", "-f", "wav", "pipe:1"],
                input=archive.read(f"{name}.wav"), stdout=subprocess.PIPE, check=True,
            ).stdout
            clips.append({"id": name, "raw_transcription": ref, "audio": {"bytes": wav}})
    pq.write_table(pa.Table.from_pylist(clips), output_path)


if __name__ == "__main__":
    main()
