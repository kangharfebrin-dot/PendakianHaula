# Repack the pinned local source without network access (PowerShell 7).
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot -Parent)
foreach ($file in 'mapdata/indonesia.map','mapdata/terrain-v1.bin','app/src/main/assets/peaks.tsv','app/src/main/assets/spots.tsv') {
    if (!(Test-Path -LiteralPath $file -PathType Leaf)) { throw "Sumber $file belum ada. Jalankan scripts/Prepare.ps1." }
}
if (!$env:ANDROID_HOME) { $env:ANDROID_HOME = Join-Path $env:LOCALAPPDATA 'Android/Sdk' }
node scripts/trail-map.mjs
if ($LASTEXITCODE -ne 0) {throw 'Pembuatan peta dan indeks jalur gagal'}
node scripts/verify-trails.mjs
if ($LASTEXITCODE -ne 0) {throw 'Verifikasi jalur dan cakupan peta gagal'}
node scripts/pack-pages.mjs
if ($LASTEXITCODE -ne 0) {throw 'Kompresi blok peta gagal'}
node scripts/compare-trails.mjs mapdata/trail-packed.map mapdata/trail-small.map
if ($LASTEXITCODE -ne 0) {throw 'Isi peta berubah'}
node scripts/corridors.mjs
if ($LASTEXITCODE -ne 0) {throw 'Data koridor belum lengkap. Siapkan arsip Skadi sesuai scripts/skadi.sha256.'}
node scripts/trail-terrain.mjs
if ($LASTEXITCODE -ne 0) {throw 'Pengemasan data medan gagal'}
node scripts/pack-grid.mjs
if ($LASTEXITCODE -ne 0) {throw 'Kompresi grid tanpa kehilangan data gagal'}
& .\scripts\Stage-Trails.ps1
