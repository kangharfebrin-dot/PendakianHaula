# Compare the same revision with and without the compact catalogue.
# Both builds must use the same Gradle/JDK/SDK and installed release key.
# The comparison never writes to app/src, out/ or a connected device.
param(
    [Parameter(Mandatory)][string]$Gradle,
    [ValidatePattern('^[a-z0-9-]{1,32}$')][string]$Run='benchmark',
    [switch]$Overview,
    [switch]$CompareOnly
)
$ErrorActionPreference='Stop'
Set-Location (Split-Path $PSScriptRoot -Parent)
$work=Join-Path $PWD ".local/catalog-$Run"
if (!(Test-Path -LiteralPath 'out/Haula.apk' -PathType Leaf)) {throw 'Prepare the signed release first.'}
if (!$CompareOnly) {
    if (Test-Path -LiteralPath $work) {throw "Choose a new name with -Run, or use -CompareOnly. Existing files left in $work"}
    foreach ($dir in 'app/src','scripts') { New-Item -ItemType Directory -Path (Join-Path $work $dir) -Force |Out-Null }
    Copy-Item -LiteralPath 'settings.gradle.kts','build.gradle.kts','gradle.properties' -Destination $work
    Copy-Item -LiteralPath 'scripts/PackVoice.java','scripts/trail.sha256','scripts/catalog.mjs','scripts/overview.mjs' -Destination "$work/scripts"
    Copy-Item -LiteralPath 'app/proguard-rules.pro' -Destination "$work/app"
    Copy-Item -LiteralPath 'app/src/main','app/src/compact' -Destination "$work/app/src" -Recurse
    Copy-Item -LiteralPath 'app/build.gradle.kts' -Destination "$work/app"
    # Only change the copied packer. Each control keeps the other data
    # family's byte stream and loader exactly as in the real APK.
    $packer="$work/scripts/catalog.mjs"
    $src=Get-Content -LiteralPath $packer -Raw -Encoding utf8
    $raw=if ($Overview) {
        $src.Replace('overview(src,out,check)','')
    } else {
        $src.Replace('overview(src,out,check)','overview(src,out,check);process.exit(0)')
    }
    if ($raw -eq $src) {throw 'The catalogue packing step was not found'}
    [IO.File]::WriteAllText($packer,$raw)
    if ($Overview) {
        $dest="$work/app/src/main/java/id/haula/trail/Overview.kt"
        $src=Get-Content -LiteralPath $dest -Raw -Encoding utf8
        $raw=$src.Replace('assets.open("overview.dat").overviewStream()', 'java.io.DataInputStream(assets.open("overview.dat").buffered())')
        if ($raw -eq $src) {throw 'Missing overview loader'}
        [IO.File]::WriteAllText($dest,$raw)
    } else {
    foreach ($file in 'OfflineData.kt','Places.kt') {
        $dest=Join-Path $work "app/src/main/java/id/haula/trail/$file"
        $src=Get-Content -LiteralPath $dest -Raw -Encoding utf8
        $raw=$src.Replace('.catalogReader()', '.bufferedReader()')
        if ($raw -eq $src) {throw "Missing call in $file"}
        [IO.File]::WriteAllText($dest,$raw)
    }
    }
    & $Gradle -p $work --offline -PhostUi=true -PfullMapTest=true :app:assembleRelease --console=plain
    if ($LASTEXITCODE -ne 0) {throw 'Raw release build failed'}
    $sdk=Join-Path $env:ANDROID_HOME 'build-tools/36.0.0'
    $raw="$work/app/build/outputs/apk/release/app-release-unsigned.apk"
    & "$sdk/zipalign.exe" -f -P 16 -z 4 $raw "$work/aligned.apk"
    if ($LASTEXITCODE -ne 0) {throw 'zipalign failed'}
    $pass=Join-Path $PWD '.local/keys/haula.pass'
    $store=Join-Path $PWD '.local/keys/haula.jks'
    & "$sdk/apksigner.bat" sign --ks $store --ks-key-alias haula --ks-pass "file:$pass" --v4-signing-enabled false --out "$work/control.apk" "$work/aligned.apk"
    if ($LASTEXITCODE -ne 0) {throw 'Comparison signature failed'}
    & "$sdk/apksigner.bat" verify "$work/control.apk"
    if ($LASTEXITCODE -ne 0) {throw 'Comparison APK failed verification'}
}
function Get-CatalogMeasurement([string]$Path, [bool]$IsPacked) {
    $archive=[IO.Compression.ZipFile]::OpenRead((Resolve-Path -LiteralPath $Path).Path)
    try {
        $sum=0
        $names=if ($Overview) { 'overview.dat' } else { 'peaks.tsv','spots.tsv' }
        foreach ($name in $names) {
            $entry=$archive.GetEntry("assets/$name")
            $dir=if ($IsPacked) { 'app/build/generated/haulaCatalogue' } else { 'app/src/main' }
            $stream=$entry.Open()
            try {
                $digest=[Convert]::ToHexString([Security.Cryptography.SHA256]::HashData($stream))
                if ((Get-FileHash -LiteralPath "$dir/assets/$name").Hash -ne $digest) {throw "Mismatched reference $name"}
            } finally { $stream.Dispose() }
            $sum+=$entry.CompressedLength
        }
        $dex=($archive.Entries | Where-Object { $_.FullName -match '^classes\d*\.dex$' } | Measure-Object -Property CompressedLength -Sum).Sum
        $size=(Get-Item -LiteralPath $Path).Length
        [pscustomobject]@{ Packed=$IsPacked; Catalogue=$sum; Dex=$dex; Other=$size-$dex-$sum; Bytes=$size }
    } finally { $archive.Dispose() }
}
$a=Get-CatalogMeasurement "$work/control.apk" $false
$b=Get-CatalogMeasurement 'out/Haula.apk' $true
@($a,$b) | Format-Table
"Gross saving $($a.Catalogue-$b.Catalogue) bytes. Net saving after R8, alignment and signature $($a.Bytes-$b.Bytes) bytes."
