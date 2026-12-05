<#
.SYNOPSIS
Repeatable smoke-test script for ProcureFlow (local or deployed).

.DESCRIPTION
Verifies:
  1. Backend health (/actuator/health and /api/v1/health)
  2. Frontend health (/health), when -FrontendUrl is provided
  3. Unauthenticated access rejection (401 on /api/v1/vendors)
  4. Optional authenticated login, role check, and read-only smoke checks when
     -AdminEmail and -AdminPassword are supplied (no credentials are hardcoded).
#>
param(
    [string]$BackendUrl = "http://localhost:8080",
    [string]$FrontendUrl = "",
    [string]$AdminEmail = $env:PROCUREFLOW_ADMIN_EMAIL,
    [string]$AdminPassword = $env:PROCUREFLOW_ADMIN_PASSWORD
)

$ErrorActionPreference = "Stop"
$base = $BackendUrl.TrimEnd('/')

Write-Host "1. Checking backend /actuator/health..." -ForegroundColor Cyan
$actuator = Invoke-RestMethod -Uri "$base/actuator/health" -Method Get
if ($actuator.status -ne "UP") {
    throw "Backend /actuator/health returned status '$($actuator.status)'"
}
Write-Host "   PASS: /actuator/health is UP" -ForegroundColor Green

Write-Host "2. Checking backend /api/v1/health..." -ForegroundColor Cyan
$apiHealth = Invoke-RestMethod -Uri "$base/api/v1/health" -Method Get
if ($apiHealth.status -ne "UP") {
    throw "Backend /api/v1/health returned status '$($apiHealth.status)'"
}
Write-Host "   PASS: /api/v1/health is UP" -ForegroundColor Green

if (-not [string]::IsNullOrWhiteSpace($FrontendUrl)) {
    $fe = $FrontendUrl.TrimEnd('/')
    Write-Host "3. Checking frontend /health..." -ForegroundColor Cyan
    $feResp = Invoke-WebRequest -Uri "$fe/health" -Method Get -UseBasicParsing
    if ($feResp.StatusCode -ne 200) {
        throw "Frontend /health returned HTTP $($feResp.StatusCode)"
    }
    Write-Host "   PASS: Frontend /health returned 200" -ForegroundColor Green
}

Write-Host "4. Verifying unauthenticated API access returns 401..." -ForegroundColor Cyan
try {
    Invoke-WebRequest -Uri "$base/api/v1/vendors" -Method Get -UseBasicParsing | Out-Null
    throw "Expected 401 Unauthorized for unauthenticated /api/v1/vendors"
} catch {
    $status = if ($_.Exception.Response) { [int]$_.Exception.Response.StatusCode } else { 0 }
    if ($status -ne 401) {
        throw "Expected 401 Unauthorized, got HTTP $status"
    }
    Write-Host "   PASS: Unauthenticated /api/v1/vendors rejected with 401" -ForegroundColor Green
}

if ([string]::IsNullOrWhiteSpace($AdminEmail) -or [string]::IsNullOrWhiteSpace($AdminPassword)) {
    Write-Host "5. Skipping authenticated workflow smoke checks (pass -AdminEmail/-AdminPassword or set PROCUREFLOW_ADMIN_EMAIL/PROCUREFLOW_ADMIN_PASSWORD)." -ForegroundColor Yellow
    exit 0
}

Write-Host "5. Testing Admin authentication..." -ForegroundColor Cyan
$loginBody = @{ email = $AdminEmail; password = $AdminPassword } | ConvertTo-Json
$loginResp = Invoke-RestMethod -Uri "$base/api/v1/auth/login" -Method Post -ContentType "application/json" -Body $loginBody
if ([string]::IsNullOrWhiteSpace($loginResp.accessToken)) {
    throw "Login succeeded without accessToken"
}
$headers = @{ Authorization = "Bearer $($loginResp.accessToken)" }
Write-Host "   PASS: Authenticated as $($loginResp.role)" -ForegroundColor Green

Write-Host "6. Checking Admin dashboard, users, and audit endpoints..." -ForegroundColor Cyan
Invoke-RestMethod -Uri "$base/api/v1/dashboard/admin" -Headers $headers -Method Get | Out-Null
Invoke-RestMethod -Uri "$base/api/v1/users?page=0&size=5" -Headers $headers -Method Get | Out-Null
Invoke-RestMethod -Uri "$base/api/v1/audit-events?page=0&size=5" -Headers $headers -Method Get | Out-Null
Write-Host "   PASS: Admin operational endpoints reachable" -ForegroundColor Green

Write-Host "All smoke checks passed." -ForegroundColor Green
