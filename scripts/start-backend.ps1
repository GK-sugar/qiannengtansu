# ============================================================
# 黔能碳溯 · 后端启动脚本
# 1) 自动加载 backend\.env 中密钥（DASHSCOPE_API_KEY / AMAP_WEB_KEY 等）
# 2) 使用 Temurin17 启动 Spring Boot（系统默认 JDK 为 8 会导致启动失败）
# 用法：powershell -ExecutionPolicy Bypass -File scripts\start-backend.ps1
# ============================================================

$ROOT = Split-Path -Parent $PSScriptRoot
$envFile = Join-Path $ROOT 'backend\.env'

# --- 加载本地密钥（覆盖已存在的同名环境变量） ---
if (Test-Path $envFile) {
  Get-Content $envFile -Encoding UTF8 | ForEach-Object {
    $line = $_.Trim()
    if ($line -and -not $line.StartsWith('#') -and $line.Contains('=')) {
      $parts = $line -split '=', 2
      if ($parts.Count -eq 2) {
        [Environment]::SetEnvironmentVariable($parts[0].Trim(), $parts[1].Trim(), 'Process')
      }
    }
  }
  Write-Host "[start-backend] loaded $envFile"
} else {
  Write-Host "[start-backend] backend\.env not found; ensure required environment variables are set"
}

# --- 选择 JDK17（JAVA_HOME / 常见安装目录 / PATH，并校验主版本） ---
function Test-Jdk17([string]$jdkHome) {
  if ([string]::IsNullOrWhiteSpace($jdkHome)) { return $false }
  $java = Join-Path $jdkHome 'bin\java.exe'
  if (-not (Test-Path $java)) { return $false }
  return ((& $java -version 2>&1 | Select-Object -First 1) -match '"17\.')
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
$java17 = Join-Path $javaHome 'bin\java.exe'
Write-Host "[start-backend] JAVA_HOME=$javaHome"

$javaArgs = @('-jar', (Join-Path $ROOT 'backend\target\qnct-backend.jar'))
& $java17 @javaArgs