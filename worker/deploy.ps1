# Construye el jar de BookAF y despliega el Worker con su contenedor en Cloudflare.
# Uso: powershell -ExecutionPolicy Bypass -File worker\deploy.ps1   (Docker Desktop tiene que estar en marcha)
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot

Push-Location $root
try {
    & mvn.cmd -q -B -DskipTests -pl bookaf-bootstrap -am clean package
    if ($LASTEXITCODE -ne 0) { throw "Falló la compilación con Maven" }
    $jar = Get-ChildItem bookaf-bootstrap\target\*.jar | Where-Object Name -notlike "*original*" | Select-Object -First 1
    Copy-Item $jar.FullName (Join-Path $PSScriptRoot "app.jar") -Force
} finally {
    Pop-Location
}

Push-Location $PSScriptRoot
try {
    & npx.cmd wrangler deploy
    if ($LASTEXITCODE -ne 0) { throw "Falló wrangler deploy" }
} finally {
    Pop-Location
}
