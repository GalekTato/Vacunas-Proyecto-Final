[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$ErrorActionPreference = 'Stop'

$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$ProjectDir = Split-Path -Parent $ScriptDir
$JarPath = Join-Path $ProjectDir 'server\target\vacunas-server.jar'

if ($args -contains '--help' -or $args -contains '-h') {
    Write-Host 'Uso: .\scripts\run-server.ps1 [--bind 0.0.0.0] [--port 5050] [--data-file ruta] [--workers 8] [--max-clients 64]'
    exit 0
}

if (-not (Test-Path $JarPath)) {
    Write-Host 'Compilando servidor...'
    Push-Location $ProjectDir
    try {
        & mvn -q -pl server -am package -DskipTests
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    } finally {
        Pop-Location
    }
}

$ExtraArgs = @()
if ($args -notcontains '--data-file') {
    $DefaultData = Join-Path $ProjectDir 'server\data\pacientes.txt'
    $ExtraArgs += @('--data-file', $DefaultData)
}

$JavaArgs = @(
    '-Dfile.encoding=UTF-8',
    '-Dorg.slf4j.simpleLogger.showThreadName=true',
    '-Dorg.slf4j.simpleLogger.showDateTime=true',
    '-Dorg.slf4j.simpleLogger.dateTimeFormat=HH:mm:ss.SSS',
    '-jar', $JarPath
) + $ExtraArgs + $args

& java @JavaArgs
exit $LASTEXITCODE
