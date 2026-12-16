param(
    [switch]$SkipBuild,
    [string]$Flow = ".maestro\flows\smoke"
)

$ErrorActionPreference = "Stop"

$RootDir = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
Set-Location $RootDir

# Ensure common Maestro and Android SDK tool paths are on PATH
$ExtraPaths = @(
    (Join-Path $env:USERPROFILE ".maestro\bin"),
    (Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools")
)
foreach ($p in $ExtraPaths) {
    if ((Test-Path $p) -and ($env:PATH -notlike "*$p*")) {
        $env:PATH = "$p;$env:PATH"
    }
}

function Require-Command {
    param([string]$Name, [string]$Hint)
    if (-not (Get-Command $Name -ErrorAction SilentlyContinue)) {
        Write-Error "Required command '$Name' not found in PATH. $Hint"
        exit 1
    }
}

Require-Command "adb" "Install Android SDK Platform-Tools and add platform-tools to PATH."
Require-Command "node" "Install Node.js 22+."
Require-Command "npm" "Install npm."
Require-Command "maestro" "Install Maestro CLI: https://maestro.mobile.dev/getting-started/installing-maestro"

# Detect booted Android emulator or connected USB device
$DeviceSerial = $env:ANDROID_SERIAL
if ([string]::IsNullOrWhiteSpace($DeviceSerial)) {
    $DeviceLines = & adb devices | Select-Object -Skip 1
    foreach ($line in $DeviceLines) {
        if ($line -match '^(\S+)\s+device\s*$') {
            $DeviceSerial = $Matches[1]
            break
        }
    }
}

if ([string]::IsNullOrWhiteSpace($DeviceSerial)) {
    Write-Error "No booted Android emulator or device detected. Start an AVD in Android Studio (or connect a device) and retry."
    exit 1
}

$env:ANDROID_SERIAL = $DeviceSerial
Write-Host "Using Android target: $DeviceSerial"

if ($DeviceSerial -like "emulator-*") {
    if ([string]::IsNullOrWhiteSpace($env:FIREBASE_EMULATOR_HOST)) {
        $env:FIREBASE_EMULATOR_HOST = "10.0.2.2"
    }
} else {
    if ([string]::IsNullOrWhiteSpace($env:FIREBASE_EMULATOR_HOST)) {
        $env:FIREBASE_EMULATOR_HOST = "127.0.0.1"
    }
    Write-Host "Physical device detected; configuring adb reverse for ports 9099 and 8085..."
    & adb -s $DeviceSerial reverse tcp:9099 tcp:9099
    & adb -s $DeviceSerial reverse tcp:8085 tcp:8085
}

# Ensure pinned Firebase CLI is installed
$FirebaseBin = Join-Path $RootDir "node_modules\.bin\firebase.cmd"
if (-not (Test-Path $FirebaseBin)) {
    Write-Host "Installing pinned Firebase CLI via npm ci..."
    & npm ci --no-audit --no-fund
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}

# Restore debug.keystore if needed
$DebugKeystore = Join-Path $RootDir "debug.keystore"
$DebugKeystoreB64 = Join-Path $RootDir "debug.keystore.base64"
if ((-not (Test-Path $DebugKeystore)) -and (Test-Path $DebugKeystoreB64)) {
    Write-Host "Restoring debug.keystore from debug.keystore.base64..."
    $b64 = (Get-Content -Raw $DebugKeystoreB64) -replace '\s+', ''
    [System.IO.File]::WriteAllBytes($DebugKeystore, [System.Convert]::FromBase64String($b64))
}

# Build Debug APK in Firebase Emulator Mode
if (-not $SkipBuild) {
    Write-Host "Building Debug APK with Firebase Emulator Mode (host=$($env:FIREBASE_EMULATOR_HOST))..."
    $Gradlew = Join-Path $RootDir "gradlew.bat"
    if (Test-Path $Gradlew) {
        & $Gradlew :app:assembleDebug `
            "-PuseFirebaseEmulator=true" `
            "-PfirebaseEmulatorHost=$($env:FIREBASE_EMULATOR_HOST)"
    } elseif (Get-Command "gradle" -ErrorAction SilentlyContinue) {
        & gradle :app:assembleDebug `
            "-PuseFirebaseEmulator=true" `
            "-PfirebaseEmulatorHost=$($env:FIREBASE_EMULATOR_HOST)"
    } else {
        Write-Error "Neither gradlew.bat nor gradle was found."
        exit 1
    }
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}

if ([string]::IsNullOrWhiteSpace($env:FIREBASE_PROJECT_ID))          { $env:FIREBASE_PROJECT_ID = "gen-lang-client-0542576536" }
if ([string]::IsNullOrWhiteSpace($env:FIRESTORE_DATABASE_ID))        { $env:FIRESTORE_DATABASE_ID = "ai-studio-android-pawguard-3e0ccb54-f0ca-49d5-a00d-a019f3acfb8e" }
if ([string]::IsNullOrWhiteSpace($env:E2E_ANDROID_EMAIL))            { $env:E2E_ANDROID_EMAIL = "e2e-android@pawguard.test" }
if ([string]::IsNullOrWhiteSpace($env:E2E_ANDROID_PASSWORD))         { $env:E2E_ANDROID_PASSWORD = "PawGuardTest123!" }
if ([string]::IsNullOrWhiteSpace($env:E2E_ANDROID_ADMIN_EMAIL))      { $env:E2E_ANDROID_ADMIN_EMAIL = "e2e-admin@pawguard.test" }
if ([string]::IsNullOrWhiteSpace($env:E2E_ANDROID_ADMIN_PASSWORD))   { $env:E2E_ANDROID_ADMIN_PASSWORD = "PawGuardAdmin123!" }
if ([string]::IsNullOrWhiteSpace($env:E2E_ANDROID_BLOCKED_EMAIL))    { $env:E2E_ANDROID_BLOCKED_EMAIL = "e2e-blocked@pawguard.test" }
if ([string]::IsNullOrWhiteSpace($env:E2E_ANDROID_BLOCKED_PASSWORD)) { $env:E2E_ANDROID_BLOCKED_PASSWORD = "PawGuardBlocked123!" }

function Test-PortOpen {
    param([int]$Port)
    try {
        $client = New-Object System.Net.Sockets.TcpClient
        $async = $client.BeginConnect("127.0.0.1", $Port, $null, $null)
        $connected = $async.AsyncWaitHandle.WaitOne(1000, $false)
        if ($connected) { $client.EndConnect($async) }
        $client.Close()
        return $connected
    } catch {
        return $false
    }
}

$EmulatorProc = $null
$EmulatorOutLog = Join-Path $env:TEMP "firebase-emulators-local.out.log"
$EmulatorErrLog = Join-Path $env:TEMP "firebase-emulators-local.err.log"

try {
    if (-not ((Test-PortOpen 9099) -and (Test-PortOpen 8085))) {
        Write-Host "Starting Firebase Auth (9099) & Firestore (8085) Emulators..."
        $EmulatorProc = Start-Process -FilePath "cmd.exe" `
            -ArgumentList "/c", "`"$FirebaseBin`" --config firebase.emulator-android.json emulators:start --project $($env:FIREBASE_PROJECT_ID) --only auth,firestore" `
            -WorkingDirectory $RootDir `
            -RedirectStandardOutput $EmulatorOutLog `
            -RedirectStandardError $EmulatorErrLog `
            -NoNewWindow `
            -PassThru
    } else {
        Write-Host "Reusing already-running local Firebase Emulators (Auth :9099, Firestore :8085)."
    }

    Write-Host "Seeding Android E2E accounts into Firebase Emulators..."
    & node scripts/seed-android-emulator.mjs
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

    $ResultsDir = Join-Path $RootDir "maestro-results"
    New-Item -ItemType Directory -Force -Path $ResultsDir | Out-Null

    $ApkPath = Join-Path $RootDir "app\build\outputs\apk\debug\app-debug.apk"
    if (-not (Test-Path $ApkPath)) {
        Write-Error "Debug APK not found at $ApkPath. Run without -SkipBuild first."
        exit 1
    }

    Write-Host "Installing Debug APK on $DeviceSerial..."
    & adb -s $DeviceSerial install -r -g $ApkPath
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

    & adb -s $DeviceSerial logcat -c 2>$null

    Write-Host "Running Maestro tests: $Flow"
    $env:MAESTRO_CLI_NO_ANALYTICS = "1"
    $ErrorActionPreference = "Continue"
    & maestro --device $DeviceSerial test `
        --format junit `
        --output (Join-Path $ResultsDir "junit.xml") `
        -e "E2E_ANDROID_EMAIL=$($env:E2E_ANDROID_EMAIL)" `
        -e "E2E_ANDROID_PASSWORD=$($env:E2E_ANDROID_PASSWORD)" `
        -e "E2E_ANDROID_ADMIN_EMAIL=$($env:E2E_ANDROID_ADMIN_EMAIL)" `
        -e "E2E_ANDROID_ADMIN_PASSWORD=$($env:E2E_ANDROID_ADMIN_PASSWORD)" `
        -e "E2E_ANDROID_BLOCKED_EMAIL=$($env:E2E_ANDROID_BLOCKED_EMAIL)" `
        -e "E2E_ANDROID_BLOCKED_PASSWORD=$($env:E2E_ANDROID_BLOCKED_PASSWORD)" `
        -e "FIREBASE_EMULATOR_HOST=$($env:FIREBASE_EMULATOR_HOST)" `
        $Flow
    $MaestroExit = $LASTEXITCODE
    $ErrorActionPreference = "Stop"

    $LogcatPath = Join-Path $ResultsDir "logcat.txt"
    & adb -s $DeviceSerial logcat -d | Out-File -FilePath $LogcatPath -Encoding utf8

    if ($MaestroExit -ne 0) {
        Write-Host "=== Maestro failed (exit $MaestroExit) ==="
        Write-Host "Saved full logcat to: $LogcatPath"
        Write-Host "Emulator logs: $EmulatorOutLog / $EmulatorErrLog"
        Write-Host "--- Filtered Android logcat ---"
        Select-String -Path $LogcatPath -Pattern "FirebaseEmulatorConfig|PawGuardRepo|PawGuardVM|FirebaseAuth|Firestore|Auth|AndroidRuntime|FATAL|Exception|com\.aistudio\.pawguard" |
            Select-Object -Last 100 |
            ForEach-Object { $_.Line }
    }

    exit $MaestroExit
} finally {
    if ($null -ne $EmulatorProc -and -not $EmulatorProc.HasExited) {
        Write-Host "Stopping local Firebase Emulators..."
        & taskkill /PID $EmulatorProc.Id /T /F 2>$null | Out-Null
    }
}
