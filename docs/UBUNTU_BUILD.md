# Build no Ubuntu — Gaplin Music

Guia para preparar o ambiente e compilar o Gaplin Music (1.4.10) no Ubuntu
24.04. Os mesmos passos são executados pela CI em
`.github/workflows/android-build.yml`.

## 1. Pré-requisitos

```bash
sudo apt-get update
sudo apt-get install -y openjdk-17-jdk curl git unzip python3 python3-pip
```

Confirme o Java:

```bash
java -version   # deve ser 17
```

## 2. Android SDK

Instale as Command Line Tools e defina `ANDROID_HOME`
(exemplo: `$HOME/Android/Sdk`):

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
```

Instale plataforma, build-tools, NDK e CMake usados pelo projeto:

```bash
yes | sdkmanager --licenses
sdkmanager --install \
  "platforms;android-36" \
  "build-tools;36.0.0" \
  "ndk;27.2.12479018" \
  "cmake;3.22.1"
```

## 3. Dependências de compilação do FFmpeg

O workflow da CI compila o FFmpeg n7.1.1 do zero para `arm64-v8a` e
`x86_64` (com componentes GPL e o encoder LAME). Instale as ferramentas:

```bash
sudo apt-get install -y autoconf automake build-essential curl git \
  libtool pkg-config texinfo yasm nasm zlib1g-dev
```

O script `scripts/build-ffmpeg-android.sh` faz o resto durante o build
(ou rode-o manualmente por ABI, se quiser pré-compilar as bibliotecas).

## 4. Compilar e testar

Na raiz do repositório:

```bash
chmod +x gradlew
./gradlew testDebugUnitTest assembleDebug
```

O APK debug fica em `app/build/outputs/apk/debug/app-debug.apk`
(aprox. 59 MB: FFmpeg + FFprobe + QuickJS + runtime Python/Chaquopy
para as duas ABIs).

Para rodar o lint:

```bash
./gradlew :app:lintDebug
```

Para rodar o teste instrumentado (precisa do emulador Android API 36,
x86_64 — a CI usa `reactivecircus/android-emulator-runner@v2`):

```bash
./gradlew connectedDebugAndroidTest
```

## 5. Observações

- **Gradle wrapper:** o `gradlew` deste repositório é um bootstrap: se
  `gradle/wrapper/gradle-wrapper.jar` existir, ele é usado pelo caminho
  canônico; senão, usa o `gradle` do PATH ou baixa a distribuição
  Gradle 8.13 de `services.gradle.org`. Quem tiver um Gradle instalado
  pode gerar o jar canônico com `gradle wrapper --gradle-version 8.13`
  e commitá-lo.
- **Somente 64 bits:** o build gera apenas `arm64-v8a` e `x86_64`
  (`minSdk = 24`). Aparelhos 32 bits não são suportados.
- **Página de 16 KB:** FFmpeg e QuickJS são compilados com
  `-Wl,-z,max-page-size=16384`, exigido para apps 64 bits no Android 15+.
- **Emulador lento na CI:** o passo do emulador tem timeout de boot de
  1200 s. Se falhar com "Timeout waiting for emulator to boot", re-rode
  apenas os jobs falhos ("Re-run failed jobs") — em geral é
  intermitência da infraestrutura do runner, não erro de compilação.
- **targetSdk 36:** a Play Store exige API 36 desde 31/08/2026. Com
  `targetSdk = 36`, o edge-to-edge é obrigatório (a `MainActivity`
  chama `enableEdgeToEdge()` e o `Scaffold` aplica o padding dos
  insets) e o back preditivo fica ativo por padrão.
- **Sem assinatura:** o build acima gera APK **debug, sem assinatura**.
  Assinatura e AAB de release são um passo separado, após o teste do APK.
