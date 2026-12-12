param(
    [string]$Target = "deploy/.env",
    [switch]$Force
)

if ((Test-Path $Target) -and -not $Force) {
    Write-Error "$Target already exists. Running this again creates a new token and invalidates the old one. Use -Force to replace it, then recreate the services: docker compose -f deploy/docker-compose.yml --profile apps up -d --force-recreate control-plane"
    exit 1
}

$bytes = New-Object byte[] 32
[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
$token = "adm_" + [Convert]::ToBase64String($bytes).TrimEnd('=').Replace('+','-').Replace('/','_')
$hash = ([System.Security.Cryptography.SHA256]::Create().ComputeHash([Text.Encoding]::UTF8.GetBytes($token)) | ForEach-Object { $_.ToString("x2") }) -join ""

Set-Content -Path $Target -Value "ADMIN_AUTH_HASHES=$hash" -Encoding ascii
Write-Host "Wrote $Target. The admin token is printed once and stored nowhere else, keep it safe:"
$token
