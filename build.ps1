# Builds fit3-sender.apk without Gradle. Needs JAVA_HOME (JDK 17+) and ANDROID_HOME
# (with a platform and build-tools installed).
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

if (-not $env:JAVA_HOME -or -not $env:ANDROID_HOME) { throw 'Set JAVA_HOME and ANDROID_HOME first.' }
$tools = (Get-ChildItem "$env:ANDROID_HOME\build-tools" | Sort-Object { [version]$_.Name } | Select-Object -Last 1).FullName
$jar = (Get-ChildItem "$env:ANDROID_HOME\platforms\*\android.jar" | Sort-Object LastWriteTime | Select-Object -Last 1).FullName
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"

function Invoke-Tool($exe) {
    & $exe @args
    if ($LASTEXITCODE -ne 0) { throw "$exe failed" }
}

if (Test-Path build) { Remove-Item build -Recurse -Force }
New-Item -ItemType Directory build\classes, build\dex | Out-Null

Invoke-Tool "$tools\aapt2.exe" link -I $jar --manifest AndroidManifest.xml --min-sdk-version 29 --target-sdk-version 34 -o build\unaligned.apk
$sources = @((Get-ChildItem src -Recurse -Filter *.java).FullName)
Invoke-Tool javac --release 8 -encoding UTF-8 -classpath $jar -d build\classes @sources
$classes = @((Get-ChildItem build\classes -Recurse -Filter *.class).FullName)
Invoke-Tool "$tools\d8.bat" --lib $jar --min-api 29 --output build\dex @classes
Invoke-Tool jar uf build\unaligned.apk -C build\dex classes.dex
Invoke-Tool "$tools\zipalign.exe" -f 4 build\unaligned.apk build\aligned.apk

# A local debug key, fine for installing on your own phone.
if (-not (Test-Path debug.keystore)) {
    Invoke-Tool keytool -genkeypair -keystore debug.keystore -storepass android -keypass android -alias debug -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Debug'
}
Invoke-Tool "$tools\apksigner.bat" sign --ks debug.keystore --ks-pass pass:android --out fit3-sender.apk build\aligned.apk
Write-Host 'Built fit3-sender.apk'
