import java.util.Properties
import java.io.FileInputStream

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
    id("com.google.gms.google-services") apply false
    id("com.google.firebase.crashlytics") apply false
    id("kotlin-parcelize")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Cloud features are optional. Never generate a fake Firebase project for CI.
val hasFirebaseConfig = file("google-services.json").isFile
if (hasFirebaseConfig) {
    pluginManager.apply("com.google.gms.google-services")
    pluginManager.apply("com.google.firebase.crashlytics")
}

val customDebugKeystore = rootProject.file("debug.keystore")
val envProperties = Properties()
val envFile = rootProject.file(".env")
if (envFile.exists()) {
    envProperties.load(FileInputStream(envFile))
}

fun getProp(key: String): String {
    return System.getenv(key) ?: envProperties.getProperty(key) ?: ""
}

android {
    namespace = "com.chemscanner.omniscient"
    compileSdk = 35

    signingConfigs {
        if (customDebugKeystore.isFile) create("debugConfig") {
            storeFile = customDebugKeystore
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    defaultConfig {
        applicationId = "com.chemscanner.omnisovereign"
        minSdk = 24
        targetSdk = 34
        versionCode = 3
        versionName = "2.1.0"
        testInstrumentationRunner = "com.chemscanner.omniscient.HiltTestRunner"
        vectorDrawables.useSupportLibrary = true

        buildConfigField("boolean", "FREE_ENGINE_ONLY", "true")
        buildConfigField("String", "PUBCHEM_BASE_URL", "\"https://pubchem.ncbi.nlm.nih.gov/rest/pug/\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug {
            isMinifyEnabled = false
            // AGP generates its standard debug keystore for clean checkouts.
            if (customDebugKeystore.isFile) signingConfig = signingConfigs.getByName("debugConfig")
        }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        viewBinding = true
        dataBinding = false
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "META-INF/INDEX.LIST"
            excludes += "META-INF/io.netty.versions.properties"
            excludes += "META-INF/kotlinx-serialization-json.kotlin_module"
        }
        jniLibs {
            // Exclude obsolete 32-bit x86 emulator ABI (llama.cpp has no x86 build; AI Studio emulator uses x86_64)
            // plus desktop/server-only x86_64 ggml microarchitecture backends (keep arm64-v8a, armeabi-v7a, x86_64)
            excludes += listOf(
                "lib/x86/**",
                "lib/x86_64/libggml-cpu-alderlake.so",
                "lib/x86_64/libggml-cpu-cannonlake.so",
                "lib/x86_64/libggml-cpu-cascadelake.so",
                "lib/x86_64/libggml-cpu-cooperlake.so",
                "lib/x86_64/libggml-cpu-icelake.so",
                "lib/x86_64/libggml-cpu-ivybridge.so",
                "lib/x86_64/libggml-cpu-piledriver.so",
                "lib/x86_64/libggml-cpu-sandybridge.so",
                "lib/x86_64/libggml-cpu-sapphirerapids.so",
                "lib/x86_64/libggml-cpu-skylakex.so",
                "lib/x86_64/libggml-cpu-zen4.so"
            )
        }
    }
}

dependencies {
    implementation(project(":planet_scanner_core"))
    implementation(project(":scios_marrow"))

    // implementation("com.google.mediapipe:tasks-genai:0.10.20") // Unused: replaced by native llama.cpp GGUF engine

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.recyclerview:recyclerview:1.3.2")

    implementation(platform("com.google.firebase:firebase-bom:33.10.0"))
    implementation("com.google.firebase:firebase-database-ktx")
    // implementation("com.google.firebase:firebase-analytics-ktx") // Unused
    implementation("com.google.firebase:firebase-crashlytics-ktx")
    // implementation("com.google.firebase:firebase-messaging-ktx") // Unused; eliminates TOO_MANY_REGISTRATIONS FCM errors
    implementation("com.google.firebase:firebase-auth-ktx")
    implementation("com.google.firebase:firebase-firestore-ktx")
    // implementation("com.google.firebase:firebase-appcheck-playintegrity") // Unused
    
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")
    
    implementation("androidx.activity:activity-ktx:1.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    
    // implementation("androidx.navigation:navigation-fragment-ktx:2.8.3") // Unused
    // implementation("androidx.navigation:navigation-ui-ktx:2.8.3") // Unused
    
    implementation("androidx.activity:activity-compose:1.9.0")
    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.runtime:runtime-livedata")
    
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")
    implementation("com.google.code.gson:gson:2.10.1")
    
    val ktor_version = "2.3.12"
    implementation("io.ktor:ktor-client-okhttp:$ktor_version")
    implementation("io.ktor:ktor-client-logging:$ktor_version")

    implementation("org.eclipse.paho:org.eclipse.paho.client.mqttv3:1.2.5")
    // implementation("org.eclipse.paho:org.eclipse.paho.android.service:1.1.1") // Unused legacy support lib

    val camerax_version = "1.4.0"
    implementation("androidx.camera:camera-core:$camerax_version")
    implementation("androidx.camera:camera-camera2:$camerax_version")
    implementation("androidx.camera:camera-lifecycle:$camerax_version")
    implementation("androidx.camera:camera-view:$camerax_version")
    implementation("androidx.camera:camera-mlkit-vision:1.4.0-beta01")
    implementation("com.google.guava:guava:32.1.3-android")

    implementation("com.google.mlkit:barcode-scanning:17.2.0")
    implementation("com.google.mlkit:text-recognition:16.0.0")
    implementation("com.google.mlkit:face-detection:16.1.6")
    // implementation("com.google.mlkit:translate:17.0.2") // Unused
    implementation("androidx.biometric:biometric:1.1.0")

    implementation("com.android.billingclient:billing-ktx:7.1.1")

    val filament_version = "1.49.3"
    implementation("com.google.ar:core:1.47.0")
    implementation("com.google.android.filament:filament-android:$filament_version")
    implementation("com.google.android.filament:filament-utils-android:$filament_version")
    implementation("com.google.android.filament:gltfio-android:$filament_version")

    implementation("org.tensorflow:tensorflow-lite:2.16.1")
    // implementation("org.tensorflow:tensorflow-lite-gpu:2.16.1") // Unused
    // implementation("org.tensorflow:tensorflow-lite-gpu-api:2.16.1") // Unused
    // implementation("org.tensorflow:tensorflow-lite-support:0.4.4") // Unused

    val room_version = "2.6.1"
    implementation("androidx.room:room-runtime:$room_version")
    implementation("androidx.room:room-ktx:$room_version")
    ksp("androidx.room:room-compiler:$room_version")
    
    implementation("com.google.dagger:hilt-android:2.54")
    ksp("com.google.dagger:hilt-compiler:2.54")
    implementation("androidx.hilt:hilt-navigation-compose:1.2.0")
    
    implementation("io.coil-kt:coil:2.6.0")
    implementation("io.coil-kt:coil-compose:2.6.0")
    implementation("com.jakewharton.timber:timber:5.0.1")
    implementation("com.github.PhilJay:MPAndroidChart:v3.1.0")
    
    // Testing
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.mockito:mockito-core:5.11.0")
    testImplementation("org.mockito.kotlin:mockito-kotlin:5.2.1")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")

    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("com.google.dagger:hilt-android-testing:2.54")
    kspAndroidTest("com.google.dagger:hilt-android-compiler:2.54")
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("dagger.hilt.internal.useAggregatingRootProcessor", "true")
}
