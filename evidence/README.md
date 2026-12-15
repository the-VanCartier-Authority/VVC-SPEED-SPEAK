# Evidencia de pruebas

## Corpus

`fleurs-es419-cpu.jsonl` contiene las primeras 40 referencias con IDs únicos de la partición de prueba `es_419` de [FLEURS de Google](https://huggingface.co/datasets/google/fleurs) y las hipótesis de Parakeet. Las referencias son CC BY 4.0. El conjunto identifica la variedad latinoamericana y carece de etiquetas de país por muestra. El archivo no incluye audio. `es-MX-references.tsv` contiene frases nuevas para grabar con hablantes mexicanos en condiciones documentadas.

## Repetición del ensayo del modelo

Python 3.12 con MediaPipe 1.4.0, PyArrow y SoundFile. Linux necesita sus bibliotecas EGL/GLES, incluso para inicializar el runtime CPU. Obtener los archivos con las licencias indicadas y conservar sus hashes en el informe del ejecutor.

```sh
python -m venv .venv
. .venv/bin/activate
python -m pip install mediapipe==1.4.0 pyarrow soundfile
curl -fL 'https://huggingface.co/datasets/google/fleurs/resolve/refs%2Fconvert%2Fparquet/es_419/test/0000.parquet?download=true' -o fleurs-es419-test.parquet
python evidence/measure_asr.py /ruta/al/modelo.litertlm fleurs-es419-test.parquet resultados.jsonl --limit 40
```

Alimentación por ráfagas de 100 ms de muestras, sin esperar tiempo real. WER y CER microagregados por distancia de Levenshtein con NFC, plegado de mayúsculas, puntuación sustituida por espacios y tildes conservadas. CER excluye espacios. La latencia de audio hasta el parcial se calcula por cantidad de PCM entregado. El tiempo de cómputo incluye las inferencias previas del mismo clip. El vaciado se cronometra desde la última entrega de PCM. Ninguno equivale a la latencia extremo a extremo desde un micrófono Android.

En hardware objetivo registrar [el protocolo de validación](../VVC_SPEED_SPEAK_TECHNICAL_DOCUMENTATION.md). Para el conjunto mexicano usar al menos seis hablantes y balancear condiciones. Guardar audio con consentimiento en un espacio autorizado y conservar solamente referencias e hipótesis desidentificadas en el repositorio.

## Ensayo complementario en español de México

`ald-esmx-cpu.jsonl` registra 30 clips espaciados uniformemente por posición en el CSV de [Ald Mexican Spanish speech dataset](https://huggingface.co/datasets/rmcpantoja/Ald_Mexican_Spanish_speech_dataset/tree/2d16849d2b745398a5b17191aa52e7579a878600), con Unlicense, un solo hablante y material conversacional transcrito. El archivo de audio original tenía SHA-256 `e5f7c2901e7362abffef89fda36c849fa512362cb799f8ca7428f440d977ce86`. Repetir con `python evidence/prepare_ald.py transcript.csv wavs.zip ald-es-mx.parquet` y luego `python evidence/measure_asr.py modelo.litertlm ald-es-mx.parquet ald-esmx-cpu.jsonl --limit 30`. FFmpeg remuestrea a 16 kHz mono. Los tiempos se obtuvieron en otra sesión de host, con carga distinta a la prueba FLEURS.

`osv-runtime-input.json` y `osv-runtime-output.json` conservan la consulta OSV de 104 coordenadas resueltas del classpath Android Debug. La cobertura depende de la base pública y del identificador de cada componente. Las bibliotecas nativas empaquetadas dentro de los AAR no se auditan por separado en esa consulta.

## Comparación y condiciones derivadas

`ald-esmx-whisper.jsonl` usa los mismos 30 archivos y el modelo [whisper-base.es.tflite de DocWolle](https://huggingface.co/DocWolle/whisper_tflite_models/tree/1703113d773feff9ee7099492548f8e24eb04c8e), 78 448 496 bytes, SHA-256 `086f37f0c805ef081df1d9fc994ea526cc3ff751faec4e9eed5d125bbc29225d`. La tarjeta del export declara MIT y deriva del modelo Whisper de OpenAI. `measure_whisper.py` usa LiteRT 2.4.1, CPU/XNNPACK, el tokenizer público de `openai/whisper-base` y los filtros `mel_80` de su proyecto, con un colchón de entrada de 30 s y sin una API de resultados parciales. Su grafo contiene tensores INT8 y FP32. Los resultados no evalúan un puerto Android de Whisper.

`ald-conditions-parakeet.jsonl` se reproduce con `python evidence/prepare_audio_conditions.py ald-es-mx.parquet ald-conditions.parquet` y el mismo comando de Parakeet con `--limit 12`. Se mezcló ruido blanco a 12 dB de SNR sobre ocho archivos fuente de un hablante, se concatenaron seis archivos en tres pares con 1.5 s de silencio entre ellos y se añadieron 8 s de silencio digital como control negativo. Los clips derivados conservan el mismo origen y no representan ruido ambiental captado por un teléfono.

El clip instrumental FLEURS 2001 se decodificó como flotante, se multiplicó por 32768, se redondeó y limitó al intervalo PCM16 firmado. Contiene 205 440 muestras a 16 kHz y tiene SHA-256 `e2b9e95c2670346bb4ef3e8161cd427576fc450c355109b9fb161380efdecbc7`. El valor máximo absoluto es 0.7124 en unidades normalizadas. En Linux, el clip corregido produjo 9 parciales, 6 segmentos finales durante la alimentación y 2 en el vaciado.

La revisión de salida de texto pasó seis pruebas instrumentales en Android 16, incluida copia exacta y reconocimiento del clip corregido. `android-run-29.txt` incluye casos, tiempos y el registro de eventos del motor. Los hashes de APK en `local-build-verification.txt` son de la compilación local con código de versión 1 y no corresponden al ZIP de Actions.
