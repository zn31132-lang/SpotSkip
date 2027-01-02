#Requires -Version 7.2
$ErrorActionPreference = 'Stop'
$classes = Join-Path $PSScriptRoot 'out\tests'
New-Item -ItemType Directory -Path $classes -Force | Out-Null
javac -encoding UTF-8 --release 8 -d $classes "$PSScriptRoot\src\Detect.java" "$PSScriptRoot\tests\DetectTest.java" "$PSScriptRoot\src\RetryDelay.java" "$PSScriptRoot\tests\RetryDelayTest.java"
if ($LASTEXITCODE -ne 0) { throw 'Could not compile tests.' }
java -cp $classes local.spotskip.DetectTest
if ($LASTEXITCODE -ne 0) { throw 'Detection tests failed.' }
java -cp $classes local.spotskip.RetryDelayTest
if ($LASTEXITCODE -ne 0) { throw 'Retry tests failed.' }
