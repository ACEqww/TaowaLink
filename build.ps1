param(
    [string]$VersionCode = '2',
    [string]$VersionName = '1.0.1'
)

# Build script for TaowaLink. No Gradle required.
#
# Requirements:
#   - JDK 21 (JAVA_HOME)
#   - Android SDK with platform android-37.2 and build-tools 37.0.0
#   - Python 3 on PATH (Pillow only needed for scripts/gen_icons.py)
#
# Override paths with environment variables:
#   ANDROID_SDK_ROOT / ANDROID_HOME, ANDROID_BUILD_TOOLS_VERSION,
#   ANDROID_PLATFORM_VERSION, JAVA_HOME.
#
# Usage:
#   powershell -File build.ps1
#   powershell -File build.ps1 -VersionCode 3 -VersionName 1.0.2

$ErrorActionPreference = 'Stop'

$Root = Split-Path -Parent $MyInvocation.MyCommand.Path
$Sdk = if ($env:ANDROID_SDK_ROOT) {
    $env:ANDROID_SDK_ROOT
} elseif ($env:ANDROID_HOME) {
    $env:ANDROID_HOME
} else {
    'D:\AndroidSdk'
}
$BuildToolsVersion = if ($env:ANDROID_BUILD_TOOLS_VERSION) { $env:ANDROID_BUILD_TOOLS_VERSION } else { '37.0.0' }
$PlatformVersion = if ($env:ANDROID_PLATFORM_VERSION) { $env:ANDROID_PLATFORM_VERSION } else { 'android-37.2' }
$BuildTools = Join-Path $Sdk "build-tools\$BuildToolsVersion"
$AndroidJar = Join-Path $Sdk "platforms\$PlatformVersion\android.jar"
$JavaHome = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { 'C:\Program Files\Java\jdk-21.0.11' }
$Javac = Join-Path $JavaHome 'bin\javac.exe'
$LambdaStubs = Join-Path $BuildTools 'core-lambda-stubs.jar'
$Keytool = Join-Path $JavaHome 'bin\keytool.exe'
$Aapt2 = Join-Path $BuildTools 'aapt2.exe'
$D8 = Join-Path $BuildTools 'd8.bat'
$ZipAlign = Join-Path $BuildTools 'zipalign.exe'
$ApkSigner = Join-Path $BuildTools 'apksigner.bat'

$App = Join-Path $Root 'app\src\main'
$Build = Join-Path $Root 'build'
$Gen = Join-Path $Build 'gen'
$Classes = Join-Path $Build 'classes'
$DexDir = Join-Path $Build 'dex'
$Keystore = Join-Path $Build 'debug.keystore'
$OutApk = Join-Path $Build 'TaowaLink.apk'

function Step($name) { Write-Host "==> $name" -ForegroundColor Cyan }
function Run($exe, $arguments) {
    $prev = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    & $exe @arguments
    $code = $LASTEXITCODE
    $ErrorActionPreference = $prev
    if ($code -ne 0) { throw "failed ($code): $exe $arguments" }
}

foreach ($p in @($AndroidJar, $Javac, $Aapt2, $D8, $ZipAlign, $ApkSigner, $Keytool)) {
    if (!(Test-Path $p)) { throw "missing tool: $p" }
}

if (Test-Path $Build) {
    Get-ChildItem $Build -Force | Where-Object { $_.Name -ne 'debug.keystore' } | Remove-Item -Recurse -Force -ErrorAction SilentlyContinue
} else {
    New-Item -ItemType Directory $Build | Out-Null
}
New-Item -ItemType Directory $Gen, $Classes, $DexDir -Force | Out-Null

Step 'aapt2 compile'
Run $Aapt2 @('compile', '--dir', (Join-Path $App 'res'), '-o', (Join-Path $Build 'res.zip'))

Step 'aapt2 link'
Run $Aapt2 @(
    'link', '-o', (Join-Path $Build 'base.apk'),
    '-I', $AndroidJar,
    '--manifest', (Join-Path $App 'AndroidManifest.xml'),
    '-R', (Join-Path $Build 'res.zip'),
    '-A', (Join-Path $App 'assets'),
    '--java', $Gen,
    '--min-sdk-version', '26',
    '--target-sdk-version', '37',
    '--version-code', $VersionCode,
    '--version-name', $VersionName,
    '--auto-add-overlay'
)

Step 'javac'
$Sources = @(Get-ChildItem -Path (Join-Path $App 'java'), $Gen -Recurse -Filter *.java | ForEach-Object { $_.FullName })
Write-Host ("    {0} source files" -f $Sources.Count)
$javacArgs = @(
    '-encoding', 'UTF-8',
    '-source', '8', '-target', '8',
    '-bootclasspath', "$AndroidJar;$LambdaStubs",
    '-classpath', $AndroidJar,
    '-d', $Classes,
    '-nowarn'
) + $Sources
Run $Javac $javacArgs

Step 'jar'
$Jar = Join-Path $Build 'classes.jar'
Run (Join-Path $JavaHome 'bin\jar.exe') @('cf', $Jar, '-C', $Classes, '.')

Step 'd8'
Run $D8 @(
    '--release', '--min-api', '26',
    '--lib', $AndroidJar,
    '--output', $DexDir,
    $Jar
)

Step 'package'
Run 'python' @(
    (Join-Path $Root 'scripts\package_apk.py'),
    (Join-Path $Build 'base.apk'),
    (Join-Path $DexDir 'classes.dex'),
    (Join-Path $Build 'unaligned.apk'),
    (Join-Path $Root 'libs\jniLibs')
)

Step 'zipalign'
Run $ZipAlign @('-P', '16', '-f', '4', (Join-Path $Build 'unaligned.apk'), (Join-Path $Build 'aligned.apk'))

if (!(Test-Path $Keystore)) {
    Step 'generate debug keystore'
    Run $Keytool @(
        '-genkeypair', '-keystore', $Keystore,
        '-storepass', 'android', '-keypass', 'android',
        '-alias', 'androiddebugkey',
        '-dname', 'CN=TaowaLink Debug,O=TaowaLink,C=CN',
        '-keyalg', 'RSA', '-keysize', '2048', '-validity', '10000'
    )
}

Step 'apksigner sign'
Run $ApkSigner @(
    'sign',
    '--ks', $Keystore,
    '--ks-pass', 'pass:android',
    '--key-pass', 'pass:android',
    '--ks-key-alias', 'androiddebugkey',
    '--out', $OutApk,
    (Join-Path $Build 'aligned.apk')
)

Step 'apksigner verify'
Run $ApkSigner @('verify', '--verbose', '--print-certs', $OutApk)

Step 'aapt2 badging'
Run $Aapt2 @('dump', 'badging', $OutApk)

Write-Host ""
Write-Host ("APK: {0} ({1:N1} MB)" -f $OutApk, ((Get-Item $OutApk).Length / 1MB)) -ForegroundColor Green
