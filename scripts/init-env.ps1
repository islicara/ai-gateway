param([string]$Target = "deploy/.env")

$bytes = New-Object byte[] 32
[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
$token = "adm_" + [Convert]::ToBase64String($bytes).TrimEnd('=').Replace('+','-').Replace('/','_')
$hash = ([System.Security.Cryptography.SHA256]::Create().ComputeHash([Text.Encoding]::UTF8.GetBytes($token)) | ForEach-Object { $_.ToString("x2") }) -join ""

Set-Content -Path $Target -Value "ADMIN_AUTH_HASHES=$hash" -Encoding ascii
Write-Host "Wrote $Target. The admin token is printed once and stored nowhere else, keep it safe:"
$token
