---
name: kardia-release-audit
description: >-
  Audita el estado de Kardia, tests unitarios y E2E en dispositivo, compilación Release/R8, catálogo OTA y
  requisitos de Google Play Store. Usar cuando el usuario pida revisar cómo va la app, pasar a producción,
  compilar un .aab o comprobar errores y regresiones antes de publicar.
---

# Kardia Release & Health Audit

Ejecuta siempre el script repetible antes de dar el visto bueno para producción o Play Console.

## 1. Script repetible todo-en-uno (`tools/run_kardia_checks.ps1`)

```powershell
powershell -ExecutionPolicy Bypass -File ".\tools\run_kardia_checks.ps1"
```

- Flags opcionales:
  - `-SkipDeviceTests`: omite las pruebas ADB/on-device si no hay teléfono conectado.
  - `-ReinstallOnSignatureMismatch`: solo si el usuario autoriza reemplazar una instalación firmada con otra clave (borra datos locales).
  - `-BuildBundle`: compila además `bundleRelease` (`.aab`).
- Qué valida automáticamente:
  1. Seguridad Git (`keystore.properties` y `*.jks` sin trackear).
  2. `testDebugUnitTest`: **15** tests JVM (`FlashcardGenerationEngineTest`, `AnkiApkgCompilerTest`, `ModelCatalogTest`).
  3. Catálogo OTA en vivo en `https://raw.githubusercontent.com/Imanolpc/Kardia-Models/main/models.json` (`HTTP 200` y `Content-Length == sizeBytes`).
  4. `assembleDebug`, `assembleRelease` (R8) y `lintDebug` (único error tolerable: `PropertyEscape` en `local.properties`).
  5. Si hay dispositivo ADB conectado: instala `app-debug.apk`, despierta la pantalla, ejecuta **7** tests on-device (`KardiaOnDeviceE2ETest` + `KardiaUiNavigationTest`: descarga OTA real, inferencia LiteRT-LM, navegación UI, pulsación de botones, generación desde pantalla, Biblioteca, estudio SM-2, `.apkg` + `FileProvider` y `default_web_client_id`), reinstala `app-debug.apk` y verifica arranque limpio de `MainActivity`.

## 2. Checklist manual de Play Store antes de subir `.aab`

- **Versión:** incrementar `versionCode` en `app/build.gradle.kts` si ya se subió la versión anterior a Play Console.
- **AdMob y GDPR (UMP):** `debug` usa IDs de prueba; `release` toma `ADMOB_RELEASE_*` de `gradle.properties`. Confirmar formulario GDPR publicado en AdMob y `ConsentManager.gatherConsent()` activo en `MainActivity`.
- **Google Sign-In:** `GoogleAuthHelper` usa `R.string.default_web_client_id` directo y `NoCredentialException`; verificar que el SHA-1 de Play App Signing está en `app/google-services.json`; `AuthScreen.kt` sin promesas de sync cloud.
- **Exportación, Anki y memoria:** `FileProvider` + `ShareHelper.kt`, permiso runtime `READ_WRITE_DATABASE`, estabilidad de `notes.guid`/`STATIC_MODEL_ID`/`csum` en `AnkiApkgCompiler.kt`, diálogo único de modelos en `MainAppNavigation.kt` y `engine.close()` + `System.gc()` en `finally`.
- **Política de dispositivo ADB:** nunca instalar `app-release.apk` para pruebas rutinarias (lleva IDs reales de AdMob) ni desinstalar sin confirmación.
