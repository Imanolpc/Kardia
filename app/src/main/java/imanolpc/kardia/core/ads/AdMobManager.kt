package imanolpc.kardia.core.ads

import android.content.Context
import android.util.Log
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Administrador global de Google Mobile Ads (AdMob).
 * Garantiza inicialización en hilo secundario y manejo a prueba de fallos offline.
 */
object AdMobManager {
    private const val TAG = "KardiaAdMob"

    @Volatile
    private var isInitialized = false

    /**
     * Inicializa el SDK de AdMob de forma asíncrona para evitar cualquier bloqueo del hilo principal (UI).
     */
    fun initialize(context: Context) {
        if (isInitialized) return

        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Habilita configuración de pruebas si es necesario
                val configuration = RequestConfiguration.Builder()
                    .build()
                MobileAds.setRequestConfiguration(configuration)

                MobileAds.initialize(context.applicationContext) { status ->
                    isInitialized = true
                    Log.d(TAG, "AdMob inicializado correctamente: ${status.adapterStatusMap}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error inicializando AdMob (tolerante a fallos offline)", e)
            }
        }
    }

    fun isReady(): Boolean = isInitialized
}
