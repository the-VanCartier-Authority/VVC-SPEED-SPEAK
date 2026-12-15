# Cambios de VVC SPEED SPEAK

## 1.0 · Rama de recuperación y dictado local

- `71ec5f7` documenta la auditoría inicial de `main` y los criterios de verificación antes de modificar código.
- `29c3f3b` y `4261617` restringen el lector a voces offline, descartan eventos TTS obsoletos y esperan la confirmación de síntesis antes de guardar el WAV. Limitan el procesamiento de documentos y cancelan importaciones desplazadas por acciones más recientes.
- `d2cd76e` y `4fc1887` añaden ejecución instrumental, corpus es-MX y evidencia del ensayo es-419.
- `70ef73b` incorpora dictado piloto, verificación criptográfica del modelo, PCMs por fragmentos, resultados parciales/finales, ciclo de vida de captura y pruebas para Android.

- `43350a0` y `ef654a5` actualizan a MediaPipe 1.2.3 conservando API 24, delimitan el diagnóstico de parciales y finales y registran la prueba en modo avión.
- `51a0879` corrige la escala de la grabación de prueba de flotante a PCM16. Se valida su amplitud y SHA-256.

- `0663d4a` añade copia de texto con la marca de contenido sensible y el selector de aplicaciones de Android. Conserva espacios de párrafo existentes y elimina la visualización de una hipótesis al llegar su segmento definitivo.

La preparación de una Release estable y el dictamen de uso cotidiano dependen de la matriz de aceptación. El [informe](VVC_SPEED_SPEAK_TEST_RESULTS.md) registra esas comprobaciones.
