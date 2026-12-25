# Veritabanini ve uygulamanin kendi kullanicisini olusturur. Bir kez calistirilir.
# Kullanim: powershell -ExecutionPolicy Bypass -File kurulum.ps1
# -Sifirla: var olan veritabanini butun kayitlariyla silip yeniden olusturur (sema degistiginde gerekir).
param(
    [string]$Sunucu = "localhost",
    [int]$Port = 5432,
    [string]$Yonetici = "postgres",
    [string]$Veritabani = "klinik",
    [switch]$Sifirla
)
$ErrorActionPreference = "Stop"

$psql = (Get-Command psql -ErrorAction SilentlyContinue).Source
if (-not $psql) {
    $psql = Get-ChildItem "C:\Program Files\PostgreSQL\*\bin\psql.exe" -ErrorAction SilentlyContinue |
        Sort-Object { [int]($_.Directory.Parent.Name -replace '\D.*$', '') } | Select-Object -Last 1 -ExpandProperty FullName
}
if (-not $psql) { Write-Host "psql bulunamadı. Önce PostgreSQL kurun: https://www.postgresql.org/download/windows/"; exit 1 }

$eskiSifre = $env:PGPASSWORD
if (-not $env:PGPASSWORD) {
    $gizli = Read-Host "PostgreSQL '$Yonetici' kullanıcısının şifresi" -AsSecureString
    $env:PGPASSWORD = (New-Object System.Net.NetworkCredential("", $gizli)).Password
}

# Turkce harfler dogru siralansin ve aransin diye veritabani tr-TR ile acilir (PostgreSQL 15+).
# Uygulama, yetkisi yalnızca kendi veritabanıyla sınırlı ayrı bir kullanıcıyla bağlanır.
$bayt = New-Object byte[] 24
$uretec = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$uretec.GetBytes($bayt)
$sifre = -join ($bayt | ForEach-Object { $_.ToString("x2") })

$sil = ""
if ($Sifirla) {
    $cevap = Read-Host "'$Veritabani' veritabanı bütün kayıtlarıyla silinecek. Devam etmek için EVET yazın"
    if ($cevap -cne "EVET") { Write-Host "Vazgeçildi."; $env:PGPASSWORD = $eskiSifre; exit 1 }
    $sil = "DROP DATABASE IF EXISTS `"$Veritabani`" WITH (FORCE);"
}

$sql = @"
$sil
SELECT 'CREATE ROLE klinik_app LOGIN' WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'klinik_app') \gexec
ALTER ROLE klinik_app PASSWORD '$sifre';
SELECT 'CREATE DATABASE "$Veritabani" OWNER klinik_app ENCODING ''UTF8'' TEMPLATE template0 LOCALE_PROVIDER icu ICU_LOCALE ''tr-TR'''
 WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = '$Veritabani') \gexec
"@
$ErrorActionPreference = "Continue"
$sql | & $psql -h $Sunucu -p $Port -U $Yonetici -d postgres -q -v ON_ERROR_STOP=1
$kod = $LASTEXITCODE
$env:PGPASSWORD = $eskiSifre
if ($kod -ne 0) { Write-Host "Kurulum tamamlanmadı. Şifreyi ve PostgreSQL servisinin çalıştığını kontrol edin."; exit 1 }

$ayar = "DB_URL=jdbc:postgresql://${Sunucu}:${Port}/$Veritabani`nDB_USER=klinik_app`nDB_PASSWORD=$sifre`n"
[System.IO.File]::WriteAllText((Join-Path $PSScriptRoot "yerel.properties"), $ayar)
Write-Host "Veritabanı hazır. Uygulamayı başlatmak için: powershell -ExecutionPolicy Bypass -File baslat.ps1"
