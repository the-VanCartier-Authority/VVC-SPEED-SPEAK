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
