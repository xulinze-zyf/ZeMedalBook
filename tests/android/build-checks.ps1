# Build an isolated test-only package. Never use the application signing key here.
$ErrorActionPreference='Stop'
$root=(Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '../..')).Path
$stage=Join-Path $root ('build/device-checks-'+[guid]::NewGuid().ToString('N'))
$testKeys=Join-Path $root 'build/device-checks-signing'
$output=Join-Path $root 'build/ZeMedalBook-DeviceChecks.apk'
New-Item -ItemType Directory -Path $stage | Out-Null
foreach ($source in 'src','assets','res','libs','build.ps1','LICENSE','THIRD_PARTY_NOTICES.md') {
    Copy-Item -LiteralPath (Join-Path $root $source) -Destination $stage -Recurse
}
Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'AndroidManifest.xml') -Destination $stage
Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'DeviceChecks.java') -Destination (Join-Path $stage 'src/cn/local/medalbook')
Copy-Item -LiteralPath (Join-Path $PSScriptRoot '../FieldRegressionChecks.java') -Destination (Join-Path $stage 'src/cn/local/medalbook')
& "$stage/build.ps1" -SigningDir $testKeys -Destination $output
