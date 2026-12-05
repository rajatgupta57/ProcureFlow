<#
.SYNOPSIS
Tests scripts/smoke-test.ps1 against a local mocked System.Net.HttpListener.
#>
$ErrorActionPreference = "Stop"
$scriptPath = Join-Path $PSScriptRoot "smoke-test.ps1"

function Start-MockServer {
    param([int]$Port)
    $listener = [System.Net.HttpListener]::new()
    $listener.Prefixes.Add("http://127.0.0.1:$Port/")
    $listener.Start()
    return $listener
}

function Get-FreePort {
    $tcp = [System.Net.Sockets.TcpListener]::new([System.Net.IPAddress]::Loopback, 0)
    $tcp.Start()
    $port = $tcp.LocalEndpoint.Port
    $tcp.Stop()
    return $port
}

$port = Get-FreePort
$baseUrl = "http://127.0.0.1:$port"
$listener = Start-MockServer -Port $port

$mode = "healthy"
$job = Start-Job -ScriptBlock {
    param($port)
    # Placeholder not used; requests are handled synchronously via background runspace below.
} -ArgumentList $port
Remove-Job $job -Force

# Use a background runspace sharing a synchronized hashtable for deterministic mock responses
$state = [hashtable]::Synchronized(@{
    Mode = "healthy"
    Stop = $false
})
$ps = [powershell]::Create()
$ps.AddScript({
    param($listener, $state)
    while (-not $state.Stop -and $listener.IsListening) {
        try {
            $ctx = $listener.GetContext()
            $path = $ctx.Request.Url.AbsolutePath
            $res = $ctx.Response
            $body = ""
            $statusCode = 200
            $res.ContentType = "application/json"

            switch ($path) {
                "/actuator/health" {
                    if ($state.Mode -eq "unhealthy") {
                        $statusCode = 503
                        $body = '{"status":"DOWN"}'
                    } else {
                        $body = '{"status":"UP"}'
                    }
                }
                "/api/v1/health" {
                    $body = '{"status":"UP"}'
                }
                "/health" {
                    $res.ContentType = "text/plain"
                    $body = "ok"
                }
                "/api/v1/vendors" {
                    if ($state.Mode -eq "unprotected") {
                        $statusCode = 200
                        $body = '[]'
                    } else {
                        $statusCode = 401
                        $body = '{"status":401}'
                    }
                }
                "/api/v1/auth/login" {
                    if ($state.Mode -eq "bad-auth") {
                        $statusCode = 401
                        $body = '{"status":401,"message":"Invalid credentials"}'
                    } else {
                        $body = '{"accessToken":"mock-jwt","role":"ADMIN"}'
                    }
                }
                default {
                    $body = '{"ok":true}'
                }
            }

            $res.StatusCode = $statusCode
            $bytes = [System.Text.Encoding]::UTF8.GetBytes($body)
            $res.ContentLength64 = $bytes.Length
            $res.OutputStream.Write($bytes, 0, $bytes.Length)
            $res.OutputStream.Close()
        } catch {
            break
        }
    }
}).AddArgument($listener).AddArgument($state) | Out-Null
$async = $ps.BeginInvoke()

try {
    Write-Host "Test 1: Healthy backend + frontend (no credentials)..."
    & powershell -NoProfile -ExecutionPolicy Bypass -File $scriptPath -BackendUrl $baseUrl -FrontendUrl $baseUrl
    if ($LASTEXITCODE -ne 0) { throw "Test 1 failed with exit code $LASTEXITCODE" }

    Write-Host "Test 2: Healthy backend + valid Admin credentials..."
    & powershell -NoProfile -ExecutionPolicy Bypass -File $scriptPath -BackendUrl $baseUrl -AdminEmail "admin@example.test" -AdminPassword "not-a-real-password"
    if ($LASTEXITCODE -ne 0) { throw "Test 2 failed with exit code $LASTEXITCODE" }

    Write-Host "Test 3: Invalid Admin credentials fail safely..."
    $state.Mode = "bad-auth"
    $ErrorActionPreference = "Continue"
    & powershell -NoProfile -ExecutionPolicy Bypass -File $scriptPath -BackendUrl $baseUrl -AdminEmail "admin@example.test" -AdminPassword "wrong-password" *> $null
    $ErrorActionPreference = "Stop"
    if ($LASTEXITCODE -eq 0) { throw "Test 3 should have failed on 401 login" }

    Write-Host "Test 4: Unprotected /api/v1/vendors (200 instead of 401) fails..."
    $state.Mode = "unprotected"
    $ErrorActionPreference = "Continue"
    & powershell -NoProfile -ExecutionPolicy Bypass -File $scriptPath -BackendUrl $baseUrl *> $null
    $ErrorActionPreference = "Stop"
    if ($LASTEXITCODE -eq 0) { throw "Test 4 should have failed when 401 was not enforced" }

    Write-Host "Test 5: Unavailable backend fails..."
    $closedPort = Get-FreePort
    $ErrorActionPreference = "Continue"
    & powershell -NoProfile -ExecutionPolicy Bypass -File $scriptPath -BackendUrl "http://127.0.0.1:$closedPort" *> $null
    $ErrorActionPreference = "Stop"
    if ($LASTEXITCODE -eq 0) { throw "Test 5 should have failed on closed port" }

    Write-Host "All 5 smoke-test validation cases passed." -ForegroundColor Green
} finally {
    $state.Stop = $true
    $listener.Stop()
    $listener.Close()
    $ps.Dispose()
}
