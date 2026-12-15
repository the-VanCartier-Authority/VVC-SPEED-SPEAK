# Auditoría técnica de VVC SPEED SPEAK

**Fecha UTC:** 2026-12-15 · **Producto:** `com.vvc.speedspeak` 1.0, código local predeterminado 1  
**Línea base:** `main` en `77bd0b9b43b97712a25ff2085b4c181f3d6c4e52`  
**Rama de intervención:** `remediate/vvc-speed-speak`

## Resumen ejecutivo y causa raíz

La base es un lector Android de texto a voz. Instancia `android.speech.tts.TextToSpeech` para leer documentos y ofrece perfiles de voz, controles de reproducción e importación de archivos. El producto pedido es voz a texto. El repositorio carece de una ruta de entrada de audio y de inferencia ASR. La diferencia es de alcance y arquitectura. Cambiar un perfil TTS, reparar el pipeline o compilar el APK no puede producir dictado. GitHub Actions publicó los dos APK de la base [en la ejecución 46935255660](https://github.com/the-VanCartier-Authority/VVC-SPEED-SPEAK/actions/runs/46935255660), con un job de empaquetado y el job histórico de Buildozer omitido. Ese registro no contiene pruebas ni lint.

## Arquitectura e inventario

| Componente | Estado observado en la línea base |
|---|---|
| Gradle y distribución | Un módulo `:app`. Wrapper 9.3.1, AGP 9.1.1, plugin Compose 2.2.10, Android compile/target 36 y mínimo 24. CI usa Temurin 17. |
| Actividad y estado | Una Activity Compose, tema Material 3 y un `AndroidViewModel` con flujos de estado. El ViewModel instancia reproductor y llama al extractor. MVVM ligero, sin capas de dominio o inyección. |
| Entrada de documentos | SAF `OpenDocument`, texto pegado y tres ejemplos. Importación sobre IO. TXT UTF-8. PDF usa un analizador de streams, Flate, operadores de texto y un escaneo de cadenas. |
| Reproducción | Android TTS, cola por oración, cambios de velocidad y tono, resaltado y búsqueda. Los catálogos Kitten y Kokoro son perfiles de parámetros. Cambiar de perfil conserva el mismo proveedor TTS. |
| Pantallas | Lector, visor, adjuntos, edición, ajustes de voz, animación decorativa y controles. Parte de los controles usa tamaños visuales de 32 dp. Falta validación con TalkBack y tamaño de fuente ampliado. |
| Exportación | Petición asíncrona del TTS a un archivo de caché. Sin selector de ubicación ni mecanismo de entrega a otra app. |
| Captura, procesamiento y salida ASR | Sin permiso, AudioRecord, control de foco, captura, cancelación, segmentación, modelo, parciales, finales, sesiones o inserción. Impide evaluar muestreo, pérdidas, silencios, pausas, llamadas y recuperación como funciones existentes. |
| Datos y privacidad | Manifest fuente sin red ni micrófono. El APK de la base declara el permiso interno de receptor dinámico añadido por AndroidX. Reglas de backup de plantilla con copia habilitada. El SAF puede enumerar proveedores externos. El TTS se ejecuta a través de un proveedor Android que puede tener permisos propios. |
| Pruebas existentes | Cuatro unitarias puras, una Robolectric para el nombre y una instrumental para el paquete. Sin fixtures de importación, carreras, síntesis, audio o UI. |
| Histórico y activos | `legacy/kivy-python` en `f397385` conserva Buildozer, Kivy y Kokoro vía ONNX para síntesis. Excluido del producto activo. El README ya lo declara histórico. El job obsoleto sigue en el workflow. Branding y recursos Android están versionados. |

Dependencias directas: AndroidX core 1.18.0, Activity Compose 1.10.1, Compose BOM 2024.09.00, Lifecycle 2.8.7, coroutines 1.10.2, JUnit 4.13.2, Robolectric 4.16.1, AndroidX Test Core 1.6.1, Runner 1.6.2, ext JUnit 1.3.0 y Espresso 3.7.0. El informe `AUDIT_REPORT.md` es histórico. Su anterior descripción de un wrapper ausente ya no aplica. No hay SDK ASR en el grafo declarado. La resolución transitiva y la consulta de avisos se registran en los resultados.

## Hallazgos y reproducción

| ID | Prioridad | Defecto y causa | Reproducción o comprobación |
|---|---|---|---|
| A01 | P0 | Imposible dictar. Falta todo el flujo micrófono → PCM → inferencia → texto. | Inspeccionar manifest, Activity, ViewModel, código y catálogo de dependencias. El único motor de audio genera voz a partir de texto. |
| A02 | P0 | La promesa offline del lector puede incumplirse si el TTS selecciona una voz que requiere red. | `loadAvailableVoices` y `applyVoiceConfig` aceptan voces sin filtrar `Voice.isNetworkConnectionRequired`. Reproducción de transferencia requiere un proveedor y trazas de red. No se observó una transferencia. |
| A03 | P1 | Eventos tardíos de TTS pueden alterar un documento nuevo o revivir una sesión detenida. | `onStart/onDone/onError` ignoran el ID y se despachan al hilo principal. Detener o saltar antes de que llegue el callback deja que avance el índice vigente. |
| A04 | P1 | Exportación confirma antes de que el motor termine y puede fallar para texto superior al máximo de Android. | El callback se invoca justo después de `synthesizeToFile`. El método no valida el código de retorno ni espera el callback de finalización. |
| A05 | P1 | PDF puede agotar memoria con un archivo grande o un stream que se expande mucho. Puede extraer metadatos como si fueran texto. | Revisar `readBytes`, `inflateSafely` con `ByteArrayOutputStream` sin límite y `extractReadableStrings`. La exactitud en PDF con CMaps o escaneados requiere fixtures. |
| A06 | P1 | Dos importaciones compiten, o una importación repone un documento que el usuario acaba de limpiar. | La corrutina de `loadUri` no se guarda ni cancela y termina escribiendo el documento. |
| A07 | P1 | CI empaqueta sin controlar tests, lint o permisos. | Comparar el flujo real con los cinco controles descritos en README y la ejecución de la base. |
| A08 | P2 | Falta persistencia de sesión de dictado, integración externa y accesibilidad específica de captura. | No hay almacenamiento de borrador, IME o acción de compartir transcripción. El visor solo interactúa con el lector. |
| A09 | P2 | Plantillas de backup y código de búsqueda redundante en el ViewModel. | Revisar reglas XML y comparar el campo `searchQuery` del ViewModel con el estado independiente del visor. |
| A10 | P3 | Métricas de rendimiento y corpus inexistentes en el repositorio. | Las tres muestras se usan para demostración de TTS. El visualizador depende de animación temporizada. |

## Compatibilidad LiteRT y selección para el piloto

| Candidato | Evidencia y decisión provisional |
|---|---|
| Parakeet-TDT-0.6B-v3 INT8 stateful | FastConformer + TDT, licencia CC BY 4.0, español por autodetección. Paquete oficial de 614 588 752 bytes, modelo base de NVIDIA. Admite resultados intermedios y finales. Piloto CPU con MediaPipe AudioTranscriber 1.2.0 y el paquete oficial fijado. GPU falló en el host por falta de adaptador Vulkan/WebGPU. La comparación física queda pendiente. |
| Parakeet TFLite directo | Mismo modelo, 614 261 072 bytes. El host añade frontend acústico, tokenizer y gestión de streaming. Existe muestra Android de Google. Alternativa para comparar integración y despliegues de GPU/NPU. |
| Parakeet NPU AOT | Modelos específicos por SoC y variantes de archivo diferentes. La tarjeta publica tamaños de 1.23–1.30 GB para TFLite FP32 compilado. Evaluación condicionada a identificar dispositivo, ABI y acelerador. |
| Whisper Base forzado a español, TFLite de DocWolle | Alternativa contrastada en LiteRT CPU en los mismos 30 clips mexicanos. WER 18.41 %, CER 6.79 %, RSS 770 124 KiB. El modelo portátil pesa 78.4 MB y mezcla INT8 y FP32. Usa un frontend log-Mel y tokenizer externos, con inferencia de clips de hasta 30 s. No pasó por Android ni por una implementación incremental. Se conserva Parakeet como candidato de streaming con mejor WER observado. |
| Gallery ML Kit y modelos generativos | Gallery ofrece caminos de ASR distintos. Su ruta `SpeechProcessorAsrService` usa AudioTranscriber. ML Kit Basic/Advanced y el chat generativo no son parte del piloto. El contenedor `.litertlm` empaqueta un modelo ASR dedicado. No se necesita un modelo generativo ni un corrector semántico. |

Google AI Edge Gallery se inspeccionó en `fc67941e4d5d6afaeef0c384c0851bbeab00151b`. Se contrastaron registro, backends, inicialización, prewarm y streaming. El manifiesto real del AAR 1.2.0 declara API 24 y contiene JNI arm64-v8a, armeabi-v7a, x86 y x86_64. La tarjeta de modelo publica resultados de RAM y velocidad en Galaxy S24 Ultra y WER en inglés. Esas cifras no son mediciones de este proyecto ni permiten aprobar es-MX. Fuentes: [Gallery](https://github.com/google-ai-edge/gallery/tree/fc67941e4d5d6afaeef0c384c0851bbeab00151b/Android/src/app/src/main/java/com/google/ai/edge/gallery/services/asr), [tarjeta Parakeet LiteRT](https://huggingface.co/litert-community/parakeet-tdt-0.6b-v3/tree/d4eae169c98e8e74706426bf2f81c5402fdf2ae6), [muestra LiteRT](https://github.com/google-ai-edge/litert-samples/tree/main/samples/litert/speech_recognition).

## Evidencia inicial, pruebas y viabilidad

- `git rev-parse HEAD`, `git ls-files`, `git log` e inspección de ramas y fuentes identificaron el baseline y el archivo histórico.
- `./gradlew --version` verificó el wrapper tras configurar el proxy del entorno. Primer intento de build limpio con Java disponible: el runtime instalado carecía de compilador. Se procede con Temurin JDK completo y el SDK Android oficial.
- `./gradlew --no-daemon --continue clean assembleDebug assembleRelease assembleDebugAndroidTest testDebugUnitTest lintDebug` es el comando de referencia. Los resultados del reintento, las mediciones y la matriz viven en `VVC_SPEED_SPEAK_TEST_RESULTS.md`.
- No había dispositivo físico conectado al iniciar. El host no expone `/dev/kvm`. Se intenta el emulador x86_64 por software. Esos resultados, si se obtienen, no acreditan micrófono físico, latencia móvil, GPU/NPU, batería ni temperatura.

**Dictamen de viabilidad.** El dictado se puede añadir como componente Android independiente del lector. El baseline recibe **NO APROBADO** para dictado por A01. La calidad de es-MX, la continuidad de captura, la privacidad en ejecución y el rendimiento requieren pruebas de aceptación de la versión intervenida.
