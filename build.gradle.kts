// Archivo de build raíz: configura los plugins comunes para todos los subproyectos.
plugins {
  alias(libs.plugins.android.application) apply false
  alias(libs.plugins.kotlin.compose) apply false
}
