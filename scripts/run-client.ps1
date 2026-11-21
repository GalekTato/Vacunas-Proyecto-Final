[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$ErrorActionPreference = 'Stop'

$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$ProjectDir = Split-Path -Parent $ScriptDir

if ($args -contains '--help' -or $args -contains '-h') {
    Write-Host @'
Uso: .\scripts\run-client.ps1 [--tui | --gui] [--host <ip>] [--port <puerto>] [--theme mocha|latte] [--name <etiqueta>] [--work-date DD/MM/AAAA]

Ejemplos:
  .\scripts\run-client.ps1 --gui --host 127.0.0.1 --port 5050 --theme mocha --name Maq1-GUI
  .\scripts\run-client.ps1 --tui --host 192.168.1.50 --port 5050 --theme latte --name Maq2-TUI
'@
    exit 0
}

$Mode = 'gui'
foreach ($arg in $args) {
    if ($arg -eq '--tui') { $Mode = 'tui' }
    elseif ($arg -eq '--gui') { $Mode = 'gui' }
}

if ($Mode -eq 'tui') {
    $JarPath = Join-Path $ProjectDir 'client-tui\target\vacunas-client-tui.jar'
    if (-not (Test-Path $JarPath)) {
        Write-Host 'Compilando cliente TUI...'
        Push-Location $ProjectDir
        try {
            & mvn -q -pl client-tui -am package -DskipTests
            if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
        } finally {
            Pop-Location
        }
    }
    $JavaArgs = @('-Dfile.encoding=UTF-8', '-jar', $JarPath) + $args
    & java @JavaArgs
    exit $LASTEXITCODE
} else {
    $JarPath = Join-Path $ProjectDir 'client-gui\target\vacunas-client-gui.jar'
    if (-not (Test-Path $JarPath)) {
        Write-Host 'Compilando cliente GUI...'
        Push-Location $ProjectDir
        try {
            & mvn -q -pl client-gui -am package -DskipTests
            if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
        } finally {
            Pop-Location
        }
    }
    $JavaArgs = @(
        '-Dfile.encoding=UTF-8',
        '-Dawt.useSystemAAFontSettings=on',
        '-Dswing.aatext=true',
        '-jar', $JarPath
    ) + $args
    & java @JavaArgs
    exit $LASTEXITCODE
}
