// Pure Kotlin rules shared by the app (Android and iOS) and the shop server, so they can never disagree.
// No platform imports in commonMain: the few platform pieces (QR encoding, secure random) are
// expect/actual, and everything is tested on the JVM, in CI and in the cloud session.
plugins {
  alias(libs.plugins.kotlin.multiplatform)
  // Report and filter shapes (UnitFilter, ReportDto) are @Serializable so the server and app read them the same way.
  alias(libs.plugins.kotlin.serialization)
}

kotlin {
  jvm { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11) } }
  iosArm64()
  iosSimulatorArm64()

  sourceSets {
    commonMain.dependencies {
      api(libs.kotlinx.serialization.core)
    }
    jvmMain.dependencies {
      // QR encoding for printed tags (and decoding, so tests prove a label reads back exactly).
      api(libs.zxing.core)
    }
    iosMain.dependencies {
      implementation(libs.qrcode.kotlin)
    }
    jvmTest.dependencies {
      implementation(libs.kotlin.test)
    }
  }
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask<*>>().configureEach {
  compilerOptions.optIn.add("kotlin.time.ExperimentalTime")
}
