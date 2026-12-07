# ============================================================================
# 黔能碳溯 · MySQL 数据库恢复脚本（PowerShell 5.1+ 兼容）
# 用法：
#   .\deploy\restore.ps1 -File .\deploy\backups\qnct_20261201_143000.sql
#   # 或从 backups 目录选择最新：
#   .\deploy\restore.ps1 -Latest
#   # 独立库演练（目标库不存在时自动创建）：
#   .\deploy\restore.ps1 -File ... -Db qnct_restore -AutoConfirm
#
# 说明：
#   - 备份文件包含 flyway_schema_history；恢复后可直接用 Flyway validate 校验。
#   - 恢复前会清空目标库的全部表（不删库），再导入备份；请确认目标库。
#   - 目标库不存在时尝试 CREATE DATABASE（需要账号有 CREATE 权限）。
#   - 建议先跑 backup.ps1，再执行本脚本。
# ============================================================================

param(
    [Alias('Host')]
    [string]$DbHost,
    [string]$User,
    [string]$Password,
    [string]$Db,
    [string]$Port,
    [string]$File,
    [switch]$Latest,
    [switch]$AutoConfirm,
    [switch]$SkipPreBackup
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

# 加载 deploy/.env（不覆盖已有进程环境变量）
$envFile = Join-Path $scriptRoot ".env"
if (Test-Path $envFile) {
    Write-Host "[restore] Loading env from $envFile"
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

# 恢复前强制校验 SHA256，避免损坏/被替换的备份直接覆盖数据库
$shaFile = "$File.sha256"
if (-not (Test-Path $shaFile)) {
    Write-Error "[restore] Missing checksum file: $shaFile (run backup.ps1 first)"
    exit 1
}
$expectedSha = (Get-Content $shaFile | Select-Object -First 1).Split(' ')[0].ToLower()
$actualSha = (Get-FileHash $File -Algorithm SHA256).Hash.ToLower()
if ($actualSha -ne $expectedSha) {
    Write-Error "[restore] SHA256 mismatch: expected $expectedSha, actual $actualSha"
    exit 1
}
Write-Host "[restore] SHA256 verified"

Write-Host "[restore] Target: mysql://$MYSQL_USER@$MYSQL_HOST`:$MYSQL_PORT/$MYSQL_DB"
Write-Host "[restore] Source: $File"

# ---------- 查找 mysql.exe ----------
$mysqlCmd = Get-Command mysql -ErrorAction SilentlyContinue
$mysql = if ($mysqlCmd) { $mysqlCmd.Source } else { $null }
if (-not $mysql) {
    $candidates = @(
        "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe",
        "C:\Program Files\MySQL\MySQL Server 5.7\bin\mysql.exe",
        "D:\MySQL\bin\mysql.exe"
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

# 密码写入临时 option file（不对命令行/进程列表可见）
$cnfFile = [System.IO.Path]::GetTempFileName()
Set-Content -Path $cnfFile -Value "[client]`npassword=$MYSQL_PASSWORD" -Encoding ascii

$commonArgs = @(
    "--defaults-extra-file=$cnfFile"
    "--host=$MYSQL_HOST"
    "--port=$MYSQL_PORT"
    "--user=$MYSQL_USER"
    "--default-character-set=utf8mb4"
)

# ---------- 二次确认 ----------
if (-not $AutoConfirm) {
    $confirm = Read-Host "[restore] This will DROP ALL TABLES in [$MYSQL_DB] and import the backup. Type YES to continue"
    if ($confirm -ne "YES") {
        Remove-Item $cnfFile -Force -ErrorAction SilentlyContinue
        Write-Host "[restore] Aborted."
        exit 0
    }
}

# 恢复前自动备份当前库（可用 -SkipPreBackup 跳过）
if (-not $SkipPreBackup) {
    $backupScript = Join-Path $scriptRoot "backup.ps1"
    if (Test-Path $backupScript) {
        Write-Host "[restore] Creating pre-restore backup..."
        & powershell -ExecutionPolicy Bypass -File $backupScript
        if ($LASTEXITCODE -ne 0) {
            Remove-Item $cnfFile -Force -ErrorAction SilentlyContinue
            Write-Error "[restore] Pre-restore backup failed; aborting"
            exit 1
        }
    }
}

# ---------- Step 1: 确保目标库存在 ----------
$dbExists = & $mysql @commonArgs -N -B -e "SELECT SCHEMA_NAME FROM information_schema.schemata WHERE SCHEMA_NAME='$MYSQL_DB'" 2>$null
if ($LASTEXITCODE -ne 0) {
    Write-Error "[restore] Failed to query target database; check credentials and server."
    exit $LASTEXITCODE
}
if (-not $dbExists) {
    Write-Host "[restore] Target database not found; creating $MYSQL_DB ..."
    & $mysql @commonArgs -e "CREATE DATABASE IF NOT EXISTS ``$MYSQL_DB`` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci"
    if ($LASTEXITCODE -ne 0) {
        Write-Error "[restore] CREATE DATABASE failed (account needs CREATE privilege)."
        exit $LASTEXITCODE
    }
}

# ---------- Step 2: 清空目标库全部表 ----------
Write-Host "[restore] Dropping all tables in $MYSQL_DB ..."
$tables = & $mysql @commonArgs -N -B $MYSQL_DB -e "SELECT table_name FROM information_schema.tables WHERE table_schema = DATABASE() AND table_type = 'BASE TABLE'" 2>$null
if ($LASTEXITCODE -ne 0) {
    Write-Error "[restore] Failed to list tables in $MYSQL_DB."
    exit $LASTEXITCODE
}
if ($tables) {
    $dropSql = "SET FOREIGN_KEY_CHECKS=0; " + (($tables | ForEach-Object { 'DROP TABLE IF EXISTS `' + $_ + '`;' }) -join " ") + " SET FOREIGN_KEY_CHECKS=1;"
    & $mysql @commonArgs $MYSQL_DB -e $dropSql
    if ($LASTEXITCODE -ne 0) {
        Write-Error "[restore] Failed to drop existing tables."
        exit $LASTEXITCODE
    }
}
Write-Host "[restore] Target schema is empty."

# ---------- Step 3: 导入备份（cmd 重定向，避免 PowerShell 管道改编码/BOM） ----------
Write-Host "[restore] Importing $File ..."
$quotedArgs = @($commonArgs + @($MYSQL_DB)) | ForEach-Object { '"' + ($_ -replace '"', '\"') + '"' }
$cmdLine = '"' + $mysql + '" ' + ($quotedArgs -join ' ') + ' < "' + $File + '"'
& cmd.exe /d /c $cmdLine
if ($LASTEXITCODE -ne 0) {
    Remove-Item $cnfFile -Force -ErrorAction SilentlyContinue
    Write-Error "[restore] mysql import failed with exit code $LASTEXITCODE"
    exit $LASTEXITCODE
}
Remove-Item $cnfFile -Force -ErrorAction SilentlyContinue

# ---------- Step 4: 校验导入结果 ----------
$tableCount = & $mysql @commonArgs -N -B $MYSQL_DB -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_type = 'BASE TABLE'"
Write-Host "[restore] Import done. tables=$tableCount"

$flywayVersion = & $mysql @commonArgs -N -B $MYSQL_DB -e "SELECT version FROM flyway_schema_history WHERE success=1 ORDER BY installed_rank DESC LIMIT 1" 2>$null
if ($LASTEXITCODE -eq 0 -and $flywayVersion) {
    Write-Host "[restore] Flyway history present, latest version=$flywayVersion"
} else {
    Write-Warning "[restore] flyway_schema_history missing or unreadable. Flyway validate will fail; re-run backup with this version of backup.ps1."
}

Write-Host ""
Write-Host "[restore] ================================================"
Write-Host "[restore] Restore complete. Next steps:"
Write-Host "[restore]   1) Start backend and check Flyway 'Successfully validated'"
Write-Host "[restore]   2) Verify key row counts and business smoke test"
Write-Host "[restore] ================================================"
