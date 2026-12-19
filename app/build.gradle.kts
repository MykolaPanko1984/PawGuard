import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.aistudio.pawguard.kxtrzm"
    minSdk = 24
    targetSdk = 36

    val versionProps = Properties().apply {
      val propsFile = rootProject.file("version.properties")
      if (propsFile.exists()) {
        propsFile.inputStream().use { load(it) }
      }
    }
    val defaultVersionName = listOf(
      versionProps.getProperty("VERSION_MAJOR", "1"),
      versionProps.getProperty("VERSION_MINOR", "0"),
      versionProps.getProperty("VERSION_PATCH", "0")
    ).joinToString(".")
    val defaultVersionCode = versionProps.getProperty("VERSION_CODE", "1").toIntOrNull() ?: 1

    val resolvedVersionCode = (project.findProperty("versionCode") as? String)?.toIntOrNull()
      ?: System.getenv("APP_VERSION_CODE")?.toIntOrNull()
      ?: defaultVersionCode
    val resolvedVersionName = (project.findProperty("versionName") as? String)?.takeIf { it.isNotBlank() }
      ?: System.getenv("APP_VERSION_NAME")?.takeIf { it.isNotBlank() }
      ?: defaultVersionName

    versionCode = resolvedVersionCode
    versionName = resolvedVersionName

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    val defaultWelcomeEmailWebhookUrl =
      "https://script.google.com/macros/s/AKfycbzTIBpq7Rab5kNK-vYwwdWRwSZO0kzD6TqPjuPCvaw4yLslmZKT1rA38bILOYVj9pnP/exec"
    val welcomeEmailWebhookUrl = (project.findProperty("welcomeEmailWebhookUrl") as? String)
      ?.takeIf { it.isNotBlank() }
      ?: System.getenv("WELCOME_EMAIL_WEBHOOK_URL")?.takeIf { it.isNotBlank() }
      ?: defaultWelcomeEmailWebhookUrl
    val escapedWelcomeWebhookUrl = welcomeEmailWebhookUrl.replace("\\", "\\\\").replace("\"", "\\\"")

    release {
      isCrunchPngs = false
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      buildConfigField("String", "APPCHECK_DEBUG_TOKEN", "\"\"")
      buildConfigField("boolean", "USE_FIREBASE_EMULATOR", "false")
      buildConfigField("String", "FIREBASE_EMULATOR_HOST", "\"10.0.2.2\"")
      buildConfigField("String", "WELCOME_EMAIL_WEBHOOK_URL", "\"$escapedWelcomeWebhookUrl\"")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      val appCheckDebugToken = (project.findProperty("appCheckDebugToken") as? String)
        ?.takeIf { it.isNotBlank() }
        ?: System.getenv("FIREBASE_APPCHECK_DEBUG_TOKEN")?.takeIf { it.isNotBlank() }
        ?: ""
      val escapedDebugToken = appCheckDebugToken.replace("\\", "\\\\").replace("\"", "\\\"")
      buildConfigField("String", "APPCHECK_DEBUG_TOKEN", "\"$escapedDebugToken\"")
      val useFirebaseEmulator = ((project.findProperty("useFirebaseEmulator") as? String)
        ?: System.getenv("USE_FIREBASE_EMULATOR")
        ?: "false").equals("true", ignoreCase = true)
      val emulatorHost = ((project.findProperty("firebaseEmulatorHost") as? String)
        ?.takeIf { it.isNotBlank() }
        ?: System.getenv("FIREBASE_EMULATOR_HOST")?.takeIf { it.isNotBlank() }
        ?: "10.0.2.2").replace("\\", "\\\\").replace("\"", "\\\"")
      buildConfigField("boolean", "USE_FIREBASE_EMULATOR", useFirebaseEmulator.toString())
      buildConfigField("String", "FIREBASE_EMULATOR_HOST", "\"$emulatorHost\"")
      buildConfigField("String", "WELCOME_EMAIL_WEBHOOK_URL", "\"$escapedWelcomeWebhookUrl\"")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      all {
        it.systemProperty(
          "robolectric.dependency.repo.url",
          "https://maven-central.storage-download.googleapis.com/maven2"
        )
        it.systemProperty("robolectric.dependency.repo.id", "google-maven-central-mirror")
      }
    }
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
  ignoreList.add("WELCOME_EMAIL_WEBHOOK_URL")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  // implementation(libs.androidx.navigation.compose)
  // implementation(libs.androidx.room.ktx)
  // implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  implementation(libs.firebase.ai)
  implementation(libs.firebase.firestore)
  implementation(libs.geofire.android.common)
  implementation(libs.firebase.auth)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  implementation(libs.firebase.appcheck.recaptcha)
  debugImplementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  implementation(libs.play.services.location)
  // implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  // "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}
