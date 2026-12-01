# ============================================================================
# 黔能碳溯 · MySQL 数据库备份脚本（PowerShell 5 兼容）
# 用法：
#   1) 环境变量注入：
#      $env:MYSQL_HOST="127.0.0.1"; $env:MYSQL_USER="root"; $env:MYSQL_PASSWORD="xxx"; $env:MYSQL_DB="qnct"
#      .\deploy\backup.ps1
#   2) 或直接参数：
#      .\deploy\backup.ps1 -Host 127.0.0.1 -User root -Password xxx -Db qnct
#   3) 或从 deploy/.env 加载（若存在）
# ============================================================================

param(
    [string]$Host,
    [string]$User,
    [string]$Password,
    [string]$Db,
    [string]$Port = "3306",
    [string]$OutDir,
    [switch]$SkipCreateOutDir
)

# ---------- 解析来源优先级：参数 > 环境变量 > deploy/.env ----------
$scriptRoot = Split-Path -Parent $MyInvocation.MyCommand.Path

function Get-Value {
    param(
        [string]$ParamValue,
        [string]$EnvName
    )
    if ($ParamValue -and $ParamValue.Trim() -ne "") { return $ParamValue }
    if ($env:$EnvName) { return $env:$EnvName }
    return $null
}

# 尝试加载 deploy/.env 里的 MYSQL_* 变量
$envFile = Join-Path $scriptRoot ".env"
if (Test-Path $envFile) {
    Write-Host "[backup] Loading env from $envFile"
    Get-Content $envFile -ErrorAction SilentlyContinue | ForEach-Object {
        if ($_ -match '^\s*([A-Z0-9_]+)\s*=\s*(.+?)\s*$') {
            $name = $Matches[1]
            $value = $Matches[2].Trim().Trim('"').Trim("'")
            if (-not $env:$name) { $env:$name = $value }
        }
    }
}

$MYSQL_HOST     = Get-Value $Host     "MYSQL_HOST"
$MYSQL_USER     = Get-Value $User     "MYSQL_USER"
$MYSQL_PASSWORD = Get-Value $Password "MYSQL_PASSWORD"
$MYSQL_DB       = Get-Value $Db       "MYSQL_DB"
$MYSQL_PORT     = if ($env:MYSQL_PORT) { $env:MYSQL_PORT } else { $Port }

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
if ($outFile.EndsWith(".sql")) {
    $gzFile = $null
}

Write-Host "[backup] Target: mysql://$MYSQL_USER@$MYSQL_HOST`:$MYSQL_PORT/$MYSQL_DB"
Write-Host "[backup] Output: $outFile"

# ---------- mysqldump ----------
# --ignore-table 排除 Flyway 版本表（每次启动由 Flyway 自己重新 baseline 或迁移）
# --single-transaction 保证 InnoDB 一致性快照
# --routines --triggers --events 一并导出
# --skip-add-locks --no-create-info 可选，保留默认更安全

$ignoreTable = "${MYSQL_DB}.flyway_schema_history"
$mysqldumpArgs = @(
    "--host=$MYSQL_HOST"
    "--port=$MYSQL_PORT"
    "--user=$MYSQL_USER"
    "--password=$MYSQL_PASSWORD"
    "--single-transaction"
    "--routines"
    "--triggers"
    "--events"
    "--set-gtid-purged=OFF"
    "--ignore-table=$ignoreTable"
    $MYSQL_DB
)

# 查找 mysqldump：优先 PATH，其次常见安装路径
$mysqldump = (Get-Command mysqldump -ErrorAction SilentlyContinue)?.Source
if (-not $mysqldump) {
    $candidates = @(
        "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysqldump.exe",
        "C:\Program Files\MySQL\MySQL Server 5.7\bin\mysqldump.exe"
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

& $mysqldump @mysqldumpArgs 2>&1 | Out-File -FilePath $outFile -Encoding utf8

if ($LASTEXITCODE -ne 0) {
    Write-Error "[backup] mysqldump failed with exit code $LASTEXITCODE"
    exit $LASTEXITCODE
}

$size = (Get-Item $outFile).Length
Write-Host "[backup] Done. $([math]::Round($size/1KB,1)) KB written to $outFile"

# ---------- 自动清理：保留最近 10 份 ----------
$allBackups = Get-ChildItem $OutDir -Filter "${MYSQL_DB}_*.sql" | Sort-Object LastWriteTime -Descending
if ($allBackups.Count -gt 10) {
    $old = $allBackups | Select-Object -Skip 10
    foreach ($f in $old) {
        Remove-Item $f.FullName -Force
        Write-Host "[backup] Rotated old backup: $($f.Name)"
    }
}

Write-Host "[backup] OK"
