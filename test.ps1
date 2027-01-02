#Requires -Version 7.2
$ErrorActionPreference = 'Stop'
$classes = Join-Path $PSScriptRoot 'out\tests'
New-Item -ItemType Directory -Path $classes -Force | Out-Null
$sources = foreach ($name in @('Detect', 'RetryDelay', 'LocalRoute', 'Release')) {
    "$PSScriptRoot\src\$name.java"
    "$PSScriptRoot\tests\${name}Test.java"
}
javac -encoding UTF-8 --release 8 -d $classes $sources
if ($LASTEXITCODE -ne 0) { throw 'Could not compile tests.' }
java -cp $classes local.spotskip.DetectTest
if ($LASTEXITCODE -ne 0) { throw 'Detection tests failed.' }
java -cp $classes local.spotskip.RetryDelayTest
if ($LASTEXITCODE -ne 0) { throw 'Retry tests failed.' }
java -cp $classes local.spotskip.LocalRouteTest
if ($LASTEXITCODE -ne 0) { throw 'Local routing tests failed.' }
java -cp $classes local.spotskip.ReleaseTest
if ($LASTEXITCODE -ne 0) { throw 'Release tests failed.' }
