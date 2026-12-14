param(
    [string]$PostgresContainer = "pgvector-db-lovable",
    [string]$PgHost = "localhost",
    [int]$PgPort = 9010,
    [string]$PgUser = "user",
    [string]$PgPassword = "password",
    [string]$EmptyDb = "etms_mig_empty",
    [string]$V1Db = "etms_mig_v1",
    [string]$ByteBuddyAgent = "C:\Users\pc\.m2\repository\net\bytebuddy\byte-buddy-agent\1.18.17\byte-buddy-agent-1.18.17.jar",
    [switch]$Offline,
    [switch]$ConfirmDisposableDb,
    [switch]$AllowRemoteDisposableHost
)

$ErrorActionPreference = "Stop"

# Safety guard: this script DROPS and recreates $EmptyDb and $V1Db.
if (-not $ConfirmDisposableDb -and $env:CONFIRM_DISPOSABLE_DB -ne "true") {
    throw @"
SAFETY STOP: This script executes 'DROP DATABASE IF EXISTS' for disposable test databases '$EmptyDb' and '$V1Db'.
Re-run with -ConfirmDisposableDb (or CONFIRM_DISPOSABLE_DB=true) ONLY against a non-production Postgres instance where these names are disposable.
"@
}

$allowedLocalHosts = @("localhost", "127.0.0.1", "::1")
if (-not ($allowedLocalHosts -contains $PgHost.ToLowerInvariant()) -and -not $AllowRemoteDisposableHost) {
    throw "SAFETY STOP: Refusing to drop/recreate databases on remote host '$PgHost' without -AllowRemoteDisposableHost."
}

$protectedNames = @("postgres", "template0", "template1", "employee_transport_db")
foreach ($db in @($EmptyDb, $V1Db)) {
    if ($protectedNames -contains $db.ToLowerInvariant() -or $db -notmatch "^[a-zA-Z0-9_]+$") {
        throw "SAFETY STOP: Invalid or protected database name '$db'."
    }
}

$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$TripServiceDir = Join-Path $RepoRoot "Java-backend\trip-service"
$V1SqlPath = Join-Path $TripServiceDir "src\main\resources\db\migration\V1__initial_schema.sql"

function Invoke-Psql([string]$Database, [string]$Sql) {
    $env:PGPASSWORD = $PgPassword
    $Sql | docker exec -i -e "PGPASSWORD=$PgPassword" $PostgresContainer psql -v ON_ERROR_STOP=1 -U $PgUser -d $Database
    if ($LASTEXITCODE -ne 0) {
        throw "psql failed on database '$Database'"
    }
}

function Run-TripPostgresIT([string]$DbName) {
    $env:DB_URL = "jdbc:postgresql://${PgHost}:${PgPort}/$DbName"
    $env:DB_PASSWORD = $PgPassword
    $env:TEST_CACHE_TYPE = "none"
    $env:KAFKA_LIVE_TEST = "false"

    Push-Location $TripServiceDir
    try {
        $mvnArgs = @()
        if ($Offline) { $mvnArgs += "-o" }
        $mvnArgs += @(
            "-Daether.syncContext.named.factory=rwlock-local",
            "-DargLine=-Duser.timezone=Asia/Kolkata -javaagent:$ByteBuddyAgent",
            "-Dgroups=integration",
            "-Dtest=TripPostgresIntegrationTest",
            "test"
        )
        & .\mvnw.cmd @mvnArgs
        if ($LASTEXITCODE -ne 0) {
            throw "TripPostgresIntegrationTest failed against $DbName"
        }
    } finally {
        Pop-Location
    }
}

try {
    Write-Host "=== 1/2 Verifying Flyway V1->V6 on EMPTY disposable PostgreSQL database ($EmptyDb) ==="
    Invoke-Psql "postgres" "DROP DATABASE IF EXISTS $EmptyDb WITH (FORCE); CREATE DATABASE $EmptyDb OWNER `"$PgUser`";"
    Run-TripPostgresIT $EmptyDb

    Write-Host "=== 2/2 Verifying Flyway baseline(V1)->V6 on EXISTING disposable pre-Flyway V1 database ($V1Db) ==="
    Invoke-Psql "postgres" "DROP DATABASE IF EXISTS $V1Db WITH (FORCE); CREATE DATABASE $V1Db OWNER `"$PgUser`";"
    $v1Sql = Get-Content -Raw $V1SqlPath
    Invoke-Psql $V1Db $v1Sql

    $legacySeed = @"
INSERT INTO public.pickup_areas (area_code, area_name, active) VALUES ('LEG-AREA', 'Legacy Zone', true);
INSERT INTO public.employees (employee_code, full_name, pickup_area_id, active) VALUES ('LEG-EMP-1', 'Legacy User', 1, true);
INSERT INTO public.trips (trip_date, shift, direction, pickup_area_id, status) VALUES ('2026-12-20', 'MORNING', 'PICKUP', 1, 'PLANNING');
INSERT INTO public.trip_passengers (trip_id, employee_id) VALUES (1, 1);
"@
    Invoke-Psql $V1Db $legacySeed
    Run-TripPostgresIT $V1Db

    Write-Host "=== SUCCESS: Both empty-DB (V1->V6) and existing-V1-DB (baseline+V2->V6) migrations & DB integration tests passed ==="
} finally {
    Write-Host "Cleaning up temporary migration verification databases..."
    try {
        Invoke-Psql "postgres" "DROP DATABASE IF EXISTS $EmptyDb WITH (FORCE); DROP DATABASE IF EXISTS $V1Db WITH (FORCE);" | Out-Null
    } catch {
        Write-Warning "Cleanup skipped: $_"
    }
}
