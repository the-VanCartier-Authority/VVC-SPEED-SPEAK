plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
}

val offlineModelDirectory = providers.gradleProperty("offlineModelDirectory").orNull?.let {
  rootProject.file(it).also { directory ->
    require(directory.resolve("parakeet_tdt_0.6b_v3_5s_i8_stateful.litertlm").length() == 614_588_752L) {
      "offlineModelDirectory must contain the complete Parakeet INT8 model."
    }
  }
}

android {
  namespace = "com.vvc.speedspeak"
  compileSdk = 36

  defaultConfig {
    applicationId = "com.vvc.speedspeak"
    minSdk = 24
    targetSdk = 36
    // CI inyecta VERSION_CODE (github.run_number) para un versionCode automático.
    versionCode = System.getenv("VERSION_CODE")?.toIntOrNull() ?: 1
    versionName = "1.0"
    manifestPlaceholders["appLabel"] = "@string/app_name"
    buildConfigField("boolean", "BUNDLED_MODEL", "false")

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // Firma estable por secrets: CI decodifica KEYSTORE_BASE64 a my-upload-key.jks
  // (alias "upload") y expone STORE_PASSWORD / KEY_PASSWORD. Si el keystore no
  // existe (build local sin keystore), la variante release queda sin firmar y
  // el build no falla.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "my-upload-key.jks"
      storeFile = rootProject.file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      val releaseKeystore =
        rootProject.file(System.getenv("KEYSTORE_PATH") ?: "my-upload-key.jks")
      signingConfig = if (releaseKeystore.exists()) signingConfigs.getByName("release") else null
    }
    debug {
      // Firma debug estándar (~/.android/debug.keystore): build local sin pasos extra.
      if (offlineModelDirectory != null) {
        applicationIdSuffix = ".piloto"
        manifestPlaceholders["appLabel"] = "@string/app_name_offline_pilot"
        buildConfigField("boolean", "BUNDLED_MODEL", "true")
      }
    }
  }
  if (offlineModelDirectory != null) {
    sourceSets.getByName("debug").assets.directories.addAll(
      listOf(offlineModelDirectory.absolutePath, file("src/pilot/assets").absolutePath)
    )
    androidResources.noCompress += "litertlm"
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

// Dependencias mínimas para la app Compose offline: nada de Firebase, Room,
// Moshi, Retrofit, OkHttp, Coil ni KSP (la app no usa red ni base de datos).
dependencies {
  implementation(libs.mediapipe.audio) {
    // AudioTranscriber uses native inference directly and requires no logging transport.
    exclude(group = "com.google.android.datatransport")
  }
  constraints {
    implementation(libs.guava.android)
    implementation(libs.protobuf.lite)
  }
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)

  testImplementation(libs.androidx.core)
  testImplementation(libs.junit)
  testImplementation(libs.robolectric)

  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)

  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
}
