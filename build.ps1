param(
    [string]$JavaHome=$env:JAVA_HOME,
    [string]$AndroidHome=$env:ANDROID_HOME,
    [string]$Destination=(Join-Path $PSScriptRoot "build\MedalBook.apk"),
    [string]$SigningDir=(Join-Path $PSScriptRoot "keys")
)
$ErrorActionPreference = "Stop"
function Invoke-BuildStep([string]$Program, [string[]]$Arguments) {
    & $Program @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Build failed for $Program (exit $LASTEXITCODE)" }
}
if (!$JavaHome) { $JavaHome = Join-Path $env:USERPROFILE ".androidtool\jdk\jdk-17.0.20.1+1" }
if (!$AndroidHome) { $AndroidHome = Join-Path $env:USERPROFILE ".androidtool\sdk" }
$bin = Join-Path $JavaHome 'bin'
$tools = (Get-ChildItem -Directory -LiteralPath "$AndroidHome\build-tools" | Where-Object Name -Match '^\d+\.\d+\.\d+$' | Sort-Object { [version]$_.Name } -Descending | Select-Object -First 1).FullName
$api = (Get-ChildItem -Directory -LiteralPath "$AndroidHome\platforms" | Where-Object Name -Match '^android-\d+$' | Sort-Object { [int]($_.Name.Substring(8)) } -Descending | Select-Object -First 1).FullName
$jar = Join-Path $api 'android.jar'
$stage = 'build\' + [guid]::NewGuid().ToString('N')
$Destination = [IO.Path]::GetFullPath($Destination)
$SigningDir = [IO.Path]::GetFullPath($SigningDir)
Push-Location -LiteralPath $PSScriptRoot
try {
New-Item -ItemType Directory -Force -Path "$stage\classes","$stage\dex",$SigningDir,(Split-Path -Parent $Destination) | Out-Null
Copy-Item -LiteralPath $jar -Destination "$stage\android.jar"
New-Item -ItemType Directory -Path "$stage\notices" | Out-Null
Copy-Item -LiteralPath 'LICENSE' -Destination "$stage\notices\ze-license.txt"
Copy-Item -LiteralPath 'THIRD_PARTY_NOTICES.md' -Destination "$stage\notices\components.txt"
Invoke-BuildStep "$tools\aapt2.exe" @("compile","--dir","res","-o","$stage\compiled.zip")
Invoke-BuildStep "$tools\aapt2.exe" @("link","-o","$stage\unsigned.apk","--manifest","AndroidManifest.xml","-I","$stage\android.jar","-A","assets","-A","$stage\notices","$stage\compiled.zip")
$sources = (Get-ChildItem -Path "$PSScriptRoot\src" -Recurse -Filter *.java).FullName
Invoke-BuildStep "$bin\javac.exe" (@("-J-Duser.language=en","-encoding","UTF-8","-source","8","-target","8","-bootclasspath","$tools\core-lambda-stubs.jar;$jar","-cp","libs\ort.jar","-d","$stage\classes") + $sources)
Invoke-BuildStep "$bin\jar.exe" @("cf","$stage\app.jar","-C","$stage\classes",".")
Invoke-BuildStep "$bin\java.exe" @("-cp","$tools\lib\d8.jar","com.android.tools.r8.D8","--release","--min-api","26","--lib",$jar,"--output","$stage\dex","$stage\app.jar","libs\ort.jar")
Invoke-BuildStep "$bin\jar.exe" @("uf","$stage\unsigned.apk","-C","$stage\dex","classes.dex","-C","libs","lib")
Invoke-BuildStep "$tools\zipalign.exe" @("-f","-p","4","$stage\unsigned.apk","$stage\aligned.apk")
$secret = Join-Path $SigningDir 'password.txt'
$key = Join-Path $SigningDir 'medalbook.p12'
if (!(Test-Path -LiteralPath $key)) {
    if (Test-Path -LiteralPath $secret) {throw 'Signing key missing. Restore your signing key before rebuilding.'}
    $bytes = New-Object byte[] 30
    $provider = [Security.Cryptography.RandomNumberGenerator]::Create()
    $provider.GetBytes($bytes)
    $provider.Dispose()
    [IO.File]::WriteAllText($secret,[Convert]::ToBase64String($bytes),[Text.Encoding]::ASCII)
    Invoke-BuildStep "$bin\keytool.exe" @("-genkeypair","-alias","medal","-storetype","PKCS12","-keystore",$key,"-storepass:file",$secret,"-keypass:file",$secret,"-keyalg","RSA","-keysize","3072","-validity","14000","-dname","CN=MedalBook Local")
}
Invoke-BuildStep "$bin\java.exe" @("-jar","$tools\lib\apksigner.jar","sign","--ks",$key,"--ks-key-alias","medal","--ks-pass","file:$secret","--v4-signing-enabled","false","--out",$Destination,"$stage\aligned.apk")
Invoke-BuildStep "$bin\java.exe" @("-jar","$tools\lib\apksigner.jar","verify","--verbose","--print-certs",$Destination)
Copy-Item -LiteralPath $Destination -Destination "$stage\signed.apk"
Invoke-BuildStep "$tools\zipalign.exe" @("-c","-p","4","$stage\signed.apk")
Get-FileHash -LiteralPath $Destination | Format-List
} finally {Pop-Location}
