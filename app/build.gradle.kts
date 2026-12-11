import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

android {
    namespace = "app.flyrecorder"
    compileSdk = 37

    // Compress native libs and dex inside the APK so the sideloaded download stays small (Drive upload limit).
    packaging {
        jniLibs.useLegacyPackaging = true
        dex.useLegacyPackaging = true
    }

    defaultConfig {
        // Self-use on a Pixel: one ABI keeps ML Kit's native libraries from quadrupling the APK.
        ndk { abiFilters += "arm64-v8a" }
        applicationId = "app.flyrecorder"
        minSdk = 31
        targetSdk = 36
        versionCode = 13
        versionName = "0.8.0"

        // Free AviationStack key, kept out of git in local.properties (aviationstack.key=…).
        val local = Properties().apply { rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use(::load) }
        buildConfigField("String", "AVIATIONSTACK_KEY", "\"${local.getProperty("aviationstack.key", "")}\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // Sideloaded test builds for now: signed with the local debug key.
            // TODO: dedicated release keystore before any store or wider distribution.
            signingConfig = signingConfigs.getByName("debug")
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

    androidResources {
        // English is the primary locale; Simplified Chinese is chosen in Settings → Language.
        localeFilters += listOf("en", "zh-rCN")
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.graphics.shapes)
    implementation(libs.coil.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.coil.network.okhttp)

    implementation(libs.mlkit.barcode.scanning)
    implementation(libs.mlkit.text.recognition)
    implementation(libs.mlkit.text.recognition.chinese)
    implementation(libs.mlkit.entity.extraction)
    implementation(libs.mlkit.genai.prompt)
    implementation(libs.anthropic.java)
    implementation(libs.okhttp)
    implementation(libs.material.color.utilities)
    implementation(libs.androidx.palette)
    implementation(libs.haze.blur)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)

    testImplementation(libs.junit)
}
