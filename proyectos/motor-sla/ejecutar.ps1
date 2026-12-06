param(
    [switch]$Probar,
    [string]$Entrada = 'ejemplos/incidencias.csv',
    [string]$Salida = 'salidas/informe.csv',
    [string]$Ahora = '',
    [string]$Festivos = '',
    [string]$Zona = 'America/Bogota'
)
$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    $taskSources = @(Get-ChildItem src/main/java -Filter *.java -Recurse | ForEach-Object FullName)
    if ($Probar) { $taskSources += @(Get-ChildItem src/test/java -Filter *.java -Recurse | ForEach-Object FullName) }
    New-Item -ItemType Directory -Path build/classes -Force | Out-Null
    & javac --release 17 -encoding UTF-8 -d build/classes $taskSources
    if ($LASTEXITCODE -ne 0) { throw 'Falló la compilación' }
    if ($Probar) { & java -cp build/classes dev.brayansantamaria.sla.PruebasSla }
    else {
        $taskArgs = @('--entrada', $Entrada, '--salida', $Salida, '--zona', $Zona)
        if ($Ahora) { $taskArgs += @('--ahora', $Ahora) }
        if ($Festivos) { $taskArgs += @('--festivos', $Festivos) }
        & java -cp build/classes dev.brayansantamaria.sla.Main @taskArgs
    }
    if ($LASTEXITCODE -ne 0) { throw "Ejecución fallida: $LASTEXITCODE" }
} finally { Pop-Location }
