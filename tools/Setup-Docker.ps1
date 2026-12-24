$ErrorActionPreference = "Stop"

# Run this once from PowerShell. Reuse the generated env file, since H2 passwords
# must stay the same as the persistent volumes across restarts.
Push-Location (Join-Path $PSScriptRoot "..")
try {
    if (Test-Path ".env.docker") {
        Write-Host ".env.docker already exists; preserving signing keys and database passwords."
        exit 0
    }

    $hasPublic = Test-Path "keys/jwt-public.b64"
    $hasPrivate = Test-Path "keys/jwt-private.b64"
    if ($hasPublic -xor $hasPrivate) {
        throw "Only one JWT key exists. Restore the missing key before continuing."
    }
    if (-not $hasPublic) {
        & java tools/GenerateJwtKeys.java
        if ($LASTEXITCODE -ne 0) { throw "JWT key generation failed." }
    }

    $publicKey = (Get-Content "keys/jwt-public.b64" -Raw).Trim()
    $privateKey = (Get-Content "keys/jwt-private.b64" -Raw).Trim()
    if (-not $publicKey -or -not $privateKey) { throw "JWT key files are empty." }

    function New-DatabasePassword {
        $bytes = New-Object byte[] 32
        $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
        try { $rng.GetBytes($bytes); return [Convert]::ToBase64String($bytes) }
        finally { $rng.Dispose() }
    }

    @(
        "JWT_PUBLIC_KEY=$publicKey"
        "JWT_PRIVATE_KEY=$privateKey"
        "ORDER_DB_PASSWORD=$(New-DatabasePassword)"
        "USER_DB_PASSWORD=$(New-DatabasePassword)"
    ) | Set-Content -Path ".env.docker" -Encoding ascii
    Write-Host "Created .env.docker. Keep it private and retain it for the life of the database volumes."
}
finally {
    Pop-Location
}

