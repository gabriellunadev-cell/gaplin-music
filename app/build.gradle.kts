plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

// O Coil 3.5.0 puxa kotlin-stdlib 2.4.0, mas o compilador Kotlin do projeto
// é o 2.2.20 e não lê metadados binários 2.4.0 ("Module was compiled with an
// incompatible version of Kotlin"). Força a stdlib para 2.2.20, a mesma
// versão do compilador. Um constraint simples não bastaria: o Gradle
// escolheria a maior versão (2.4.0) entre o requisito do Coil e o
// constraint, por isso o useVersion aqui. NÃO usar
// -Xskip-metadata-version-check — isso só esconderia o problema.
configurations.all {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.jetbrains.kotlin" && requested.name.startsWith("kotlin-stdlib")) {
            useVersion("2.2.20")
            because("Kotlin 2.2.20 compiler cannot read kotlin-stdlib 2.4.0 metadata (pulled by Coil 3.5.0)")
        }
    }
}

android {
    namespace = "com.gaplin.music"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.gaplin.music"
        minSdk = 24
        ndk { abiFilters += setOf("arm64-v8a", "x86_64") }
        targetSdk = 36
        versionCode = 64
        versionName = "1.4.47"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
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
    buildTypes {
        release {
            // R8 + remocao de recursos nao usados (build de release para a Play Store).
            // NAO ha signingConfig aqui: o AAB de publicacao e assinado fora do
            // repositorio. `assembleRelease` gera um APK/AAB nao assinado.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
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
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.room:room-runtime:2.7.0")
    implementation("androidx.room:room-ktx:2.7.0")
    ksp("androidx.room:room-compiler:2.7.0")
    implementation("androidx.datastore:datastore-preferences:1.1.0")
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-ui:1.11.1")
    implementation("androidx.media3:media3-session:1.11.1")
    implementation("io.coil-kt.coil3:coil-compose:3.5.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.5.0")
    implementation(project(":yt-dlp-runtime"))
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    // org.json real no classpath de testes: permite testar o parsing JSON
    // (GaplinPreferences, LibraryMigrationParsing) na JVM, sem o stub do Android.
    testImplementation("org.json:json:20240303")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
