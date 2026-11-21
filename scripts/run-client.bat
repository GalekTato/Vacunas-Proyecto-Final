@echo off
setlocal enabledelayedexpansion
chcp 65001 >nul

set "SCRIPT_DIR=%~dp0"
for %%I in ("%SCRIPT_DIR%..") do set "PROJECT_DIR=%%~fI"

set "MODE=gui"
for %%A in (%*) do (
    if "%%~A"=="--help" goto :usage
    if "%%~A"=="-h" goto :usage
    if "%%~A"=="--tui" set "MODE=tui"
    if "%%~A"=="--gui" set "MODE=gui"
)

if "%MODE%"=="tui" (
    set "JAR_PATH=%PROJECT_DIR%\client-tui\target\vacunas-client-tui.jar"
    if not exist "!JAR_PATH!" (
        echo Compilando cliente TUI...
        pushd "%PROJECT_DIR%"
        call mvn -q -pl client-tui -am package -DskipTests
        if errorlevel 1 (
            popd
            exit /b 1
        )
        popd
    )
    java -Dfile.encoding=UTF-8 -jar "!JAR_PATH!" %*
    exit /b %errorlevel%
) else (
    set "JAR_PATH=%PROJECT_DIR%\client-gui\target\vacunas-client-gui.jar"
    if not exist "!JAR_PATH!" (
        echo Compilando cliente GUI...
        pushd "%PROJECT_DIR%"
        call mvn -q -pl client-gui -am package -DskipTests
        if errorlevel 1 (
            popd
            exit /b 1
        )
        popd
    )
    java -Dfile.encoding=UTF-8 -Dawt.useSystemAAFontSettings=on -Dswing.aatext=true -jar "!JAR_PATH!" %*
    exit /b %errorlevel%
)

:usage
echo Uso: %~nx0 [--tui ^| --gui] [--host ^<ip^>] [--port ^<puerto^>] [--theme mocha^|latte] [--name ^<etiqueta^>] [--work-date DD/MM/AAAA]
echo.
echo Ejemplos:
echo   %~nx0 --gui --host 127.0.0.1 --port 5050 --theme mocha --name Maq1-GUI
echo   %~nx0 --tui --host 192.168.1.50 --port 5050 --theme latte --name Maq2-TUI
exit /b 0
