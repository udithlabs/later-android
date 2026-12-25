import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
}

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
  if (keystorePropsFile.isFile) {
    keystorePropsFile.inputStream().use { load(it) }
  }
}

android {
  namespace = "com.udithlabs.later"
  compileSdk = 36
  defaultConfig {
    applicationId = "com.udithlabs.later"
    minSdk = 26
    targetSdk = 36
    versionCode = 3
    versionName = "1.0.2"
  }

  signingConfigs {
    if (keystorePropsFile.isFile) {
      create("release") {
        storeFile = rootProject.file(
          requireNotNull(keystoreProps.getProperty("storeFile")) { "Missing 'storeFile' in keystore.properties" },
        )
        storePassword = requireNotNull(keystoreProps.getProperty("storePassword")) {
          "Missing 'storePassword' in keystore.properties"
        }
        keyAlias = requireNotNull(keystoreProps.getProperty("keyAlias")) {
          "Missing 'keyAlias' in keystore.properties"
        }
        keyPassword = requireNotNull(keystoreProps.getProperty("keyPassword")) {
          "Missing 'keyPassword' in keystore.properties"
        }
      }
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = true
      isShrinkResources = true
      signingConfig = if (keystorePropsFile.isFile) {
        signingConfigs.getByName("release")
      } else {
        logger.warn("WARNING: No keystore.properties found — signing release APK with the DEBUG key.")
        signingConfigs.getByName("debug")
      }
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
    aidl = false
    buildConfig = false
    shaders = false
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

kotlin {
  compilerOptions {
    jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
  }
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)

  // Core Android dependencies
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)

  // Lifecycle & ViewModel
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)

  // Jetpack Compose + Material 3
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)

  // Tooling
  debugImplementation(libs.androidx.compose.ui.tooling)

  // Unit tests
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
}

abstract class ExportSingleApkTask : DefaultTask() {
  @get:InputFile
  @get:PathSensitive(PathSensitivity.NONE)
  abstract val sourceApk: RegularFileProperty

  @get:OutputFile
  abstract val targetApk: RegularFileProperty

  @TaskAction
  fun export() {
    val src = sourceApk.get().asFile
    val dst = targetApk.get().asFile
    dst.parentFile?.mkdirs()
    src.copyTo(dst, overwrite = true)
  }
}

val packageLaterApk by tasks.registering(ExportSingleApkTask::class) {
  group = "build"
  description = "Exports the signed, R8-optimized release APK as later.apk without a debug suffix."
  dependsOn("assembleRelease")
  sourceApk.set(layout.buildDirectory.file("outputs/apk/release/app-release.apk"))
  targetApk.set(layout.buildDirectory.file("outputs/later/later.apk"))
}

val exportRootLaterApk by tasks.registering(ExportSingleApkTask::class) {
  group = "build"
  description = "Copies later.apk to the project root for quick sideloading."
  dependsOn(packageLaterApk)
  sourceApk.set(packageLaterApk.flatMap { it.targetApk })
  targetApk.set(rootProject.layout.projectDirectory.file("later.apk"))
}

tasks.matching { it.name == "assembleRelease" }.configureEach {
  finalizedBy(exportRootLaterApk)
}
