# VVC SPEED SPEAK

> **Texto → Voz → Audio** | Lector de documentos PDF/TXT 100% offline para Android.

<p align="center">
  <img src="assets/branding.png" alt="VVC SPEED SPEAK Banner" width="100%">
</p>

---

## Características

* **⚡ Rápido:** procesamiento local del documento en el dispositivo.
* **🔒 Privado:** todo se procesa localmente; la app no declara ni un solo permiso (ni red ni almacenamiento).
* **📱 100% offline:** funciona sin conexión una vez instalada.
* **📄 Lector de documentos:** carga y lectura de archivos **PDF** y **TXT** de gran tamaño, con resaltado de la oración en curso.
* **🎙️ Voz del sistema:** lectura mediante el motor TTS de Android con perfiles de tono preajustados (familias Kitten y Kokoro). **Nota honesta:** aún no hay motor neuronal integrado; KittenTTS/Kokoro-82M se integrarán en una fase posterior.

---

## Stack real

| Componente | Versión |
| --- | --- |
| Lenguaje | Kotlin 2.2 (Jetpack Compose, Material 3) |
| JDK | **21** (Temurin en CI) |
| Gradle | 9.3.1 (wrapper) con AGP 9.1.1 |
| Android SDK | **compileSdk 36** · targetSdk 36 · minSdk 24 |
| Síntesis de voz | `android.speech.tts.TextToSpeech` (voz del sistema) |
| Permisos del APK | **Ninguno** |

**Identificador de aplicación:** `com.vvc.speedspeak`

---

## Comandos reales

```bash
# APK debug (firma debug estándar, sin configuración extra)
./gradlew assembleDebug

# Tests unitarios (JUnit + Robolectric)
./gradlew testDebugUnitTest

# Análisis estático (Android Lint)
./gradlew lintDebug

# APK release firmada (requiere keystore y variables de entorno)
KEYSTORE_PATH=my-upload-key.jks STORE_PASSWORD=**** KEY_PASSWORD=**** ./gradlew assembleRelease

# versionCode automático (p. ej. desde un número de build)
VERSION_CODE=42 ./gradlew assembleRelease
```

Las APKs se generan en `app/build/outputs/apk/debug/` y `app/build/outputs/apk/release/`.

Verificación de permisos del APK resultante:

```bash
$ANDROID_HOME/build-tools/36.0.0/aapt dump badging app/build/outputs/apk/release/app-release.apk | grep uses-permission
# (sin resultados: el APK no declara permisos)
```

---

## CI/CD (GitHub Actions)

El workflow `.github/workflows/main.yml` ejecuta en cada push/PR a `main`:

1. **JDK 21 (Temurin)** + Android SDK (platform 36, build-tools 36.0.0).
2. **Unit tests**: `./gradlew testDebugUnitTest` (JUnit + Robolectric).
3. **Lint**: `./gradlew lintDebug`.
4. **Build**: `./gradlew assembleDebug assembleRelease` con `versionCode` automático (`github.run_number`).
5. **Verificación de badging**: paso `aapt dump badging` que **falla el pipeline** si el APK declara `INTERNET` o `ACCESS_NETWORK_STATE`.

**Firma estable por secrets:** define en los secrets del repositorio:

- `KEYSTORE_BASE64` — keystore (JKS) codificado en base64, alias `upload`.
- `STORE_PASSWORD` y `KEY_PASSWORD` — contraseñas del keystore y de la clave.

Sin `KEYSTORE_BASE64`, la CI genera un keystore efímero solo para esa ejecución (APK instalable pero no actualizable sobre builds previos).

**versionCode automático:** cada ejecución inyecta `VERSION_CODE=${{ github.run_number }}`, así el `versionCode` incrementa en cada build sin tocar el código.

Los artefactos (APK debug/release firmadas y reportes de tests/lint) se publican en la pestaña **Actions**.

---

## Estructura del proyecto

```
app/src/main/java/com/vvc/speedspeak/
├── MainActivity.kt        # Entrada Compose
├── model/                 # TtsVoice, ExtractedDocument, PlaybackStatus, TtsEngineType
├── tts/                   # OfflineTtsPlayer (TextToSpeech) + catálogos de perfiles
├── ui/                    # MainScreen, componentes y tema Obsidian/Neón
├── util/                  # DocumentExtractor (PDF/TXT → oraciones)
└── viewmodel/             # VvcSpeedSpeakViewModel

assets/                    # Recursos de marca (banner, logo, icono)
```

## Historia: vía Python/Kivy

La vía original de desarrollo con **Python / Kivy / Buildozer** (`main.py`, `buildozer.spec`, `requirements.txt`) está archivada en la rama [`legacy/kivy-python`](https://github.com/the-VanCartier-Authority/VVC-SPEED-SPEAK/tree/legacy/kivy-python). La app nativa Kotlin/Compose de esta rama `main` es el producto oficial y único stack mantenido.

## Licencia

Distribuido bajo la licencia [Apache-2.0](LICENSE).
