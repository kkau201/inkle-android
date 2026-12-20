import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.kaylakautai.inkle"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.kaylakautai.inkle"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
        buildConfigField("String", "BOOKS_API_KEY", "\"${booksApiKey()}\"")
    }

    buildTypes {
        debug {
            // A throwaway test account for the login screen's long-press-the-logo shortcut.
            // Debug builds only: release gets empty values, so it never contains them.
            buildConfigField("String", "DEV_LOGIN_EMAIL", "\"${secret("DEV_LOGIN_EMAIL")}\"")
            buildConfigField("String", "DEV_LOGIN_PASSWORD", "\"${secret("DEV_LOGIN_PASSWORD")}\"")
        }
        release {
            buildConfigField("String", "DEV_LOGIN_EMAIL", "\"\"")
            buildConfigField("String", "DEV_LOGIN_PASSWORD", "\"\"")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        // Lets local unit tests call android.util.Log etc. without crashing.
        unitTests.isReturnDefaultValues = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    lint {
        // Existing findings are recorded here so CI only fails on new ones. Regenerate with
        // ./gradlew :app:updateLintBaseline after fixing or deliberately accepting issues.
        baseline = file("lint-baseline.xml")
    }
}

/** One value from the untracked local secrets file, or "" if it or the file is missing. */
fun secret(name: String): String {
    val secretsFile = rootProject.file("secrets.properties")
    if (!secretsFile.exists()) return ""
    return Properties().apply {
        secretsFile.inputStream().use { load(it) }
    }.getProperty(name).orEmpty()
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
}

fun booksApiKey(): String = secret("BOOKS_API_KEY")

// A release build without the Books key would ship and then get 403s on every search, so refuse
// to build one. Debug builds and unit tests don't need the key.
val hasBooksApiKey = booksApiKey().isNotEmpty()
val checkBooksApiKey = tasks.register("checkBooksApiKey") {
    doLast {
        if (!hasBooksApiKey) {
            throw GradleException(
                "BOOKS_API_KEY is empty, so a release build would have no Google Books key. " +
                    "Set it in the project's secrets file (see CLAUDE.md), then build again."
            )
        }
    }
}
tasks.configureEach {
    if (name == "preReleaseBuild") dependsOn(checkBooksApiKey)
}

// BackupRulesTest reads the manifest and the backup rule files directly, so a change to them has
// to re-run the unit tests (Gradle can't see that dependency itself).
tasks.withType<Test>().configureEach {
    inputs.file("src/main/AndroidManifest.xml").withPropertyName("manifest")
    inputs.dir("src/main/res/xml").withPropertyName("xmlResources")
}

// Versions live in gradle/libs.versions.toml.
dependencies {

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockk)
    testImplementation(libs.okhttp.mockwebserver3)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)

    // Navigation 3
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.kotlinx.serialization.json)

    // Lifecycle
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)

    // Coil
    implementation(libs.coil.compose)

    // Retrofit
    implementation(libs.retrofit)

    // OkHttp (the logging interceptor is only used when BuildConfig.DEBUG; R8 drops it from release)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging.interceptor)

    // JSON Converter (kotlinx.serialization, same as the Navigation 3 routes)
    implementation(libs.retrofit.converter.kotlinx.serialization)

    // Material
    implementation(libs.androidx.compose.material.icons.extended)

    // Lottie
    implementation(libs.lottie.compose)

    // Home screen widget (the weekly reading streak)
    implementation(libs.androidx.glance.appwidget)

    // Daily reading reminder (survives reboots)
    implementation(libs.androidx.work.runtime.ktx)

    // Firebase
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    // Chapter summaries: Gemini through Firebase AI Logic, protected by App Check.
    implementation(libs.firebase.ai)
    // The debug provider (for the emulator and local builds) never ships in a release build.
    debugImplementation(libs.firebase.appcheck.debug)
    releaseImplementation(libs.firebase.appcheck.playintegrity)

    // Credential Manager (Sign in with Google)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)

    // Barcode scanning (Google's scanner UI runs in Play services: no camera permission needed)
    implementation(libs.play.services.code.scanner)
    // Cover text recognition (unbundled: the model comes from Play services, keeping the APK small)
    implementation(libs.play.services.text.recognition)

}
