# Guía de Compilación para Producción (Google Play Store)

Esta guía documenta los pasos necesarios para compilar y generar los artefactos firmados de producción de **Kardia** para su subida a Google Play Console.

---

## 1. Firma de Producción (Keystore)

El proyecto cuenta con configuración automática de firma en `app/build.gradle.kts` a través de `keystore.properties`:

- **Archivo de propiedades:** `keystore.properties` (en la raíz del proyecto).
- **Keystore:** `kardia-release-key.jks`.
- **Alias:** `kardia-alias`.

Al compilar en modo `release`, Gradle detecta `keystore.properties` y firma automáticamente el Android App Bundle (.aab) y el APK.

---

## 2. Configuración de Identificadores de Google AdMob

El proyecto está preparado para alternar de forma transparente entre los identificadores de prueba de Google y los identificadores de producción.

Si **no** se especifican propiedades de producción, el compilador utilizará automáticamente los IDs oficiales de prueba de Google AdMob.

### Para compilar con IDs reales de producción de AdMob:

Añadir al archivo `gradle.properties` (o pasar como parámetros `-P` en Gradle):

```properties
ADMOB_RELEASE_APP_ID=ca-app-pub-XXXXXXXXXXXXXXXX~YYYYYYYYYY
ADMOB_RELEASE_BANNER_ID=ca-app-pub-XXXXXXXXXXXXXXXX/ZZZZZZZZZZ
```

O bien directamente por línea de comandos:
```powershell
cmd.exe /c "set JAVA_HOME=C:\Program Files\Android\Android Studio1\jbr&& gradlew.bat bundleRelease -PADMOB_RELEASE_APP_ID=ca-app-pub-XXX~YYY -PADMOB_RELEASE_BANNER_ID=ca-app-pub-XXX/ZZZ"
```

---

## 3. Comandos de Compilación

### Generar Android App Bundle (.aab) para Google Play (Recomendado)
```powershell
cmd.exe /c "set JAVA_HOME=C:\Program Files\Android\Android Studio1\jbr&& gradlew.bat bundleRelease"
```
- **Salida:** `app/build/outputs/bundle/release/app-release.aab`
- Este archivo está firmado, optimizado y ofuscado con R8 y listo para subir al track de pruebas internas, cerradas o producción en **Google Play Console**.

### Generar APK de Release Firmado (Para pruebas directas en dispositivo)
```powershell
cmd.exe /c "set JAVA_HOME=C:\Program Files\Android\Android Studio1\jbr&& gradlew.bat assembleRelease"
```
- **Salida:** `app/build/outputs/apk/release/app-release.apk`

### Compilación rápida de depuración (Debug)
```powershell
cmd.exe /c "set JAVA_HOME=C:\Program Files\Android\Android Studio1\jbr&& gradlew.bat assembleDebug"
```
- **Salida:** `app/build/outputs/apk/debug/app-debug.apk`

---

## 4. Estructura de Publicidad Implementada (Paso 4)
- **Localización del Anuncio:** Exclusivamente en la pantalla de generación con IA (`GeneratingLayout`).
- **Comportamiento:** Mientras el modelo local analiza el texto y genera las tarjetas, se muestra el banner de AdMob.
- **Resto de la app:** 100% limpia de publicidad.
- **Tolerancia offline:** Si el dispositivo está sin conexión o el anuncio falla, no interrumpe el flujo ni muestra huecos en la interfaz.
