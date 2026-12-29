# Compare two local, signed installers read-only. PowerShell 7 and Android build tools 36.
param(
    [string]$Previous = '.local/previous/Haula-3.3.0-code11.apk',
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
if (!$historical -and !$v330 -and !$v321 -and ($oldSize -ne 97721886 -or (Get-FileHash -LiteralPath $prev).Hash -ne '8e6a6ad1c031b38657ae6b7f57140ffe32d3325d3fe3a7bbcfef43a2b92ac5b5')) {
    throw 'Gunakan rilis acuan Haula 3.3.0 kode 11.'
}
if ($size -ge $oldSize) { throw 'APK lebih besar atau sama dengan versi acuan.' }
function Get-HaulaSignerDigest([string]$File) {
    $certificate = & "$tools/apksigner.bat" verify --print-certs $File | Select-String 'certificate SHA-256 digest'
    if ($LASTEXITCODE -ne 0 -or !$certificate) {throw 'Tanda tangan APK tidak dapat diverifikasi.'}
    return $certificate.Line
}
if ((Get-HaulaSignerDigest $apk) -ne (Get-HaulaSignerDigest $prev)) {throw 'Sertifikat berubah.'}
& "$tools/zipalign.exe" -c -P 16 4 $apk
if ($LASTEXITCODE -ne 0) {throw 'Penyelarasan APK gagal.'}
$pkg = (& "$tools/aapt.exe" dump badging $apk)[0]
$expectedVersion = if ($v330) { "versionCode='12' versionName='3.4.0'" } elseif ($v321) { "versionCode='11' versionName='3.3.0'" } elseif ($historical) { "versionCode='9' versionName='3.2.0'" } else { "versionCode='10' versionName='3.2.1'" }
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
     $line=Get-Content scripts/trail.sha256|Where-Object {$_.EndsWith($now.Name)}
     if(!$line -or $hash -ne $line.Split(' ')[0]){throw $n}
     "$n $($now.Length) OK"
   } elseif ((Get-HaulaAssetDigest $entry) -ne $hash){throw "Asset changed $n"}
   $verified++
 }
 if ($verified -ne 166) {throw 'Incomplete baseline asset set'}
 if ($zip.Entries | Where-Object { $_.FullName -like 'assets/*' -and $_.Length -and !$before.GetEntry($_.FullName) }) {
    throw 'Unexpected additional assets'
 }
 $audios=0
 $previousClips = @($before.Entries | Where-Object {$_.FullName -like 'res/*.wav'} | ForEach-Object { Get-HaulaAssetDigest $_ })
 $audioEntries = $zip.Entries | Where-Object {$_.FullName -like 'res/*.wav'}
 foreach ($wav in (Get-ChildItem app/src/main/res/raw/alert*.wav)) {
   $expected=(Get-FileHash -LiteralPath $wav.FullName).Hash
   if (!$v330 -and $expected -notin $previousClips){throw 'Different alert audio'}
   if (!$v330 -and !$v321 -and !($audioEntries | Where-Object {$_.Length -eq $wav.Length -and (Get-HaulaAssetDigest $_) -eq $expected})) {throw $wav.Name}
   $audios++
 }
 if ($v330 -or $v321) {
   if ($v330) {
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
 if (!$historical -and ($mapSaving -ne 0 -or (Get-HaulaAssetDigest $before.GetEntry('assets/indonesia.map')) -ne (Get-HaulaAssetDigest $zip.GetEntry('assets/indonesia.map')))) {throw 'National map changed'}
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
"Before $oldSize, after $size bytes, lower by $([Math]::Round(100*(1-$size/$oldSize),3))%"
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
