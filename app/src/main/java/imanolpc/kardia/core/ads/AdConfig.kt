package imanolpc.kardia.core.ads

import imanolpc.kardia.BuildConfig

/**
 * Configuración centralizada de identificadores para Google Mobile Ads (AdMob).
 *
 * En modo Debug o si no se especifican propiedades de release, se emplean
 * automáticamente los identificadores de prueba oficiales de Google.
 *
 * Para compilar en Producción con IDs reales:
 * Añadir en `gradle.properties` (o variables de entorno / flags CLI):
 * ADMOB_RELEASE_APP_ID=ca-app-pub-XXXXXXXXXXXXX~YYYYYYYYYY
 * ADMOB_RELEASE_BANNER_ID=ca-app-pub-XXXXXXXXXXXXX/ZZZZZZZZZZ
 */
object AdConfig {
    // ID de aplicación de prueba oficial de Google
    const val SAMPLE_APP_ID = "ca-app-pub-3940256099942544~3347511713"

    // ID de bloque de anuncios de prueba oficial para Banner Adaptativo / Estándar
    const val TEST_BANNER_AD_UNIT_ID = "ca-app-pub-3940256099942544/6300978111"

    /**
     * Devuelve el ID de bloque de anuncios a utilizar (dinámico según build type).
     */
    val bannerAdUnitId: String
        get() = BuildConfig.ADMOB_BANNER_ID
}
