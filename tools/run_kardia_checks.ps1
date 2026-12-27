param(
    [switch]$SkipDeviceTests,
    [switch]$ReinstallOnSignatureMismatch,
    [switch]$BuildBundle
)

$ErrorActionPreference = "Stop"

$env:JAVA_HOME = "C:\Program Files\Android\Android Studio1\jbr"
$Adb = "C:\Users\imano\AppData\Local\Android\Sdk\platform-tools\adb.exe"
$CatalogUrl = "https://raw.githubusercontent.com/Imanolpc/Kardia-Models/main/models.json"
$PackageId = "imanolpc.kardia"

function Write-Section([string]$Title) {
    Write-Host ""
    Write-Host "============================================================" -ForegroundColor Cyan
    Write-Host " $Title" -ForegroundColor Cyan
    Write-Host "============================================================" -ForegroundColor Cyan
}

# 1. Seguridad Git (secretos fuera de staging/tracking)
Write-Section "1. Verificando secretos y estado Git"
$trackedSecrets = git ls-files keystore.properties *.jks *.keystore
if ($trackedSecrets) {
    throw "PELIGRO: Hay archivos de firma trackeados en Git: $trackedSecrets"
}
Write-Host "[OK] keystore.properties y keystores no están trackeados en Git." -ForegroundColor Green

# 2. Tests Unitarios JVM
Write-Section "2. Ejecutando tests unitarios JVM (testDebugUnitTest)"
& .\gradlew.bat testDebugUnitTest
if ($LASTEXITCODE -ne 0) { throw "Fallo en testDebugUnitTest" }

$totalUnitTests = 0
$totalUnitFailures = 0
Get-ChildItem "app\build\test-results\testDebugUnitTest\*.xml" | ForEach-Object {
    [xml]$x = Get-Content $_.FullName
    $tests = [int]$x.testsuite.tests
    $failures = [int]$x.testsuite.failures + [int]$x.testsuite.errors
    $totalUnitTests += $tests
    $totalUnitFailures += $failures
    Write-Host "  - $($_.Name): $tests tests, $failures fallos"
}
if ($totalUnitTests -eq 0 -or $totalUnitFailures -gt 0) {
    throw "Suite unitaria inválida: tests=$totalUnitTests, failures=$totalUnitFailures"
}

# 3. Verificación en vivo del catálogo OTA en Imanolpc/Kardia-Models
Write-Section "3. Verificando catálogo OTA en vivo (HTTP 200 + Content-Length)"
$catalog = (Invoke-WebRequest -Uri $CatalogUrl -UseBasicParsing -TimeoutSec 15).Content | ConvertFrom-Json
if ($catalog.Count -lt 1) { throw "El catálogo remoto está vacío" }
foreach ($m in $catalog) {
    $head = Invoke-WebRequest -Uri $m.downloadUrl -Method Head -MaximumRedirection 5 -TimeoutSec 15 -UseBasicParsing
    $remoteSize = [int64]$head.Headers["Content-Length"]
    if ($head.StatusCode -ne 200 -or $remoteSize -ne [int64]$m.sizeBytes) {
        throw "Error en modelo $($m.id): HTTP $($head.StatusCode), remoteSize=$remoteSize vs expected=$($m.sizeBytes)"
    }
    Write-Host ("  [OK] {0} -> HTTP {1} ({2} bytes)" -f $m.id, $head.StatusCode, $remoteSize) -ForegroundColor Green
}

# 4. Compilación Debug, Release (R8) y Lint
Write-Section "4. Compilando Debug, Release (R8) y Lint"
$gradleTasks = @("assembleDebug", "assembleRelease", "lintDebug")
if ($BuildBundle) {
    $gradleTasks += "bundleRelease"
}
& .\gradlew.bat @gradleTasks
if ($LASTEXITCODE -ne 0) { throw "Fallo en compilación/lint" }

$lintMatch = Select-String -Path "app\build\reports\lint-results-debug.html" -Pattern "Lint Report:.*" | Select-Object -First 1
if ($lintMatch) {
    Write-Host "  $($lintMatch.Line.Trim())"
}

