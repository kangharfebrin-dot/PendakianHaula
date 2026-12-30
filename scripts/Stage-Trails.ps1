$ErrorActionPreference="Stop"
Set-Location (Split-Path $PSScriptRoot -Parent)
$expected=@{}
foreach ($line in Get-Content -LiteralPath "scripts/trail.sha256") {
    $hash,$name=$line -split '  ',2
    $expected[$name]=$hash
}
$files=@(
    @('mapdata/trail-small.map','app/src/compact/assets/indonesia.map'),
    @('mapdata/corridors.bin','app/src/main/assets/corridors.bin'),
    @('mapdata/terrain-compact.bin','app/src/main/assets/terrain.bin')
)
foreach ($pair in $files) {
    $name=Split-Path $pair[1] -Leaf
    if ((Get-FileHash -LiteralPath $pair[0]).Hash -ne $expected[$name]) {
        throw "Aset $name tidak cocok dengan data yang diuji. Verifikasi hasil sebelum mengganti acuan rilis."
    }
}
foreach ($pair in $files) {
    $dst=Join-Path $PWD $pair[1]
    New-Item -Force -ItemType Directory -Path (Split-Path $dst -Parent) | Out-Null
    Copy-Item -LiteralPath $pair[0] -Destination "$dst.tmp"
    [IO.File]::Move("$dst.tmp",$dst,$true)
}
