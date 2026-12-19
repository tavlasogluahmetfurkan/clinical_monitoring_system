# Uygulamayi baslatir. Tablolar ve ornek veriler ilk acilista kendiliginden kurulur.
# Kullanim: powershell -ExecutionPolicy Bypass -File baslat.ps1
Set-Location $PSScriptRoot
if (-not (Test-Path "yerel.properties") -and -not $env:DB_PASSWORD) {
    Write-Host "Önce kurulumu çalıştırın: powershell -ExecutionPolicy Bypass -File kurulum.ps1"
    exit 1
}
Write-Host "Açılınca tarayıcıda http://localhost:8080 adresine gidin. Durdurmak için Ctrl+C."
& .\mvnw.cmd -q spring-boot:run
