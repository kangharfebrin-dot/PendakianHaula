param([switch]$SkipBuild)
# Execute in PowerShell 7. Signing material stays outside the deliverable directory.
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot -Parent)
if (-not $env:ANDROID_HOME) { $env:ANDROID_HOME = Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
$tools = Join-Path $env:ANDROID_HOME 'build-tools\36.0.0'
$signer = Join-Path $tools 'apksigner.bat'
$keytool = Join-Path $env:JAVA_HOME 'bin\keytool.exe'
$keys = Join-Path $PWD '.local\keys'
$target = Join-Path $PWD 'out'
$keystore = Join-Path $keys 'haula.jks'
$password = Join-Path $keys 'haula.pass'
$inputApk = 'app\build\outputs\apk\release\app-release-unsigned.apk'
$apk = Join-Path $target 'Haula.apk'
$staged = Join-Path $target 'Haula.staging.apk'
$maxBytes = 100000000
$expected = @{}
foreach ($line in (Get-Content -LiteralPath 'scripts/trail.sha256')) {
    $digest,$name = $line -split '  ',2
    $expected[$name] = $digest
}
New-Item -ItemType Directory -Force -Path $keys,$target | Out-Null
if (-not $SkipBuild) {
    & .\gradlew.bat --offline -PfullMapTest=true -PhostUi=true :app:assembleRelease :app:testDebugUnitTest :app:lintDebug
    if ($LASTEXITCODE -ne 0) {throw 'Build Android gagal'}
}
if (-not (Test-Path $inputApk)) {throw 'APK release belum dibuat'}
& node scripts/catalog.mjs app/src/main/assets app/build/generated/haulaCatalogue/assets check
if ($LASTEXITCODE -ne 0) {throw 'Katalog tidak dapat dipulihkan secara utuh'}
foreach ($name in 'peaks.tsv','spots.tsv','overview.dat') {
    $expected[$name] = (Get-FileHash -LiteralPath ("app/build/generated/haulaCatalogue/assets/"+$name)).Hash
}
$zip = [IO.Compression.ZipFile]::OpenRead((Resolve-Path $inputApk).Path)
try {
    foreach ($asset in 'indonesia.map','peaks.tsv','spots.tsv','terrain.bin','corridors.bin','overview.dat','earth.bin') {
        $entry = $zip.GetEntry("assets/$asset")
        if (-not $entry -or $entry.Length -lt 1000) {throw "Aset tidak lengkap: $asset"}
        if ($asset -in 'indonesia.map','terrain.bin','corridors.bin','earth.bin' -and $entry.Length -ne $entry.CompressedLength) {throw "Aset terkompresi: $asset"}
        if ($expected.ContainsKey($asset)) {
            $stream = $entry.Open()
            try { $digest = [Convert]::ToHexString([Security.Cryptography.SHA256]::HashData($stream)) }
            finally { $stream.Dispose() }
            if ($digest -ne $expected[$asset]) {throw "Aset nasional tidak cocok: $asset"}
        }
    }
} finally { $zip.Dispose() }
# Never generate a different identity over a user's existing installation.
if ((Test-Path -LiteralPath $apk) -and
    (!(Test-Path -LiteralPath $keystore -PathType Leaf) -or !(Test-Path -LiteralPath $password -PathType Leaf))) {
    throw 'Rilis lama ada. Pulihkan kedua berkas kunci asli agar Haula tetap dapat diperbarui.'
}
if (-not (Test-Path $keystore)) {
    if (-not (Test-Path $password)) {
        $bytes = [byte[]]::new(32)
        [Security.Cryptography.RandomNumberGenerator]::Fill($bytes)
        [IO.File]::WriteAllText($password,[Convert]::ToBase64String($bytes))
    }
    & $keytool -genkeypair -alias haula -keystore $keystore -storetype PKCS12 -keyalg RSA -keysize 3072 -validity 12000 -dname 'CN=Haula Personal, O=Haula, C=ID' -storepass:file $password -keypass:file $password
    if ($LASTEXITCODE -ne 0) {throw 'Pembuatan kunci gagal'}
}
# Recompress only deflated entries using the already installed SDK. The map,
# elevation and seekable audio must remain uncompressed and page-aligned.
$packed = Join-Path $PWD 'app\build\haula-aligned-unsigned.apk'
$align = Join-Path $tools 'zipalign.exe'
& $align -f -P 16 -z 4 $inputApk $packed
if ($LASTEXITCODE -ne 0) {throw 'Optimasi APK gagal'}
& $align -c -P 16 4 $packed
if ($LASTEXITCODE -ne 0) {throw 'Penyelarasan pustaka APK gagal'}
$original = [IO.Compression.ZipFile]::OpenRead((Resolve-Path $inputApk).Path)
$after = [IO.Compression.ZipFile]::OpenRead((Resolve-Path $packed).Path)
function Get-HaulaPackedHash([IO.Compression.ZipArchiveEntry]$Entry) {
    $inputStream = $Entry.Open()
    try { [Convert]::ToHexString([Security.Cryptography.SHA256]::HashData($inputStream)) }
    finally { $inputStream.Dispose() }
}
try {
    if ($original.Entries.Count -ne $after.Entries.Count) {throw 'Jumlah isi APK berubah'}
    foreach ($entry in $original.Entries) {
        $other = $after.GetEntry($entry.FullName)
        if (!$other -or $entry.Length -ne $other.Length -or
            ($entry.Length -eq $entry.CompressedLength -and $other.Length -ne $other.CompressedLength) -or
            (Get-HaulaPackedHash $entry) -ne (Get-HaulaPackedHash $other)) {
            throw "Isi APK berubah setelah kompresi $($entry.FullName)"
        }
    }
} finally { $after.Dispose(); $original.Dispose() }
& $signer sign --ks $keystore --ks-key-alias haula --ks-pass "file:$password" --v4-signing-enabled false --out $staged $packed
if ($LASTEXITCODE -ne 0) {throw 'Penandatanganan gagal'}
& $signer verify --verbose $staged
if ($LASTEXITCODE -ne 0) {throw 'Verifikasi tanda tangan gagal'}
& (Join-Path $tools 'zipalign.exe') -c -P 16 4 $staged
if ($LASTEXITCODE -ne 0) {throw 'Alignment APK tidak valid'}
$pkg = & (Join-Path $tools 'aapt.exe') dump badging $staged | Select-Object -First 1
if ($pkg -notmatch "name='id\.haula\.trail' versionCode='17' versionName='4\.3\.0'") {
    throw 'Identitas paket atau versi APK tidak sesuai dengan rilis Haula 4.3.0'
}
$permissions = & (Join-Path $tools 'aapt.exe') dump permissions $staged
if ($LASTEXITCODE -ne 0 -or $permissions -match "android.permission.INTERNET") {throw 'Manifest offline gagal diperiksa'}
$permissions
if ((Get-Item -LiteralPath $staged).Length -ge $maxBytes) {
    throw 'APK harus di bawah 100 MB (100.000.000 byte). APK sebelumnya tetap tersedia.'
}
if (Test-Path -LiteralPath $apk) {
    function Get-HaulaUpdateCertificate([string]$File) {
        $cert = & $signer verify --print-certs $File | Select-String 'certificate SHA-256 digest'
        if ($LASTEXITCODE -ne 0 -or !$cert) { throw 'Verifikasi sertifikat pembaruan gagal.' }
        return ($cert.Line -join "`n")
    }
    if ((Get-HaulaUpdateCertificate $apk) -ne (Get-HaulaUpdateCertificate $staged)) {
        throw 'Sertifikat berbeda. APK sebelumnya dipertahankan.'
    }
}
& "$env:JAVA_HOME/bin/java.exe" scripts/PackVoice.java app/src/main/res/raw app/build/generated/haulaVoice/res/raw $staged
if ($LASTEXITCODE -ne 0) {throw 'Verifikasi audio offline gagal'}
$sum = Get-FileHash -LiteralPath $staged -Algorithm SHA256
[IO.File]::Move($staged,$apk,$true)
"$($sum.Hash.ToLower())  Haula.apk" | Set-Content -Encoding utf8NoBOM (Join-Path $target 'Haula.apk.sha256')
Get-Item -LiteralPath $apk | Format-Table FullName,Length
$sum.Hash
