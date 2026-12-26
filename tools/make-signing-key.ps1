# Makes the key that signs Betts.TV, on your own PC. Nothing is sent anywhere.
# Run it once, then follow what it prints. Works in the PowerShell that comes with Windows.
param([switch]$OnlyMakeKey)
$ErrorActionPreference = 'Stop'
$folder = Join-Path ([Environment]::GetFolderPath('MyDocuments')) 'Betts.TV signing key'
$file = Join-Path $folder 'betts-tv.p12'
if (Test-Path $file) { Write-Host "You already have a key: $file"; Write-Host 'Making another would stop updates from working, so nothing was changed.'; return }
New-Item -ItemType Directory -Force $folder | Out-Null

# A long random password without characters that are easy to mix up
$letters = 'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789'
$bytes = New-Object byte[] 32
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
$password = -join ($bytes | ForEach-Object { $letters[$_ % $letters.Length] })

$cert = New-SelfSignedCertificate -Subject 'CN=Betts.TV' -FriendlyName 'betts' -KeyAlgorithm RSA -KeyLength 4096 -HashAlgorithm SHA256 `
    -KeyExportPolicy Exportable -CertStoreLocation 'Cert:\CurrentUser\My' -NotAfter (Get-Date).AddYears(30)
try {
    Export-PfxCertificate -Cert $cert -FilePath $file -Password (ConvertTo-SecureString $password -AsPlainText -Force) | Out-Null
} finally {
    Remove-Item "Cert:\CurrentUser\My\$($cert.Thumbprint)" -DeleteKey
}
Set-Content (Join-Path $folder 'password.txt') $password
if ($OnlyMakeKey) { return }

$page = 'https://github.com/EthanBytes007/betts-tv-app/settings/secrets/actions/new'
Write-Host "`nYour key is in: $folder`nBack up that folder somewhere safe, such as a USB drive.`n"
Start-Process $page
[Convert]::ToBase64String([IO.File]::ReadAllBytes($file)) | Set-Clipboard
Read-Host 'SECRET 1. On the page that opened, type the name KEYSTORE_BASE64, paste (Ctrl+V) into Secret and click Add secret. Then press Enter here'
$password | Set-Clipboard
Start-Process $page
Read-Host 'SECRET 2. On the new page, type the name KEYSTORE_PASSWORD, paste (Ctrl+V) into Secret and click Add secret. Then press Enter here'
Set-Clipboard ' '
Write-Host 'Done. Tell Claude the key is in place.'
