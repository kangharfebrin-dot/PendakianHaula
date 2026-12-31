# Compare the same revision with and without the compact catalogue.
# Both builds must use the same Gradle/JDK/SDK and installed release key.
# The comparison never writes to app/src, out/ or a connected device.
param(
    [Parameter(Mandatory)][string]$Gradle,
    [ValidatePattern('^[a-z0-9-]{1,32}$')][string]$Run='benchmark',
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
    Copy-Item -LiteralPath 'scripts/PackVoice.java','scripts/trail.sha256','scripts/catalog.mjs' -Destination "$work/scripts"
    Copy-Item -LiteralPath 'app/proguard-rules.pro' -Destination "$work/app"
    Copy-Item -LiteralPath 'app/src/main','app/src/compact' -Destination "$work/app/src" -Recurse
    $src=Get-Content -LiteralPath 'app/build.gradle.kts' -Raw -Encoding utf8
    $raw=$src.Replace('sourceSets.getByName("release").assets.srcDir(packCatalogue)','')
    if ($raw -eq $src) {throw 'The release overlay was not found'}
    [IO.File]::WriteAllText("$work/app/build.gradle.kts",$raw)
    foreach ($file in 'OfflineData.kt','Places.kt') {
        $dest=Join-Path $work "app/src/main/java/id/haula/trail/$file"
        $src=Get-Content -LiteralPath $dest -Raw -Encoding utf8
        $raw=$src.Replace('.catalogReader()', '.bufferedReader()')
        if ($raw -eq $src) {throw "Missing call in $file"}
        [IO.File]::WriteAllText($dest,$raw)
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
        foreach ($name in 'peaks.tsv','spots.tsv') {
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
