// The app itself, shared by Android and iOS: the InScan screens (Compose Multiplatform), this
// phone's copy of the inventory (Room), the shop system client (Ktor) and sync. The platform
// pieces (camera, sharing, fonts, settings storage) are expect/actual in androidMain and iosMain.
plugins {
  alias(libs.plugins.kotlin.multiplatform)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.compose.multiplatform)
  alias(libs.plugins.google.devtools.ksp)
  // LOCAL-NO-ANDROID-START
  alias(libs.plugins.android.kotlin.multiplatform.library)
  // LOCAL-NO-ANDROID-END
}

kotlin {
  // LOCAL-NO-ANDROID-START
  androidLibrary {
    namespace = "com.example.shared"
    compileSdk { version = release(36) { minorApiLevel = 1 } }
    minSdk = 24
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11) }
    // The InScan fonts live in androidMain/res/font.
    androidResources { enable = true }
  }
  // LOCAL-NO-ANDROID-END

  listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
    target.binaries.framework {
      baseName = "InScanShared"
      isStatic = true
    }
  }

  sourceSets {
    commonMain.dependencies {
      api(project(":core"))
      implementation(compose.runtime)
      implementation(compose.foundation)
      implementation(compose.material3)
      implementation(compose.ui)
      implementation(libs.cmp.material.icons.extended)
      implementation(libs.kotlinx.coroutines.core)
      implementation(libs.kotlinx.serialization.json)
      implementation(libs.kotlinx.datetime)
      implementation(libs.ktor.client.core)
      implementation(libs.okio)
      api(libs.androidx.room.runtime)
    }
    // LOCAL-NO-ANDROID-START
    androidMain.dependencies {
      implementation(libs.ktor.client.okhttp)
      implementation(libs.kotlinx.coroutines.android)
      implementation(libs.androidx.activity.compose)
      implementation(libs.androidx.core.ktx)
      implementation(libs.androidx.lifecycle.runtime.compose)
      implementation(libs.accompanist.permissions)
      implementation(libs.androidx.camera.camera2)
      implementation(libs.androidx.camera.core)
      implementation(libs.androidx.camera.lifecycle)
      implementation(libs.androidx.camera.view)
      implementation(libs.mlkit.barcode.scanning)
    }
    // LOCAL-NO-ANDROID-END
    iosMain.dependencies {
      implementation(libs.ktor.client.darwin)
      implementation(libs.androidx.sqlite.bundled)
    }
    commonTest.dependencies {
      implementation(libs.kotlin.test.common)
      implementation(libs.kotlinx.coroutines.test)
    }
  }
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask<*>>().configureEach {
  compilerOptions.optIn.addAll("kotlin.time.ExperimentalTime", "androidx.compose.material3.ExperimentalMaterial3Api")
  compilerOptions.freeCompilerArgs.add("-Xexpect-actual-classes")
}

ksp {
  // One schema history for every platform; the Android migration tests read it from here.
  arg("room.schemaLocation", "$rootDir/app/schemas")
}

dependencies {
  // LOCAL-NO-ANDROID-START
  add("kspAndroid", libs.androidx.room.compiler)
  // LOCAL-NO-ANDROID-END
  add("kspIosArm64", libs.androidx.room.compiler)
  add("kspIosSimulatorArm64", libs.androidx.room.compiler)
}

// Ktor's OkHttp engine would pull OkHttp 5.5, whose Android library needs compileSdk 37. Hold it at
// 5.3 until the app moves to compileSdk 37.
dependencies {
  constraints {
    add("androidMainImplementation", "com.squareup.okhttp3:okhttp") { version { strictly("5.3.2") } }
    add("androidMainImplementation", "com.squareup.okhttp3:okhttp-android") { version { strictly("5.3.2") } }
    add("androidMainImplementation", "com.squareup.okhttp3:logging-interceptor") { version { strictly("5.3.2") } }
  }
}
