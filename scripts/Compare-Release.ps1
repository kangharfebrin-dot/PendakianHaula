# Compare two local, signed installers read-only. PowerShell 7 and Android build tools 36.
param(
    [string]$Previous = '.local/43/Haula-4.2.0.apk',
    [string]$Current = 'out/Haula.apk',
    [switch]$MeasureMap
)
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot -Parent)
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { Join-Path $env:LOCALAPPDATA 'Android/Sdk' }
$tools = Join-Path $sdk 'build-tools/36.0.0'
$apk = (Resolve-Path -LiteralPath $Current).Path
$prev = (Resolve-Path -LiteralPath $Previous).Path
$oldSize = (Get-Item -LiteralPath $prev).Length
$size = (Get-Item -LiteralPath $apk).Length
$historical = $oldSize -eq 97947166 -and (Get-FileHash -LiteralPath $prev).Hash -eq 'f4b43bcb0bb50fa8b99945ceb46b662e58baccbb402f8f0b2998341d0030fac0'
$v321 = $oldSize -eq 97625478 -and (Get-FileHash -LiteralPath $prev).Hash -eq '266abe45fcf9c847312cebeb5cc8e995f9d0d9f4a6bdebca945ea681e3483a56'
$v330 = $oldSize -eq 97289615 -and (Get-FileHash -LiteralPath $prev).Hash -eq '0f315c3ece31ac72900c4b1cc5462834d37f4fbaa17bd0415fee7277c66673f8'
$v340 = $oldSize -eq 97191311 -and (Get-FileHash -LiteralPath $prev).Hash -eq '95ae0faf41d6546b788ed4d1675715930259ec31bc2ca7894ab0e49c7eacf144'
$v350 = $oldSize -eq 97146321 -and (Get-FileHash -LiteralPath $prev).Hash -eq '3db31a926fe72b179bf82cf5ee2cde5d17e7be293ff86cc152d72561f485ac69'
$v420 = $oldSize -eq 99718671 -and (Get-FileHash -LiteralPath $prev).Hash -eq '0e48de0c2bc389dbe12030ccb993d5337e0b067af5a0b3919a486f4d65780f60'
$v410 = $oldSize -eq 99743247 -and (Get-FileHash -LiteralPath $prev).Hash -eq 'a8d271b6cc7c30a235a493ef6b90719a9606b4aee54e1d67e9746e48d381401a'
$v400 = $oldSize -eq 97261009 -and (Get-FileHash -LiteralPath $prev).Hash -eq 'bbe288311ff6f46933a27f7106d5e8efd4b8ae88703a833678618bf96de93d0c'
if (!$v420 -and !$v410 -and !$v400 -and !$v350 -and !$historical -and !$v340 -and !$v330 -and !$v321 -and ($oldSize -ne 97721886 -or (Get-FileHash -LiteralPath $prev).Hash -ne '8e6a6ad1c031b38657ae6b7f57140ffe32d3325d3fe3a7bbcfef43a2b92ac5b5')) {
    throw 'Gunakan rilis acuan Haula 4.2.0 kode 16.'
}
if ($size -ge 100000000) { throw 'Batas APK adalah kurang dari 100 MB.' }
if (!$v420 -and !$v410 -and !$v400 -and !$v350 -and $size -ge $oldSize) { throw 'APK lebih besar atau sama dengan versi acuan.' }
function Get-HaulaSignerDigest([string]$File) {
    $certificate = & "$tools/apksigner.bat" verify --print-certs $File | Select-String 'certificate SHA-256 digest'
    if ($LASTEXITCODE -ne 0 -or !$certificate) {throw 'Tanda tangan APK tidak dapat diverifikasi.'}
    return $certificate.Line
}
if ((Get-HaulaSignerDigest $apk) -ne (Get-HaulaSignerDigest $prev)) {throw 'Sertifikat berubah.'}
& "$tools/zipalign.exe" -c -P 16 4 $apk
if ($LASTEXITCODE -ne 0) {throw 'Penyelarasan APK gagal.'}
$pkg = (& "$tools/aapt.exe" dump badging $apk)[0]
$expectedVersion = if ($v420) { "versionCode='17' versionName='4.3.0'" } elseif ($v410) { "versionCode='16' versionName='4.2.0'" } elseif ($v400) { "versionCode='15' versionName='4.1.0'" } elseif ($v350) { "versionCode='14' versionName='4.0.0'" } elseif ($v340) { "versionCode='13' versionName='3.5.0'" } elseif ($v330) { "versionCode='12' versionName='3.4.0'" } elseif ($v321) { "versionCode='11' versionName='3.3.0'" } elseif ($historical) { "versionCode='9' versionName='3.2.0'" } else { "versionCode='10' versionName='3.2.1'" }
if (!$pkg.Contains("name='id.haula.trail' $expectedVersion")) {throw $pkg}
$pers = & "$tools/aapt.exe" dump permissions $apk
$oldPerm = & "$tools/aapt.exe" dump permissions $prev
if ($LASTEXITCODE -ne 0 -or ($pers -match 'android.permission.INTERNET') -or (Compare-Object $pers $oldPerm)) {throw "Permission difference"}
$zip=[IO.Compression.ZipFile]::OpenRead($apk)
$before=[IO.Compression.ZipFile]::OpenRead($prev)
function Get-HaulaAssetDigest([IO.Compression.ZipArchiveEntry]$Entry) {
  $s=$Entry.Open()
  try { [Convert]::ToHexString([System.Security.Cryptography.SHA256]::HashData($s)) } finally { $s.Dispose() }
}
try {
 $previousAssets = @{
    'assets/indonesia.map' = '0d03cbe4eea427066be34f6f78f570f2db05557ee9cd9bf38dce0df8ba2ec037'
    'assets/terrain.bin' = '53fa5ef832ba6ba4d4416df3443eb45cb504869117190423894d2f07353837dd'
 }
 if (!$historical) {
    $previousAssets['assets/indonesia.map'] = '51c17c5d8ffad0ac5c3d6127460ed84538adf3ecfd3af92d94ab593c63371ab7'
 }
 if ($v350 -or $v400 -or $v410 -or $v420) {
    $previousAssets['assets/indonesia.map']='688ef862d0bd7052a6cc86edc49e38ea3a7b332fb749e24f90f76166cd193c9f'
    $corridor=$zip.GetEntry('assets/corridors.bin')
    if (!$corridor -or $corridor.CompressedLength -ne $corridor.Length) {throw 'Missing or compressed corridors'}
 }
 if ($v420 -or $v410) {
    & node scripts/catalog.mjs app/src/main/assets app/build/generated/haulaCatalogue/assets check
    if ($LASTEXITCODE -ne 0) {throw 'Catalog round trip failed'}
 }
 $verified=0
 foreach ($entry in $before.Entries | Where-Object {$_.FullName -like 'assets/*' -and $_.Length -gt 0}) {
   $n=$entry.FullName
   $now=$zip.GetEntry($n)
   if(!$now){throw "Missing $n"}
   if ($n -like 'assets/dexopt/*') {if(!$now.Length){throw 'Missing profile'};continue}
   $hash=Get-HaulaAssetDigest $now
   if ($n -in 'assets/indonesia.map','assets/terrain.bin') {
     if((Get-HaulaAssetDigest $entry) -ne $previousAssets[$n]){throw "Unexpected reference $n"}
     if($now.CompressedLength -ne $now.Length){throw 'Asset is not seekable'}
     $expected = if ($v340 -or $v350 -or $v400 -or $v410 -or $v420) {
        ((Get-Content scripts/trail.sha256 | Where-Object {$_.EndsWith("  "+$now.Name)}) -split '  ')[0]
     } elseif ($n -eq 'assets/indonesia.map') { '51c17c5d8ffad0ac5c3d6127460ed84538adf3ecfd3af92d94ab593c63371ab7' } else { $previousAssets[$n] }
     if (!$expected -or $hash -ne $expected){throw $n}
     "$n $($now.Length) OK"
   } elseif ($v420 -and $n -eq 'assets/overview.dat') {
        $base = (Get-FileHash -LiteralPath ("app/src/main/"+$n)).Hash
        $new = (Get-FileHash -LiteralPath ("app/build/generated/haulaCatalogue/"+$n)).Hash
        if ((Get-HaulaAssetDigest $entry) -ne $base -or $hash -ne $new) {throw "Overview mismatch"}
        "$n $($entry.CompressedLength) -> $($now.CompressedLength) compressed bytes. Decoded polygons identical."
   } elseif ($v410 -and $n -in 'assets/peaks.tsv','assets/spots.tsv') {
        $base = (Get-FileHash -LiteralPath ("app/src/main/"+$n)).Hash
        $new = (Get-FileHash -LiteralPath ("app/build/generated/haulaCatalogue/"+$n)).Hash
        if ((Get-HaulaAssetDigest $entry) -ne $base -or $hash -ne $new) {throw "Catalog mismatch $n"}
        "$n $($entry.CompressedLength) -> $($now.CompressedLength) compressed bytes. Decoded TSV identical."
    } elseif ((Get-HaulaAssetDigest $entry) -ne $hash){throw "Asset changed $n"}
   $verified++
 }
 $count = if ($v420 -or $v410) { 168 } elseif ($v350 -or $v400) { 167 } else { 166 }
 if ($verified -ne $count) {throw 'Incomplete baseline asset set'}
 $extra = if ($v400) { 'assets/earth.bin' } elseif ($v340) { 'assets/corridors.bin' } else { '' }
 if ($v400) {
    $atlas=$zip.GetEntry($extra)
    $expected=((Get-Content scripts/trail.sha256 | Where-Object { $_.EndsWith("  earth.bin") }) -split '  ')[0]
    if (!$atlas -or $atlas.Length -ne $atlas.CompressedLength -or (Get-HaulaAssetDigest $atlas) -ne $expected) {throw 'Unverified Earth atlas'}
    "Verified Earth atlas $($atlas.Length) bytes"
 }
 if ($v340) {
    $corridor=$zip.GetEntry($extra)
    $expected=((Get-Content scripts/trail.sha256 | Where-Object { $_.EndsWith("  corridors.bin") }) -split '  ')[0]
    if (!$corridor -or $corridor.CompressedLength -ne $corridor.Length -or (Get-HaulaAssetDigest $corridor) -ne $expected) {throw 'Missing or mismatched corridors'}
    "New terrain corridors $($corridor.Length) bytes, verified"
 }
 if ($zip.Entries | Where-Object { $_.FullName -like 'assets/*' -and $_.FullName -ne $extra -and $_.Length -and !$before.GetEntry($_.FullName) }) {
    throw 'Unexpected additional assets'
 }
 $audios=0
 $previousClips = @($before.Entries | Where-Object {$_.FullName -like 'res/*.wav'} | ForEach-Object { Get-HaulaAssetDigest $_ })
 $audioEntries = $zip.Entries | Where-Object {$_.FullName -like 'res/*.wav'}
 foreach ($wav in (Get-ChildItem app/src/main/res/raw/alert*.wav)) {
   $expected=(Get-FileHash -LiteralPath $wav.FullName).Hash
   if (!$v420 -and !$v410 -and !$v400 -and !$v350 -and !$v340 -and !$v330 -and $expected -notin $previousClips){throw 'Different alert audio'}
   if (!$v420 -and !$v410 -and !$v400 -and !$v350 -and !$v340 -and !$v330 -and !$v321 -and !($audioEntries | Where-Object {$_.Length -eq $wav.Length -and (Get-HaulaAssetDigest $_) -eq $expected})) {throw $wav.Name}
   $audios++
 }
 if ($v420 -or $v410 -or $v400 -or $v350 -or $v340 -or $v330 -or $v321) {
   if ($v420 -or $v410 -or $v400 -or $v350 -or $v340 -or $v330) {
     $previousClips = @($before.Entries | Where-Object {$_.FullName -like 'res/*.flac'} | ForEach-Object { Get-HaulaAssetDigest $_ })
     $flac = @($zip.Entries | Where-Object {$_.FullName -like 'res/*.flac'})
     if ($flac.Count -ne 9 -or ($flac | Where-Object { $_.Length -ne $_.CompressedLength })) {throw 'FLAC layout'}
     if (Compare-Object $previousClips @($flac | ForEach-Object { Get-HaulaAssetDigest $_ })) {throw 'Audio changed'}
   }
   if (@($audioEntries).Count -ne 0 -or $audios -ne 9 -or @($previousClips).Count -ne 9) {throw 'Audio count'}
   & "$env:JAVA_HOME/bin/java.exe" scripts/PackVoice.java app/src/main/res/raw app/build/generated/haulaVoice/res/raw $apk
   if ($LASTEXITCODE -ne 0) {throw 'Audio samples changed'}
 } elseif($audios -ne 9 -or @($audioEntries).Count -ne 9) {throw 'Missing voice'}
 if ($audioEntries | Where-Object { $_.Length -ne $_.CompressedLength }) {throw 'Audio must be seekable'}
 $oldFonts = $before.Entries | Where-Object { $_.FullName -like "res/*.ttf" }
 $fonts = $zip.Entries | Where-Object { $_.FullName -like "res/*.ttf" }
 if (@($oldFonts).Count -ne 1 -or @($fonts).Count -ne 1) {throw 'Bundled font count changed'}
 foreach ($font in $oldFonts) {
    $hash = Get-HaulaAssetDigest $font
    if (!($fonts | Where-Object { (Get-HaulaAssetDigest $_) -eq $hash })) {throw 'Font mismatch'}
 }
 if (($zip.Entries | Group-Object FullName | Where-Object { $_.Count -gt 1 })) { throw 'Duplicate ZIP entry' }
 if ((@($zip.Entries | Where-Object { $_.FullName -like 'assets/*.map' })).Count -ne 1) {throw 'Unexpected extra map'}
 if ($zip.Entries | Where-Object { $_.FullName -match '\.(jks|pass|p12|kdbx|db)$' }) {throw 'Unexpected private files'}
 $dex = @($zip.Entries | Where-Object { $_.FullName -match '^classes\d*\.dex$' })
 $oldDex = @($before.Entries | Where-Object { $_.FullName -match '^classes\d*\.dex$' })
 if (!$dex.Count -or !$oldDex.Count) {throw 'DEX missing'}
 $dexOldBytes = ($oldDex | Measure-Object CompressedLength -Sum).Sum
 $dexBytes = ($dex | Measure-Object CompressedLength -Sum).Sum
 $mapSaving = $before.GetEntry('assets/indonesia.map').Length - $zip.GetEntry('assets/indonesia.map').Length
 if (!$historical -and !$v340 -and ($mapSaving -ne 0 -or (Get-HaulaAssetDigest $before.GetEntry('assets/indonesia.map')) -ne (Get-HaulaAssetDigest $zip.GetEntry('assets/indonesia.map')))) {throw 'National map changed'}
 if ($v340 -and ($mapSaving -le 0 -or ($dexBytes - $dexOldBytes + $corridor.Length) -ge $mapSaving)) {throw 'Map saving must exceed the new data and DEX'}
 if ($historical -and ($mapSaving -le 0 -or ($dexBytes - $dexOldBytes) -ge $mapSaving)) {throw 'Map saving must exceed growth in DEX'}
 if ((Get-HaulaAssetDigest $before.GetEntry('assets/terrain.bin')) -ne (Get-HaulaAssetDigest $zip.GetEntry('assets/terrain.bin'))) {throw 'Terrain changed'}
 "DEX in APK $dexOldBytes -> $dexBytes ($($dexBytes - $dexOldBytes))"
 foreach ($n in 'assets/indonesia.map', 'assets/terrain.bin') {
    $left = $before.GetEntry($n).CompressedLength
    $right = $zip.GetEntry($n).CompressedLength
    "$n $left -> $right ($($right-$left))"
 }
 "Verified $verified assets, $audios voice clips"
}finally{$before.Dispose();$zip.Dispose()}
if((Get-FileHash -LiteralPath $apk).Hash -ne ((Get-Content "$apk.sha256" -First 1) -split ' ')[0]){throw 'Mismatch APK'}
$pkg
"Certificate and permissions match, INTERNET absent"
"Before $oldSize, after $size bytes, delta $([Math]::Round(100*($size/$oldSize-1),3))%"
Get-Content -LiteralPath "$apk.sha256"

if ($MeasureMap) {
    # Use the existing release class files and the exact version of Kotlin used in this project.
    $classes = 'app/build/tmp/kotlin-classes/release'
    if (!(Test-Path -LiteralPath "$classes/id/haula/trail/MapPages.class")) {throw 'Jalankan assembleRelease sebelum mengukur pembaca peta.'}
    $cache = if ($env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME } else { Join-Path $env:USERPROFILE '.gradle' }
    $lib = Get-ChildItem -LiteralPath "$cache/caches/modules-2/files-2.1/org.jetbrains.kotlin/kotlin-stdlib/2.2.21" -Recurse -File -Filter 'kotlin-stdlib-2.2.21.jar' | Select-Object -First 1
    if (!$lib) {throw 'Kotlin 2.2.21 tidak ditemukan di cache lokal.'}
    $classpath = $classes + [IO.Path]::PathSeparator + $lib.FullName
    & java -Xmx768m -cp $classpath 'scripts/BenchMap.java' $prev $apk
    if ($LASTEXITCODE -ne 0) {throw 'Pembacaan kedua peta tidak cocok atau pengukuran gagal.'}
}
