# VVC SPEED SPEAK

Aplicación Android con un piloto de dictado local y un lector de documentos PDF/TXT. Las dos funciones están en **Dictado** y **Lector**, respectivamente.

<p align="center">
  <img src="assets/branding.png" alt="VVC SPEED SPEAK" width="100%">
</p>

## Dictado local

El APK piloto con modelo integrado prepara el dictado al abrirse por primera vez. Abre **VVC SPEED SPEAK Dictado**, espera a que aparezca **Listo para dictar** y pulsa **Iniciar dictado**. Android solicita el permiso de micrófono en ese momento. [GitHub Releases](https://github.com/the-VanCartier-Authority/VVC-SPEED-SPEAK/releases)

Las compilaciones estándar permiten importar [Parakeet-TDT-0.6B-v3 INT8](https://huggingface.co/litert-community/parakeet-tdt-0.6b-v3/tree/d4eae169c98e8e74706426bf2f81c5402fdf2ae6) (615 MB, CC BY 4.0) desde el almacenamiento del teléfono. MediaPipe AudioTranscriber ejecuta LiteRT en CPU y el APK carece de permiso de red. [Documentación técnica](VVC_SPEED_SPEAK_TECHNICAL_DOCUMENTATION.md)

El estado de validación es el de la [matriz de pruebas](VVC_SPEED_SPEAK_TEST_RESULTS.md). El lector usa voces locales instaladas del TTS de Android. Los nombres Kitten y Kokoro distinguen perfiles de tono y configuraciones del lector.

## Compilación

JDK 21, wrapper Gradle 9.3.1, Android SDK 36 y build-tools 36.0.0. La app requiere Android API 24 o posterior. El identificador es `com.vvc.speedspeak`.

```sh
./gradlew --no-daemon clean assembleDebug assembleRelease assembleDebugAndroidTest testDebugUnitTest lintDebug
./gradlew connectedDebugAndroidTest
```

Para compilar el APK piloto con identificador `com.vvc.speedspeak.piloto`, coloca solo el archivo `parakeet_tdt_0.6b_v3_5s_i8_stateful.litertlm` en un directorio y pasa su ruta absoluta.

```sh
./gradlew assembleDebug -PofflineModelDirectory=/ruta/al/modelo
```

GitHub Actions conserva APK y reportes por ejecución. Release requiere JKS y credenciales propias para distribuir una actualización con la misma firma. Consulta la [auditoría](VVC_SPEED_SPEAK_AUDIT_REPORT.md), el [plan de remediación](VVC_SPEED_SPEAK_REMEDIATION_PLAN.md) y el [historial de cambios](VVC_SPEED_SPEAK_CHANGELOG.md).

La implementación histórica en Python y Kivy permanece en la rama [legacy/kivy-python](https://github.com/the-VanCartier-Authority/VVC-SPEED-SPEAK/tree/legacy/kivy-python). Código fuente bajo [Apache-2.0](LICENSE).
