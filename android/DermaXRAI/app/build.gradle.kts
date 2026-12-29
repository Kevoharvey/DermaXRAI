plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.codenytra.amme.dermaxrai"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.codenytra.amme.dermaxrai"
        minSdk = 26
        targetSdk = 36
        versionCode = 4
        versionName = "1.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
    // The medicine tables of the repository are copied into the app as they are. The model itself is
    // app/src/main/assets/skin_model.tflite: make it with model/convert_to_litert.py before building.
    androidResources {
        // Packed as they are, so the app can read them directly
        noCompress += listOf("litertlm", "db")
    }
    sourceSets {
        getByName("main") {
            assets.srcDir("../../../medicine")
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.camera.view)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.adaptive.navigation.suite)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.compose.material.icons.extended)

    val cameraxVersion = "1.4.2"

    // CameraX
    implementation("androidx.camera:camera-camera2:$cameraxVersion")
    implementation("androidx.camera:camera-lifecycle:$cameraxVersion")
    implementation("androidx.camera:camera-view:$cameraxVersion")
    implementation("androidx.camera:camera-core:${cameraxVersion}")

    // ML Kit Face Detection
    implementation("com.google.mlkit:face-detection:16.1.7")

    // Reads the rotation that cameras store in a photo
    implementation("androidx.exifinterface:exifinterface:1.4.1")

    // LiteRT - runs the skin model on the phone
    implementation("com.google.ai.edge.litert:litert-ynnpack:2.5.0")

    // LiteRT-LM - runs the chat (Gemma) and the case search (EmbeddingGemma for Biomedicine) on the phone
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.21.0") {
        exclude(group = "com.google.ai.edge.litert", module = "litert")
    }


}