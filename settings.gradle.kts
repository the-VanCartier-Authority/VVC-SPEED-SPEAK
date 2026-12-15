pluginManagement {
  repositories {
    google {
      content {
        includeGroupByRegex("com\\.android.*")
        includeGroupByRegex("com\\.google.*")
        includeGroupByRegex("androidx.*")
      }
    }
    mavenCentral()
    gradlePluginPortal()
  }
}

plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    // GitHub-hosted runners hit Maven Central's rate limit for this large Robolectric JAR.
    exclusiveContent {
      forRepository {
        maven("https://maven-central.storage-download.googleapis.com/maven2")
      }
      filter { includeModule("org.robolectric", "nativeruntime-dist-compat") }
    }
    mavenCentral()
  }
}

rootProject.name = "VVC SPEED SPEAK"

include(":app")
