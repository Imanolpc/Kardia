# Kardia — Reglas del Proyecto

App Android nativa (Kotlin + Jetpack Compose, `imanolpc.kardia`, `minSdk 26`, `compileSdk/targetSdk 36`, JDK 17) que genera flashcards Anki (`.apkg` y AnkiDroid ContentProvider) con IA local LiteRT-LM (`litertlm-android:0.20.1`, catálogo propio en `Imanolpc/Kardia-Models`).

## Comandos locales de compilación y verificación (PowerShell)
- **Compilar debug:** `$env:JAVA_HOME='C:\Program Files\Android\Android Studio1\jbr'; .\gradlew.bat assembleDebug`
- **Tests unitarios:** `$env:JAVA_HOME='C:\Program Files\Android\Android Studio1\jbr'; .\gradlew.bat testDebugUnitTest`
- **Listar dispositivos:** `& 'C:\Users\imano\AppData\Local\Android\Sdk\platform-tools\adb.exe' devices`
- **Instalar y lanzar:** `& 'C:\Users\imano\AppData\Local\Android\Sdk\platform-tools\adb.exe' install -r app\build\outputs\apk\debug\app-debug.apk; & 'C:\Users\imano\AppData\Local\Android\Sdk\platform-tools\adb.exe' shell am start -n imanolpc.kardia/.MainActivity`
- **Ver logs de IA/errores:** `& 'C:\Users\imano\AppData\Local\Android\Sdk\platform-tools\adb.exe' logcat -d -s KardiaAI:V AndroidRuntime:E`

## Restricciones críticas
- Mantener los IDs de prueba de AdMob en `debug` y nunca commitear `keystore.properties` ni secretos.
- Ejecutar la inferencia LiteRT-LM siempre fuera del hilo principal (`Dispatchers.IO`/`Default`) y preservar la prevención de LMK.
- No romper la estabilidad de `notes.guid` (SHA-256 + Base64 10 chars), `mid` ni `csum` en el compilador offline `.apkg`.

## Copiloto de flujo y contexto
Cuando aplique de forma clara, añade al final una única línea discreta con el aviso:
- `[Skill]`: flujo repetible o corrección útil para crear/actualizar una `SKILL.md`.
- `[Fork]`: desvío o investigación ruidosa que convenga aislar en subagente o hilo aparte.
- `[Compact]`: hilo largo o cierre de fase donde convenga `/compact` o abrir chat nuevo.
- `[Regla]`: convención permanente o instrucción obsoleta que convenga fijar o podar en `AGENTS.md`.
- `[Verificar]`: comprobación rápida sugerida antes de dar por cerrado un cambio.
