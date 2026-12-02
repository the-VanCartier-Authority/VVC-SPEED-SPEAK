# Archivo legacy — Vía Python / Kivy (Buildozer)

Esta rama conserva la vía de desarrollo **Python / Kivy / Buildozer** de VVC SPEED SPEAK tal como existía en `main` hasta el commit `e8b1d05` (18 de octubre de 2026).

Contiene:

- `main.py` — app Kivy (Kokoro TTS vía ONNX, lector PDF/TXT).
- `buildozer.spec` — configuración de empaquetado Buildozer (`com.vvc.vvcspeedspeak`).
- `requirements.txt` — dependencias Python (kivy, plyer, pypdf, soundfile, numpy, onnxruntime, kokoro-onnx).
- `metadata.json` y `.env.example` — artefactos de la plantilla original de AI Studio.

## Estado

**Archivada.** A partir de la Fase 1 de corrección (diciembre de 2026), la rama `main` conserva únicamente la app nativa **Kotlin / Jetpack Compose** (`app/`), que es el producto oficial. Esta rama queda como referencia histórica y punto de partida si en el futuro se retoma la síntesis neuronal on-device basada en ONNX.

La integración del motor neuronal de voz (KittenTTS / Kokoro) en la app nativa está planificada como fase posterior; hasta entonces la app nativa usa la **voz del sistema Android** con perfiles de tono preajustados.

No se recibirá mantenimiento activo ni CI en esta rama.
