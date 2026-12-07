plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.gaplin.music"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.gaplin.music"
        minSdk = 24
        ndk { abiFilters += setOf("arm64-v8a", "x86_64") }
        // Play Store exige targetSdk 36 (API 36 / Android 16) desde 31/08/2026.
        // Com targetSdk 36 o edge-to-edge é obrigatório e sem opt-out: a
        // MainActivity chama enableEdgeToEdge() e o Scaffold já aplica o
        // padding dos insets do sistema. O back preditivo fica ativo por
        // padrão; o app não sobrescreve onBackPressed()/BackHandler.
        targetSdk = 36
        versionCode = 27
        versionName = "1.4.10"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures { compose = true }
    packaging {
        jniLibs {
            useLegacyPackaging = true
            keepDebugSymbols += "**/libqjs.so"
            keepDebugSymbols += "**/libffmpeg.so"
            keepDebugSymbols += "**/libffprobe.so"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.10.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")
    implementation("androidx.media3:media3-exoplayer:1.8.0")
    implementation("androidx.media3:media3-ui:1.8.0")
    implementation("androidx.media3:media3-session:1.8.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation(project(":yt-dlp-runtime"))
    implementation("androidx.documentfile:documentfile:1.0.1")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
