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
New-Item -ItemType Directory -Force -Path $keys,$target | Out-Null
if (-not $SkipBuild) {
    & .\gradlew.bat :app:assembleRelease :app:testDebugUnitTest
    if ($LASTEXITCODE -ne 0) {throw 'Build Android gagal'}
}
if (-not (Test-Path $inputApk)) {throw 'APK release belum dibuat'}
$zip = [IO.Compression.ZipFile]::OpenRead((Resolve-Path $inputApk).Path)
try {
    foreach ($asset in 'indonesia.map','peaks.tsv','spots.tsv','terrain.bin','overview.dat') {
        $entry = $zip.GetEntry("assets/$asset")
        if (-not $entry -or $entry.Length -lt 1000) {throw "Aset tidak lengkap: $asset"}
        if ($asset -in 'indonesia.map','terrain.bin' -and $entry.Length -ne $entry.CompressedLength) {throw "Aset terkompresi: $asset"}
        if ($asset -eq 'indonesia.map' -and $entry.Length -ne 1852193034) {throw 'Bukan peta nasional versi yang diperiksa'}
    }
} finally { $zip.Dispose() }
if (-not (Test-Path $keystore)) {
    if (-not (Test-Path $password)) {
        $bytes = [byte[]]::new(32)
        [Security.Cryptography.RandomNumberGenerator]::Fill($bytes)
        [IO.File]::WriteAllText($password,[Convert]::ToBase64String($bytes))
    }
    & $keytool -genkeypair -alias haula -keystore $keystore -storetype PKCS12 -keyalg RSA -keysize 3072 -validity 12000 -dname 'CN=Haula Personal, O=Haula, C=ID' -storepass:file $password -keypass:file $password
    if ($LASTEXITCODE -ne 0) {throw 'Pembuatan kunci gagal'}
}
& $signer sign --ks $keystore --ks-key-alias haula --ks-pass "file:$password" --v4-signing-enabled false --out $apk $inputApk
if ($LASTEXITCODE -ne 0) {throw 'Penandatanganan gagal'}
& $signer verify --verbose $apk
if ($LASTEXITCODE -ne 0) {throw 'Verifikasi tanda tangan gagal'}
& (Join-Path $tools 'zipalign.exe') -c -P 16 4 $apk
if ($LASTEXITCODE -ne 0) {throw 'Alignment APK tidak valid'}
$permissions = & (Join-Path $tools 'aapt.exe') dump permissions $apk
if ($LASTEXITCODE -ne 0 -or $permissions -match "android.permission.INTERNET") {throw 'Manifest offline gagal diperiksa'}
$permissions
$sum = Get-FileHash -LiteralPath $apk -Algorithm SHA256
"$($sum.Hash.ToLower())  Haula.apk" | Set-Content -Encoding utf8NoBOM (Join-Path $target 'Haula.apk.sha256')
Get-Item -LiteralPath $apk | Format-Table FullName,Length
$sum.Hash
