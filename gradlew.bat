@rem Gaplin Music — Gradle wrapper bootstrap (Gradle 8.13).
@rem
@rem Uso:
@rem   gradlew.bat testDebugUnitTest assembleDebug
@rem
@rem Como funciona (nesta ordem):
@rem   1. Se gradle\wrapper\gradle-wrapper.jar existir, ele é usado pelo
@rem      caminho canônico do wrapper (GradleWrapperMain).
@rem   2. Senão, se houver um comando `gradle` no PATH, ele é usado.
@rem   3. Senão, a distribuição Gradle 8.13 é baixada de services.gradle.org
@rem      com PowerShell para %USERPROFILE%\.gradle\wrapper\dists.
@rem
@rem O passo 1 é o comportamento padrão do Gradle. Os passos 2 e 3 existem
@rem porque este repositório ainda não versiona o gradle-wrapper.jar (binário).
@rem Quem tiver um Gradle instalado pode gerar o jar canônico com
@rem `gradle wrapper --gradle-version 8.13` e commitá-lo.
@echo off
setlocal

set GRADLE_VERSION=8.13
set APP_HOME=%~dp0
set WRAPPER_JAR=%APP_HOME%gradle\wrapper\gradle-wrapper.jar
set DIST_DIR=%USERPROFILE%\.gradle\wrapper\dists\gradle-%GRADLE_VERSION%-bin\gradle-%GRADLE_VERSION%

if exist "%WRAPPER_JAR%" (
    if defined JAVA_HOME (
        if exist "%JAVA_HOME%\bin\java.exe" set JAVA_CMD=%JAVA_HOME%\bin\java.exe
    )
    if not defined JAVA_CMD set JAVA_CMD=java
    "%JAVA_CMD%" -classpath "%WRAPPER_JAR%" org.gradle.wrapper.GradleWrapperMain %*
    exit /b %ERRORLEVEL%
)

where gradle >nul 2>nul
if %ERRORLEVEL% equ 0 (
    gradle %*
    exit /b %ERRORLEVEL%
)

if not exist "%DIST_DIR%\bin\gradle.bat" (
    echo gradlew.bat: baixando Gradle %GRADLE_VERSION% ...
    powershell -NoProfile -ExecutionPolicy Bypass -Command "$url='https://services.gradle.org/distributions/gradle-%GRADLE_VERSION%-bin.zip'; $zip=\"$env:TEMP\gradle-%GRADLE_VERSION%.zip\"; Invoke-WebRequest -Uri $url -OutFile $zip; $dest='%USERPROFILE%\.gradle\wrapper\dists\gradle-%GRADLE_VERSION%-bin'; New-Item -ItemType Directory -Force -Path $dest | Out-Null; Expand-Archive -Path $zip -DestinationPath $dest -Force; Remove-Item $zip"
    if %ERRORLEVEL% neq 0 (
        echo gradlew.bat: falha ao baixar o Gradle. Instale o JDK 17 e o Gradle 8.13.
        exit /b 1
    )
)

call "%DIST_DIR%\bin\gradle.bat" %*
exit /b %ERRORLEVEL%
