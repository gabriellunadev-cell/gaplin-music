#!/bin/sh
#
# Gaplin Music — Gradle wrapper bootstrap (Gradle 8.13).
#
# Uso:
#   ./gradlew testDebugUnitTest assembleDebug
#
# Como funciona (nesta ordem):
#   1. Se o arquivo gradle/wrapper/gradle-wrapper.jar existir, ele é usado
#      pelo caminho canônico do wrapper (GradleWrapperMain).
#   2. Senão, se houver um comando `gradle` no PATH, ele é usado.
#   3. Senão, a distribuição Gradle 8.13 é baixada de services.gradle.org
#      para ~/.gradle/wrapper/dists e usada diretamente.
#
# O passo 1 é o comportamento padrão do Gradle. Os passos 2 e 3 existem
# porque este repositório ainda não versiona o gradle-wrapper.jar (binário):
# quem tiver um Gradle instalado pode gerar o jar canônico com
# `gradle wrapper --gradle-version 8.13` e commitá-lo; até lá, este
# script garante que `./gradlew` funciona num clone novo no Ubuntu.
#
GRADLE_VERSION="8.13"
APP_HOME="$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"
WRAPPER_JAR="$APP_HOME/gradle/wrapper/gradle-wrapper.jar"
DISTRIBUTION_URL="https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip"
DIST_DIR="$HOME/.gradle/wrapper/dists/gradle-${GRADLE_VERSION}-bin/gradle-${GRADLE_VERSION}"

die() {
    echo "gradlew: $*" >&2
    exit 1
}

# 1. Caminho canônico do wrapper.
if [ -f "$WRAPPER_JAR" ]; then
    if [ -n "$JAVA_HOME" ] && [ -x "$JAVA_HOME/bin/java" ]; then
        JAVA_CMD="$JAVA_HOME/bin/java"
    else
        JAVA_CMD="java"
    fi
    command -v "$JAVA_CMD" >/dev/null 2>&1 || die "java não encontrado; instale o JDK 17 (veja docs/UBUNTU_BUILD.md)."
    exec "$JAVA_CMD" -classpath "$WRAPPER_JAR" org.gradle.wrapper.GradleWrapperMain "$@"
fi

# 2. Gradle já instalado no sistema.
if command -v gradle >/dev/null 2>&1; then
    exec gradle "$@"
fi

# 3. Baixar a distribuição Gradle 8.13 (só na primeira execução).
if [ ! -x "$DIST_DIR/bin/gradle" ]; then
    echo "gradlew: baixando Gradle $GRADLE_VERSION de $DISTRIBUTION_URL ..." >&2
    TMP_DIR="$(mktemp -d)" || die "não foi possível criar diretório temporário."
    trap 'rm -rf "$TMP_DIR"' EXIT INT TERM
    if command -v curl >/dev/null 2>&1; then
        curl -fsSL "$DISTRIBUTION_URL" -o "$TMP_DIR/gradle.zip" || die "falha ao baixar o Gradle."
    elif command -v wget >/dev/null 2>&1; then
        wget -q "$DISTRIBUTION_URL" -O "$TMP_DIR/gradle.zip" || die "falha ao baixar o Gradle."
    else
        die "nem curl nem wget encontrados; instale um dos dois ou instale o Gradle 8.13."
    fi
    mkdir -p "$(dirname "$DIST_DIR")"
    if command -v unzip >/dev/null 2>&1; then
        unzip -q -o "$TMP_DIR/gradle.zip" -d "$(dirname "$DIST_DIR")" || die "falha ao descompactar o Gradle."
    elif command -v python3 >/dev/null 2>&1; then
        python3 -c "import zipfile,sys; zipfile.ZipFile(sys.argv[1]).extractall(sys.argv[2])" "$TMP_DIR/gradle.zip" "$(dirname "$DIST_DIR")" || die "falha ao descompactar o Gradle."
    else
        die "nem unzip nem python3 encontrados para descompactar o Gradle."
    fi
    trap - EXIT INT TERM
    rm -rf "$TMP_DIR"
fi

exec "$DIST_DIR/bin/gradle" "$@"
