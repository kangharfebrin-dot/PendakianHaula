# Only the development machine needs an internet connection. Run from PowerShell 7 with a JDK.
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot -Parent)
New-Item -Force -ItemType Directory mapdata,app/src/compact/assets | Out-Null
$map = Join-Path $PWD 'mapdata\indonesia.map'
$expected = 1852193034
if (!(Test-Path -LiteralPath $map) -or (Get-Item -LiteralPath $map).Length -lt $expected) {
    curl.exe --fail --location --retry 5 -C - 'https://download.mapsforge.org/maps/v5/asia/indonesia.map' --output $map
    if ($LASTEXITCODE -ne 0) {throw 'Unduh peta gagal.'}
}
if ((Get-Item -LiteralPath $map).Length -ne $expected) {throw 'Versi peta berbeda. Periksa metadata dan lisensi sebelum memperbarui.'}
if (Test-Path scripts/indonesia.sha256) {
    if ((Get-FileHash -LiteralPath $map).Hash -ne (Get-Content scripts/indonesia.sha256 -First 1)) {throw 'Hash peta tidak cocok'}
}
npm.cmd ci --prefix scripts --ignore-scripts --no-audit --no-fund
if ($LASTEXITCODE -ne 0) {throw 'Pasang PNGJS gagal'}
node scripts/test-map.cjs
if ($LASTEXITCODE -ne 0) {throw 'Pembuatan aset debug gagal'}
node scripts/overview.mjs
if ($LASTEXITCODE -ne 0) {throw 'Pembuatan ikhtisar gagal'}
$modules = 'mapsforge-core','mapsforge-map','mapsforge-map-reader'
foreach ($m in $modules) {
    if (!(Test-Path "mapdata/$m.jar")) {
        curl.exe -fsSL --retry 3 "https://repo.maven.apache.org/maven2/org/mapsforge/$m/0.25.0/$m-0.25.0.jar" -o "mapdata/$m.jar"
        if ($LASTEXITCODE -ne 0) {throw "Unduh $m gagal"}
    }
}
$cp = ($modules | ForEach-Object {"mapdata/$_.jar"}) -join ';'
java -Xmx900m -cp $cp scripts/PeakIndex.java mapdata/indonesia.map mapdata/all.tsv app/src/main/assets/spots.tsv
if ($LASTEXITCODE -ne 0) {throw 'Indeks gunung gagal'}
node scripts/gazetteer.mjs
if ($LASTEXITCODE -ne 0) {throw 'Penamaan wilayah gagal'}
node scripts/terrain.mjs
if ($LASTEXITCODE -ne 0) {throw 'Pembuatan data medan gagal'}
# Download only the public, pinned HGT data. Build-Trails itself stays offline.
node scripts/corridors.mjs --fetch --download-only
if ($LASTEXITCODE -ne 0) {throw 'Pengambilan data koridor gagal'}
& .\scripts\Build-Trails.ps1
