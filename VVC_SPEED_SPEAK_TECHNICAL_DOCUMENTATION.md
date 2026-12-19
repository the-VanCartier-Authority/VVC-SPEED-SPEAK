# Documentación técnica de VVC SPEED SPEAK

## Instalar y probar el APK

Instala el APK piloto con modelo integrado y abre **VVC SPEED SPEAK Dictado**. En el primer arranque la aplicación verifica y prepara el modelo en el almacenamiento privado, para lo que requiere 615 MB libres además del APK. El paquete `com.vvc.speedspeak.piloto` se instala junto con las compilaciones estándar. [APK piloto en GitHub Releases](https://github.com/the-VanCartier-Authority/VVC-SPEED-SPEAK/releases)

Cuando aparezca **Listo para dictar**, pulsa **Iniciar dictado**, autoriza el micrófono y empieza a hablar cuando aparezca **Micrófono activo**. Pulsa **Detener dictado** para vaciar los fragmentos pendientes. El resultado definitivo queda en **Transcripción** y puede editarse, copiarse o compartirse. El portapapeles se marca como sensible. En **Lector** puedes abrir un TXT o PDF con texto seleccionable y reproducirlo si hay una voz local de Android instalada. El WAV se guarda mediante el selector del sistema para textos dentro del límite del proveedor TTS.

En la compilación estándar, descarga el modelo a tu teléfono y selecciónalo desde **Dictado → Instalar modelo local**. Tanto el importador como la preparación automática verifican 614 588 752 bytes y SHA-256 `66c5a74cf6c2c1d2b990901f6cece5bb53e3214dbceafa0989900a6f0eeb3504`. El modelo es una conversión INT8 de Parakeet-TDT-0.6B-v3 de NVIDIA publicada por LiteRT Community bajo CC BY 4.0. [Modelo Parakeet INT8](https://huggingface.co/litert-community/parakeet-tdt-0.6b-v3/tree/d4eae169c98e8e74706426bf2f81c5402fdf2ae6)

## Componentes y ciclo de vida

La app conserva una Activity Compose y dos ViewModels. El lector encapsula `TextToSpeech` y el extractor de documentos. El dictado abre un `AudioRecord` de 16 kHz, mono, PCM16 con fuente `VOICE_RECOGNITION` y pasa frames de 100 ms a una cola acotada de tres segundos. Una sobrecarga explícita interrumpe la sesión y conserva los segmentos ya reconocidos. El trabajo de captura va a IO y la inferencia usa un hilo dedicado. La aplicación vacía LiteRT al detenerse y detiene captura al salir de Dictado o al recibir `ON_STOP`. Si Android silencia el micrófono, API 29+ consulta `isClientSilenced`; los errores de lectura y tiempos sin muestras también finalizan la sesión. El cliente empieza otra sesión deliberadamente. No se solicita foco de salida para capturar; al entrar en Dictado se detiene el lector.

MediaPipe Tasks Audio 1.2.3 proporciona `AudioTranscriber` y LiteRT CPU. El modelo ASR tiene codificador FastConformer y transductor TDT, con peso INT8 y autodetección de idioma. El bundle `.litertlm` aporta tokenizer, configuración y modelo acústico sin necesidad de usar las APIs de un modelo de chat. Las ventanas y uniones de audio son responsabilidad del motor. La UI conserva por separado hipótesis y texto final. Solo suprime un evento final idéntico con los mismos tiempos. El dictado conserva el contenido de las frases. Parakeet proporciona puntuación y mayúsculas.

El audio queda en memoria. El modelo vive en `noBackupFilesDir`. El texto queda en el ViewModel activo durante cambios de configuración y se pierde al terminar el proceso. Se conserva el texto definitivo anterior al iniciar otra captura. La app declara micrófono y se comprueba que el APK carezca de permisos de red. Se excluye el transporte de datos de MediaPipe y se desactiva el backup de la app. El lector limita la entrada a 16 MiB, y sus datos PDF decodificados acumulados a 32 MiB. El soporte PDF se limita al analizador existente de texto seleccionable. Escaneados, PDF complejos y límites del motor de voz están indicados en los defectos pendientes.

## Compilación y pruebas

JDK 21, platform-tools, plataforma Android 36 y build-tools 36.0.0. API mínima 24. Para release estable configura `KEYSTORE_PATH`, `STORE_PASSWORD` y `KEY_PASSWORD` con un JKS propiedad del proyecto y alias `upload`. El build Debug usa la clave de desarrollo y el Release sin esas credenciales sale sin firmar.

```sh
./gradlew --no-daemon clean assembleDebug assembleRelease assembleDebugAndroidTest testDebugUnitTest lintDebug
"$ANDROID_HOME/build-tools/36.0.0/aapt" dump permissions app/build/outputs/apk/debug/app-debug.apk
"$ANDROID_HOME/build-tools/36.0.0/apksigner" verify --verbose app/build/outputs/apk/debug/app-debug.apk
adb push /ruta/al/modelo.litertlm /data/local/tmp/vvc-parakeet.litertlm
./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.verifyAsr=true
```

## Validación en el teléfono objetivo

- Registrar fabricante, modelo, versión de Android, ABI, SoC, memoria, estado de batería, temperatura de partida, versión y firma del APK, y SHA del modelo.
- Grabar el corpus [es-MX](evidence/es-MX-references.tsv) con seis o más hablantes, mínimo 120 muestras y consentimiento para el conjunto de pruebas. Medir WER/CER global y por condiciones. Evaluar cifras, signos, nombres y direcciones de forma separada.
- Repetir dictado con micrófono integrado, distancias registradas y ruido medido. Usar marcas de voz alrededor de pausas y examinar omisiones y repeticiones. Medir 30 minutos continuos, eventos de buffer, pausas, llamadas, revocación y reentrada. Registrar resultados visibles y si el último parcial llegó a finalizar.
- Medir desde el comienzo de voz al primer parcial y desde la acción de detener hasta el texto definitivo, en p50 y p95. Usar Perfetto y `adb shell dumpsys meminfo com.vvc.speedspeak` para CPU/RAM. Registrar descarga de batería y `adb shell dumpsys thermalservice`; comparar contra reposo en condiciones equivalentes.
- Probar TalkBack, tamaño de fuente ampliado, teclado, selección y pegado en una aplicación de notas. Repetir con modo avión, verificar el manifiesto y observar tráfico por UID al habilitar red en un entorno de prueba.
