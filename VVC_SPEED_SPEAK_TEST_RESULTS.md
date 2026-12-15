# Matriz y resultados de pruebas

**Fecha UTC** 2026-12-15. **Base** `77bd0b9b43b97712a25ff2085b4c181f3d6c4e52`. **Versión de trabajo** 1.0. **Entorno** Linux Cloud x86_64 AMD EPYC 9V74, cuota de 4 CPU, JDK Temurin 21.0.13.1+2, Gradle 9.3.1, Android SDK 36, build-tools 36.0.0. Teléfono objetivo aún sin identificar.

| Área | Comprobación | Resultado observado |
|---|---|---|
| Compilación base | `clean assembleDebug assembleRelease assembleDebugAndroidTest` | Las tres variantes se empaquetaron. El primer intento había fallado con un JRE que carecía de `javac`. |
| Unitarias base | JUnit y Robolectric | 5/5 al fijar caché de Robolectric bajo el workspace. |
| Recuperación del lector | SHA `42616177611500d88d24f0cd253a49b43755b803` | APK Debug firmado, Release sin firmar y APK de instrumentación generados. 10/10 unitarias y Robolectric, lint 0 errores y 40 avisos. Verificación estática sin permisos de red. La ejecución GitHub 49449875633 encontró HTTP 429 en la dependencia Robolectric; se acotó un espejo al artefacto afectado. |
| Código base | `lintDebug` | 0 errores, 40 avisos. |
| Permisos base | `aapt dump permissions` | Sin red y sin micrófono. AndroidX añadió el permiso interno de receptor dinámico con protección de firma. |
| ASR | Parakeet INT8, MediaPipe 1.4.0, CPU, FLEURS es-419 | 40/40 resultados finales no vacíos. 40/40 produjeron parciales. |
| Calidad lingüística | FLEURS es-419, 40 referencias distintas | WER **6.35 %**, CER **3.66 %**, con signos excluidos del cómputo y tildes conservadas. Las hipótesis incluyen inserciones y duplicaciones reales. |
| Streaming | Fragmentos de 100 ms y vaciado | Primer parcial p50 **2.50 s** y p95 **2.565 s** de audio alimentado. Cómputo acumulado del parcial p50 **951 ms** y p95 **1 510 ms**. Vaciado p50 **761 ms** y p95 **1 446 ms**. |
| Rendimiento de modelo | Arranque y factor de tiempo real en host | **2.74 s** para carga y prewarm. RTF **0.563**. El host no mide rendimiento en Android. |
| Aceleración | Delegate GPU del mismo artefacto | Error de inicialización por falta de Vulkan/WebGPU compatible. Se comprobó CPU. NPU requiere un SoC específico. |
| Privacidad | Análisis estático de APK | El manifiesto base carece de permisos de red. La captura de tráfico y la prueba en modo avión se reservan para la aplicación intervenida. |
| Voz mexicana | Validación del corpus es-MX | Pendiente de grabaciones y teléfono. El piloto es-419 no acredita el umbral es-MX. |
| Captura y audio | Micrófono, pérdidas, revocación, llamadas, pausas y ruido | Pendiente de validar producto ASR. 40/40 corresponde a inferencia de clips, no a sesiones de micrófono. |
| Interfaz y resiliencia | Controles, TalkBack, copia/compartir, bloqueo y sesiones de 30 min | Pendiente de la fase correspondiente y de ejecución en Android. |
| Energía | CPU/GPU/NPU móvil, temperatura y consumo | Sin medición en teléfono físico. |
| Dependencias ASR | OSV sobre coordenadas muestreadas | Guava 27.0.1-android y protobuf-javalite 4.26.1, transitivas del AAR, tienen avisos. Guava 33.8.0-android y protobuf-javalite 4.36.2 no devolvieron avisos en esa consulta. No constituye cobertura completa del grafo. |

El corpus y las hipótesis reproducibles están en [evidence](evidence/README.md). Sacar WER/CER de las transcripciones manuales de es-MX, registrar p50/p95 en vivo, y conservar identificadores de marcadores y errores de captura. Para pérdida de audio usar entrada medida y comparación de muestras o marcadores. Sin entrada de referencia no se calcula una tasa de pérdidas fiable.
