# Diseño de integración Kokoro 82M — VVC-SPEED-SPEAK

Estado: **diseño, sin implementar**. La decisión de garantía (sección 4) es de
Vladimir; este documento la deja planteada, no la toma. SPEED sigue siendo
solo texto a voz: nada de STT ni traducción.

## 1. Modelo verificado (fuentes primarias, 28-dic-2026)

- **Qué es:** `litert-community/Kokoro-82M` en Hugging Face: hexgrad/Kokoro-82M
  (82M parámetros, StyleTTS 2 + ISTFTNet) empaquetado como bundle `.litertlm`
  para la MediaPipe Text-to-Speech Task y LiteRT-LM. Es el modelo que Google
  AI Edge Gallery anunció el 10-nov-2026 entre sus bundles de voz on-device.
- **Archivo ordenado:** `kokoro_int8_gpu_fp16.litertlm`, **295 MB** según la
  model card. Vocoder en GPU (delegate GPU, OpenCL/WebGPU/Metal), acústico en
  CPU, pico de memoria declarado ~0,35–0,5 GB. Existe variante CPU/GPU del
  mismo tamaño (`kokoro_int8_fp16.litertlm`, pico ~0,7–0,95 GB) para equipos
  sin GPU usable: en CPU, la variante GPU puede sonar más ruidosa según la
  propia model card, así que el diseño debe contemplar elegir archivo por
  capacidad del dispositivo o aceptar esa degradación declarada.
- **Licencia:** Apache-2.0 (modelo y stack completo, sin librerías GPL de
  fonemas ni Python: front-ends de normalización y G2P dentro del archivo).
- **Idiomas/voces:** 54 voces, 9 idiomas/dialectos. Español incluido con
  voces `ef_dora`, `em_alex`, `em_santa` (locale `es` en la model card; no
  consta un locale `es-ES` diferenciado de `es-MX`/`es-419`, a verificar en
  dispositivo contra `listVoices()`).
- **Salida:** PCM mono float32 a 24 kHz, streaming por oraciones, timestamps
  por palabra (útil para el resaltado karaoke actual), control de velocidad
  y cancelación.
- **Runtime Android:** dependencia `com.google.mediapipe:tasks-audio`
  (MediaPipe Audio Tasks), `minSdk = 26`, `arm64-v8a` según la guía de la
  model card. Ojo: SPEED hoy declara `minSdk 24`; integrar Kokoro sube el
  mínimo efectivo a 26 o exige degradación declarada en API 24–25.
- **Hash:** la model card no publica SHA-256 del archivo. El hash debe
  fijarse en el código tras descargar el archivo de una revisión concreta de
  Hugging Face (pin por commit del repo del modelo, no por `main`), y
  verificarse en cada instalación antes de cargar el modelo. Sin pin de
  revisión + hash, «descargable con verificación» no es verificable.

Fuentes: model card `litert-community/Kokoro-82M` (README en Hugging Face,
consultado 28-dic-2026) y anuncio de Google AI Edge Gallery
(developers.googleblog.com, 10-nov-2026).

## 2. Arquitectura propuesta

```
TtsEngine (interfaz)
├── SystemTtsEngine   (actual OfflineTtsPlayer, siempre disponible)
└── KokoroTtsEngine   (MediaPipe TextToSpeech Task + .litertlm local)
```

- Selección de motor en UI con estado honesto: «Kokoro (modelo local)» solo
  si el archivo está presente y verificado; si no, «Voz del sistema».
- **Degradación declarada:** si el modelo falta, el hash no coincide, el
  dispositivo no soporta el delegate o la síntesis falla, se cae al TTS del
  sistema **avisando en UI** (nunca en silencio, como exige la orden).
- Reproducción y exportación comparten motor: la exportación WAV de la
  Fase 1 ya segmenta y concatena; con Kokoro los segmentos salen del PCM
  float32 a 24 kHz y se escriben como WAV PCM16 con la misma concatenación.
- El modelo vive en almacenamiento interno de la app
  (`filesDir/models/`), nunca en `cacheDir` (295 MB no son caché borrable
  sin aviso) y con opción de borrarlo desde ajustes.

## 3. Obtención del modelo (295 MB)

Tres rutas, con su efecto sobre la garantía actual:

| Ruta | Cómo llega el modelo | Permisos | Garantía resultante |
|---|---|---|---|
| A. Descarga en la app | La app descarga de Hugging Face con hash verificado | **INTERNET** (+ ACCESS_NETWORK_STATE si se quiere detectar red) | Se rompe «cero permisos/sin red»: el APK pasa a declarar INTERNET y el badging de CI (Fase 0) fallará hasta reformular la garantía |
| B. Archivo aportado por el usuario (SAF) | El usuario descarga el `.litertlm` por su cuenta y lo importa con el selector de archivos; la app verifica tamaño+hash antes de aceptarlo | **Ninguno** | **Garantía intacta**: cero permisos, sin red; la app jamás abre un socket |
| C. Flavor/módulo separado | Build «con Kokoro descargable» (ruta A) y build «offline estricto» (ruta B o sin Kokoro) | Según flavor | Dos garantías distintas que mantener y explicar; más superficie de CI y de soporte |

## 4. Decisión que necesita Vladimir

La garantía actual de SPEED es verificable y fuerte: **cero
`uses-permission`, sin red**, congelada en CI desde la Fase 0. Descargar el
modelo desde la app (ruta A) la rompe de forma permanente en el manifiesto,
aunque la descarga sea opcional y el resto siga offline: cualquier auditor
verá `INTERNET` en el badging.

Recomendación de este diseño: **ruta B primero** (importación SAF con
verificación de hash/tamaño, garantía intacta, degradación declarada al TTS
del sistema), y solo pasar a la ruta A si Vladimir decide reformular la
garantía a algo como «sin red salvo descarga opcional del modelo de voz,
verificada por hash» y actualizar README, badging de CI y textos de UI en el
mismo commit. Lo que no debe pasar es romperla en silencio.

## 5. Criterios de cierre de la fase de implementación (cuando se autorice)

1. Modelo importado/descargado con hash SHA-256 fijado por revisión y
   verificado antes de cargar; archivo corrupto o de otra revisión se
   rechaza con error claro y se sigue con voz del sistema.
2. Voces en español (`ef_dora`, `em_alex`, `em_santa`) audibles en
   dispositivo real; locale real confirmado vía `listVoices()`.
3. Sin modelo: la app se comporta como hoy (voz del sistema) y lo declara.
4. Badging de CI coherente con la garantía elegida en la sección 4.
5. Exportación WAV con Kokoro completa y reproducible (mismo criterio que
   Fase 1), y lectura larga sin cortes con pantalla encendida; pantalla
   apagada sigue siendo la decisión de la Fase 5.
6. Peso: APK + modelo medidos; `minSdk` resultante declarado (26 si
   MediaPipe lo exige) o degradación en API 24–25 probada.
