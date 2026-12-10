# Build do Gaplin Music no Ubuntu

Guia de build do Gaplin Music **1.4.40** (versionCode 57, targetSdk 36) no **Ubuntu 24.04**.
O build gera um APK **Debug, não assinado**, para testes. Não há assinatura nem
geração de AAB neste guia.

## 1. Pré-requisitos

```bash
sudo apt-get update
sudo apt-get install -y openjdk-17-jdk curl unzip git python3 python3-pip
```

- **JDK 17** (`java -version` deve mostrar 17).
- **Python 3.13** (para os testes do adaptador yt-dlp).
- **Android SDK**: Platform 36 (`platforms;android-36`) e Build Tools 36.0.0.
- **Android NDK 27.2.12479018** e **CMake 3.22.1** (instalados pelo SDK Manager,
  como faz a CI).
- **Gradle 8.13**, obtido automaticamente pelo Gradle Wrapper (`./gradlew`) —
  não é preciso instalar o Gradle no sistema.

Defina `ANDROID_HOME` (e `ANDROID_SDK_ROOT`) apontando para o SDK, por exemplo:

```bash
export ANDROID_HOME=$HOME/Android/Sdk
export ANDROID_SDK_ROOT=$ANDROID_HOME
export PATH=$PATH:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools
```

Instale os pacotes Android:

```bash
yes | sdkmanager --licenses
sdkmanager "platforms;android-36" "build-tools;36.0.0" "ndk;27.2.12479018" "cmake;3.22.1"
```

## 2. Dependências de build do FFmpeg

O build do FFmpeg (executado pela CI e pelo script `scripts/build-ffmpeg-android.sh`)
precisa de:

```bash
sudo apt-get install -y autoconf automake build-essential curl git libtool pkg-config texinfo yasm nasm zlib1g-dev
```

O script compila o FFmpeg n7.1.1 com componentes GPL e o LAME 3.100 para
`arm64-v8a` e `x86_64`, com `-Wl,-z,max-page-size=16384` (página de 16 KB,
exigida pelo Android 16 / targetSdk 36).

## 3. Build e testes

Na raiz do repositório:

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Outros comandos úteis:

```bash
./gradlew :app:lintDebug            # lint do Android (relatório em app/build/reports/lint-results-debug.html)
python -m unittest discover -s yt-dlp-runtime/src/test/python -p "test_*.py" -v   # testes Python do adaptador yt-dlp
./gradlew :app:connectedDebugAndroidTest   # teste instrumentado (precisa de emulador ou aparelho, API 36)
```

O APK fica em `app/build/outputs/apk/debug/app-debug.apk`.

Verifique os runtimes nativos dentro do APK:

```bash
unzip -l app/build/outputs/apk/debug/app-debug.apk | grep -E "lib(arm64-v8a|x86_64)/(libqjs|libffmpeg|libffprobe)\.so"
```

## 4. Teste no emulador

A CI usa o emulador API 36 (`google_apis`, `x86_64`, perfil `pixel_2`) com
`emulator-boot-timeout` de 1200 s e aceleração por SwiftShader quando não há KVM.
Localmente, crie um AVD API 36 e rode:

```bash
./gradlew :app:connectedDebugAndroidTest
```

## 5. Observações

- O projeto usa o **Gradle Wrapper** (`gradlew`, `gradlew.bat`,
  `gradle/wrapper/gradle-wrapper.properties`, Gradle 8.13). Use sempre
  `./gradlew`, nunca um `gradle` instalado no sistema, para garantir a mesma
  versão da CI.
- O app é **só 64-bit**: `abiFilters` inclui apenas `arm64-v8a` e `x86_64`.
- `targetSdk = 36` (Android 16): o edge-to-edge é obrigatório e sem opt-out —
  a `MainActivity` chama `enableEdgeToEdge()` e o `Scaffold` principal aplica o
  padding dos insets do sistema. O back preditivo fica ativo por padrão.
- Os downloads usam **WorkManager 2.12.0** (fila FIFO persistente) e pedem as
  permissões `FOREGROUND_SERVICE_DATA_SYNC`, `POST_NOTIFICATIONS`,
  `RECEIVE_BOOT_COMPLETED` e `WAKE_LOCK`.
- A CI (`.github/workflows/android-build.yml`) roda em `ubuntu-22.04` e publica
  o artefato `gaplin-music-1.4.40-debug-apk`, retido por 14 dias.
- **Licença:** o app é GPLv3 (veja `LICENSE` na raiz). O FFmpeg com componentes
  GPL e o LAME (LGPLv2) estão declarados em
  `yt-dlp-runtime/THIRD-PARTY-NOTICES.txt`.
