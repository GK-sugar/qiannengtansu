# ============================================================================
# 黔能碳溯 · MySQL 数据库备份脚本（PowerShell 5.1+ 兼容）
# 用法：
#   1) 环境变量注入：
#      $env:MYSQL_HOST="127.0.0.1"; $env:MYSQL_PORT="3306"
#      $env:MYSQL_USER="root"; $env:MYSQL_PASSWORD="xxx"; $env:MYSQL_DB="qnct"
#      .\deploy\backup.ps1
#   2) 或直接参数：
#      .\deploy\backup.ps1 -Host 127.0.0.1 -Port 3306 -User root -Password xxx -Db qnct
#   3) 或从 deploy/.env 加载（若存在）
#
# 说明：
#   - 备份包含 flyway_schema_history，恢复后可直接用 Flyway validate 校验；
#   - 使用 --single-transaction 获得 InnoDB 一致性快照；
#   - --result-file 直接落盘，避免 PowerShell 管道改写编码/BOM；
#   - 同时生成 .sha256 校验文件。
# ============================================================================

param(
    [Alias('Host')]
    [string]$DbHost,
    [string]$User,
    [string]$Password,
    [string]$Db,
    [string]$Port,
    [string]$OutDir,
    [switch]$SkipCreateOutDir
)

$scriptRoot = $PSScriptRoot
if (-not $scriptRoot) { $scriptRoot = Split-Path -Parent $MyInvocation.MyCommand.Path }

function Get-EnvValue {
    param([string]$Name)
    $value = [Environment]::GetEnvironmentVariable($Name)
    if ([string]::IsNullOrWhiteSpace($value)) { return $null }
    return $value
}

function Get-Value {
    param([string]$ParamValue, [string]$EnvName)
    if ($ParamValue -and $ParamValue.Trim() -ne "") { return $ParamValue }
    return (Get-EnvValue $EnvName)
}

# 尝试加载 deploy/.env 里的 MYSQL_* 变量（不覆盖已有进程环境变量）
$envFile = Join-Path $scriptRoot ".env"
if (Test-Path $envFile) {
    Write-Host "[backup] Loading env from $envFile"
    Get-Content $envFile -ErrorAction SilentlyContinue | ForEach-Object {
        if ($_ -match '^\s*([A-Z0-9_]+)\s*=\s*(.*?)\s*$') {
            $name = $Matches[1]
            $value = $Matches[2].Trim().Trim('"').Trim("'")
            if ([string]::IsNullOrWhiteSpace((Get-EnvValue $name))) {
                [Environment]::SetEnvironmentVariable($name, $value, 'Process')
            }
        }
    }
}

$MYSQL_HOST     = Get-Value $DbHost   "MYSQL_BACKUP_HOST"
if (-not $MYSQL_HOST) { $MYSQL_HOST = Get-Value $null "MYSQL_HOST" }
$MYSQL_USER     = Get-Value $User     "MYSQL_BACKUP_USER"
if (-not $MYSQL_USER) { $MYSQL_USER = Get-Value $null "MYSQL_USER" }
$MYSQL_PASSWORD = Get-Value $Password "MYSQL_BACKUP_PASSWORD"
if (-not $MYSQL_PASSWORD) { $MYSQL_PASSWORD = Get-Value $null "MYSQL_PASSWORD" }
$MYSQL_DB       = Get-Value $Db       "MYSQL_DB"
$envPort        = Get-EnvValue "MYSQL_BACKUP_PORT"
if (-not $envPort) { $envPort = Get-EnvValue "MYSQL_PORT" }
$MYSQL_PORT     = if ($Port) { $Port } elseif ($envPort) { $envPort } else { "3306" }

if (-not $MYSQL_HOST -or -not $MYSQL_USER -or -not $MYSQL_PASSWORD -or -not $MYSQL_DB) {
    Write-Error "[backup] Missing one of MYSQL_HOST / MYSQL_USER / MYSQL_PASSWORD / MYSQL_DB"
    exit 1
}

# ---------- 输出目录 ----------
if (-not $OutDir) { $OutDir = Join-Path $scriptRoot "backups" }
if (-not (Test-Path $OutDir)) {
    if ($SkipCreateOutDir) {
        Write-Error "[backup] OutDir $OutDir not found and -SkipCreateOutDir set"
        exit 1
    }
    New-Item -ItemType Directory -Path $OutDir -Force | Out-Null
    Write-Host "[backup] Created out dir: $OutDir"
}

