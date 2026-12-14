param(
    [switch]$Offline
)

$ErrorActionPreference = "Stop"
$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$TripDir = Join-Path $RepoRoot "Java-backend\trip-service"

# Dedicated migration step: executes trip-service Flyway V1-V6 before starting
# employee-service, auth-service, driver-service, or vehicle-service.
Push-Location $TripDir
try {
    $argsList = @()
    if ($Offline) { $argsList += "-o" }
    $argsList += @(
        "spring-boot:run",
        "-Dspring-boot.run.arguments=--server.port=0 --spring.main.web-application-type=none --eureka.client.enabled=false --spring.cloud.discovery.enabled=false --app.kafka.enabled=false --spring.flyway.enabled=true"
    )
    & .\mvnw.cmd @argsList
    if ($LASTEXITCODE -ne 0) {
        throw "Flyway migration run failed with exit code $LASTEXITCODE"
    }
} finally {
    Pop-Location
}