# 5. Pruebas reales en dispositivo conectado (ADB)
Write-Section "5. Pruebas reales en dispositivo Android (ADB)"
$deviceLines = & $Adb devices | Select-String -Pattern "^\S+\s+device$"
if ($SkipDeviceTests) {
    Write-Host "[OMITIDO] -SkipDeviceTests activado." -ForegroundColor Yellow
} elseif (-not $deviceLines) {
    Write-Host "[AVISO] No hay ningún dispositivo conectado por ADB. Conecta el móvil y re-ejecuta para pasar los tests E2E on-device." -ForegroundColor Yellow
} else {
    $serial = ($deviceLines[0].Line -split "\s+")[0]
    $model = (& $Adb -s $serial shell getprop ro.product.model).Trim()
    $androidVer = (& $Adb -s $serial shell getprop ro.build.version.release).Trim()
    Write-Host "Dispositivo detectado: $model (Android $androidVer, serial=$serial)"

    $apkPath = "app\build\outputs\apk\debug\app-debug.apk"
    $prevEap = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    $installOut = (& $Adb -s $serial install -r $apkPath 2>&1) -join "`n"
    $installCode = $LASTEXITCODE
    $ErrorActionPreference = $prevEap
    if ($installCode -ne 0) {
        if ($installOut -match "INSTALL_FAILED_UPDATE_INCOMPATIBLE" -and $ReinstallOnSignatureMismatch) {
            Write-Host "[INFO] Firma distinta detectada. Desinstalando versión previa (-ReinstallOnSignatureMismatch)..." -ForegroundColor Yellow
            & $Adb -s $serial uninstall $PackageId | Out-Null
            & $Adb -s $serial install $apkPath
            if ($LASTEXITCODE -ne 0) { throw "Error instalando $apkPath tras desinstalar." }
        } else {
            throw "Fallo instalando $apkPath`: $installOut`nSi deseas reemplazar una instalación con otra firma, pasa -ReinstallOnSignatureMismatch."
        }
    }
    Write-Host "[OK] app-debug.apk instalado correctamente." -ForegroundColor Green

    # Despertar pantalla para pruebas de interfaz Compose
    & $Adb -s $serial shell input keyevent KEYCODE_WAKEUP | Out-Null
    & $Adb -s $serial shell wm dismiss-keyguard | Out-Null

    & $Adb -s $serial logcat -c
    Write-Host "Ejecutando pruebas instrumentadas (E2E motor + UI Compose) en $model..."
    & .\gradlew.bat connectedDebugAndroidTest
    if ($LASTEXITCODE -ne 0) {
        Write-Host "--- LOGCAT DE ERROR ---" -ForegroundColor Red
        & $Adb -s $serial logcat -d -s KardiaE2E:V KardiaAI:V AndroidRuntime:E TestRunner:E
        throw "Fallo en connectedDebugAndroidTest"
    }

    $totalAndroidTests = 0
    $totalAndroidFailures = 0
    Get-ChildItem "app\build\outputs\androidTest-results\connected\debug\*.xml" -ErrorAction SilentlyContinue | ForEach-Object {
        [xml]$ax = Get-Content $_.FullName
        $t = [int]$ax.testsuite.tests
        $f = [int]$ax.testsuite.failures + [int]$ax.testsuite.errors
        $totalAndroidTests += $t
        $totalAndroidFailures += $f
        Write-Host "  - $($_.Name): $t tests, $f fallos"
    }
    if ($totalAndroidTests -eq 0 -or $totalAndroidFailures -gt 0) {
        throw "Suite on-device inválida: tests=$totalAndroidTests, failures=$totalAndroidFailures"
    }

    Write-Host "`n--- Evidencia de pruebas on-device (KardiaE2E + KardiaAI) ---" -ForegroundColor Green
    & $Adb -s $serial logcat -d -s KardiaE2E:I KardiaAI:V

    # AGP desinstala la app al terminar connectedDebugAndroidTest; reinstalar para verificar arranque real
    & $Adb -s $serial install -r $apkPath | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "Error reinstalando $apkPath tras connectedDebugAndroidTest." }

    # Lanzar app principal y confirmar arranque sin crashes
    & $Adb -s $serial logcat -c
    & $Adb -s $serial shell am start -n "$PackageId/.MainActivity" | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "Error al lanzar $PackageId/.MainActivity." }
    Start-Sleep -Seconds 4
    $pidRaw = (& $Adb -s $serial shell pidof $PackageId) | Out-String
    $appPid = $pidRaw.Trim()
    $crashes = (& $Adb -s $serial logcat -d -s AndroidRuntime:E | Select-String -Pattern "FATAL EXCEPTION")
    if (-not $appPid -or $crashes) {
        & $Adb -s $serial logcat -d -s AndroidRuntime:E
        throw "La aplicación no quedó viva o tuvo FATAL EXCEPTION tras el arranque."
    }
    Write-Host "[OK] MainActivity arrancó limpia en $model (PID=$appPid, 0 crashes)." -ForegroundColor Green
}

Write-Section "RESUMEN FINAL: TODAS LAS COMPROBACIONES SUPERADAS"
Write-Host "- Tests unitarios JVM: $totalUnitTests pasados ($totalUnitFailures fallos)" -ForegroundColor Green
Write-Host "- Catálogo OTA Imanolpc/Kardia-Models: $($catalog.Count) modelos HTTP 200 verificados" -ForegroundColor Green
Write-Host "- Compilación Debug + Release (R8) + Lint: OK" -ForegroundColor Green
if (-not $SkipDeviceTests -and $deviceLines) {
    Write-Host "- Tests instrumentados on-device ($totalAndroidTests pasados, $totalAndroidFailures fallos) + arranque MainActivity: OK" -ForegroundColor Green
}
