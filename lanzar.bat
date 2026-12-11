@echo off
setlocal enabledelayedexpansion
title NetScanner - Instalador y Lanzador

echo.
echo  ============================================
echo   NetScanner - Compilador y Lanzador
echo  ============================================
echo.

:: -------------------------------------------------------
:: 1. Comprobar Java
:: -------------------------------------------------------
echo [1/4] Comprobando Java...
java -version >nul 2>&1
if errorlevel 1 (
    echo.
    echo  ERROR: Java no esta instalado o no esta en el PATH.
    echo  Descargalo desde: https://adoptium.net/
    echo.
    start https://adoptium.net/
    pause
    exit /b 1
)
for /f "tokens=3" %%g in ('java -version 2^>^&1 ^| findstr /i "version"') do (
    set JAVA_VER=%%g
)
echo  OK - Java encontrado: %JAVA_VER%

:: -------------------------------------------------------
:: 2. Comprobar si ya existe el JAR compilado
:: -------------------------------------------------------
echo.
echo [2/4] Comprobando si ya existe el JAR...
if exist "target\netscanner-1.0.0.jar" (
    echo  OK - JAR ya compilado. Saltando compilacion.
    goto LAUNCH
)

:: -------------------------------------------------------
:: 3. Descargar Maven de forma temporal
:: -------------------------------------------------------
echo.
echo [3/4] Descargando Apache Maven ^(solo para compilar^)...

set MAVEN_VERSION=3.9.6
set MAVEN_URL=https://archive.apache.org/dist/maven/maven-3/%MAVEN_VERSION%/binaries/apache-maven-%MAVEN_VERSION%-bin.zip
set MAVEN_ZIP=%TEMP%\maven-temp.zip
set MAVEN_DIR=%TEMP%\maven-temp

:: Limpiar descarga previa si existe
if exist "%MAVEN_ZIP%" del /f /q "%MAVEN_ZIP%"
if exist "%MAVEN_DIR%" rmdir /s /q "%MAVEN_DIR%"

:: Descargar con PowerShell (viene en Windows 7+)
echo  Descargando Maven %MAVEN_VERSION%...
powershell -Command "& { [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12; $wc = New-Object System.Net.WebClient; $wc.DownloadFile('%MAVEN_URL%', '%MAVEN_ZIP%') }"
if errorlevel 1 (
    echo.
    echo  ERROR: No se pudo descargar Maven. Comprueba tu conexion a internet.
    pause
    exit /b 1
)
echo  Descarga completada.

:: Descomprimir
echo  Descomprimiendo...
powershell -Command "Expand-Archive -Path '%MAVEN_ZIP%' -DestinationPath '%MAVEN_DIR%' -Force"
if errorlevel 1 (
    echo  ERROR: No se pudo descomprimir Maven.
    pause
    exit /b 1
)

set MVN_BIN=%MAVEN_DIR%\apache-maven-%MAVEN_VERSION%\bin\mvn.cmd

:: -------------------------------------------------------
:: 4. Compilar con Maven
:: -------------------------------------------------------
echo.
echo [4/4] Compilando NetScanner...
echo  ^(Esto puede tardar unos minutos la primera vez^)
echo.

call "%MVN_BIN%" clean package -q
if errorlevel 1 (
    echo.
    echo  ERROR: La compilacion fallo. Revisa los mensajes anteriores.
    :: Limpiar Maven temporal
    if exist "%MAVEN_ZIP%" del /f /q "%MAVEN_ZIP%"
    if exist "%MAVEN_DIR%" rmdir /s /q "%MAVEN_DIR%"
    pause
    exit /b 1
)

echo.
echo  Compilacion exitosa.

:: Limpiar Maven temporal (ya no lo necesitamos)
echo  Limpiando archivos temporales de Maven...
if exist "%MAVEN_ZIP%" del /f /q "%MAVEN_ZIP%"
if exist "%MAVEN_DIR%" rmdir /s /q "%MAVEN_DIR%"

:: -------------------------------------------------------
:: Lanzar la app
:: -------------------------------------------------------
:LAUNCH
echo.
echo  ============================================
echo   Iniciando NetScanner...
echo  ============================================
echo.
java -jar "target\netscanner-1.0.0.jar"

endlocal
