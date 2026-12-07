# ============================================================
# QianNeng CarbonTrace - backend build script (JDK 17)
# Usage: powershell -ExecutionPolicy Bypass -File scripts\build-backend.ps1
# Optional: -Clean
# ============================================================
param(
  [switch]$Clean
)

$ErrorActionPreference = 'Continue'
$ROOT = Split-Path -Parent $PSScriptRoot

function Test-Jdk17([string]$jdkHome) {
  if ([string]::IsNullOrWhiteSpace($jdkHome)) { return $false }
  $java = Join-Path $jdkHome 'bin\java.exe'
  if (-not (Test-Path $java)) { return $false }
  $first = (& $java -version 2>&1 | Select-Object -First 1)
  return ($first -match '"17\.')
}

$candidates = @($env:JAVA_HOME)
$candidates += @(Get-ChildItem 'C:\Program Files\Eclipse Adoptium' -Directory -Filter 'jdk-17*' -ErrorAction SilentlyContinue | ForEach-Object { $_.FullName })
$candidates += @(Get-ChildItem 'C:\Program Files\Java' -Directory -Filter 'jdk-17*' -ErrorAction SilentlyContinue | ForEach-Object { $_.FullName })
$javaCmd = Get-Command java -ErrorAction SilentlyContinue
if ($javaCmd) { $candidates += (Split-Path -Parent (Split-Path -Parent $javaCmd.Source)) }

$javaHome = $null
foreach ($c in $candidates) {
  if (Test-Jdk17 $c) { $javaHome = $c; break }
}

if (-not $javaHome) {
  throw 'JDK 17 not found. Install Temurin 17 or set JAVA_HOME to a JDK 17 directory.'
}

$env:JAVA_HOME = $javaHome
$env:Path = "$javaHome\bin;$env:Path"

Write-Host "[build-backend] JAVA_HOME=$javaHome"
& "$javaHome\bin\java.exe" -version

Push-Location (Join-Path $ROOT 'backend')
try {
  if ($Clean) {
    & mvn -DskipTests clean package
  } else {
    & mvn -DskipTests package
  }
  if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
} finally {
  Pop-Location
}

Write-Host "[build-backend] done: backend\target\qnct-backend.jar"
exit 0
