#Requires -Version 7.2
# Windows, JDK 17, Android SDK Platform 35 and Build Tools 35.0.0.
$ErrorActionPreference = 'Stop'
if (!$IsWindows -or !$env:ANDROID_HOME) { throw 'Set ANDROID_HOME in PowerShell 7 on Windows.' }
$tools = Join-Path $env:ANDROID_HOME 'build-tools\35.0.0'
$platform = Join-Path $env:ANDROID_HOME 'platforms\android-35\android.jar'
$csc = "$env:windir\Microsoft.NET\Framework64\v4.0.30319\csc.exe"
foreach ($tool in @($platform, "$tools\aapt2.exe", "$tools\d8.bat", "$tools\apksigner.bat", "$tools\zipalign.exe", $csc)) {
    if (!(Test-Path -LiteralPath $tool)) { throw "Missing $tool" }
}
function Assert-ToolExit {
    if ($LASTEXITCODE -ne 0) { throw "Build command exited with $LASTEXITCODE" }
}
function Get-PinnedLibrary($item, $build) {
    $name = $item.name
    $ext = [IO.Path]::GetExtension($item.url)
    $file = Join-Path $PSScriptRoot ".cache\$name-$($item.sha256)$ext"
    if (!(Test-Path -LiteralPath $file)) {
        Write-Host "Downloading $name"
        Invoke-WebRequest -Uri $item.url -OutFile $file -MaximumRetryCount 2
    }
    if ((Get-FileHash $file -Algorithm SHA256).Hash -ne $item.sha256) {
        throw "Checksum mismatch. Inspect the download and dependency lock before retrying: $file"
    }
    $jar = "$build\libs\$name.jar"
    if ($ext -eq '.jar') { Copy-Item $file $jar; return }
    $archive = [IO.Compression.ZipFile]::OpenRead($file)
    try {
        [IO.Compression.ZipFileExtensions]::ExtractToFile($archive.GetEntry('classes.jar'), $jar)
        foreach ($entry in $archive.Entries) {
            if ($entry.FullName -match '^jni/arm64-v8a/([A-Za-z0-9_.-]+\.so)$') {
                [IO.Compression.ZipFileExtensions]::ExtractToFile($entry, "$build\lib\arm64-v8a\$($Matches[1])")
            }
        }
    } finally { $archive.Dispose() }
}

& "$PSScriptRoot\test.ps1"
$build = Join-Path $env:TEMP ("SpotSkip-build-" + [Guid]::NewGuid().ToString('N'))
$keys = Join-Path $env:USERPROFILE '.android\spotskip-community'
$store = Join-Path $keys 'local.p12'
$secret = Join-Path $keys 'local.dat'
$previous = $env:SPOTSKIP_PASS
Push-Location -LiteralPath $PSScriptRoot
try {
    New-Item -ItemType Directory -Force -Path '.cache', 'out', $keys, "$build\libs", "$build\gen",
        "$build\classes", "$build\dex", "$build\lib\arm64-v8a" | Out-Null
    foreach ($item in (Get-Content dependencies.json -Raw | ConvertFrom-Json)) {
        Get-PinnedLibrary $item $build
    }
    & "$tools\aapt2.exe" compile --dir res -o "$build\res.zip"
    Assert-ToolExit
    & "$tools\aapt2.exe" link -o "$build\base.apk" -I $platform --manifest AndroidManifest.xml --java "$build\gen" "$build\res.zip"
    Assert-ToolExit
    $files = (Get-ChildItem src,"$build\gen" -Recurse -Filter '*.java').FullName
    javac "-J-Dfile.encoding=UTF-8" -encoding UTF-8 --release 8 -classpath "$platform;$build\libs\*" -d "$build\classes" $files
    Assert-ToolExit
    jar cf "$build\all.jar" -C "$build\classes" .
    Assert-ToolExit
    $jars = (Get-ChildItem "$build\libs" -Filter '*.jar').FullName
    & "$tools\d8.bat" --lib $platform --min-api 31 --output "$build\dex" "$build\all.jar" $jars
    Assert-ToolExit
    jar uf "$build\base.apk" -C "$build\dex" . -C $build lib
    Assert-ToolExit
    & "$tools\zipalign.exe" -f 4 "$build\base.apk" "$build\aligned.apk"
    Assert-ToolExit

    # Use a per-user signing key, outside the source tree. Protect its password with Windows DPAPI.
    if (!(Test-Path $secret) -and !(Test-Path $store)) {
        $random = [Security.Cryptography.RandomNumberGenerator]::GetBytes(32)
        ConvertTo-SecureString ([Convert]::ToBase64String($random)) -AsPlainText -Force |
            ConvertFrom-SecureString | Set-Content $secret
    }
    $env:SPOTSKIP_PASS = [Net.NetworkCredential]::new('local', (Get-Content $secret | ConvertTo-SecureString)).Password
    if (!(Test-Path $store)) {
        keytool -genkeypair -keystore $store -storepass:env SPOTSKIP_PASS -alias local -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=SpotSkip local build'
        Assert-ToolExit
    }
    & "$tools\apksigner.bat" sign --ks $store --ks-pass env:SPOTSKIP_PASS --out "$build\SpotSkip.apk" "$build\aligned.apk"
    Assert-ToolExit
    & "$tools\apksigner.bat" verify --print-certs "$build\SpotSkip.apk"
    Assert-ToolExit
    $digest = (Get-FileHash "$build\SpotSkip.apk" -Algorithm SHA256).Hash.ToLowerInvariant()
    (Get-Content Restore.cs -Raw).Replace('__BUILD_APK_SHA256__', $digest) | Set-Content "$build\Restore.cs" -Encoding utf8
    & $csc /nologo /codepage:65001 /target:winexe /optimize+ /r:System.Windows.Forms.dll "/out:$build\Restore.exe" "$build\Restore.cs"
    Assert-ToolExit
    Copy-Item "$build\SpotSkip.apk","$build\Restore.exe" -Destination out -Force
    Write-Host "Built out\SpotSkip.apk and out\Restore.exe. APK SHA-256 $digest"
} finally {
    $env:SPOTSKIP_PASS = $previous
    Pop-Location
    if ((Split-Path $build -Parent) -eq [IO.Path]::GetFullPath($env:TEMP).TrimEnd('\') -and
        (Split-Path $build -Leaf) -match '^SpotSkip-build-[a-f0-9]{32}$' -and (Test-Path -LiteralPath $build)) {
        Remove-Item -LiteralPath $build -Recurse -Force
    }
}
