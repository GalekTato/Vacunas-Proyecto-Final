@echo off
setlocal enabledelayedexpansion
chcp 65001 >nul

set "SCRIPT_DIR=%~dp0"
for %%I in ("%SCRIPT_DIR%..") do set "PROJECT_DIR=%%~fI"
set "JAR_PATH=%PROJECT_DIR%\server\target\vacunas-server.jar"

set "HAS_DATA_FILE=false"
for %%A in (%*) do (
    if "%%~A"=="--help" goto :usage
    if "%%~A"=="-h" goto :usage
    if "%%~A"=="--data-file" set "HAS_DATA_FILE=true"
)

if not exist "%JAR_PATH%" (
    echo Compilando servidor...
    pushd "%PROJECT_DIR%"
    call mvn -q -pl server -am package -DskipTests
    if errorlevel 1 (
        popd
        exit /b 1
    )
    popd
)

set "EXTRA_ARGS="
if "%HAS_DATA_FILE%"=="false" (
    set "EXTRA_ARGS=--data-file "%PROJECT_DIR%\server\data\pacientes.txt""
)

java -Dfile.encoding=UTF-8 ^
     -Dorg.slf4j.simpleLogger.showThreadName=true ^
     -Dorg.slf4j.simpleLogger.showDateTime=true ^
     -Dorg.slf4j.simpleLogger.dateTimeFormat="HH:mm:ss.SSS" ^
     -jar "%JAR_PATH%" %EXTRA_ARGS% %*
exit /b %errorlevel%

:usage
echo Uso: %~nx0 [--bind 0.0.0.0] [--port 5050] [--data-file ruta] [--workers 8] [--max-clients 64]
exit /b 0