# ---------- 时间戳 + 文件名 ----------
$ts = Get-Date -Format "yyyyMMdd_HHmmss"
$outFile = Join-Path $OutDir "${MYSQL_DB}_${ts}.sql"

Write-Host "[backup] Target: mysql://$MYSQL_USER@$MYSQL_HOST`:$MYSQL_PORT/$MYSQL_DB"
Write-Host "[backup] Output: $outFile"

# 密码写入临时 option file（不对命令行/进程列表可见）
$cnfFile = [System.IO.Path]::GetTempFileName()
Set-Content -Path $cnfFile -Value "[client]`npassword=$MYSQL_PASSWORD" -Encoding ascii

# ---------- mysqldump ----------
# 注意：不要排除 flyway_schema_history。恢复后 Flyway validate 依赖该表。
# --single-transaction 保证 InnoDB 一致性快照；--no-tablespaces 避免 app 账号缺 PROCESS 权限。
$mysqldumpArgs = @(
    "--defaults-extra-file=$cnfFile"
    "--host=$MYSQL_HOST"
    "--port=$MYSQL_PORT"
    "--user=$MYSQL_USER"
    "--single-transaction"
    "--routines"
    "--triggers"
    "--events"
    "--set-gtid-purged=OFF"
    "--no-tablespaces"
    "--hex-blob"
    "--default-character-set=utf8mb4"
    "--result-file=$outFile"
    $MYSQL_DB
)

# 查找 mysqldump：优先 PATH，其次常见安装路径
$mysqldumpCmd = Get-Command mysqldump -ErrorAction SilentlyContinue
$mysqldump = if ($mysqldumpCmd) { $mysqldumpCmd.Source } else { $null }
if (-not $mysqldump) {
    $candidates = @(
        "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysqldump.exe",
        "C:\Program Files\MySQL\MySQL Server 5.7\bin\mysqldump.exe",
        "D:\MySQL\bin\mysqldump.exe"
    )
    foreach ($c in $candidates) {
        if (Test-Path $c) { $mysqldump = $c; break }
    }
}
if (-not $mysqldump) {
    Write-Error "[backup] mysqldump not found. Install MySQL client or add to PATH."
    exit 1
}
Write-Host "[backup] Using mysqldump: $mysqldump"

$errFile = "$outFile.err"
& $mysqldump @mysqldumpArgs 2> $errFile
$dumpExit = $LASTEXITCODE
if ($dumpExit -ne 0) {
    if (Test-Path $errFile) { Get-Content $errFile | ForEach-Object { Write-Host $_ } }
    Remove-Item $outFile -Force -ErrorAction SilentlyContinue
    Remove-Item $errFile -Force -ErrorAction SilentlyContinue
    Remove-Item $cnfFile -Force -ErrorAction SilentlyContinue
    Write-Error "[backup] mysqldump failed with exit code $dumpExit"
    exit $dumpExit
}
Remove-Item $errFile -Force -ErrorAction SilentlyContinue
Remove-Item $cnfFile -Force -ErrorAction SilentlyContinue

$size = (Get-Item $outFile).Length
$hash = (Get-FileHash $outFile -Algorithm SHA256).Hash
"$hash  $([IO.Path]::GetFileName($outFile))" | Set-Content "$outFile.sha256" -Encoding Ascii
Write-Host "[backup] Done. $([math]::Round($size/1KB,1)) KB written to $outFile"
Write-Host "[backup] SHA256: $hash"

# ---------- 自动清理：保留最近 10 份 ----------
$allBackups = Get-ChildItem $OutDir -Filter "${MYSQL_DB}_*.sql" | Sort-Object LastWriteTime -Descending
if ($allBackups.Count -gt 10) {
    $old = $allBackups | Select-Object -Skip 10
    foreach ($f in $old) {
        Remove-Item $f.FullName -Force
        Remove-Item "$($f.FullName).sha256" -Force -ErrorAction SilentlyContinue
        Write-Host "[backup] Rotated old backup: $($f.Name)"
    }
}

Write-Host "[backup] OK"
