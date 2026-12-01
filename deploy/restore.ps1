# ============================================================================
# 黔能碳溯 · MySQL 数据库恢复脚本（PowerShell 5 兼容）
# 用法：
#   .\deploy\restore.ps1 -File .\deploy\backups\qnct_20261201_143000.sql
#   # 或从 backups 目录选择最新：
#   .\deploy\restore.ps1 -Latest
#
# 说明：
#   - 恢复前会 DROP flyway_schema_history（Flyway 自己会重新 baseline 或迁移）
#   - 恢复完成后请重启后端，Flyway 会接管版本管理
#   - 强烈建议先跑 backup.ps1 再 restore
# ============================================================================

param(
    [string]$Host,
    [string]$User,
    [string]$Password,
    [string]$Db,
    [string]$Port = "3306",
    [string]$File,
    [switch]$Latest,
    [switch]$AutoConfirm
)

$scriptRoot = Split-Path -Parent $MyInvocation.MyCommand.Path

function Get-Value {
    param([string]$ParamValue, [string]$EnvName)
    if ($ParamValue -and $ParamValue.Trim() -ne "") { return $ParamValue }
    if ($env:$EnvName) { return $env:$EnvName }
    return $null
}

# 加载 deploy/.env
$envFile = Join-Path $scriptRoot ".env"
if (Test-Path $envFile) {
    Write-Host "[restore] Loading env from $envFile"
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
    Write-Error "[restore] Missing one of MYSQL_HOST / MYSQL_USER / MYSQL_PASSWORD / MYSQL_DB"
    exit 1
}

# ---------- 定位备份文件 ----------
$backupsDir = Join-Path $scriptRoot "backups"
if ($Latest) {
    if (-not (Test-Path $backupsDir)) {
        Write-Error "[restore] backups dir not found: $backupsDir"
        exit 1
    }
    $latestFile = Get-ChildItem $backupsDir -Filter "*.sql" | Sort-Object LastWriteTime -Descending | Select-Object -First 1
    if (-not $latestFile) {
        Write-Error "[restore] no .sql backup found in $backupsDir"
        exit 1
    }
    $File = $latestFile.FullName
    Write-Host "[restore] Latest backup: $File"
}
if (-not $File) {
    Write-Error "[restore] -File or -Latest required"
    exit 1
}
if (-not (Test-Path $File)) {
    Write-Error "[restore] File not found: $File"
    exit 1
}

Write-Host "[restore] Target: mysql://$MYSQL_USER@$MYSQL_HOST`:$MYSQL_PORT/$MYSQL_DB"
Write-Host "[restore] Source: $File"

# ---------- 查找 mysql.exe ----------
$mysql = (Get-Command mysql -ErrorAction SilentlyContinue)?.Source
if (-not $mysql) {
    $candidates = @(
        "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe",
        "C:\Program Files\MySQL\MySQL Server 5.7\bin\mysql.exe"
    )
    foreach ($c in $candidates) {
        if (Test-Path $c) { $mysql = $c; break }
    }
}
if (-not $mysql) {
    Write-Error "[restore] mysql.exe not found. Install MySQL client or add to PATH."
    exit 1
}
Write-Host "[restore] Using mysql: $mysql"

# ---------- 二次确认 ----------
if (-not $AutoConfirm) {
    $confirm = Read-Host "[restore] This will DROP flyway_schema_history and restore backup. Type YES to continue"
    if ($confirm -ne "YES") {
        Write-Host "[restore] Aborted."
        exit 0
    }
}

# ---------- Step 1: Drop Flyway version table (if exists) ----------
Write-Host "[restore] Dropping flyway_schema_history (if any)..."
$dropSql = "DROP TABLE IF EXISTS flyway_schema_history;"
& $mysql --host="$MYSQL_HOST" --port="$MYSQL_PORT" --user="$MYSQL_USER" `
        "--password=$MYSQL_PASSWORD" $MYSQL_DB -e $dropSql 2>&1 | Out-Null
if ($LASTEXITCODE -ne 0) {
    # 不致命，继续
    Write-Warning "[restore] flyway_schema_history drop returned $LASTEXITCODE (may not exist)"
} else {
    Write-Host "[restore] flyway_schema_history dropped (or did not exist)"
}

# ---------- Step 2: Import dump ----------
Write-Host "[restore] Importing $File ..."
& $mysql --host="$MYSQL_HOST" --port="$MYSQL_PORT" --user="$MYSQL_USER" `
        "--password=$MYSQL_PASSWORD" $MYSQL_DB --default-character-set=utf8mb4 `
        < $File

if ($LASTEXITCODE -ne 0) {
    Write-Error "[restore] mysql import failed with exit code $LASTEXITCODE"
    exit $LASTEXITCODE
}

Write-Host "[restore] Import done."
Write-Host ""
Write-Host "[restore] ================================================"
Write-Host "[restore] Next step: restart the backend so Flyway can"
Write-Host "[restore] re-baseline (existing tables) or run migrations."
Write-Host "[restore] ================================================"
