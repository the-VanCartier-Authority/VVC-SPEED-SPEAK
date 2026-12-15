# Matriz y resultados de pruebas

**Fecha UTC** 2026-12-15. **Base** `77bd0b9b43b97712a25ff2085b4c181f3d6c4e52`. **Versión de trabajo** 1.0. **Entorno** Linux Cloud x86_64 AMD EPYC 9V74, cuota de 4 CPU, JDK Temurin 21.0.13.1+2, Gradle 9.3.1, Android SDK 36, build-tools 36.0.0. Teléfono objetivo aún sin identificar. Revisión del piloto con salida de texto `0663d4affcec9b24e57af8ac8892651e7e7899f5`. Versión local 1.0, código 1; ejecución GitHub 29, código 29. La prueba de inferencia inicial que pasó corresponde a la revisión `51a0879b5ec0657c8841639e60a67d0a419ef906` y código de APK 27.

| Área | Comprobación | Resultado observado |
|---|---|---|
| Compilación base | `clean assembleDebug assembleRelease assembleDebugAndroidTest` | Las tres variantes se empaquetaron. El primer intento había fallado con un JRE que carecía de `javac`. |
| Unitarias base | JUnit y Robolectric | 5/5 al fijar caché de Robolectric bajo el workspace. |
| Recuperación del lector | SHA `42616177611500d88d24f0cd253a49b43755b803` | APK Debug firmado, Release sin firmar y APK de instrumentación generados. 10/10 unitarias y Robolectric, lint 0 errores y 40 avisos. Verificación estática sin permisos de red. La ejecución GitHub 49449875633 encontró HTTP 429 en la dependencia Robolectric; se acotó un espejo al artefacto afectado. |
| Candidato de dictado | Debug, Release local sin firma y APK de pruebas | Generados en Linux. 13/13 unitarias/Robolectric. Lint 0 errores, 42 advertencias. APK Debug de 169 MiB, firma v2 verificada. Los SHA-256 locales están en [evidencia de compilación](evidence/local-build-verification.txt). |
| Código base | `lintDebug` | 0 errores, 40 avisos. |
| Permisos base | `aapt dump permissions` | Sin red y sin micrófono. AndroidX añadió el permiso interno de receptor dinámico con protección de firma. |
| ASR | Parakeet INT8, MediaPipe 1.4.0, CPU, FLEURS es-419 | 40/40 resultados finales no vacíos. 40/40 produjeron parciales. |
| Calidad lingüística | FLEURS es-419, 40 referencias distintas | WER **6.35 %**, CER **3.66 %**, con signos excluidos del cómputo y tildes conservadas. Las hipótesis incluyen inserciones y duplicaciones reales. |
| Streaming | Fragmentos de 100 ms y vaciado | Primer parcial p50 **2.50 s** y p95 **2.565 s** de audio alimentado. Cómputo acumulado del parcial p50 **951 ms** y p95 **1 510 ms**. Vaciado p50 **761 ms** y p95 **1 446 ms**. |
| Rendimiento de modelo | Arranque y factor de tiempo real en host | **2.74 s** para carga y prewarm. RTF **0.563**. El host no mide rendimiento en Android. |
| Aceleración | Delegate GPU del mismo artefacto | Error de inicialización por falta de Vulkan/WebGPU compatible. Se comprobó CPU. NPU requiere un SoC específico. |
| Privacidad | Análisis estático de APK | APK piloto sin permisos INTERNET ni ACCESS_NETWORK_STATE; solo micrófono y permiso interno AndroidX con protección de firma. El tráfico por UID sigue pendiente en hardware. |
| Voz mexicana | Validación del corpus es-MX | Piloto adicional con 30 clips de un hablante mexicano. WER **15.16 %** y CER **7.26 %**. 30/30 finales y parciales. El WER supera el umbral limpio de 15 % y falta el corpus de aceptación con seis hablantes y teléfono. |
| Rendimiento es-MX en host | Archivos Ald en Linux x86_64 | Inicio **2.31 s**; RTF **0.168**; RSS máximo del proceso **1 625 084 KiB**. Parcial p50/p95 **172/229 ms** de cómputo y **1.30/1.30 s** de audio. Vaciado p50/p95 **206/297 ms**. |
| Comparación LiteRT CPU | Whisper Base es TFLite en los mismos 30 clips Ald | 30/30 finales; WER **18.41 %**, CER **6.79 %**, RSS **770 124 KiB**, RTF **0.070**. Clip completo p50/p95 **635/824 ms**. Sin medición de parciales, porque esa firma procesa un clip completo. |
| Control acústico | Archivos mexicanos derivados, Parakeet CPU | Ruido blanco 12 dB en 8 clips subió WER de **8.72 %** a **11.41 %**, CER de **4.96 %** a **6.51 %**. Pausa de 1.5 s en tres pares subió WER de **12.07 %** a **15.52 %**, CER de **4.89 %** a **7.44 %**. Un control de silencio digital de 8 s devolvió texto vacío. |
| ASR en Android | [GitHub Actions 49453380515](https://github.com/the-VanCartier-Authority/VVC-SPEED-SPEAK/actions/runs/49453380515), Android 16 x86_64, modo avión | **5/5 instrumentales**. MediaPipe 1.2.3/LiteRT CPU produjo **9 parciales**, **6 finales durante alimentación** y **2 al vaciar** el clip de español latinoamericano. Pasaron las palabras de referencia «viajeros» y «clima». La prueba ASR tardó 24.93 s con copia del modelo y reproducción de 12.84 s de audio. No es una métrica de latencia de micrófono. |
| Tiempo del clip en Android | [Reejecución 49454698179](https://github.com/the-VanCartier-Authority/VVC-SPEED-SPEAK/actions/runs/49454698179), mismo emulador API 36 | Apertura y calentamiento **1.27 s**; la alimentación pautada de **12.84 s** de audio tomó **18.58 s**; vaciado **1.77 s**. Un clip. La ejecución quedó por detrás del ritmo del audio. En el APK final, la prueba equivalente midió **1.47 s** de apertura y calentamiento, **20.49 s** de alimentación y **2.15 s** de vaciado para el mismo clip de **12.84 s**. La latencia desde micrófono y el rendimiento ARM siguen pendientes. |
| Captura y audio | Micrófono, pérdidas, revocación, llamadas, pausas y ruido | El emulador API 36 de GitHub instaló la app y entregó bloques PCM con el permiso concedido. Todavía se requiere probar voz real, revocación, interrupciones, estabilidad larga y pérdidas de captura. |
| Instrumentación inicial | [GitHub Actions 49451243879](https://github.com/the-VanCartier-Authority/VVC-SPEED-SPEAK/actions/runs/49451243879), Android 16 x86_64 | 4/5 pruebas. Pasaron paquete, navegación, permiso sin Internet y entrega de bloques PCM. La prueba del clip local recibió una señal reducida a ±1 cuenta PCM16. Los vacíos observados en las ejecuciones 49451243879 y 49452204020 se explican por leer el WAV flotante como entero sin escalar. El clip corregido alcanza un pico de 0.7124 de la escala y se valida por SHA-256, cantidad de muestras y amplitud antes de atribuir un fallo al reconocimiento. |
| Puntuación literal | 30 clips Ald | Cómputo literal (incluye mayúsculas, espacios y signos) CER **10.54 %** para Parakeet y **10.64 %** para Whisper. Puntuación final exacta en **18/26** y **10/26** referencias con signo final, respectivamente. La muestra carece de secuencias en dígitos y no valida la transcripción de cantidades. |
| Interfaz y resiliencia | Controles, TalkBack, copia/compartir, bloqueo y sesiones de 30 min | La navegación del piloto pasó en Android 16. La rama añade copia y compartir. La validación con TalkBack, pegado real en aplicaciones de terceros, bloqueo y 30 min de uso requiere seguimiento de la matriz. |
| Energía | CPU/GPU/NPU móvil, temperatura y consumo | Sin medición en teléfono físico. |
| Dependencias ASR | OSV sobre coordenadas muestreadas | Guava 27.0.1-android y protobuf-javalite 4.26.1, transitivas del AAR, tienen avisos. Guava 33.8.0-android y protobuf-javalite 4.36.2 no devolvieron avisos en esa consulta. El grafo resuelve las versiones corregidas. La consulta de 104 coordenadas de runtime no devolvió avisos; no cubre el contenido nativo de los AAR. |

El corpus y las hipótesis reproducibles están en [evidence](evidence/README.md). Sacar WER/CER de las transcripciones manuales de es-MX, registrar p50/p95 en vivo, y conservar identificadores de marcadores y errores de captura. Para pérdida de audio usar entrada medida y comparación de muestras o marcadores. Sin entrada de referencia no se calcula una tasa de pérdidas fiable.

## APK de prueba

GitHub Actions 29 completó la compilación limpia, 13 pruebas locales y 6 instrumentales. Generó el APK Debug instalable de VVC SPEED SPEAK 1.0 (código 29) y verificó sus permisos. La evidencia del emulador está en [android-run-29](evidence/android-run-29.txt). SHA-256 del ZIP de verificación `114e7332ffeaf5122629ee647896f46adebf39227f0059e0d9a28f25d73a9db4`. Extraer `app-debug.apk` del directorio `outputs/apk/debug` del artefacto. [APK y reportes de GitHub Actions](https://github.com/the-VanCartier-Authority/VVC-SPEED-SPEAK/actions/runs/49454840342/artifacts/16838394756).

## Dictamen de esta entrega

**NO APROBADO para uso cotidiano.** El producto de origen funcionaba como lector de documentos y carecía de micrófono e inferencia ASR. Se recuperaron el lector local y la exportación de audio en su alcance comprobable. Se integró Parakeet INT8 con MediaPipe AudioTranscriber/LiteRT CPU en Android, seleccionado como candidato por los resultados parciales/finales y su menor WER en la comparación mexicana del piloto. La corrección del fixture PCM permitió comprobar el flujo ASR en el emulador en modo avión. La precisión mexicana de aceptación, las pérdidas en captura, la recuperación ante llamadas y el rendimiento del teléfono objetivo siguen abiertos. El APK firmado de depuración sirve para el piloto.

Las fases 0 a 2 se verificaron con repositorio, compilación, pruebas locales e instrumentación en Android. La fase 3 incorpora dictado editable, copia, compartir, mediciones y controles acústicos. La validación de calidad con varios hablantes y destinos reales queda pendiente. Las comprobaciones físicas de manos libres, estabilidad y validación de uso cotidiano quedan en las fases 4 a 6.

## Pendientes antes de aceptar el MVP

| Prioridad | Defecto o comprobación pendiente | Evidencia requerida |
|---|---|---|
| P0 | Falta validación en el teléfono físico objetivo. | Instalación, sesión completa de micrófono en modo avión y comprobación de privacidad por UID. |
| P1 | El piloto mexicano de un hablante excedió el WER limpio propuesto. | Corpus de aceptación con seis o más hablantes de México, casos difíciles y ambientes de ruido. |
| P1 | Ritmo de ingestión y captura continua en el dispositivo objetivo. | Validar si la CPU física transcribe más rápido de lo que llega el audio, medir la cola acotada y registrar interrupciones por desbordamiento. |
| P1 | Interrupciones, reanudación y sesiones largas. | Revocación de permiso, llamadas, suspensión, marcadores de continuidad y mediciones de pérdidas en Android físico. |
| P2 | Accesibilidad y destino externo. | TalkBack, fuente ampliada, controles con una mano y prueba de pegado en una app de destino. |
| P2 | Recuperación si Android termina el proceso y control manos libres. | Probar borrador privado, avisos accesibles y falsas activaciones antes de habilitar comandos vocales. |
| P2 | Rendimiento en aceleradores y batería. | Comparación en el SoC real, RAM, CPU, p95, consumo y temperatura. |
| P2 | Cobertura del lector PDF y WAV. | El analizador actual requiere texto seleccionable. El proveedor TTS limita el tamaño de entrada de una exportación. |
